package com.rani.ai;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.provider.AlarmClock;
import android.provider.Settings;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class CommandExecutor {
    private static boolean torchOn = false;
    // Context for natural follow-up commands (e.g. "خاموش", "بیشتر", "بازش کن").
    private static String lastContextTarget = null;
    private static long lastContextAt = 0L;
    private CommandExecutor() {}

    public static String execute(Context context, String raw) {
        String command = applyConversationContext(SmartCommandEngine.normalize(raw));
        rememberCommandTarget(command);
        try {
            String deviceAction = DeviceActions.execute(context, command);
            if (deviceAction != null) return deviceAction;
            Boolean screenAction = RaniAccessibilityService.execute(command);
            if (screenAction != null) {
                if (!screenAction) return RaniAccessibilityService.getLastActionError() != null
                        ? RaniAccessibilityService.getLastActionError()
                        : "این عملیات روی صفحه انجام نشد؛ هدف پیدا نشد یا قابل کلیک نبود.";
                if (RaniAccessibilityService.isCaptureRequest(command)) {
                    return "دکمه شاتر دوربین را لمس کردم؛ برای اطمینان از ذخیره‌شدن عکس، گالری را بررسی کن.";
                }
                return "کنترل صفحه انجام شد.";
            }
            if (has(command, "تنظیمات گوشی", "تنظیمات رو باز کن", "تنظیمات را باز کن")) {
                open(context, new Intent(Settings.ACTION_SETTINGS)); return "تنظیمات گوشی رو باز کردم.";
            }

            // Android 13 restricts several connectivity toggles for ordinary apps.
            if (has(command, "هات اسپات", "هات‌اسپات", "نقطه اتصال", "اشتراک اینترنت")) {
                openFirstAvailable(context, new Intent("android.settings.TETHER_SETTINGS"),
                        new Intent(Settings.ACTION_WIRELESS_SETTINGS), new Intent(Settings.ACTION_SETTINGS));
                return "صفحه تنظیمات هات‌اسپات رو باز کردم.";
            }
            if (has(command, "حالت پرواز", "پرواز رو روشن", "پرواز رو خاموش", "airplane mode")) {
                openFirstAvailable(context, new Intent("android.settings.AIRPLANE_MODE_SETTINGS"),
                        new Intent(Settings.ACTION_WIRELESS_SETTINGS), new Intent(Settings.ACTION_SETTINGS));
                return "صفحه تنظیمات حالت پرواز رو باز کردم.";
            }
            if (has(command, "اینترنت همراه", "دیتای موبایل", "داده تلفن همراه", "مصرف اینترنت")) {
                openFirstAvailable(context, new Intent("android.settings.DATA_USAGE_SETTINGS"),
                        new Intent(Settings.ACTION_WIRELESS_SETTINGS), new Intent(Settings.ACTION_SETTINGS));
                return "صفحه تنظیمات اینترنت همراه رو باز کردم.";
            }
            if (has(command, "مزاحم نشو", "عدم مزاحمت", "do not disturb")) {
                openFirstAvailable(context, new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS),
                        new Intent(Settings.ACTION_SETTINGS));
                return "صفحه تنظیمات مزاحم نشو رو باز کردم.";
            }
            if (has(command, "چرخش خودکار", "چرخش صفحه", "چرخش اتوماتیک", "auto rotate")) {
                open(context, new Intent(Settings.ACTION_DISPLAY_SETTINGS));
                return "تنظیمات نمایشگر رو باز کردم.";
            }
            if (has(command, "روشنایی", "نور صفحه رو", "نور نمایشگر")) {
                openFirstAvailable(context,
                        new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).setData(Uri.parse("package:" + context.getPackageName())),
                        new Intent(Settings.ACTION_DISPLAY_SETTINGS));
                return "صفحه تنظیمات روشنایی رو باز کردم.";
            }
            if (has(command, "وای فای رو روشن", "وای فای رو خاموش", "وای فای را روشن", "وای فای را خاموش", "وایفای رو روشن", "وایفای رو خاموش")) {
                Intent panel = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                        ? new Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
                        : new Intent(Settings.ACTION_WIFI_SETTINGS);
                openFirstAvailable(context, panel, new Intent(Settings.ACTION_WIFI_SETTINGS),
                        new Intent(Settings.ACTION_WIRELESS_SETTINGS), new Intent(Settings.ACTION_SETTINGS));
                return "پنل اینترنت باز شد؛ کلید وای‌فای رو لمس کن. اندروید اجازه تغییر بی‌واسطهٔ وای‌فای رو به برنامهٔ معمولی نمی‌ده.";
            }
            if (has(command, "بلوتوث رو روشن", "بلوتوث رو خاموش", "بلوتوث را روشن", "بلوتوث را خاموش")) {
                Intent panel = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                        ? new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                        : new Intent(Settings.ACTION_BLUETOOTH_SETTINGS);
                openFirstAvailable(context, panel, new Intent(Settings.ACTION_BLUETOOTH_SETTINGS),
                        new Intent(Settings.ACTION_WIRELESS_SETTINGS), new Intent(Settings.ACTION_SETTINGS));
                return "پنل بلوتوث باز شد؛ وضعیت بلوتوث رو از همون‌جا تغییر بده.";
            }
            if (has(command, "تنظیمات وای فای", "وای فای رو باز کن", "وای فای را باز کن", "wifi settings")) {
                open(context, new Intent(Settings.ACTION_WIFI_SETTINGS)); return "تنظیمات وای‌فای رو باز کردم.";
            }
            if (has(command, "تنظیمات بلوتوث", "بلوتوث رو باز کن", "بلوتوث را باز کن")) {
                open(context, new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); return "تنظیمات بلوتوث رو باز کردم.";
            }
            if (has(command, "تنظیمات صدا", "تنظیمات صدا رو باز کن")) {
                open(context, new Intent(Settings.ACTION_SOUND_SETTINGS)); return "تنظیمات صدا رو باز کردم.";
            }
            if (has(command, "تنظیمات صفحه", "تنظیمات نمایشگر", "نور صفحه", "تنظیمات صفحه نمایش")) {
                open(context, new Intent(Settings.ACTION_DISPLAY_SETTINGS)); return "تنظیمات نمایشگر رو باز کردم.";
            }
            if (has(command, "تنظیمات برنامه ها", "مدیریت برنامه ها", "برنامه های نصب شده")) {
                open(context, new Intent(Settings.ACTION_APPLICATION_SETTINGS)); return "تنظیمات برنامه‌ها رو باز کردم.";
            }
            if (has(command, "تنظیمات باتری", "مصرف باتری")) {
                open(context, new Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)); return "تنظیمات باتری رو باز کردم.";
            }
            if (has(command, "تنظیمات مکان", "تنظیمات موقعیت مکانی", "لوکیشن")) {
                open(context, new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)); return "تنظیمات مکان رو باز کردم.";
            }
            if (has(command, "تنظیمات تاریخ", "تنظیمات زمان", "تاریخ و ساعت")) {
                open(context, new Intent(Settings.ACTION_DATE_SETTINGS)); return "تنظیمات تاریخ و ساعت رو باز کردم.";
            }
            if (has(command, "تنظیمات حافظه", "فضای ذخیره سازی")) {
                open(context, new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)); return "تنظیمات حافظه رو باز کردم.";
            }

            // Flashlight understands natural variants and contextual one-word follow-ups.
            boolean namesTorch = has(command, "چراغ قوه", "چراغ", "فلش", "فلاش", "نور پشت گوشی", "چراغ گوشی");
            boolean asksOn = has(command, "روشن کن", "روشنش کن", "روشن", "بزن روشن");
            boolean asksOff = has(command, "خاموش کن", "خاموشش کن", "خاموش", "بزن خاموش");
            if (namesTorch && asksOn) return setTorch(context, true);
            if (namesTorch && asksOff) return setTorch(context, false);
            if (namesTorch && !asksOn && !asksOff) return setTorch(context, !torchOn);

            if (has(command, "صدای گوشی رو زیاد کن", "صدا رو زیاد کن", "ولوم زیاد", "صدا را زیاد کن", "صدای رسانه رو زیاد کن")) {
                return adjustVolume(context, AudioManager.ADJUST_RAISE);
            }
            if (has(command, "صدای گوشی رو کم کن", "صدا رو کم کن", "ولوم کم", "صدا را کم کن")) {
                return adjustVolume(context, AudioManager.ADJUST_LOWER);
            }
            if (has(command, "صدای گوشی رو قطع کن", "صدا رو قطع کن", "بی صدا کن", "سایلنت کن")) {
                return adjustVolume(context, AudioManager.ADJUST_MUTE);
            }
            if (has(command, "صدا رو وصل کن", "از بی صدا در بیار", "از حالت سکوت خارج کن")) {
                return adjustVolume(context, AudioManager.ADJUST_UNMUTE);
            }

            if (has(command, "تایمر", "زمان سنج")) {
                Matcher m = Pattern.compile("(\\d+)\\s*(ثانیه|دقیقه|ساعت)").matcher(toEnglishDigits(command));
                if (!m.find()) return "برای تایمر مدت زمان رو هم بگو؛ مثلاً تایمر ۵ دقیقه.";
                int amount = Integer.parseInt(m.group(1));
                String unit = m.group(2);
                int seconds = unit.equals("ساعت") ? amount * 3600 : unit.equals("دقیقه") ? amount * 60 : amount;
                if (seconds <= 0 || seconds > 86400) return "زمان تایمر باید بین یک ثانیه تا ۲۴ ساعت باشه.";
                Intent timer = new Intent(AlarmClock.ACTION_SET_TIMER)
                        .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                        .putExtra(AlarmClock.EXTRA_MESSAGE, "RANI AI")
                        .putExtra(AlarmClock.EXTRA_SKIP_UI, false);
                open(context, timer); return "صفحه تایمر برای " + amount + " " + unit + " باز شد؛ تأییدش کن.";
            }

            if (has(command, "آلارم", "زنگ بیدارباش", "ساعت زنگ", "زنگ ساعت")) {
                Matcher m = Pattern.compile("(\\d{1,2})\\s*[:٫.]\\s*(\\d{1,2})").matcher(toEnglishDigits(command));
                Intent alarm = new Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_MESSAGE, "RANI AI");
                if (m.find()) {
                    int hour = Integer.parseInt(m.group(1)), minute = Integer.parseInt(m.group(2));
                    if (hour > 23 || minute > 59) return "زمان آلارم درست نیست؛ ساعت و دقیقه رو بررسی کن.";
                    alarm.putExtra(AlarmClock.EXTRA_HOUR, hour).putExtra(AlarmClock.EXTRA_MINUTES, minute);
                } else {
                    Matcher hourOnly = Pattern.compile("ساعت\\s*(\\d{1,2})").matcher(toEnglishDigits(command));
                    if (hourOnly.find()) {
                        int hour = Integer.parseInt(hourOnly.group(1));
                        if (hour > 23) return "ساعت واردشده درست نیست.";
                        alarm.putExtra(AlarmClock.EXTRA_HOUR, hour).putExtra(AlarmClock.EXTRA_MINUTES, 0);
                    }
                }
                open(context, alarm); return "صفحه تنظیم زنگ ساعت باز شد؛ زمان رو بررسی و تأیید کن.";
            }

            if (has(command, "پیامک به", "اس ام اس به", "sms to")) {
                String digits = toEnglishDigits(command).replaceAll("[^0-9+]", "");
                if (digits.length() >= 5) {
                    open(context, new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + digits)));
                    return "صفحه پیامک باز شد. متن رو بنویس و خودت ارسال کن.";
                }
                return "شماره گیرنده رو واضح نگرفتم.";
            }

            if (has(command, "عکس بگیر", "یه عکس بگیر", "یک عکس بگیر", "تصویر بگیر", "take a photo", "take photo", "capture photo")) {
                return "برای ثبت عکس، دوربین را باز نگه دار و سرویس دسترس‌پذیری رانی را فعال کن تا دکمه شاتر را لمس کند.";
            }
            if (has(command, "دوربین رو باز کن", "دوربین را باز کن", "دوربین")) {
                Intent camera = new Intent("android.media.action.IMAGE_CAPTURE");
                open(context, camera); return "دوربین رو باز کردم؛ برای ثبت عکس، شاتر را لمس کن.";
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
            if (has(command, "باز کن", "اجرا کن", "برنامه")) {
                String appAnswer = launchInstalledAppByName(context, command);
                if (appAnswer != null) return appAnswer;
            }
            if (has(command, "ماشین حساب رو باز کن", "حسابگر رو باز کن", "ماشین حساب")) {
                Intent calc = context.getPackageManager().getLaunchIntentForPackage("com.google.android.calculator");
                if (calc == null) calc = context.getPackageManager().getLaunchIntentForPackage("com.miui.calculator");
                if (calc != null) { calc.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); context.startActivity(calc); return "ماشین حساب رو باز کردم."; }
                return "ماشین حساب روی گوشی پیدا نشد.";
            }
        } catch (SecurityException e) {
            return "برای این کار باید مجوز مربوطه رو از تنظیمات گوشی تأیید کنی.";
        } catch (Exception e) {
            return "نتونستم این فرمان رو اجرا کنم؛ ممکنه برنامه یا قابلیت موردنظر روی گوشی موجود نباشه.";
        }
        return null;
    }

    /**
     * Resolve very short follow-ups using the last explicit command target.
     * Context expires after 45 seconds and is cleared by unrelated speech.
     */
    private static String applyConversationContext(String command) {
        if (command == null || command.isEmpty()) return command;
        boolean shortFollowUp = command.matches("(روشن|روشن کن|روشنش کن|خاموش|خاموش کن|خاموشش کن|بیشتر|بیشتر کن|زیاد کن|کمتر|کمتر کن|کم کن|قطع|قطع کن|وصل|وصل کن|باز کن|بازش کن|همونو باز کن|همونو روشن کن|همونو خاموش کن)");
        if (!shortFollowUp) return command;
        if (lastContextTarget == null || System.currentTimeMillis() - lastContextAt > 45000L) {
            lastContextTarget = null;
            return command;
        }
        String action = command.replace("همونو", "").trim();
        if (action.isEmpty()) action = command;
        return lastContextTarget + " " + action;
    }

    private static void rememberCommandTarget(String command) {
        String target = null;
        if (has(command, "چراغ قوه", "چراغ گوشی", "فلش", "فلاش")) target = "چراغ قوه";
        else if (has(command, "وای فای", "وایفای")) target = "وای فای";
        else if (has(command, "بلوتوث")) target = "بلوتوث";
        else if (has(command, "حالت پرواز", "پرواز")) target = "حالت پرواز";
        else if (has(command, "هات اسپات", "نقطه اتصال", "اشتراک اینترنت")) target = "هات اسپات";
        else if (has(command, "دیتای موبایل", "اینترنت همراه", "داده تلفن همراه")) target = "اینترنت همراه";
        else if (has(command, "مزاحم نشو", "عدم مزاحمت")) target = "مزاحم نشو";
        else if (has(command, "چرخش خودکار", "چرخش صفحه")) target = "چرخش خودکار";
        else if (has(command, "روشنایی", "نور صفحه", "نور نمایشگر")) target = "روشنایی";
        else if (has(command, "مکان", "لوکیشن", "موقعیت مکانی")) target = "مکان";
        else if (has(command, "صدا", "ولوم", "بلندی صدا")) target = "صدا";
        else {
            String app = packageFor(command);
            if (app != null) target = command;
        }
        if (target != null) {
            lastContextTarget = target;
            lastContextAt = System.currentTimeMillis();
        } else if (!command.matches("(روشن|روشن کن|روشنش کن|خاموش|خاموش کن|خاموشش کن|بیشتر|بیشتر کن|زیاد کن|کمتر|کمتر کن|کم کن|قطع|قطع کن|وصل|وصل کن|باز کن|بازش کن)")) {
            lastContextTarget = null;
            lastContextAt = 0L;
        }
    }

    /** تشخیص پاسخ‌های خطا تا موفقیت فقط پس از اجرای واقعی اعلام شود. */
    public static boolean isFailureResult(String result) {
        if (result == null || result.trim().isEmpty()) return true;
        String value = normalize(result);
        return has(value,
                "پیدا نشد", "متوجه نشدم", "واضح نگرفتم", "در دسترس نیست",
                "پشتیبانی نمی کنه", "نتونستم", "نمی تونم", "باید مجوز",
                "مجوز مربوطه", "زمان تایمر باید", "زمان آلارم درست نیست",
                "ساعت واردشده درست نیست");
    }

    private static String launchInstalledAppByName(Context context, String command) {
        String wanted = normalize(command)
                .replace("لطفا", "").replace("خواهشا", "")
                .replace("برنامه", "").replace("اپلیکیشن", "").replace("اپ", "")
                .replace("رو باز کن", "").replace("را باز کن", "").replace("باز کن", "")
                .replace("اجرا کن", "").replace("رو اجرا کن", "").trim();
        if (wanted.isEmpty()) return null;
        try {
            Intent query = new Intent(Intent.ACTION_MAIN);
            query.addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> apps = context.getPackageManager().queryIntentActivities(query, 0);
            ResolveInfo best = null;
            int bestScore = 0;
            boolean ambiguousBest = false;
            for (ResolveInfo info : apps) {
                if (info.activityInfo == null) continue;
                String label = normalize(String.valueOf(info.loadLabel(context.getPackageManager())));
                if (label.isEmpty()) continue;
                int score = 0;
                if (label.equals(wanted)) score = 1000 + label.length();
                else if (label.contains(wanted)) score = 500 + wanted.length();
                else if (wanted.contains(label) && label.length() > 2) score = 300 + label.length();
                if (score > bestScore) { bestScore = score; best = info; ambiguousBest = false; }
                else if (score > 0 && score == bestScore && best != null
                        && (!best.activityInfo.packageName.equals(info.activityInfo.packageName)
                        || !best.activityInfo.name.equals(info.activityInfo.name))) {
                    ambiguousBest = true;
                }
            }
            if (best != null && bestScore >= 300 && ambiguousBest) {
                return "چند برنامه با نام مشابه پیدا کردم؛ نام دقیق‌تر برنامه را بگو تا اشتباهی برنامه دیگری باز نشود.";
            }
            if (best != null && bestScore >= 300) {
                Intent launch = new Intent(Intent.ACTION_MAIN);
                launch.addCategory(Intent.CATEGORY_LAUNCHER);
                launch.setClassName(best.activityInfo.packageName, best.activityInfo.name);
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(launch);
                return "برنامه «" + best.loadLabel(context.getPackageManager()) + "» رو باز کردم.";
            }
        } catch (Exception ignored) { }
        return null;
    }

    private static String setTorch(Context context, boolean enabled) {
        try {
            if (android.os.Build.VERSION.SDK_INT < 23) return "این گوشی از کنترل چراغ‌قوه پشتیبانی نمی‌کنه.";
            if (context.checkSelfPermission(android.Manifest.permission.CAMERA)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                DeviceActions.requestPermissionAtPointOfUse(context, android.Manifest.permission.CAMERA,
                        "برای کنترل چراغ‌قوه، رانی به اجازه دوربین نیاز دارد. این دسترسی فقط برای روشن و خاموش کردن فلاش استفاده می‌شود.");
                return "برای کنترل چراغ‌قوه، اجازه دوربین لازم است. پنجره مجوز اندروید را تأیید کن و بعد فرمان را دوباره بگو.";
            }
            CameraManager manager = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
            for (String id : manager.getCameraIdList()) {
                CameraCharacteristics c = manager.getCameraCharacteristics(id);
                Boolean flash = c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                Integer facing = c.get(CameraCharacteristics.LENS_FACING);
                if (Boolean.TRUE.equals(flash) && (facing == null || facing == CameraCharacteristics.LENS_FACING_BACK)) {
                    manager.setTorchMode(id, enabled);
                    torchOn = enabled;
                    return enabled ? "چراغ‌قوه رو روشن کردم." : "چراغ‌قوه رو خاموش کردم.";
                }
            }
            return "چراغ‌قوه در دسترس نیست.";
        } catch (SecurityException e) {
            return "اجازه دوربین برای چراغ‌قوه فعال نیست؛ مجوز را تأیید کن و فرمان را دوباره بگو.";
        } catch (Exception e) {
            return "نتونستم چراغ‌قوه رو کنترل کنم.";
        }
    }

    private static String adjustVolume(Context context, int direction) {
        AudioManager audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (audio == null) return "کنترل صدای رسانه در اندروید در دسترس نیست.";
        try {
            int before = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
            boolean mutedBefore = audio.isStreamMute(AudioManager.STREAM_MUSIC);
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI);
            int after = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
            boolean mutedAfter = audio.isStreamMute(AudioManager.STREAM_MUSIC);
            if (direction == AudioManager.ADJUST_RAISE) {
                if (after > before) return "صدای رسانه رو بیشتر کردم.";
                return "صدای رسانه از قبل روی بیشترین مقدار بود.";
            }
            if (direction == AudioManager.ADJUST_LOWER) {
                if (after < before) return "صدای رسانه رو کمتر کردم.";
                return "صدای رسانه از قبل روی کمترین مقدار بود.";
            }
            if (direction == AudioManager.ADJUST_MUTE) {
                return mutedAfter || audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0
                        ? "صدای رسانه قطع شد." : "اندروید اجازه بی‌صداکردن این جریان صدا را نداد.";
            }
            if (direction == AudioManager.ADJUST_UNMUTE) {
                return !mutedAfter && (mutedBefore || after > 0)
                        ? "صدای رسانه دوباره فعال شد." : "صدای رسانه از قبل فعال بود یا اندروید اجازه تغییر نداد.";
            }
            return "وضعیت صدای رسانه تغییر نکرد.";
        } catch (RuntimeException error) {
            return "اندروید اجازه تغییر صدای رسانه را نداد.";
        }
    }
    private static void open(Context context, Intent intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
    }
    private static void openFirstAvailable(Context context, Intent... intents) {
        PackageManager pm = context.getPackageManager();
        for (Intent intent : intents) {
            if (intent.resolveActivity(pm) != null) {
                open(context, intent);
                return;
            }
        }
        throw new IllegalStateException("No supported settings activity");
    }
    private static String packageFor(String c) {
        if (has(c, "واتساپ", "whatsapp")) return "com.whatsapp";
        if (has(c, "تلگرام", "telegram")) return "org.telegram.messenger";
        if (has(c, "یوتیوب", "youtube")) return "com.google.android.youtube";
        if (has(c, "کروم", "مرورگر", "chrome")) return "com.android.chrome";
        if (has(c, "نقشه", "مسیریاب", "گوگل مپ", "google maps")) return "com.google.android.apps.maps";
        if (has(c, "گالری", "عکس ها", "تصاویر")) return "com.miui.gallery";
        if (has(c, "موسیقی", "موزیک پلیر", "پخش موسیقی")) return "com.miui.player";
        if (has(c, "فایل منیجر", "مدیریت فایل", "فایل ها")) return "com.mi.android.globalFileexplorer";
        if (has(c, "پیامک", "پیام ها", "پیام‌ها")) return "com.google.android.apps.messaging";
        if (has(c, "جیمیل", "gmail")) return "com.google.android.gm";
        if (has(c, "اینستاگرام", "instagram")) return "com.instagram.android";
        if (has(c, "اسنپ", "snapp")) return "cab.snapp.passenger";
        if (has(c, "تیک تاک", "تیک‌تاک", "tiktok")) return "com.zhiliaoapp.musically";
        if (has(c, "فیسبوک", "فیس بوک", "facebook")) return "com.facebook.katana";
        if (has(c, "مسنجر", "فیس مسنجر", "messenger")) return "com.facebook.orca";
        if (has(c, "اسپاتیفای", "spotify")) return "com.spotify.music";
        if (has(c, "توییتر", "twitter", "x app")) return "com.twitter.android";
        if (has(c, "ردیت", "reddit")) return "com.reddit.frontpage";
        if (has(c, "زوم", "zoom")) return "us.zoom.videomeetings";
        return null;
    }
    private static boolean has(String s, String... words) {
        for (String word : words) if (s.contains(normalize(word))) return true;
        return false;
    }
    private static String normalize(String s) {
        return IntentNormalizer.normalize(toEnglishDigits(s == null ? "" : s));
    }
    private static String toEnglishDigits(String s) {
        char[] fa = "۰۱۲۳۴۵۶۷۸۹".toCharArray(), ar = "٠١٢٣٤٥٦٧٨٩".toCharArray();
        StringBuilder out = new StringBuilder();
        for (int i=0;i<s.length();i++) {
            char c=s.charAt(i); boolean found=false;
            for(int j=0;j<10;j++) if(c==fa[j] || c==ar[j]) { out.append((char)('0'+j)); found=true; break; }
            if(!found) out.append(c);
        }
        return out.toString();
    }
}
