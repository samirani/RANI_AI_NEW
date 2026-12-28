package com.rani.ai;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;
import android.provider.ContactsContract;
import android.provider.Settings;

import java.util.Locale;
import java.util.HashSet;
import java.util.Set;

/**
 * Safe device actions for RANI. Calls are placed directly only after an explicit
 * call command and Android's CALL_PHONE runtime permission has been granted.
 * Messages continue to open the system composer for user review.
 */
public final class DeviceActions {
    private DeviceActions() {}

    public static String execute(Context context, String raw) {
        String s = IntentNormalizer.normalize(raw);
        try {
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
            String contactName = extractContactName(s);
            boolean contactCall = has(s, "تماس", "زنگ", "زنگ بزن", "شماره گیری", "شماره‌گیری");
            boolean contactMessage = has(s, "پیام", "پیامک", "اس ام اس", "sms");
            boolean contactLookup = has(s, "مخاطب", "شماره", "تماس", "زنگ", "پیام");
            if (!contactName.isEmpty() && contactLookup && (contactCall || contactMessage
                    || has(s, "شماره", "مخاطب"))) {
                if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                    return "برای پیدا کردن مخاطب، اجازه خواندن مخاطبین لازمه. اگر موافقی از بخش تنظیمات رانی، گزینه «مخاطبین • فقط خواندن» رو بزن و اجازه رو تأیید کن.";
                }
                ContactResult contact = findContact(context, contactName);
                if (contact == null) return "برای «" + contactName + "» شماره‌ای در مخاطبین پیدا نکردم.";
                if (contact.ambiguous) return "چند شماره یا مخاطب با نام «" + contactName + "» پیدا شد؛ نام کامل‌تری بگو تا اشتباهی تماس یا پیامک باز نشود.";
                String number = contact.number;
                if (contactCall) {
                    if (context.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
                        Intent call = new Intent(Intent.ACTION_CALL, Uri.parse("tel:" + Uri.encode(number)));
                        if (!canResolve(context, call)) return "برنامه‌ای برای برقراری تماس روی گوشی پیدا نشد.";
                        open(context, call);
                        return "درخواست تماس مستقیم با «" + contactName + "» به گوشی داده شد.";
                    }
                    open(context, new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))));
                    return "برای تماس مستقیم، اجازه «تماس مستقیم • شماره‌گیری» رو از تنظیمات رانی فعال کن؛ فعلاً شماره‌گیر برای «" + contactName + "» باز شد تا خودت تماس رو بزنی.";
                }
                if (contactMessage) {
                    open(context, new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number))));
                    return "صفحه پیامک برای «" + contactName + "» باز شد؛ متن و ارسال با تأیید خودته.";
                }
                return "شماره «" + contactName + "» پیدا شد. بگو تماس یا پیامک؟";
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

    /**
     * Extracts a person's name from common spoken Persian call/message commands.
     * The returned name is intentionally conservative; unknown phrasing is not guessed.
     */
    private static String extractContactName(String command) {
        String s = IntentNormalizer.normalize(command).replaceAll("\\s+", " ").trim();
        String[] prefixes = {
                "به ", "با ", "برای ", "مخاطب ", "شماره تماس ", "شماره "
        };
        String[] suffixes = {
                " زنگ بزن", " زنگ بزن به من", " تماس بگیر", " تماس بزن",
                " پیام بده", " پیامک بده", " اس ام اس بده",
                " رو پیدا کن", " را پیدا کن", " رو بیار", " را بیار",
                " شماره رو پیدا کن", " شماره را پیدا کن", " تماس بگیر"
        };
        boolean contactIntent = has(s, "تماس", "زنگ", "پیام", "پیامک", "اس ام اس", "شماره", "مخاطب");
        if (!contactIntent) return "";
        String name = s;
        for (String prefix : prefixes) {
            if (name.startsWith(prefix)) { name = name.substring(prefix.length()).trim(); break; }
        }
        for (String suffix : suffixes) {
            if (name.endsWith(suffix)) { name = name.substring(0, name.length() - suffix.length()).trim(); break; }
        }
        if (name.startsWith("زنگ بزن به ")) name = name.substring("زنگ بزن به ".length()).trim();
        if (name.startsWith("تماس بگیر با ")) name = name.substring("تماس بگیر با ".length()).trim();
        if (name.startsWith("تماس با ")) name = name.substring("تماس با ".length()).trim();
        if (name.startsWith("پیام بده به ")) name = name.substring("پیام بده به ".length()).trim();
        if (name.startsWith("پیامک به ")) name = name.substring("پیامک به ".length()).trim();
        name = name.replaceAll("^(رو|را)\\s+", "").replaceAll("\\s+(رو|را)$", "").trim();
        if (name.isEmpty() || name.matches(".*[0-9+].*")
                || has(name, "خودم", "شماره", "مخاطب", "تماس", "زنگ", "پیام")
                || name.equals("من")) return "";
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
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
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
