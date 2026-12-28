package com.rani.ai;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.telecom.TelecomManager;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Deterministic, on-device contact lookup and outgoing-call coordinator.
 * Reads only contact display names and phone numbers; never logs contact data.
 */
public final class ContactCallResolver {
    private static final long PENDING_TTL_MS = 60_000L;
    private static final int MAX_CHOICES = 5;

    private static final class Choice {
        final String number;
        final String label;
        Choice(String number, String label) {
            this.number = number;
            this.label = label;
        }
    }

    private static List<Choice> pendingChoices;
    private static long pendingAt;

    private ContactCallResolver() {}

    /**
     * Returns null when this is not a contact-call intent (or it is a numeric
     * number call, which remains handled by the existing dialer path).
     */
    public static synchronized String handle(Context context, String rawCommand) {
        String command = normalize(rawCommand);
        if (command.isEmpty()) return null;

        if (pendingChoices != null) {
            if (System.currentTimeMillis() - pendingAt > PENDING_TTL_MS) {
                clearPending();
            } else {
                int selected = selectionIndex(command);
                if (selected >= 0) {
                    if (selected >= pendingChoices.size()) {
                        clearPending();
                        return "این شماره در فهرست انتخاب‌ها نیست؛ دوباره نام مخاطب رو بگو.";
                    }
                    Choice choice = pendingChoices.get(selected);
                    clearPending();
                    return placeCall(context, choice.number);
                }
                if (command.equals("لغو") || command.equals("بیخیال") || command.equals("انصراف")) {
                    clearPending();
                    return "انتخاب تماس لغو شد.";
                }
            }
        }

        String name = extractContactName(command);
        if (name == null || name.isEmpty()) return null;

        String digits = command.replaceAll("[^0-9+]", "");
        if (digits.replace("+", "").length() >= 5) return null;

        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS)
                != PackageManager.PERMISSION_GRANTED) {
            return "برای پیدا کردن مخاطب‌ها، اجازه «مخاطبین • فقط خواندن» رو از تنظیمات رانی فعال کن.";
        }

        List<Choice> matches = findMatches(context, name);
        if (matches.isEmpty()) {
            return "مخاطبی با نام «" + name + "» و شماره ذخیره‌شده پیدا نکردم؛ می‌تونی شماره رو مستقیم بگی تا شماره‌گیر رو باز کنم.";
        }
        if (matches.size() == 1) return placeCall(context, matches.get(0).number);

        pendingChoices = matches.subList(0, Math.min(matches.size(), MAX_CHOICES));
        pendingAt = System.currentTimeMillis();
        StringBuilder answer = new StringBuilder("چند شماره برای «")
                .append(name).append("» پیدا کردم. بگو شماره چندم رو بگیرم: ");
        for (int i = 0; i < pendingChoices.size(); i++) {
            Choice choice = pendingChoices.get(i);
            if (i > 0) answer.append("؛ ");
            answer.append(numberWord(i + 1)).append("، ")
                    .append(choice.label).append("، پایان شماره ")
                    .append(lastFour(choice.number));
        }
        if (matches.size() > MAX_CHOICES) answer.append("؛ برای بقیه شماره‌ها نام مخاطب رو دقیق‌تر بگو");
        return answer.toString();
    }

    private static List<Choice> findMatches(Context context, String requestedName) {
        Map<String, Choice> unique = new LinkedHashMap<>();
        String exact = normalizeName(requestedName);
        List<Choice> exactMatches = new ArrayList<>();
        List<Choice> partialMatches = new ArrayList<>();
        Uri uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI;
        String[] projection = {
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.TYPE,
                ContactsContract.CommonDataKinds.Phone.LABEL
        };
        try (Cursor cursor = context.getContentResolver().query(uri, projection, null, null,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE NOCASE ASC")) {
            if (cursor == null) return exactMatches;
            int nameCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME);
            int numberCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER);
            int typeCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.TYPE);
            int labelCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.LABEL);
            while (cursor.moveToNext()) {
                String displayName = nameCol >= 0 ? cursor.getString(nameCol) : null;
                String number = numberCol >= 0 ? cursor.getString(numberCol) : null;
                if (displayName == null || number == null || number.trim().isEmpty()) continue;
                String candidate = normalizeName(displayName);
                boolean isExact = candidate.equals(exact);
                boolean isPrefix = candidate.startsWith(exact + " ");
                if (!isExact && !isPrefix) continue;

                String key = number.replaceAll("[^0-9+]", "");
                if (key.isEmpty() || unique.containsKey(key)) continue;
                int type = typeCol >= 0 ? cursor.getInt(typeCol) : ContactsContract.CommonDataKinds.Phone.TYPE_OTHER;
                String custom = labelCol >= 0 ? cursor.getString(labelCol) : null;
                CharSequence typeLabel = ContactsContract.CommonDataKinds.Phone.getTypeLabel(
                        context.getResources(), type, custom);
                String label = displayName + "، " + (typeLabel == null ? "شماره" : typeLabel.toString());
                Choice choice = new Choice(number.trim(), label);
                unique.put(key, choice);
                if (isExact) exactMatches.add(choice); else partialMatches.add(choice);
            }
        } catch (SecurityException ignored) {
            return new ArrayList<>();
        } catch (Exception ignored) {
            return new ArrayList<>();
        }
        return exactMatches.isEmpty() ? partialMatches : exactMatches;
    }

    private static String placeCall(Context context, String number) {
        if (context.checkSelfPermission(Manifest.permission.CALL_PHONE)
                != PackageManager.PERMISSION_GRANTED) {
            return "مخاطب پیدا شد؛ برای تماس مستقیم، اجازه «تماس مستقیم • شماره‌گیری» رو از تنظیمات رانی فعال کن.";
        }
        try {
            TelecomManager telecom = (TelecomManager) context.getSystemService(Context.TELECOM_SERVICE);
            if (telecom == null) return "سرویس تماس گوشی در دسترس نیست؛ می‌تونم شماره رو در صفحه شماره‌گیر باز کنم.";
            telecom.placeCall(Uri.fromParts("tel", number, null), new Bundle());
            return "درخواست تماس با مخاطب ثبت شد.";
        } catch (SecurityException e) {
            return "اندروید اجازه تماس مستقیم نداد؛ مجوز تماس رو بررسی کن.";
        } catch (Exception e) {
            return "تماس مستقیم انجام نشد؛ می‌تونی دوباره فرمان بدی یا شماره‌گیر رو باز کنی.";
        }
    }

    private static String extractContactName(String command) {
        String value = command.trim();
        String[] prefixes = {"زنگ بزن به ", "تماس بگیر با ", "تماس با ", "به ", "با "};
        String[] suffixes = {" زنگ بزن", " تماس بگیر", " زنگ بزن لطفا", " رو بگیر", " را بگیر"};
        for (String prefix : prefixes) {
            if (!value.startsWith(prefix)) continue;
            value = value.substring(prefix.length()).trim();
            for (String suffix : suffixes) {
                if (value.endsWith(suffix)) {
                    value = value.substring(0, value.length() - suffix.length()).trim();
                    break;
                }
            }
            if (value.endsWith(" تماس")) value = value.substring(0, value.length() - 6).trim();
            if (value.endsWith(" زنگ")) value = value.substring(0, value.length() - 4).trim();
            return cleanName(value);
        }
        if (value.startsWith("تماس بگیر با ")) {
            return cleanName(value.substring("تماس بگیر با ".length()));
        }
        return null;
    }

    private static String cleanName(String value) {
        String name = value.replaceAll("^(لطفا|خواهشا|مثلا)\\s*", "")
                .replaceAll("\\s+(رو|را)$", "").trim();
        if (name.isEmpty() || name.length() > 80 || name.matches(".*[0-9+].*")) return null;
        if (name.matches("(شماره گیری|شماره|تماس|زنگ|بگیر|بزن)")) return null;
        return name;
    }

    private static int selectionIndex(String command) {
        String value = command.replace("شماره", "").replace("گزینه", "").trim();
        if (value.matches("اولی( رو بگیر)?|اول( رو بگیر)?|یک( رو بگیر)?|۱( رو بگیر)?")) return 0;
        if (value.matches("دومی( رو بگیر)?|دوم( رو بگیر)?|دو( رو بگیر)?|۲( رو بگیر)?")) return 1;
        if (value.matches("سومی( رو بگیر)?|سوم( رو بگیر)?|سه( رو بگیر)?|۳( رو بگیر)?")) return 2;
        if (value.matches("چهارمی( رو بگیر)?|چهارم( رو بگیر)?|چهار( رو بگیر)?|۴( رو بگیر)?")) return 3;
        if (value.matches("پنجمی( رو بگیر)?|پنجم( رو بگیر)?|پنج( رو بگیر)?|۵( رو بگیر)?")) return 4;
        return -1;
    }

    private static String numberWord(int index) {
        switch (index) {
            case 1: return "اول";
            case 2: return "دوم";
            case 3: return "سوم";
            case 4: return "چهارم";
            default: return "پنجم";
        }
    }

    private static String lastFour(String number) {
        String digits = number.replaceAll("[^0-9]", "");
        return digits.length() <= 4 ? digits : digits.substring(digits.length() - 4);
    }

    private static synchronized void clearPending() {
        pendingChoices = null;
        pendingAt = 0L;
    }

    private static String normalize(String value) {
        return IntentNormalizer.normalize(value == null ? "" : value)
                .replace('ي', 'ی').replace('ك', 'ک')
                .replace('‌', ' ').replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT);
    }

    private static String normalizeName(String value) {
        String normalized = Normalizer.normalize(normalize(value), Normalizer.Form.NFKC);
        return normalized.replaceAll("[^\\p{L}\\p{N} ]", "")
                .replaceAll("\\s+", " ").trim();
    }
}
