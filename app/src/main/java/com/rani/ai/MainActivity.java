package com.rani.ai;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class MainActivity extends Activity {
    private TextView statusText;
    private Button toggleButton;
    private EditText keyInput, endpointInput, modelInput;
    private SharedPreferences prefs;
    private boolean assistantEnabled;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("rani_settings", MODE_PRIVATE);
        buildUi();
        requestPermissionsIfNeeded();
        refreshState();
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22), dp(28), dp(22), dp(28));
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(12,18,35), Color.rgb(27,39,65), Color.rgb(16,25,43)}));

        TextView logo = new TextView(this);
        logo.setText("RANI AI");
        logo.setTextColor(Color.WHITE);
        logo.setTextSize(34);
        logo.setTypeface(Typeface.DEFAULT_BOLD);
        logo.setGravity(Gravity.CENTER);
        root.addView(logo, matchWrap());

        TextView subtitle = new TextView(this);
        subtitle.setText("دستیار صوتی هوشمند فارسی");
        subtitle.setTextColor(Color.rgb(160,220,225));
        subtitle.setTextSize(16);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setPadding(0, dp(4), 0, dp(22));
        root.addView(subtitle, matchWrap());

        LinearLayout statusCard = card();
        TextView statusTitle = new TextView(this);
        statusTitle.setText("وضعیت دستیار");
        statusTitle.setTextColor(Color.LTGRAY);
        statusTitle.setTextSize(14);
        statusCard.addView(statusTitle);
        statusText = new TextView(this);
        statusText.setText("در حال بررسی...");
        statusText.setTextColor(Color.WHITE);
        statusText.setTextSize(19);
        statusText.setTypeface(null, Typeface.BOLD);
        statusText.setPadding(0, dp(10), 0, dp(6));
        statusCard.addView(statusText);
        root.addView(statusCard, matchWrap());

        toggleButton = new Button(this);
        toggleButton.setText("روشن کردن رانی");
        toggleButton.setTextSize(16);
        toggleButton.setOnClickListener(v -> toggleAssistant());
        LinearLayout.LayoutParams bp = matchWrap();
        bp.topMargin = dp(14);
        root.addView(toggleButton, bp);

        LinearLayout info = card();
        TextView infoText = new TextView(this);
        infoText.setText("برای فعال‌سازی بگو «سلام رانی». تشخیص بیدارباش و فرمان‌های پایه به‌صورت آفلاین انجام می‌شوند. برای پاسخ هوشمند به سؤال‌های عمومی، اتصال اینترنت و کلید سرویس هوش مصنوعی لازم است.");
        infoText.setTextColor(Color.rgb(220,225,235));
        infoText.setTextSize(14);
        infoText.setLineSpacing(dp(4), 1f);
        info.addView(infoText);
        root.addView(info, matchWrap());

        LinearLayout settings = card();
        TextView settingsTitle = new TextView(this);
        settingsTitle.setText("تنظیمات هوش مصنوعی");
        settingsTitle.setTextColor(Color.WHITE);
        settingsTitle.setTextSize(18);
        settingsTitle.setTypeface(null, Typeface.BOLD);
        settings.addView(settingsTitle);

        keyInput = field("کلید API را وارد کن");
        keyInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        settings.addView(label("کلید API"));
        settings.addView(keyInput, matchWrap());

        endpointInput = field("https://api.openai.com/v1/chat/completions");
        settings.addView(label("نشانی سرویس (Endpoint)"));
        settings.addView(endpointInput, matchWrap());

        modelInput = field("gpt-4o-mini");
        settings.addView(label("نام مدل"));
        settings.addView(modelInput, matchWrap());

        Button save = new Button(this);
        save.setText("ذخیره تنظیمات");
        save.setOnClickListener(v -> saveSettings());
        LinearLayout.LayoutParams sp = matchWrap();
        sp.topMargin = dp(10);
        settings.addView(save, sp);
        root.addView(settings, matchWrap());

        TextView footer = new TextView(this);
        footer.setText("RANI AI • نسخه آزمایشی");
        footer.setTextColor(Color.rgb(145,160,185));
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, dp(18), 0, dp(6));
        root.addView(footer, matchWrap());

        scroll.addView(root);
        setContentView(scroll);
        loadSettings();
    }

    private LinearLayout card() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(16), dp(16), dp(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.argb(225, 36, 49, 73));
        bg.setCornerRadius(dp(18));
        box.setBackground(bg);
        LinearLayout.LayoutParams p = matchWrap();
        p.topMargin = dp(12);
        box.setLayoutParams(p);
        return box;
    }

    private TextView label(String value) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextColor(Color.rgb(195,210,230));
        t.setTextSize(13);
        t.setPadding(0, dp(12), 0, dp(5));
        return t;
    }

    private EditText field(String hint) {
        EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setTextSize(14);
        e.setTextColor(Color.WHITE);
        e.setHintTextColor(Color.GRAY);
        e.setHint(hint);
        e.setPadding(dp(12), dp(8), dp(12), dp(8));
        e.setBackgroundColor(Color.rgb(49,62,86));
        return e;
    }

    private void loadSettings() {
        keyInput.setText(prefs.getString("api_key", ""));
        endpointInput.setText(prefs.getString("api_endpoint", "https://api.openai.com/v1/chat/completions"));
        modelInput.setText(prefs.getString("api_model", "gpt-4o-mini"));
    }

    private void saveSettings() {
        prefs.edit()
                .putString("api_key", keyInput.getText().toString().trim())
                .putString("api_endpoint", endpointInput.getText().toString().trim())
                .putString("api_model", modelInput.getText().toString().trim())
                .apply();
        statusText.setText("تنظیمات ذخیره شد");
    }

    private void requestPermissionsIfNeeded() {
        java.util.ArrayList<String> missing = new java.util.ArrayList<>();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            missing.add(Manifest.permission.RECORD_AUDIO);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            missing.add(Manifest.permission.POST_NOTIFICATIONS);
        if (!missing.isEmpty()) requestPermissions(missing.toArray(new String[0]), 100);
    }

    private void toggleAssistant() {
        if (!assistantEnabled && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissionsIfNeeded();
            statusText.setText("ابتدا مجوز میکروفون را تأیید کن");
            return;
        }
        Intent intent = new Intent(this, VoiceService.class);
        if (!assistantEnabled) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent);
                else startService(intent);
                assistantEnabled = true;
                prefs.edit().putBoolean("assistant_enabled", true).apply();
                statusText.setText("رانی روشن است؛ بگو سلام رانی");
                toggleButton.setText("خاموش کردن رانی");
            } catch (Exception e) {
                statusText.setText("اجرای سرویس ممکن نشد؛ مجوزها را بررسی کن");
            }
        } else {
            stopService(intent);
            assistantEnabled = false;
            prefs.edit().putBoolean("assistant_enabled", false).apply();
            statusText.setText("رانی خاموش است");
            toggleButton.setText("روشن کردن رانی");
        }
    }

    private void refreshState() {
        assistantEnabled = prefs.getBoolean("assistant_enabled", false);
        statusText.setText(assistantEnabled ? "رانی روشن است" : "دستیار خاموش است");
        toggleButton.setText(assistantEnabled ? "خاموش کردن رانی" : "روشن کردن رانی");
    }

    @Override protected void onResume() { super.onResume(); if (statusText != null) refreshState(); }
    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == 100) {
            boolean mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
            statusText.setText(mic ? "مجوز میکروفون داده شد؛ رانی آماده است" : "برای شنیدن فرمان، مجوز میکروفون لازم است");
        }
    }
    private int dp(int value) { return (int)(value * getResources().getDisplayMetrics().density + 0.5f); }
    private LinearLayout.LayoutParams matchWrap() { return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT); }
}