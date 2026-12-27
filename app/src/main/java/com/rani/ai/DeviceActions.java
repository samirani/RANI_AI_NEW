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

/**
 * Safe device actions for RANI. Sensitive actions open the system's own
 * confirmation/editor UI; this class never silently sends messages or places calls.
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
            if (has(s, "مخاطب ", "شماره ", "شماره تماس ")) {
                String name = extractAfter(s, new String[]{"مخاطب ", "شماره تماس ", "شماره "});
                if (!name.isEmpty() && has(s, "شماره", "مخاطب")) {
                    String number = findContact(context, name);
                    if (number == null) return "شماره‌ای برای «" + name + "» پیدا نکردم؛ مجوز مخاطبین رو بررسی کن.";
                    if (has(s, "تماس", "زنگ", "شماره گیری")) {
                        open(context, new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))));
                        return "صفحه تماس با «" + name + "» باز شد؛ تماس رو خودت تأیید کن.";
                    }
                    if (has(s, "پیام", "پیامک", "اس ام اس")) {
                        open(context, new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number))));
                        return "صفحه پیامک برای «" + name + "» باز شد؛ متن و ارسال با تأیید خودته.";
                    }
                    return "شماره «" + name + "» پیدا شد. بگو تماس یا پیامک؟";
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

    private static String findContact(Context context, String name) {
        if (android.os.Build.VERSION.SDK_INT >= 23
                && context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return null;
        }
        Cursor c = null;
        try {
            c = context.getContentResolver().query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    new String[]{ContactsContract.CommonDataKinds.Phone.NUMBER},
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
                    new String[]{"%" + name + "%"},
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC");
            if (c != null && c.moveToFirst()) return c.getString(0);
        } finally {
            if (c != null) c.close();
        }
        return null;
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
