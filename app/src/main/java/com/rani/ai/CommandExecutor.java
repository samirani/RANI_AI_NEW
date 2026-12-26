package com.rani.ai;

import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.net.Uri;
import android.provider.AlarmClock;
import android.provider.Settings;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class CommandExecutor {
    private CommandExecutor() {}

    public static String execute(Context context, String raw) {
        String command = normalize(raw);
        try {
            if (containsAny(command, "ساعت چنده", "ساعت رو بگو", "الان ساعت")) {
                return "الان ساعت " + new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date()) + " است.";
            }
            if (containsAny(command, "امروز چندمه", "تاریخ امروز", "امروز چه روزیه")) {
                return "تاریخ امروز " + new SimpleDateFormat("EEEE، d MMMM yyyy", new Locale("fa", "IR")).format(new Date()) + " است.";
            }
            if (containsAny(command, "تنظیمات گوشی", "تنظیمات رو باز کن")) {
                open(context, new Intent(Settings.ACTION_SETTINGS));
                return "تنظیمات گوشی رو باز کردم.";
            }
            if (containsAny(command, "تنظیمات وای فای", "وای فای رو باز کن", "wifi")) {
                open(context, new Intent(Settings.ACTION_WIFI_SETTINGS));
                return "تنظیمات وای‌فای رو باز کردم.";
            }
            if (containsAny(command, "بلوتوث رو باز کن", "تنظیمات بلوتوث")) {
                open(context, new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
                return "تنظیمات بلوتوث رو باز کردم.";
            }
            if (containsAny(command, "صدای گوشی رو زیاد کن", "صدا رو زیاد کن", "ولوم زیاد")) {
                AudioManager audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI);
                return "صدای رسانه رو بیشتر کردم.";
            }
            if (containsAny(command, "صدای گوشی رو کم کن", "صدا رو کم کن", "ولوم کم")) {
                AudioManager audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI);
                return "صدای رسانه رو کمتر کردم.";
            }
            if (containsAny(command, "آلارم", "زنگ بیدارباش", "ساعت زنگ")) {
                Matcher m = Pattern.compile("(\\d{1,2})\\s*[:٫ و ]\\s*(\\d{1,2})").matcher(toEnglishDigits(command));
                Intent alarm = new Intent(AlarmClock.ACTION_SET_ALARM);
                alarm.putExtra(AlarmClock.EXTRA_MESSAGE, "RANI AI");
                if (m.find()) {
                    alarm.putExtra(AlarmClock.EXTRA_HOUR, Math.min(23, Integer.parseInt(m.group(1))));
                    alarm.putExtra(AlarmClock.EXTRA_MINUTES, Math.min(59, Integer.parseInt(m.group(2))));
                }
                open(context, alarm);
                return "صفحه تنظیم زنگ ساعت رو باز کردم. زمان رو بررسی و تأیید کن.";
            }
            if (containsAny(command, "تماس با", "زنگ بزن به", "شماره گیری")) {
                String digits = toEnglishDigits(command).replaceAll("[^0-9+]", "");
                if (digits.length() >= 5) {
                    Intent dial = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + digits));
                    open(context, dial);
                    return "صفحه تماس باز شد؛ قبل از تماس شماره رو بررسی کن.";
                }
                return "شماره تماس رو متوجه نشدم. لطفاً شماره رو واضح‌تر بگو.";
            }
            if (containsAny(command, "جستجو کن", "تو اینترنت بگرد", "سرچ کن")) {
                String query = command.replace("جستجو کن", "").replace("تو اینترنت بگرد", "").replace("سرچ کن", "").trim();
                open(context, new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(query))));
                return "نتایج جستجو رو باز کردم.";
            }
            String packageName = packageFor(command);
            if (packageName != null) {
                Intent launch = context.getPackageManager().getLaunchIntentForPackage(packageName);
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    context.startActivity(launch);
                    return "برنامه رو باز کردم.";
                }
                return "این برنامه روی گوشی پیدا نشد.";
            }
        } catch (Exception e) {
            return "نتونستم این فرمان رو اجرا کنم. ممکنه اندروید برای این کار اجازه یا تأیید بخواد.";
        }
        return null;
    }

    private static void open(Context c, Intent i) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        c.startActivity(i);
    }

    private static String packageFor(String c) {
        if (containsAny(c, "واتساپ", "whatsapp")) return "com.whatsapp";
        if (containsAny(c, "تلگرام", "telegram")) return "org.telegram.messenger";
        if (containsAny(c, "یوتیوب", "youtube")) return "com.google.android.youtube";
        if (containsAny(c, "کروم", "مرورگر", "chrome")) return "com.android.chrome";
        if (containsAny(c, "دوربین", "camera")) return "com.android.camera";
        if (containsAny(c, "ماشین حساب", "حسابگر", "calculator")) return "com.google.android.calculator";
        if (containsAny(c, "نقشه", "مسیریاب", "گوگل مپ")) return "com.google.android.apps.maps";
        if (containsAny(c, "پیامک", "پیام ها", "پیام‌ها")) return "com.google.android.apps.messaging";
        return null;
    }

    private static boolean containsAny(String s, String... words) {
        for (String word : words) if (s.contains(normalize(word))) return true;
        return false;
    }

    private static String normalize(String s) {
        return s == null ? "" : s.replace('ي','ی').replace('ك','ک').replace('‌',' ').toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}: +]", " ").replaceAll("\\s+", " ").trim();
    }

    private static String toEnglishDigits(String s) {
        return s.replace('۰','0').replace('۱','1').replace('۲','2').replace('۳','3').replace('۴','4').replace('۵','5').replace('۶','6').replace('۷','7').replace('۸','8').replace('۹','9');
    }
}
