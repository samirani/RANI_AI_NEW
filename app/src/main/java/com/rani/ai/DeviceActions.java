package com.rani.ai;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.telecom.TelecomManager;
import android.provider.CalendarContract;
import android.provider.ContactsContract;
import android.provider.Settings;

import java.util.Locale;
import java.util.HashSet;
import java.util.Set;

/**
 * Safe device actions for RANI. Calls require explicit spoken confirmation
 * and CALL_PHONE permission; SMS opens the system composer for user approval.
 */
public final class DeviceActions {
    private DeviceActions() {}

    public static String execute(Context context, String raw) {
        String s = IntentNormalizer.normalize(raw);
        try {
            if (pendingCall != null && has(s, "شماره گیر دستی", "شماره‌گیر دستی",
                    "شماره گیر رو باز کن", "شماره‌گیر رو باز کن")) {
                return openPendingCallInDialer(context);
            }
            String pendingCallResponse = handlePendingCall(context, s);
            if (pendingCallResponse != null) return pendingCallResponse;
            if (isCallRequest(s)) return prepareCall(context, s);

            if (has(s, "اعلان های اخیر", "اعلان های گوشی", "اعلان ها چی اومده", "پیام های اعلان", "نوتیفیکیشن های اخیر")) {
                String notifications = RaniNotificationListener.getRecent(context);
                return notifications == null || notifications.isEmpty()
                        ? "اعلان تازه‌ای ذخیره نشده. اول دسترسی اعلان‌ها رو از تنظیمات رانی فعال کن."
                        : notifications;
            }
            if (has(s, "دسترسی پذیری", "کنترل صفحه", "فعال سازی کنترل گوشی", "تنظیمات دسترس پذیری")) {
                open(context, new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                return "تنظیمات دسترس‌پذیری باز شد؛ سرویس RANI AI را فقط اگر می‌خواهی خودت فعال کن.";
            }
            if (has(s, "تنظیمات اعلان", "دسترسی اعلان", "خواندن اعلان")) {
                open(context, new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
                return "تنظیمات دسترسی اعلان‌ها باز شد؛ اجازه را خودت انتخاب کن.";
            }
            if (has(s, "مجوزهای رانی", "مجوز برنامه", "دسترسی های برنامه", "تنظیمات مجوز")) {
                open(context, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + context.getPackageName())));
                return "صفحه مجوزها و تنظیمات RANI AI باز شد.";
            }
            if (has(s, "مکان من", "لوکیشن من", "موقعیت من", "نقشه اطراف")) {
                open(context, new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
                return "تنظیمات مکان باز شد. بعد از فعال‌کردن مکان، می‌تونی درخواست مسیر یا جست‌وجوی مکان بدی.";
            }
            if (has(s, "مسیر به ", "مسیریابی به ", "نقشه به ")) {
                String destination = extractAfter(s, new String[]{"مسیر به ", "مسیریابی به ", "نقشه به "});
                if (destination.isEmpty()) return "مقصد رو هم بگو؛ مثلاً مسیر به حافظیه شیراز.";
                Uri uri = Uri.parse("google.navigation:q=" + Uri.encode(destination));
                Intent map = new Intent(Intent.ACTION_VIEW, uri).setPackage("com.google.android.apps.maps");
                if (!canResolve(context, map)) map = new Intent(Intent.ACTION_VIEW,
                        Uri.parse("geo:0,0?q=" + Uri.encode(destination)));
                open(context, map);
                return "مسیریابی به «" + destination + "» باز شد؛ مسیر رو بررسی کن.";
            }
            if (has(s, "مخاطب ", "شماره ", "شماره تماس ")) {
                String name = extractAfter(s, new String[]{"مخاطب ", "شماره تماس ", "شماره "});
                if (!name.isEmpty() && has(s, "شماره", "مخاطب")) {
                    if (android.os.Build.VERSION.SDK_INT >= 23
                            && context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                        requestPermission(context, Manifest.permission.READ_CONTACTS,
                                "برای جست‌وجوی شماره مخاطبی که گفتی، رانی به اجازه خواندن مخاطبین نیاز دارد. فقط نام و شماره لازم برای همین جست‌وجو خوانده می‌شود.");
                        return "برای پیدا کردن شماره مخاطب، اجازه مخاطبین لازم است. پنجره مجوز اندروید را تأیید کن و بعد فرمان را دوباره بگو.";
                    }
                    ContactResult contact = findContact(context, name);
                    if (contact == null) return "شماره‌ای برای «" + name + "» پیدا نکردم؛ مجوز مخاطبین رو بررسی کن.";
                    if (contact.ambiguous) return "چند شماره یا مخاطب با نام «" + name + "» پیدا شد؛ نام کامل‌تری بگو تا اشتباهی تماس یا پیامک باز نشود.";
                    String number = contact.number;
                    if (has(s, "پیام", "پیامک", "اس ام اس")) {
                        open(context, new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number))));
                        return "صفحه پیامک برای «" + name + "» باز شد؛ متن و ارسال با تأیید خودته.";
                    }
                    return "شماره «" + name + "» پیدا شد: " + normalizePhoneNumber(number) + ". اگر می‌خواهی تماس بگیرم، بگو «به " + name + " زنگ بزن»؛ برای پیامک هم بگو پیامک به " + name + ".";
                }
            }
            if (has(s, "رویداد جدید", "قرار ملاقات", "ثبت قرار", "یادآور تقویم")) {
                Intent event = new Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI);
                event.putExtra(CalendarContract.Events.TITLE, "قرار با کمک رانی");
                open(context, event);
                return "فرم رویداد تقویم باز شد؛ عنوان و زمان رو کامل کن و ذخیره کن.";
            }
            if (has(s, "مدیریت فایل", "فایل های گوشی", "فایل‌های گوشی", "باز کردن فایل ها")) {
                Intent files = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                files.addCategory(Intent.CATEGORY_OPENABLE);
                files.setType("*/*");
                open(context, files);
                return "انتخاب‌گر فایل گوشی باز شد؛ فایل موردنظرت رو انتخاب کن.";
            }
        } catch (SecurityException e) {
            return "برای این کار مجوز لازم فعاله نیست؛ از تنظیمات مجوزهای RANI AI اجازه بده.";
        } catch (Exception e) {
            return "این قابلیت روی گوشی در دسترس نبود یا برنامهٔ لازم نصب نیست.";
        }
        return null;
    }

    private static final long PENDING_CALL_TIMEOUT_MS = 60_000L;
    private static volatile PendingCall pendingCall;
    private static volatile PendingCall callAfterSpeech;
    private static final String CALL_AFTER_SPEECH_PREFIX = "\u0001RANI_CALL_AFTER_SPEECH:";

    private static final class PendingCall {
        final String number;
        final String label;
        final long createdAt;
        PendingCall(String number, String label) {
            this.number = number;
            this.label = label;
            this.createdAt = System.currentTimeMillis();
        }
    }

    private static boolean isCallRequest(String command) {
        return has(command, "تماس با", "تماس بگیر", "زنگ بزن", "شماره گیری", "شماره‌گیری", "شماره رو بگیر", "شماره بگیر");
    }

    private static String prepareCall(Context context, String command) {
        if (containsMultiplePhoneNumbers(command)) return "چند شماره در فرمان شنیدم؛ لطفاً هر بار فقط یک شماره را بگو.";
        String number = extractPhoneNumber(command);
        String label;
        if (number != null) {
            label = number;
        } else {
            String name = extractCallName(command);
            if (name.isEmpty()) return "نام مخاطب یا شماره تلفن را واضح بگو.";
            if (android.os.Build.VERSION.SDK_INT >= 23
                    && context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                requestPermission(context, Manifest.permission.READ_CONTACTS,
                        "برای پیدا کردن شماره مخاطبی که گفتی، رانی به اجازه خواندن مخاطبین نیاز دارد. فقط نام و شماره لازم برای همین تماس خوانده می‌شود.");
                return "برای پیدا کردن شماره مخاطب، اجازه مخاطبین لازم است. پنجره مجوز اندروید را بررسی کن؛ اگر نمایش داده نشد، برنامه رانی را باز کن و دوباره فرمان بده.";
            }
            ContactResult contact = findContact(context, name);
            if (contact == null) return "مخاطبی با نام «" + name + "» و شماره قابل استفاده پیدا نکردم.";
            if (contact.ambiguous) return "چند شماره یا مخاطب با نام «" + name + "» پیدا شد؛ نام کامل‌تر یا شماره دقیق را بگو تا اشتباهی تماس نگیرم.";
            number = normalizePhoneNumber(contact.number);
            label = name + " (" + number + ")";
        }
        if (number == null || number.replaceAll("[^0-9]", "").length() < 7
                || number.replaceAll("[^0-9]", "").length() > 15) {
            return "شماره تلفن کامل و معتبری پیدا نکردم؛ شماره را دوباره بگو.";
        }
        if (android.os.Build.VERSION.SDK_INT >= 23
                && context.checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            requestPermission(context, Manifest.permission.CALL_PHONE,
                    "برای برقراری تماس، رانی به اجازه شماره‌گیری نیاز دارد. مجوز را تأیید کن و فرمان تماس را دوباره بگو.");
            return "برای شروع تماس اجازه شماره‌گیری لازم است. پنجره مجوز اندروید را تأیید کن و فرمان تماس را دوباره بگو.";
        }
        TelecomManager telecomManager =
                (TelecomManager) context.getSystemService(Context.TELECOM_SERVICE);
        if (telecomManager == null) {
            return "سرویس تماس تلفنی روی این گوشی در دسترس نیست؛ هیچ تماسی برقرار نشد.";
        }
        // The voice service speaks the short announcement first, then dispatches the call.
        // Never put the phone number into the announcement or ordinary chat text.
        callAfterSpeech = new PendingCall(number, label);
        return CALL_AFTER_SPEECH_PREFIX + (number != null && !label.equals("شماره واردشده") ? "contact" : "number");
    }

    private static String handlePendingCall(Context context, String command) {
        PendingCall pending = pendingCall;
        if (pending == null) return null;
        if (System.currentTimeMillis() - pending.createdAt > PENDING_CALL_TIMEOUT_MS) {
            pendingCall = null;
            if (isCallRequest(command)) return null;
            return "مهلت تأیید تماس گذشت؛ اگر هنوز می‌خواهی تماس بگیری، دوباره فرمان بده.";
        }
        if (has(command, "نه", "لغو", "بیخیال", "بی خیال", "منصرف شدم")) {
            pendingCall = null;
            return "باشه، تماس لغو شد.";
        }
        // A bare acknowledgement such as "باشه" can refer to unrelated conversation.
        // Require an explicit call-specific confirmation before any direct dial attempt.
        if (has(command, "بله تماس بگیر", "آره تماس بگیر", "اره تماس بگیر",
                "تأیید تماس", "تایید تماس", "تماس رو برقرار کن", "تماس را برقرار کن",
                "شروع تماس", "الان تماس بگیر")) {
            if (android.os.Build.VERSION.SDK_INT >= 23
                    && context.checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
                requestPermission(context, Manifest.permission.CALL_PHONE,
                        "برای شروع تماس تلفنی، رانی به اجازه شماره‌گیری نیاز دارد. پس از تأیید مجوز، دوباره بگو «بله تماس بگیر» تا تماس شروع شود.");
                return "برای تماس مستقیم اجازه شماره‌گیری لازم است. پنجره مجوز اندروید را تأیید کن؛ بعد دوباره بگو «بله تماس بگیر». اگر پنجره نمایش داده نشد، برنامه رانی را باز کن و مجوز تماس را فعال کن.";
            }
            try {
                TelecomManager telecomManager =
                        (TelecomManager) context.getSystemService(Context.TELECOM_SERVICE);
                if (telecomManager == null) {
                    open(context, new Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", pending.number, null)));
                    pendingCall = null;
                    return "سرویس تماس مستقیم در دسترس نبود؛ شماره‌گیر با شماره " + pending.label + " باز شد تا خودت تماس را آغاز کنی.";
                }
                telecomManager.placeCall(Uri.fromParts("tel", pending.number, null), new Bundle());
                pendingCall = null;
                return "درخواست تماس با " + pending.label + " به سیستم تلفن ارسال شد؛ وضعیت برقراری تماس را از صفحه تماس بررسی کن.";
            } catch (SecurityException e) {
                requestPermission(context, Manifest.permission.CALL_PHONE,
                        "برای تماس مستقیم، اجازه شماره‌گیری تلفنی لازم است.");
                return "اجازه تماس مستقیم فعال نیست. مجوز تماس را تأیید کن و دوباره بگو «بله تماس بگیر».";
            } catch (Exception e) {
                try {
                    open(context, new Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", pending.number, null)));
                    pendingCall = null;
                    return "تماس مستقیم در دسترس نبود؛ شماره‌گیر با شماره " + pending.label + " باز شد تا خودت تماس را آغاز کنی.";
                } catch (Exception ignored) {
                    pendingCall = null;
                    return "باز کردن صفحه تماس ممکن نشد؛ شماره را دوباره بررسی کن.";
                }
            }
        }
        pendingCall = null;
        return null;
    }

    public static boolean isCallAfterSpeechResult(String value) {
        return value != null && value.startsWith(CALL_AFTER_SPEECH_PREFIX);
    }

    public static String callAnnouncement(String value) {
        return value != null && value.endsWith("number")
                ? "شماره رو دریافت کردم"
                : "مخاطب رو پیدا کردم";
    }

    /**
     * Dispatches only after VoiceService has finished speaking the short announcement.
     * Returns null on success; a user-facing, number-free error on failure.
     */
    public static String dispatchCallAfterSpeech(Context context) {
        PendingCall prepared = callAfterSpeech;
        callAfterSpeech = null;
        if (prepared == null) return "درخواست تماس آماده نبود؛ فرمان را دوباره بگو.";
        if (android.os.Build.VERSION.SDK_INT >= 23
                && context.checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            return "تماس شروع نشد؛ اجازه شماره‌گیری فعال نیست.";
        }
        try {
            TelecomManager telecomManager =
                    (TelecomManager) context.getSystemService(Context.TELECOM_SERVICE);
            if (telecomManager == null) return "تماس شروع نشد؛ سرویس تماس تلفنی در دسترس نیست.";
            telecomManager.placeCall(Uri.fromParts("tel", prepared.number, null), new Bundle());
            return null;
        } catch (SecurityException error) {
            return "تماس شروع نشد؛ مجوز شماره‌گیری توسط اندروید پذیرفته نشد.";
        } catch (Exception error) {
            return "تماس شروع نشد؛ سیستم تلفن نتوانست درخواست را اجرا کند.";
        }
    }

    public static String cancelPendingCall() {
        pendingCall = null;
        callAfterSpeech = null;
        return "درخواست تماس لغو شد؛ هیچ تماسی برقرار نمی‌شود.";
    }

    public static String openPendingCallInDialer(Context context) {
        PendingCall pending = pendingCall;
        if (pending == null) return "درخواست تماس فعالی برای باز کردن شماره‌گیر وجود ندارد.";
        try {
            open(context, new Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", pending.number, null)));
            pendingCall = null;
            return "شماره‌گیر با شماره " + pending.label + " باز شد؛ تماس را خودت آغاز کن.";
        } catch (Exception e) {
            pendingCall = null;
            return "باز کردن شماره‌گیر ممکن نشد؛ شماره را دوباره بررسی کن.";
        }
    }

    public static void requestPermissionAtPointOfUse(Context context, String permission, String reason) {
        requestPermission(context, permission, reason);
    }

    private static void requestPermission(Context context, String permission, String reason) {
        context.getSharedPreferences("rani_settings", Context.MODE_PRIVATE).edit()
                .putString("pending_voice_permission", permission)
                .putString("pending_voice_permission_reason", reason)
                .apply();
        Intent request = new Intent(VoiceService.ACTION_PERMISSION_NEEDED);
        request.setPackage(context.getPackageName());
        request.putExtra(VoiceService.EXTRA_PERMISSION_NAME, permission);
        request.putExtra(VoiceService.EXTRA_PERMISSION_REASON, reason);
        context.sendBroadcast(request);
    }

    private static boolean containsMultiplePhoneNumbers(String command) {
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("(?<![0-9])\\+?[0-9][0-9\\s().-]{4,}[0-9]")
                .matcher(toEnglishDigits(command));
        return matcher.find() && matcher.find();
    }

    private static String extractPhoneNumber(String command) {
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("(?<![0-9])\\+?[0-9][0-9\\s().-]{4,}[0-9]")
                .matcher(toEnglishDigits(command));
        if (matcher.find()) {
            String number = normalizePhoneNumber(matcher.group());
            if (number != null && number.replaceAll("[^0-9]", "").length() >= 7) return number;
        }

        StringBuilder spokenDigits = new StringBuilder();
        String[] tokens = toEnglishDigits(command).split("\\s+");
        for (String token : tokens) {
            String digit = spokenDigit(token);
            if (digit != null) {
                spokenDigits.append(digit);
            } else if (!isCallFiller(token)) {
                return null;
            }
        }
        return spokenDigits.length() >= 7 ? spokenDigits.toString() : null;
    }

    private static String spokenDigit(String token) {
        switch (token) {
            case "صفر": case "zero": return "0";
            case "یک": case "يه": case "یه": case "one": return "1";
            case "دو": case "two": return "2";
            case "سه": case "three": return "3";
            case "چهار": case "four": return "4";
            case "پنج": case "five": return "5";
            case "شش": case "six": return "6";
            case "هفت": case "seven": return "7";
            case "هشت": case "eight": return "8";
            case "نه": case "nine": return "9";
            default: return null;
        }
    }

    private static boolean isCallFiller(String token) {
        return token.equals("به") || token.equals("با") || token.equals("برای")
                || token.equals("زنگ") || token.equals("بزن") || token.equals("تماس")
                || token.equals("بگیر") || token.equals("شماره") || token.equals("تلفن")
                || token.equals("موبایل") || token.equals("شماره‌گیری") || token.equals("شماره گیری")
                || token.equals("گیری") || token.equals("رو") || token.equals("را");
    }

    private static String normalizePhoneNumber(String value) {
        if (value == null) return null;
        String normalized = toEnglishDigits(value);
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("\\+?[0-9][0-9\\s().-]*[0-9]")
                .matcher(normalized);
        String digits = matcher.find() ? matcher.group() : normalized.replaceAll("[^0-9+]", "");
        digits = digits.replaceAll("[^0-9+]", "");
        int plus = digits.indexOf('+');
        if (plus > 0) digits = digits.replace("+", "");
        if (digits.indexOf('+') == 0) digits = "+" + digits.substring(1).replace("+", "");
        else digits = digits.replace("+", "");
        return digits;
    }

    private static String toEnglishDigits(String value) {
        if (value == null) return "";
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c >= '۰' && c <= '۹') c = (char) ('0' + (c - '۰'));
            else if (c >= '٠' && c <= '٩') c = (char) ('0' + (c - '٠'));
            out.append(c);
        }
        return out.toString();
    }

    private static String extractCallName(String command) {
        String name = command;
        String[] remove = {"زنگ بزن", "تماس بگیر", "تماس", "شماره گیری", "شماره‌گیری", "شماره رو بگیر", "شماره بگیر", "شماره"};
        for (String phrase : remove) name = name.replace(phrase, " ");
        name = name.replace("به ", " ").replace("با ", " ").replace("برای ", " ")
                .replace("را ", " ").replace(" رو", " ").replaceAll("\\s+", " ").trim();
        return name;
    }

    private static final class ContactResult {
        final String number;
        final boolean ambiguous;
        ContactResult(String number, boolean ambiguous) {
            this.number = number;
            this.ambiguous = ambiguous;
        }
    }

    private static ContactResult findContact(Context context, String name) {
        if (android.os.Build.VERSION.SDK_INT >= 23
                && context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return null;
        }
        ContactResult exact = queryContact(context, name, false);
        if (exact != null) return exact;
        return queryContact(context, name, true);
    }

    private static ContactResult queryContact(Context context, String name, boolean partial) {
        Cursor cursor = null;
        Set<String> matches = new HashSet<>();
        String selectedNumber = null;
        try {
            cursor = context.getContentResolver().query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    new String[]{ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                            ContactsContract.CommonDataKinds.Phone.NUMBER},
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + (partial ? " LIKE ?" : " = ?"),
                    new String[]{partial ? "%" + name + "%" : name},
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC");
            if (cursor != null) {
                while (cursor.moveToNext()) {
                    String displayName = cursor.getString(0);
                    String number = cursor.getString(1);
                    if (displayName == null || number == null || number.trim().isEmpty()) continue;
                    matches.add(displayName.trim() + " / " + number.trim());
                    selectedNumber = number.trim();
                    if (matches.size() > 1) return new ContactResult(null, true);
                }
            }
        } finally {
            if (cursor != null) cursor.close();
        }
        return matches.isEmpty() ? null : new ContactResult(selectedNumber, false);
    }

    private static boolean canResolve(Context context, Intent intent) {
        return intent.resolveActivity(context.getPackageManager()) != null;
    }
    private static void open(Context context, Intent intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
    }
    private static String extractAfter(String s, String[] prefixes) {
        for (String p : prefixes) {
            int i = s.indexOf(p);
            if (i >= 0) return s.substring(i + p.length()).trim();
        }
        return "";
    }
    private static boolean has(String s, String... words) {
        for (String w : words) if (s.contains(IntentNormalizer.normalize(w))) return true;
        return false;
    }
}
