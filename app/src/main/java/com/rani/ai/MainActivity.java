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
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int REQUEST_PERMISSIONS = 100;
    private static final int BG = Color.rgb(10, 16, 31);
    private static final int PANEL = Color.rgb(23, 33, 55);
    private static final int TEAL = Color.rgb(31, 205, 190);
    private SharedPreferences prefs;
    private LinearLayout messages;
    private ScrollView chatScroll;
    private EditText messageInput, keyInput, endpointInput, modelInput;
    private TextView statusText, micState, settingsPanel;
    private Button voiceButton;
    private RaniTTS speaker;
    private boolean assistantEnabled;
    private boolean settingsVisible = false;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("rani_settings", MODE_PRIVATE);
        speaker = new RaniTTS(this);
        buildUi();
        requestPermissionsIfNeeded();
        refreshState();
        if (prefs.getBoolean("first_chat", true)) {
            addMessage("سلام! من رانی هستم ❤️\nمی‌تونی با دکمه میکروفون حالت شنیدن «سلام رانی» رو روشن کنی، یا همین‌جا پیام بنویسی. فرمان‌های گوشی بدون اینترنت هم اجرا می‌شن.", false);
            prefs.edit().putBoolean("first_chat", false).apply();
        }
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(12), dp(18), dp(10));
        root.setBackgroundColor(BG);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, dp(5), 0, dp(12));
        TextView emblem = new TextView(this);
        emblem.setText("R");
        emblem.setTextColor(Color.WHITE);
        emblem.setTextSize(27);
        emblem.setTypeface(Typeface.DEFAULT_BOLD);
        emblem.setGravity(Gravity.CENTER);
        GradientDrawable circle = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{TEAL, Color.rgb(53, 105, 190)});
        circle.setShape(GradientDrawable.OVAL);
        emblem.setBackground(circle);
        header.addView(emblem, new LinearLayout.LayoutParams(dp(52), dp(52)));

        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        names.setPadding(dp(12), 0, 0, 0);
        TextView title = text("RANI AI", 21, Color.WHITE, true);
        names.addView(title);
        TextView sub = text("دستیار شخصی فارسی", 12, Color.rgb(155, 180, 205), false);
        names.addView(sub);
        header.addView(names, new LinearLayout.LayoutParams(0, -2, 1));

        TextView gear = text("⚙", 25, Color.WHITE, true);
        gear.setGravity(Gravity.CENTER);
        gear.setOnClickListener(v -> toggleSettings());
        header.addView(gear, new LinearLayout.LayoutParams(dp(48), dp(48)));
        root.addView(header);

        LinearLayout statusCard = panel();
        LinearLayout statusRow = new LinearLayout(this);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView dot = text("●", 12, TEAL, true);
        statusRow.addView(dot);
        statusText = text("در حال بررسی وضعیت…", 13, Color.WHITE, true);
        statusText.setPadding(dp(8), 0, 0, 0);
        statusRow.addView(statusText);
        statusCard.addView(statusRow);
        root.addView(statusCard, params(-1, -2, 0, 0, 0, 12));

        TextView chatTitle = text("گفت‌وگو با رانی", 16, Color.WHITE, true);
        chatTitle.setPadding(dp(2), dp(2), 0, dp(8));
        root.addView(chatTitle);

        chatScroll = new ScrollView(this);
        chatScroll.setFillViewport(false);
        messages = new LinearLayout(this);
        messages.setOrientation(LinearLayout.VERTICAL);
        messages.setPadding(0, 0, 0, dp(12));
        chatScroll.addView(messages);
        root.addView(chatScroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout composer = panel();
        composer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout entryRow = new LinearLayout(this);
        entryRow.setGravity(Gravity.CENTER_VERTICAL);
        messageInput = new EditText(this);
        messageInput.setSingleLine(false);
        messageInput.setMaxLines(4);
        messageInput.setTextSize(15);
        messageInput.setTextColor(Color.WHITE);
        messageInput.setHintTextColor(Color.rgb(135, 150, 175));
        messageInput.setHint("پیامت رو برای رانی بنویس…");
        messageInput.setPadding(dp(12), dp(9), dp(12), dp(9));
        messageInput.setBackground(round(Color.rgb(37, 49, 72), 16));
        entryRow.addView(messageInput, new LinearLayout.LayoutParams(0, -2, 1));
        Button send = actionButton("ارسال", TEAL, BG);
        send.setOnClickListener(v -> sendTypedMessage());
        LinearLayout.LayoutParams sendP = new LinearLayout.LayoutParams(dp(72), dp(46));
        sendP.leftMargin = dp(7);
        entryRow.addView(send, sendP);
        composer.addView(entryRow);

        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        controls.setPadding(0, dp(9), 0, 0);
        voiceButton = actionButton("🎙  روشن کردن شنیدن", Color.rgb(38, 166, 154), Color.WHITE);
        voiceButton.setOnClickListener(v -> toggleAssistant());
        controls.addView(voiceButton, new LinearLayout.LayoutParams(0, dp(46), 1));
        Button stopVoice = actionButton("توقف صدا", Color.rgb(57, 68, 90), Color.WHITE);
        stopVoice.setOnClickListener(v -> { if (speaker != null) speaker.stop(); });
        LinearLayout.LayoutParams stopP = new LinearLayout.LayoutParams(dp(105), dp(46));
        stopP.leftMargin = dp(8);
        controls.addView(stopVoice, stopP);
        composer.addView(controls);
        micState = text("فرمان بیدارباش: «سلام رانی»", 11, Color.rgb(150, 170, 195), false);
        micState.setPadding(0, dp(8), 0, 0);
        composer.addView(micState);
        root.addView(composer, params(-1, -2, 0, 0, 0, 8));

        settingsPanel = new TextView(this);
        settingsPanel.setVisibility(View.GONE);
        settingsPanel.setTextColor(Color.WHITE);
        settingsPanel.setTextSize(13);
        root.addView(settingsPanel);
        buildSettings(root);

        TextView footer = text("RANI AI  •  نسخه 2.0 آزمایشی", 10, Color.rgb(105, 125, 155), false);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, dp(8), 0, 0);
        root.addView(footer);

        setContentView(root);
    }

    private void buildSettings(LinearLayout root) {
        LinearLayout settings = panel();
        settings.setVisibility(View.GONE);
        settingsPanel = new TextView(this);
        settingsPanel.setText("تنظیمات اتصال هوش مصنوعی");
        settingsPanel.setTextColor(Color.WHITE);
        settingsPanel.setTextSize(16);
        settingsPanel.setTypeface(null, Typeface.BOLD);
        settings.addView(settingsPanel);
        keyInput = field("کلید API (در دستگاه ذخیره می‌شود)");
        keyInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        endpointInput = field("https://api.openai.com/v1/chat/completions");
        modelInput = field("gpt-4o-mini");
        settings.addView(label("کلید API")); settings.addView(keyInput);
        settings.addView(label("نشانی سرویس")); settings.addView(endpointInput);
        settings.addView(label("مدل")); settings.addView(modelInput);
        Button save = actionButton("ذخیره تنظیمات", TEAL, BG);
        save.setOnClickListener(v -> saveSettings());
        settings.addView(save, params(-1, dp(44), 0, 10, 0, 0));
        Button hide = actionButton("بستن تنظیمات", Color.rgb(57,68,90), Color.WHITE);
        hide.setOnClickListener(v -> toggleSettings());
        settings.addView(hide, params(-1, dp(42), 0, 6, 0, 0));
        root.addView(settings, params(-1, -2, 0, 8, 0, 0));
        settings.setTag("settings");
        loadSettings();
    }

    private void toggleSettings() {
        View settings = findViewById(android.R.id.content);
        LinearLayout root = (LinearLayout) ((android.view.ViewGroup)settings).getChildAt(0);
        View panel = null;
        for (int i = 0; i < root.getChildCount(); i++) {
            View child = root.getChildAt(i);
            if ("settings".equals(child.getTag())) panel = child;
        }
        if (panel != null) {
            settingsVisible = !settingsVisible;
            panel.setVisibility(settingsVisible ? View.VISIBLE : View.GONE);
        }
    }

    private void sendTypedMessage() {
        String question = messageInput.getText().toString().trim();
        if (question.isEmpty()) return;
        messageInput.setText("");
        addMessage(question, true);
        String local = CommandExecutor.execute(this, question);
        if (local != null) {
            addMessage(local, false);
            if (speaker != null) speaker.speak(local);
        } else {
            addMessage("دارم فکر می‌کنم…", false);
            AiClient.ask(this, question, answer -> runOnUiThread(() -> {
                replaceLastMessage(answer);
                if (speaker != null) speaker.speak(answer);
            }));
        }
    }

    private void addMessage(String value, boolean mine) {
        TextView bubble = text(value, 14, mine ? Color.WHITE : Color.rgb(230, 240, 247), false);
        bubble.setPadding(dp(14), dp(11), dp(14), dp(11));
        bubble.setBackground(round(mine ? Color.rgb(29, 111, 124) : Color.rgb(35, 48, 72), 18));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams((int)(getResources().getDisplayMetrics().widthPixels * .82f), -2);
        p.gravity = mine ? Gravity.RIGHT : Gravity.LEFT;
        p.topMargin = dp(5); p.bottomMargin = dp(5);
        messages.addView(bubble, p);
        chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
    }

    private void replaceLastMessage(String answer) {
        int index = messages.getChildCount() - 1;
        if (index >= 0) messages.removeViewAt(index);
        addMessage(answer, false);
    }

    private void refreshState() {
        assistantEnabled = prefs.getBoolean("assistant_enabled", false);
        statusText.setText(assistantEnabled ? "رانی روشن است • آماده شنیدن" : "رانی خاموش است");
        voiceButton.setText(assistantEnabled ? "■  خاموش کردن شنیدن" : "🎙  روشن کردن شنیدن");
        micState.setText(assistantEnabled ? "برای شروع بگو «سلام رانی»" : "حالت شنیدن در پس‌زمینه خاموش است");
    }

    private void toggleAssistant() {
        if (!assistantEnabled && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissionsIfNeeded();
            addMessage("برای شنیدن صدای تو باید اجازه میکروفون رو تأیید کنی.", false);
            return;
        }
        Intent intent = new Intent(this, VoiceService.class);
        if (!assistantEnabled) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent); else startService(intent);
                assistantEnabled = true;
                prefs.edit().putBoolean("assistant_enabled", true).apply();
                addMessage("حالت شنیدن روشن شد. بگو «سلام رانی».", false);
            } catch (Exception e) {
                addMessage("سرویس صوتی شروع نشد. مجوز میکروفون و اعلان‌ها رو بررسی کن.", false);
            }
        } else {
            stopService(intent);
            assistantEnabled = false;
            prefs.edit().putBoolean("assistant_enabled", false).apply();
            addMessage("حالت شنیدن خاموش شد.", false);
        }
        refreshState();
    }

    private void requestPermissionsIfNeeded() {
        java.util.ArrayList<String> missing = new java.util.ArrayList<>();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) missing.add(Manifest.permission.RECORD_AUDIO);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) missing.add(Manifest.permission.POST_NOTIFICATIONS);
        if (!missing.isEmpty()) requestPermissions(missing.toArray(new String[0]), REQUEST_PERMISSIONS);
    }

    private void saveSettings() {
        prefs.edit().putString("api_key", keyInput.getText().toString().trim())
                .putString("api_endpoint", endpointInput.getText().toString().trim())
                .putString("api_model", modelInput.getText().toString().trim()).apply();
        addMessage("تنظیمات اتصال ذخیره شد.", false);
    }

    private void loadSettings() {
        keyInput.setText(prefs.getString("api_key", ""));
        endpointInput.setText(prefs.getString("api_endpoint", "https://api.openai.com/v1/chat/completions"));
        modelInput.setText(prefs.getString("api_model", "gpt-4o-mini"));
    }

    private LinearLayout panel() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(13), dp(12), dp(13), dp(12));
        box.setBackground(round(PANEL, 18));
        return box;
    }
    private EditText field(String hint) {
        EditText e = new EditText(this); e.setSingleLine(true); e.setTextSize(13);
        e.setTextColor(Color.WHITE); e.setHintTextColor(Color.GRAY); e.setHint(hint);
        e.setPadding(dp(10), dp(5), dp(10), dp(5)); e.setBackground(round(Color.rgb(38,51,75), 10));
        return e;
    }
    private TextView label(String value) {
        TextView t = text(value, 12, Color.rgb(180,200,220), false); t.setPadding(0, dp(8), 0, dp(4)); return t;
    }
    private Button actionButton(String value, int bg, int fg) {
        Button b = new Button(this); b.setText(value); b.setTextSize(12); b.setTextColor(fg);
        b.setAllCaps(false); b.setBackground(round(bg, 14)); return b;
    }
    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD); return t;
    }
    private GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    private LinearLayout.LayoutParams params(int w, int h, int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(dp(left), dp(top), dp(right), dp(bottom)); return p;
    }
    private int dp(int v) { return (int)(v * getResources().getDisplayMetrics().density + .5f); }

    @Override protected void onResume() { super.onResume(); if (statusText != null) refreshState(); }
    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQUEST_PERMISSIONS && statusText != null) refreshState();
    }
    @Override protected void onDestroy() { if (speaker != null) { speaker.shutdown(); speaker = null; } super.onDestroy(); }
}