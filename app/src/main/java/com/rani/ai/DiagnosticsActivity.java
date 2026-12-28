package com.rani.ai;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;

public class DiagnosticsActivity extends Activity {
    private TextView report;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        buildScreen();
        refreshReport();
    }

    private void buildScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(16), dp(18), dp(16));
        root.setBackgroundColor(0xFF101A2B);

        TextView title = new TextView(this);
        title.setText("عیب‌یابی رانی");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(22);
        title.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(title, new LinearLayout.LayoutParams(-1, dp(48)));

        TextView note = new TextView(this);
        note.setText("این صفحه فقط وضعیت مدل‌های محلی و مجوزها را نشان می‌دهد. هیچ متن خصوصی مکالمه نمایش داده نمی‌شود.");
        note.setTextColor(0xFFB8C6D9);
        note.setTextSize(13);
        note.setPadding(0, dp(4), 0, dp(12));
        root.addView(note);

        Button refresh = new Button(this);
        refresh.setText("به‌روزرسانی وضعیت");
        refresh.setOnClickListener(v -> refreshReport());
        root.addView(refresh, new LinearLayout.LayoutParams(-1, dp(46)));

        ScrollView scroll = new ScrollView(this);
        report = new TextView(this);
        report.setTextColor(0xFFE7EEF8);
        report.setTextSize(14);
        report.setLineSpacing(dp(4), 1.0f);
        report.setPadding(0, dp(14), 0, dp(24));
        scroll.addView(report, new ScrollView.LayoutParams(-1, -2));
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(-1, 0, 1);
        scrollParams.topMargin = dp(8);
        root.addView(scroll, scrollParams);

        setContentView(root);
    }

    private void refreshReport() {
        if (report == null) return;
        StringBuilder out = new StringBuilder();
        out.append("وضعیت سرویس و موتور گفتار\n");
        boolean serviceRunning = VoiceService.isRunning();
        out.append(line("سرویس شنیدن واقعاً در حال اجراست", serviceRunning));
        out.append(line("فایل‌های مدل ASR در حافظه خصوصی استخراج و اعتبارسنجی شده‌اند", BundledModelInstaller.isAsrReady(this)));
        out.append(line("موتور ASR در حافظه", serviceRunning && getSharedPreferences("rani_settings", MODE_PRIVATE)
                .getBoolean("speech_engine_loaded", false)));


        out.append("\nموتور هوشمند آفلاین\n");
        out.append(line("فایل مدل Qwen3 در حافظه خصوصی استخراج و اعتبارسنجی شده", BundledModelInstaller.isQwenReady(this)));
        out.append(line("موتور محلی بارگذاری شده", LocalLanguageEngine.isReady()));
        String selectedVoice = getSharedPreferences("rani_settings", MODE_PRIVATE).getString("tts_voice_name", "");
        out.append("صدای فارسی TTS: ").append(selectedVoice == null || selectedVoice.isEmpty()
                ? "انتخاب خودکار (ترجیح صدای مردانه در صورت وجود)" : selectedVoice).append("\n");
        int ttsVolume = Math.max(10, Math.min(100, Math.round(getSharedPreferences("rani_settings", MODE_PRIVATE)
                .getFloat("tts_volume", 1.0f) * 100f)));
        out.append("بلندی خروجی TTS: ").append(ttsVolume).append("%\n");
        out.append("\nمجوزها و محدودیت‌های گوشی\n");
        out.append(line("مجوز میکروفون", hasPermission(android.Manifest.permission.RECORD_AUDIO)));
        out.append(line("مجوز اعلان‌ها", Build.VERSION.SDK_INT < 33 ||
                hasPermission(android.Manifest.permission.POST_NOTIFICATIONS)));
        out.append(line("مجوز مخاطبین", hasPermission(android.Manifest.permission.READ_CONTACTS)));
        out.append(line("مجوز تماس", hasPermission(android.Manifest.permission.CALL_PHONE)));
        out.append(line("مجوز دوربین", hasPermission(android.Manifest.permission.CAMERA)));
        out.append(line("سرویس دسترس‌پذیری رانی", isAccessibilityEnabled()));
        out.append(line("دسترسی خواندن اعلان‌ها", isNotificationListenerEnabled()));
        out.append(line("محدودیت باتری برداشته شده", isIgnoringBatteryOptimizations()));

        out.append("\nیادآوری: تأیید فایل‌های بسته‌بندی‌شده با بارگذاری موفق مدل در حافظه یکی نیست. نتیجه نهایی فقط پس از آزمایش واقعی روی POCO F3 تأیید می‌شود.");
        report.setText(out.toString());
    }

    private String line(String label, boolean ok) {
        return (ok ? "✓ آماده: " : "• نیازمند بررسی: ") + label + "\n";
    }

    private boolean hasPermission(String permission) {
        return checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean isAccessibilityEnabled() {
        try {
            String enabled = Settings.Secure.getString(getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            return enabled != null && enabled.toLowerCase(Locale.ROOT).contains(
                    getPackageName().toLowerCase(Locale.ROOT));
        } catch (Exception ignored) {
            return false;
        }
    }

    private boolean isNotificationListenerEnabled() {
        try {
            String enabled = Settings.Secure.getString(getContentResolver(),
                    "enabled_notification_listeners");
            return enabled != null && enabled.toLowerCase(Locale.ROOT).contains(
                    getPackageName().toLowerCase(Locale.ROOT));
        } catch (Exception ignored) {
            return false;
        }
    }

    private boolean isIgnoringBatteryOptimizations() {
        try {
            PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
            return power != null && power.isIgnoringBatteryOptimizations(getPackageName());
        } catch (Exception ignored) {
            return false;
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
