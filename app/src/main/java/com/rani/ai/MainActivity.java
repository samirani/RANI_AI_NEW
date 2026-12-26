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
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class MainActivity extends Activity {
    private TextView statusText;
    private TextView conversationText;
    private Button toggleButton;
    private Button sendButton;
    private EditText commandInput, keyInput, endpointInput, modelInput;
    private SharedPreferences prefs;
    private RaniTTS tts;
    private boolean assistantEnabled;
    private boolean requestInProgress;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("rani_settings", MODE_PRIVATE);
        tts = new RaniTTS(this);
        buildUi();
        requestPermissionsIfNeeded();
        refreshState();
    }

    private void buildUi() {
        ScrollView page = new ScrollView(this);
        page.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(22), dp(20), dp(28));
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(9,16,32), Color.rgb(22,38,62), Color.rgb(10,20,37)}));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.rani_icon);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams logoParams = new LinearLayout.LayoutParams(dp(92), dp(92));
        logoParams.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(logo, logoParams);

        TextView title = new TextView(this);
        title.setText("RANI AI");
        title.setTextColor(Color.WHITE);
        title.setTextSize(30);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        root.addView(title, matchWrap());

        TextView subtitle = new TextView(this);
        subtitle.setText("دستیار صوتی و هوشمند فارسی");
        subtitle.setTextColor(Color.rgb(128,220,218));
        subtitle.setTextSize(15);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setPadding(0, dp(4), 0, dp(18));
        root.addView(subtitle, matchWrap());

        LinearLayout statusCard = card();
        addLabel(statusCard, "وضعیت دستیار");
        statusText = new TextView(this);
        statusText.setText("در حال بررسی...");
        statusText.setTextColor(Color.WHITE);
        statusText.setTextSize(18);
        statusText.setTypeface(null, Typeface.BOLD);
        statusText.setPadding(0, dp(8), 0, dp(2));
        statusCard.addView(statusText);
        root.addView(statusCard, matchWrap());

        toggleButton = new Button(this);
        toggleButton.setText("روشن کردن رانی");
        toggleButton.setTextSize(16);
        toggleButton.setOnClickListener(v -> toggleAssistant());
        LinearLayout.LayoutParams toggleParams = matchWrap();
        toggleParams.topMargin = dp(12);
        root.addView(toggleButton, toggleParams);

        LinearLayout chatCard = card();
        addTitle(chatCard, "گفت‌وگو با رانی");
        TextView help = new TextView(this);
        help.setText("فرمانت را بنویس و ارسال کن؛ یا دستیار پس‌زمینه را روشن کن و بگو «سلام رانی».");
        help.setTextColor(Color.rgb(190,205,224));
        help.setTextSize(13);
        help.setPadding(0, dp(4), 0, dp(10));
        chatCard.addView(help);

        conversationText = new TextView(this);
        conversationText.setText("رانی: سلام! من آماده‌ام. می‌تونی یک فرمان گوشی یا سؤال بنویسی.");
        conversationText.setTextColor(Color.WHITE);
        conversationText.setTextSize(14);
        conversationText.setLineSpacing(dp(4), 1f);
        conversationText.setPadding(dp(12), dp(12), dp(12), dp(12));
        GradientDrawable conversationBg = new GradientDrawable();
        conversationBg.setColor(Color.rgb(19,31,50));
        conversationBg.setCornerRadius(dp(12));
        conversationText.setBackground(conversationBg);
        chatCard.addView(conversationText, matchWrap());

        commandInput = field("مثلاً: واتساپ را باز کن یا ساعت چنده؟");
        commandInput.setSingleLine(false);
        commandInput.setMinLines(2);
        commandInput.setMaxLines(4);
        LinearLayout.LayoutParams inputParams = matchWrap();
        inputParams.topMargin = dp(10);
        chatCard.addView(commandInput, inputParams);

        sendButton = new Button(this);
        sendButton.setText("ارسال فرمان");
        sendButton.setOnClickListener(v -> sendCommand());
        LinearLayout.LayoutParams sendParams = matchWrap();
        sendParams.topMargin = dp(8);
        chatCard.addView(sendButton, sendParams);
        root.addView(chatCard, matchWrap());

        LinearLayout quickCard = card();
        addTitle(quickCard, "فرمان‌های آماده");
        addQuickButton(quickCard, "باز کردن واتساپ", "واتساپ را باز کن");
        addQuickButton(quickCard, "باز کردن تلگرام", "تلگرام را باز کن");
        addQuickButton(quickCard, "باز کردن تنظیمات وای‌فای", "تنظیمات وای فای را باز کن");
        addQuickButton(quickCard, "زیاد کردن صدای گوشی", "صدای گوشی را زیاد کن");
        root.addView(quickCard, matchWrap());

        LinearLayout settings = card();
        addTitle(settings, "تنظیمات اتصال هوش مصنوعی");
        TextView note = new TextView(this);
        note.setText("برای پاسخ به سؤال‌های عمومی، اینترنت و کلید API یک سرویس سازگار با OpenAI لازم است. فرمان‌های داخلی گوشی بدون کلید هم کار می‌کنند.");
        note.setTextColor(Color.rgb(190,205,224));
        note.setTextSize(13);
        settings.addView(note);

        keyInput = field("کلید API");
        keyInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        settings.addView(label("کلید API"));
        settings.addView(keyInput, matchWrap());

        endpointInput = field("https://api.openai.com/v1/chat/completions");
        settings.addView(label("نشانی سرویس"));
        settings.addView(endpointInput, matchWrap());

        modelInput = field("gpt-4o-mini");
        settings.addView(label("نام مدل"));
        settings.addView(modelInput, matchWrap());

        Button save = new Button(this);
        save.setText("ذخیره تنظیمات");
        save.setOnClickListener(v -> saveSettings());
        LinearLayout.LayoutParams saveParams = matchWrap();
        saveParams.topMargin = dp(8);
        settings.addView(save, saveParams);
        root.addView(settings, matchWrap());

        TextView footer = new TextView(this);
        footer.setText("RANI AI • نسخه آزمایشی");
        footer.setTextColor(Color.rgb(135,155,180));
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, dp(18), 0, dp(4));
        root.addView(footer, matchWrap());

        page.addView(root);
        setContentView(page);
        loadSettings();
    }

    private void addQuickButton(LinearLayout parent, String title, String command) {
        Button button = new Button(this);
        button.setText(title);
        button.setOnClickListener(v -> {
            commandInput.setText(command);
            sendCommand();
        });
        LinearLayout.LayoutParams params = matchWrap();
        params.topMargin = dp(5);
        parent.addView(button, params);
    }

    private void sendCommand() {
        if (requestInProgress) return;
        String command = commandInput.getText().toString().trim();
        if (command.isEmpty()) {
            commandInput.setError("اول فرمان یا سؤالت را بنویس");
            return;
        }
        commandInput.setText("");
        appendMessage("تو", command);
        String localAnswer = CommandExecutor.execute(this, command);
        if (localAnswer != null) {
            showAnswer(localAnswer);
            return;
        }
        requestInProgress = true;
        sendButton.setEnabled(false);
        sendButton.setText("در حال دریافت پاسخ...");
        AiClient.ask(this, command, answer -> runOnUiThread(() -> {
            requestInProgress = false;
            sendButton.setEnabled(true);
            sendButton.setText("ارسال فرمان");
            showAnswer(answer);
        }));
    }

    private void showAnswer(String answer) {
        appendMessage("رانی", answer);
        if (tts != null) tts.speak(answer);
    }

    private void appendMessage(String speaker, String message) {
        if (conversationText == null) return;
        conversationText.append("\n\n" + speaker + ": " + message);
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
        appendMessage("سیستم", "تنظیمات اتصال ذخیره شد.");
        if (statusText != null) statusText.setText("تنظیمات ذخیره شد");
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
                statusText.setText("رانی در حال راه‌اندازی است...");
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
        statusText.setText(assistantEnabled ? "سرویس رانی فعال است" : "دستیار خاموش است");
        toggleButton.setText(assistantEnabled ? "خاموش کردن رانی" : "روشن کردن رانی");
    }

    private LinearLayout card() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(15), dp(15), dp(15), dp(15));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.argb(235, 35, 50, 74));
        bg.setCornerRadius(dp(18));
        box.setBackground(bg);
        LinearLayout.LayoutParams params = matchWrap();
        params.topMargin = dp(12);
        box.setLayoutParams(params);
        return box;
    }

    private void addTitle(LinearLayout parent, String value) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextColor(Color.WHITE);
        t.setTextSize(18);
        t.setTypeface(null, Typeface.BOLD);
        t.setPadding(0, 0, 0, dp(8));
        parent.addView(t);
    }

    private void addLabel(LinearLayout parent, String value) {
        TextView t = label(value);
        parent.addView(t);
    }

    private TextView label(String value) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextColor(Color.rgb(195,210,230));
        t.setTextSize(13);
        t.setPadding(0, dp(10), 0, dp(5));
        return t;
    }

    private EditText field(String hint) {
        EditText e = new EditText(this);
        e.setTextSize(14);
        e.setTextColor(Color.WHITE);
        e.setHintTextColor(Color.GRAY);
        e.setHint(hint);
        e.setPadding(dp(12), dp(9), dp(12), dp(9));
        e.setBackgroundColor(Color.rgb(49,62,86));
        return e;
    }

    @Override protected void onResume() {
        super.onResume();
        if (statusText != null) refreshState();
    }

    @Override protected void onDestroy() {
        if (tts != null) {
            tts.shutdown();
            tts = null;
        }
        super.onDestroy();
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == 100 && statusText != null) {
            boolean mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
            statusText.setText(mic ? "مجوز میکروفون داده شد" : "برای شنیدن فرمان، مجوز میکروفون لازم است");
        }
    }

    private int dp(int value) {
        return (int)(value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }
}