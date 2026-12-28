package com.rani.ai;

import android.annotation.SuppressLint;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.Context;
import android.content.BroadcastReceiver;
import android.content.IntentFilter;
import android.net.Uri;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private static final int REQUEST_PERMISSIONS = 100;
    private static final int BG = Color.rgb(10, 16, 31);
    private static final int PANEL = Color.rgb(23, 33, 55);
    private static final int TEAL = Color.rgb(31, 205, 190);
    private SharedPreferences prefs;
    private LinearLayout messages;
    private ScrollView chatScroll;
    private EditText messageInput;
    private TextView statusText, micState, settingsPanel, voiceDraftBubble;
    private Button endTurnButton;
    private boolean chatReceiverRegistered = false;
    private boolean suppressAutoScroll = false;
    private final BroadcastReceiver chatReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            String action = intent.getAction();
            if (VoiceService.ACTION_CHAT_PARTIAL.equals(action)) {
                showVoiceDraft(intent.getStringExtra(VoiceService.EXTRA_CHAT_TEXT));
            } else if (VoiceService.ACTION_CHAT_HISTORY_UPDATED.equals(action)) {
                renderConversationHistory(false);
                showVoiceDraft(ChatMessageStore.getDraft(MainActivity.this));
            }
            else if (VoiceService.ACTION_SERVICE_STATE_CHANGED.equals(action)) {
                refreshState();
            }
        }
    };
    private Button voiceButton, speechButton, modelButton, speechModelButton, enrollVoiceButton, onlineToggleButton;
    private EditText onlineApiKeyInput, onlineModelInput;
    private CheckBox onlineHistoryCheckBox;
    private boolean speechEnabled = true;
    private RaniTTS speaker;
    private boolean assistantEnabled;
    private boolean startAfterMicPermission = false;
    private boolean settingsVisible = false;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("rani_settings", MODE_PRIVATE);
        speaker = new RaniTTS(this);
        buildUi();
        refreshState();
        if (ChatMessageStore.load(this).length() == 0) {
            String welcome = "سلام کاکو! من رانی‌ام ❤️\nبرای شروع، پیامت رو بنویس یا شنیدن رو روشن کن و بگو «سلام رانی».";
            ChatMessageStore.append(this, "assistant", welcome, false);
        }
        renderConversationHistory(true);
        showVoiceDraft(ChatMessageStore.getDraft(this));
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
        TextView sub = text(isEnglishUi() ? "Bilingual assistant • Offline + Online" : "دستیار فارسی و انگلیسی • آفلاین + آنلاین", 12, Color.rgb(155, 180, 205), false);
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
        buildSettings(root);

        TextView chatTitle = text(isEnglishUi() ? "Chat with RANI" : "گفت‌وگو با رانی", 16, Color.WHITE, true);
        chatTitle.setPadding(dp(2), dp(2), 0, dp(8));
        root.addView(chatTitle);

        chatScroll = new ScrollView(this);
        chatScroll.setFillViewport(false);
        chatScroll.setSmoothScrollingEnabled(true);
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
        messageInput.setHint(isEnglishUi() ? "Write a message to RANI…" : "پیامت رو برای رانی بنویس…");
        messageInput.setPadding(dp(12), dp(9), dp(12), dp(9));
        messageInput.setBackground(round(Color.rgb(37, 49, 72), 16));
        entryRow.addView(messageInput, new LinearLayout.LayoutParams(0, -2, 1));
        Button send = actionButton(isEnglishUi() ? "Send" : "ارسال", TEAL, BG);
        send.setOnClickListener(v -> sendTypedMessage());
        LinearLayout.LayoutParams sendP = new LinearLayout.LayoutParams(dp(72), dp(46));
        sendP.leftMargin = dp(7);
        entryRow.addView(send, sendP);
        composer.addView(entryRow);

        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        controls.setPadding(0, dp(9), 0, 0);
        voiceButton = actionButton(isEnglishUi() ? "🎙  Enable listening" : "🎙  روشن کردن شنیدن", Color.rgb(38, 166, 154), Color.WHITE);
        voiceButton.setOnClickListener(v -> toggleAssistant());
        controls.addView(voiceButton, new LinearLayout.LayoutParams(0, dp(46), 1));
        endTurnButton = actionButton(isEnglishUi() ? "Finish turn" : "تموم شد", Color.rgb(80, 95, 125), Color.WHITE);
        endTurnButton.setOnClickListener(v -> requestEndVoiceTurn());
        LinearLayout.LayoutParams endTurnP = new LinearLayout.LayoutParams(dp(86), dp(46));
        endTurnP.leftMargin = dp(7);
        controls.addView(endTurnButton, endTurnP);
        speechButton = actionButton(isEnglishUi() ? "🔊 Voice replies" : "🔊 صدای پاسخ", Color.rgb(38, 125, 95), Color.WHITE);
        speechButton.setOnClickListener(v -> toggleSpeech());
        LinearLayout.LayoutParams speechP = new LinearLayout.LayoutParams(dp(105), dp(46));
        speechP.leftMargin = dp(7);
        controls.addView(speechButton, speechP);

        composer.addView(controls);
        micState = text(isEnglishUi() ? "Wake phrase: “Hello RANI”" : "فرمان بیدارباش: «سلام رانی»", 11, Color.rgb(150, 170, 195), false);
        micState.setPadding(0, dp(8), 0, 0);
        composer.addView(micState);
        root.addView(composer, params(-1, -2, 0, 0, 0, 8));

        TextView footer = text("RANI AI  •  نسخه 2.9.0 آزمایشی", 10, Color.rgb(105, 125, 155), false);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, dp(8), 0, 0);
        root.addView(footer);

        setContentView(root);
    }

    private void buildSettings(LinearLayout root) {
        ScrollView settingsScroll = new ScrollView(this);
        settingsScroll.setFillViewport(true);
        settingsScroll.setVisibility(View.GONE);
        LinearLayout settings = panel();
        settings.setOrientation(LinearLayout.VERTICAL);
        settingsScroll.addView(settings);

        LinearLayout offlineSection = new LinearLayout(this);
        offlineSection.setOrientation(LinearLayout.VERTICAL);
        LinearLayout onlineSection = new LinearLayout(this);
        onlineSection.setOrientation(LinearLayout.VERTICAL);
        LinearLayout voiceSection = new LinearLayout(this);
        voiceSection.setOrientation(LinearLayout.VERTICAL);
        LinearLayout phoneSection = new LinearLayout(this);
        phoneSection.setOrientation(LinearLayout.VERTICAL);

        offlineSection.addView(text("موتور آفلاین رانی", 16, Color.WHITE, true));
        TextView note = text("تشخیص گفتار فارسی و فرمان‌های اصلی روی خود گوشی انجام می‌شوند. برای این قابلیت‌ها اینترنت و کلید API لازم نیست.", 13, Color.rgb(190, 205, 224), false);
        note.setPadding(0, dp(7), 0, dp(10));
        offlineSection.addView(note);
        speechModelButton = actionButton(
                HybridSpeechManager.isModelDownloaded(this) ? "مدل گفتار شنوا ریزه آماده است" : "دانلود مدل گفتار فارسی شنوا ریزه • حدود ۶۵ مگابایت",
                Color.rgb(38, 166, 154), Color.WHITE);
        speechModelButton.setOnClickListener(v -> downloadSpeechModel());
        offlineSection.addView(speechModelButton, params(-1, dp(44), 0, 5, 0, 8));
        modelButton = actionButton(
                LocalLanguageEngine.isModelDownloaded(this) ? "موتور هوشمند دانلود شده" : "دانلود مغز هوشمند آفلاین • حدود ۳۲۹ مگابایت",
                Color.rgb(38, 125, 95), Color.WHITE);
        modelButton.setOnClickListener(v -> downloadLanguageModel());
        offlineSection.addView(modelButton, params(-1, dp(44), 0, 5, 0, 8));

        onlineSection.addView(text("مغز هوشمند آنلاین (اختیاری)", 16, Color.WHITE, true),
                params(-1, -2, 0, 10, 0, 2));
        TextView onlineNote = text("در صورت فعال بودن اینترنت و سرویس، پرسش‌های عمومی را آنلاین پاسخ می‌دهد. کلید در حافظه خصوصی و با Android Keystore رمزگذاری می‌شود، اما چون درخواست مستقیم از گوشی می‌رود، این روش امنیت بک‌اند سروری را ندارد؛ برای استفاده شخصی است. کلید را منتشر نکن و سقف هزینه و محدودیت IP را در کنسول هوشی تنظیم کن.", 12, Color.rgb(190, 205, 224), false);
        onlineNote.setPadding(0, dp(5), 0, dp(7));
        onlineSection.addView(onlineNote);
        onlineHistoryCheckBox = new CheckBox(this);
        onlineHistoryCheckBox.setText(uiText("ارسال تاریخچه اخیر مکالمه به هوش آنلاین (اختیاری)"));
        onlineHistoryCheckBox.setTextColor(Color.WHITE);
        onlineHistoryCheckBox.setTextSize(13);
        onlineHistoryCheckBox.setChecked(prefs.getBoolean("online_history_enabled", false));
        onlineHistoryCheckBox.setOnCheckedChangeListener((button, checked) -> {
            prefs.edit().putBoolean("online_history_enabled", checked).apply();
            addMessage(checked
                    ? "با فعال‌کردن این گزینه، حداکثر ۱۲ پیام اخیر مکالمه همراه درخواست به سرویس آنلاین فرستاده می‌شود."
                    : "ارسال تاریخچه به سرویس آنلاین خاموش شد؛ فقط پیام فعلی ارسال می‌شود.", false);
        });
        onlineSection.addView(onlineHistoryCheckBox, params(-1, -2, 0, 0, 0, 6));
        onlineApiKeyInput = new EditText(this);
        onlineApiKeyInput.setSingleLine(true);
        onlineApiKeyInput.setTextSize(13);
        onlineApiKeyInput.setTextColor(Color.WHITE);
        onlineApiKeyInput.setHintTextColor(Color.rgb(135, 150, 175));
        onlineApiKeyInput.setHint(OpenRouterClient.hasApiKey(this)
                ? "کلید قبلاً ذخیره شده؛ برای جایگزینی کلید جدید وارد کن"
                : "کلید API هوشی (hk-) را اینجا وارد کن");
        onlineApiKeyInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        onlineApiKeyInput.setPadding(dp(12), dp(9), dp(12), dp(9));
        onlineApiKeyInput.setBackground(round(Color.rgb(37, 49, 72), 12));
        onlineSection.addView(onlineApiKeyInput, params(-1, dp(46), 0, 3, 0, 7));

        onlineModelInput = new EditText(this);
        onlineModelInput.setSingleLine(true);
        onlineModelInput.setTextSize(13);
        onlineModelInput.setTextColor(Color.WHITE);
        onlineModelInput.setHintTextColor(Color.rgb(135, 150, 175));
        onlineModelInput.setHint("شناسه مدل هوشی؛ پیش‌فرض gemini/gemini-3.6-flash");
        onlineModelInput.setText(OpenRouterClient.getModel(this));
        onlineModelInput.setPadding(dp(12), dp(9), dp(12), dp(9));
        onlineModelInput.setBackground(round(Color.rgb(37, 49, 72), 12));
        onlineSection.addView(onlineModelInput, params(-1, dp(44), 0, 2, 0, 7));

        Button saveOnlineButton = actionButton("ذخیره تنظیمات مغز آنلاین", Color.rgb(38, 125, 95), Color.WHITE);
        saveOnlineButton.setOnClickListener(v -> {
            String newKey = onlineApiKeyInput.getText().toString().trim();
            if (!newKey.isEmpty() && !newKey.startsWith("hk-")) {
                addMessage("کلید هوشی باید با «hk-» شروع شود. کلید را فقط از پنل رسمی هوشی بگیر و اینجا وارد کن.", false);
                return;
            }
            boolean keySaved = newKey.isEmpty() || OpenRouterClient.saveApiKey(this, newKey);
            OpenRouterClient.setModel(this, onlineModelInput.getText().toString());
            if (!keySaved) {
                addMessage("ذخیره امن کلید ناموفق بود؛ کلید ذخیره نشد. دوباره تلاش کن.", false);
            } else if (!OpenRouterClient.hasApiKey(this)) {
                addMessage("شناسه مدل ذخیره شد؛ برای فعال‌کردن مغز آنلاین ابتدا کلید API را وارد کن.", false);
            } else {
                onlineApiKeyInput.setText("");
                onlineApiKeyInput.setHint("کلید ذخیره شده؛ برای جایگزینی، کلید جدید وارد کن");
                addMessage("تنظیمات مغز آنلاین ذخیره شد. کلید به‌صورت رمزگذاری‌شده روی گوشی نگهداری می‌شود.", false);
            }
            updateOnlineToggleLabel();
        });
        onlineSection.addView(saveOnlineButton, params(-1, dp(42), 0, 2, 0, 7));

        Button testOnlineButton = actionButton("آزمایش اتصال هوشی", Color.rgb(38, 166, 154), Color.WHITE);
        testOnlineButton.setOnClickListener(v -> {
            if (!OpenRouterClient.hasApiKey(this)) {
                addMessage("اول کلید API هوشی را وارد و ذخیره کن.", false);
                return;
            }
            testOnlineButton.setEnabled(false);
            testOnlineButton.setText("در حال آزمایش اتصال...");
            new Thread(() -> {
                String result = OpenRouterClient.testConnection(this);
                String error = OpenRouterClient.getLastError();
                runOnUiThread(() -> {
                    testOnlineButton.setEnabled(true);
                    testOnlineButton.setText("آزمایش دوباره اتصال هوشی");
                    addMessage(result != null
                            ? "اتصال هوشی موفق بود. پاسخ آزمایشی: " + result
                            : "اتصال هوشی ناموفق بود: " + (error == null ? "علت مشخص نشد" : error), false);
                });
            }, "RaniHooshiConnectionTest").start();
        });
        onlineSection.addView(testOnlineButton, params(-1, dp(42), 0, 2, 0, 7));

        onlineToggleButton = actionButton("", Color.rgb(38, 125, 95), Color.WHITE);
        onlineToggleButton.setOnClickListener(v -> {
            if (!OpenRouterClient.hasApiKey(this)) {
                addMessage("اول کلید API را وارد و ذخیره کن؛ بدون کلید مغز آنلاین فعال نمی‌شود.", false);
                return;
            }
            OpenRouterClient.setEnabled(this, !OpenRouterClient.isEnabled(this));
            updateOnlineToggleLabel();
            addMessage(OpenRouterClient.isEnabled(this)
                    ? "مغز آنلاین روشن شد؛ در صورت قطع یا خطای سرویس، رانی به حالت آفلاین برمی‌گردد."
                    : "مغز آنلاین خاموش شد؛ پاسخ‌گویی با موتور آفلاین ادامه دارد.", false);
        });
        onlineSection.addView(onlineToggleButton, params(-1, dp(42), 0, 2, 0, 7));
        Button clearOnlineKeyButton = actionButton("پاک کردن کلید آنلاین از گوشی", Color.rgb(145, 65, 65), Color.WHITE);
        clearOnlineKeyButton.setOnClickListener(v -> {
            OpenRouterClient.clearApiKey(this);
            OpenRouterClient.setEnabled(this, false);
            onlineApiKeyInput.setText("");
            onlineApiKeyInput.setHint("کلید API از گوشی پاک شد؛ برای استفاده دوباره وارد کن");
            updateOnlineToggleLabel();
            addMessage("کلید آنلاین و داده رمزگذاری‌شده‌اش از حافظه برنامه پاک شد.", false);
        });
        onlineSection.addView(clearOnlineKeyButton, params(-1, dp(40), 0, 2, 0, 7));
        updateOnlineToggleLabel();

        TextView backgroundNote = text("برای شنیدن با صفحه خاموش، اجازه فعالیت بدون محدودیت باتری را فعال کن. در گوشی‌های شیائومی، شروع خودکار (Autostart) و محدودیت باتری رانی را هم در تنظیمات برنامه بررسی کن.", 12, Color.rgb(170, 190, 210), false);
        backgroundNote.setPadding(0, 0, 0, dp(8));
        phoneSection.addView(backgroundNote);
        Button backgroundButton = actionButton("فعال‌سازی فعالیت پس‌زمینه", Color.rgb(38, 166, 154), Color.WHITE);
        backgroundButton.setOnClickListener(v -> requestBackgroundPermission());
        phoneSection.addView(backgroundButton, params(-1, dp(42), 0, 3, 0, 7));
        Button accessibilityButton = actionButton("فعال‌سازی کنترل صفحه و دکمه‌ها", Color.rgb(38, 125, 95), Color.WHITE);
        accessibilityButton.setOnClickListener(v -> {
            addMessage("تنظیمات دسترس‌پذیری باز می‌شود. سرویس RANI AI را خودت فعال کن تا بتواند متن و دکمه‌های صفحه را برای اجرای فرمان مشخص‌شده پیدا کند.", false);
            try { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
            catch (Exception e) { addMessage("تنظیمات دسترس‌پذیری باز نشد؛ از تنظیمات گوشی وارد دسترس‌پذیری شو.", false); }
        });
        phoneSection.addView(accessibilityButton, params(-1, dp(42), 0, 3, 0, 7));
        phoneSection.addView(text("مدیریت دسترسی‌های گوشی", 17, Color.WHITE, true), params(-1, -2, 0, 12, 0, 4));
        TextView accessNote = text("هر دسترسی فقط با انتخاب تو درخواست می‌شود. بعضی کنترل‌ها مثل GPS و وای‌فای به محدودیت اندروید وابسته‌اند. برای لغو هر مجوز از تنظیمات برنامه استفاده کن.", 12, Color.rgb(190,205,224), false);
        accessNote.setPadding(0, dp(4), 0, dp(8));
        phoneSection.addView(accessNote);
        Button diagnosticsButton = actionButton("گزارش عیب‌یابی رانی", Color.rgb(38, 125, 95), Color.WHITE);
        diagnosticsButton.setOnClickListener(v -> {
            try { startActivity(new Intent(this, DiagnosticsActivity.class)); }
            catch (Exception e) { addMessage("باز کردن صفحه عیب‌یابی ممکن نشد.", false); }
        });
        phoneSection.addView(diagnosticsButton, params(-1, dp(42), 0, 3, 0, 6));
        addPermissionButton(phoneSection, "مخاطبین • فقط خواندن", new String[]{Manifest.permission.READ_CONTACTS});
        addPermissionButton(phoneSection, "تماس مستقیم • شماره‌گیری", new String[]{Manifest.permission.CALL_PHONE});
        addPermissionButton(phoneSection, "چراغ‌قوه • دسترسی دوربین", new String[]{Manifest.permission.CAMERA});
        if (Build.VERSION.SDK_INT >= 33) {
            addPermissionButton(phoneSection, "اعلان سرویس • اختیاری", new String[]{Manifest.permission.POST_NOTIFICATIONS});
        }
        TextView limitedAccessNote = text("پیامک با برنامه پیامک و تأیید خودت باز می‌شود؛ انتخاب فایل و ساخت رویداد تقویم هم از پنجره‌های رسمی اندروید استفاده می‌کند و به مجوز گسترده نیاز ندارد.", 12, Color.rgb(190,205,224), false);
        limitedAccessNote.setPadding(0, dp(6), 0, dp(8));
        phoneSection.addView(limitedAccessNote);
        Button appSettingsButton = actionButton("مدیریت همه مجوزها و لغو دسترسی‌ها", Color.rgb(145, 65, 65), Color.WHITE);
        appSettingsButton.setOnClickListener(v -> {
            try { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))); }
            catch (Exception e) { addMessage("تنظیمات برنامه باز نشد؛ از تنظیمات گوشی وارد برنامه‌ها و RANI AI شو.", false); }
        });
        phoneSection.addView(appSettingsButton, params(-1, dp(42), 0, 4, 0, 7));
        Button notificationAccessButton = actionButton("دسترسی خواندن اعلان‌ها (اختیاری)", Color.rgb(38, 125, 95), Color.WHITE);
        notificationAccessButton.setOnClickListener(v -> {
            try { startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")); }
            catch (Exception e) { addMessage("تنظیمات دسترسی اعلان‌ها باز نشد.", false); }
        });
        phoneSection.addView(notificationAccessButton, params(-1, dp(42), 0, 4, 0, 7));
        Button overlayButton = actionButton("اجازه نمایش روی برنامه‌های دیگر", Color.rgb(38, 125, 95), Color.WHITE);
        overlayButton.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= 23) {
                try { startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))); }
                catch (Exception e) { addMessage("تنظیمات نمایش روی برنامه‌ها باز نشد.", false); }
            }
        });
        phoneSection.addView(overlayButton, params(-1, dp(42), 0, 4, 0, 7));
        voiceSection.addView(text("صدای پاسخ رانی", 16, Color.WHITE, true), params(-1, -2, 0, 5, 0, 4));
        TextView ttsVolumeLabel = text("", 13, Color.rgb(190, 205, 224), false);
        int initialTtsVolume = Math.max(10, Math.min(100, Math.round(prefs.getFloat("tts_volume", 1.0f) * 100f)));
        ttsVolumeLabel.setText("بلندی صدای رانی: " + initialTtsVolume + "%");
        voiceSection.addView(ttsVolumeLabel, params(-1, -2, 0, 2, 0, 2));
        SeekBar ttsVolumeBar = new SeekBar(this);
        ttsVolumeBar.setMax(100);
        ttsVolumeBar.setProgress(initialTtsVolume);
        ttsVolumeBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (!fromUser) return;
                int safeProgress = Math.max(10, progress);
                if (progress < 10) bar.setProgress(10);
                prefs.edit().putFloat("tts_volume", safeProgress / 100f).apply();
                ttsVolumeLabel.setText("بلندی صدای رانی: " + safeProgress + "%");
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        voiceSection.addView(ttsVolumeBar, params(-1, dp(42), 0, 0, 0, 2));
        TextView volumeNote = text("برای صدای بلندتر، ولوم سیستم گوشی را هم بالا ببر؛ رانی از حداکثر مجاز موتور TTS فراتر نمی‌رود.", 12, Color.rgb(170, 190, 210), false);
        voiceSection.addView(volumeNote, params(-1, -2, 0, 0, 0, 6));
        Button chooseTtsVoiceButton = actionButton("وضعیت و انتخاب صدای فارسی (ترجیح: مردانه)", Color.rgb(38, 125, 95), Color.WHITE);
        chooseTtsVoiceButton.setOnClickListener(v -> {
            if (speaker == null || !speaker.isReady()) {
                new AlertDialog.Builder(this).setTitle("صدای فارسی رانی")
                        .setMessage(speaker == null ? "موتور تبدیل متن به گفتار آماده نیست." : speaker.getVoiceStatus())
                        .setPositiveButton("باشه", null).show();
                return;
            }
            List<String> voiceNames = speaker.getAvailablePersianVoiceNames();
            if (voiceNames.isEmpty()) {
                new AlertDialog.Builder(this).setTitle("صدای فارسی رانی")
                        .setMessage(speaker == null ? "موتور تبدیل متن به گفتار آماده نیست." : speaker.getVoiceStatus())
                        .setPositiveButton("باشه", null).show();
                return;
            }
            String[] options = voiceNames.toArray(new String[0]);
            new AlertDialog.Builder(this).setTitle("انتخاب صدای فارسی رانی")
                    .setMessage(speaker.getVoiceStatus())
                    .setItems(options, (dialog, which) -> {
                        if (speaker.setVoiceByName(options[which])) {
                            if (VoiceService.isRunning()) {
                                Intent reloadTts = new Intent(this, VoiceService.class)
                                        .setAction(VoiceService.ACTION_RELOAD_TTS_SETTINGS);
                                startService(reloadTts);
                            }
                            addMessage("صدای فارسی رانی انتخاب شد: " + options[which], false);
                        } else {
                            addMessage("انتخاب این صدا ناموفق بود؛ موتور TTS را بررسی کن.", false);
                        }
                    }).setNegativeButton("بستن", null).show();
        });
        voiceSection.addView(chooseTtsVoiceButton, params(-1, dp(42), 0, 2, 0, 8));
        enrollVoiceButton = actionButton(
                SpeakerVerifier.isEnrolled(this) ? "ثبت دوباره صدای صاحب رانی" : "ثبت صدای خودم برای تشخیص گوینده",
                Color.rgb(38, 125, 95), Color.WHITE);
        enrollVoiceButton.setOnClickListener(v -> startVoiceEnrollment());
        voiceSection.addView(enrollVoiceButton, params(-1, dp(42), 0, 3, 0, 7));
        Button clearVoiceButton = actionButton("پاک کردن نمونه صدای ثبت‌شده", Color.rgb(145, 65, 65), Color.WHITE);
        clearVoiceButton.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("پاک‌کردن امضای صوتی")
                .setMessage("پروفایل صوتی ذخیره‌شده و نمونه‌های نیمه‌تمام از این گوشی پاک می‌شوند. ادامه می‌دهی؟")
                .setNegativeButton("انصراف", null)
                .setPositiveButton("پاک کن", (dialog, which) -> {
                    SpeakerVerifier.clear(this);
                    prefs.edit().putBoolean("speaker_recognition_enabled", false).apply();
                    addMessage("امضای صوتی از حافظه محلی گوشی پاک شد و شناسایی گوینده خاموش شد.", false);
                }).show());
        voiceSection.addView(clearVoiceButton, params(-1, dp(42), 0, 3, 0, 7));

        LinearLayout languageSection = new LinearLayout(this);
        languageSection.setOrientation(LinearLayout.VERTICAL);
        languageSection.addView(text("رابط کاربری فارسی و انگلیسی / App language", 14, Color.WHITE, true));
        Button languageToggle = actionButton(isEnglishUi() ? "Switch to فارسی" : "Switch to English", Color.rgb(38, 125, 95), Color.WHITE);
        languageToggle.setOnClickListener(v -> { prefs.edit().putBoolean("ui_english", !isEnglishUi()).apply(); recreate(); });
        languageSection.addView(languageToggle, params(-1, dp(42), 0, 5, 0, 6));
        addSettingsCategory(settings, "🌐  زبان برنامه / App language", "انتخاب زبان رابط کاربری", languageSection, false);

        LinearLayout dictionarySection = new LinearLayout(this);
        dictionarySection.setOrientation(LinearLayout.VERTICAL);
        dictionarySection.addView(text("دیکشنری English ⇄ فارسی", 15, Color.WHITE, true));
        dictionarySection.addView(text("دانلود جداگانه • ۱۶۴٬۵۲۴ مدخل • جست‌وجوی آفلاین در هر دو جهت", 12, Color.rgb(190,205,224), false));
        Button openDictionary = actionButton("باز کردن تنظیمات و دیکشنری", Color.rgb(38, 125, 95), Color.WHITE);
        openDictionary.setOnClickListener(v -> startActivity(new Intent(this, DictionaryActivity.class)));
        dictionarySection.addView(openDictionary, params(-1, dp(42), 0, 6, 0, 4));
        addSettingsCategory(settings, "📚  دیکشنری و ترجمه", "دانلود، توقف، ادامه، حذف و جست‌وجوی فارسی ↔ انگلیسی", dictionarySection, false);

        addSettingsCategory(settings, "🧠  تنظیمات آفلاین", "مدل گفتار و مغز محلی؛ بدون نیاز به کلید آنلاین", offlineSection, true);
        addSettingsCategory(settings, "🌐  تنظیمات آنلاین", "کلید هوشی، مدل، آزمایش اتصال و روشن/خاموش کردن مغز آنلاین", onlineSection, false);
        addSettingsCategory(settings, "🎙  امضای صدا", "ثبت، بررسی و پاک‌کردن صدای صاحب رانی", voiceSection, false);
        addSettingsCategory(settings, "📱  دسترسی‌ها و کنترل گوشی", "مجوزها و قابلیت‌های اتصال به امکانات اندروید", phoneSection, false);
        addOfflineButton(settings, "راهنمای قابلیت‌ها", "راهنما");
        addOfflineButton(settings, "درصد باتری", "باتری گوشی چند درصد شارژ دارد؟");
        addOfflineButton(settings, "ساعت", "ساعت چنده؟");
        addOfflineButton(settings, "تست محاسبه", "۱۲ ضربدر ۸");
        addOfflineButton(settings, "بستن", null);
        root.addView(settingsScroll, params(-1, dp(280), 0, 8, 0, 0));
        settingsScroll.setTag("settings");
    }

    private void addSettingsCategory(LinearLayout parent, String title, String subtitle,
                                     LinearLayout content, boolean expandedInitially) {
        LinearLayout card = panel();
        card.setOrientation(LinearLayout.VERTICAL);
        TextView heading = text(title, 15, Color.WHITE, true);
        heading.setPadding(dp(2), dp(3), dp(2), dp(3));
        TextView detail = text(subtitle, 11, Color.rgb(165, 185, 210), false);
        detail.setPadding(dp(2), 0, dp(2), dp(7));
        card.addView(heading);
        card.addView(detail);
        card.addView(content);
        content.setVisibility(expandedInitially ? View.VISIBLE : View.GONE);
        heading.setOnClickListener(v -> {
            boolean show = content.getVisibility() != View.VISIBLE;
            content.setVisibility(show ? View.VISIBLE : View.GONE);
        });
        detail.setOnClickListener(v -> heading.performClick());
        parent.addView(card, params(-1, -2, 0, 0, 0, 8));
    }

    private void updateOnlineToggleLabel() {
        if (onlineToggleButton == null) return;
        boolean enabled = OpenRouterClient.isEnabled(this);
        onlineToggleButton.setText(enabled ? (isEnglishUi() ? "Online AI is ON • Turn off" : "مغز آنلاین روشن است • خاموش کردن") : (isEnglishUi() ? "Online AI is OFF • Turn on" : "مغز آنلاین خاموش است • روشن کردن"));
        onlineToggleButton.setBackground(round(enabled ? Color.rgb(25, 155, 92) : Color.rgb(145, 65, 65), 14));
    }

    private void startVoiceEnrollment() {
        try {
            startActivity(new Intent(this, VoiceEnrollmentActivity.class));
        } catch (Exception e) {
            addMessage("باز کردن صفحه امضای صوتی ممکن نشد.", false);
        }
    }

    private void downloadSpeechModel() {
        if (HybridSpeechManager.isModelDownloaded(this)) {
            addMessage("مدل شنوا ریزه از قبل دانلود شده است. رانی را خاموش و روشن کن تا موتور جدید بارگذاری شود.", false);
            return;
        }
        speechModelButton.setEnabled(false);
        speechModelButton.setText("در حال دانلود مدل گفتار...");
        addMessage("دانلود مدل شنوا ریزه حدود ۶۵ مگابایت است. بهتره با وای‌فای انجامش بدی. فایل‌ها فقط روی گوشی ذخیره می‌شوند.", false);
        HybridSpeechManager.downloadModel(this, new HybridSpeechManager.DownloadListener() {
            @Override public void onProgress(int percent) {
                runOnUiThread(() -> speechModelButton.setText("دانلود فایل‌های موتور گفتار: " + Math.max(1, (percent + 24) / 25) + " از ۴"));
            }
            @Override public void onComplete(boolean success, String message) {
                runOnUiThread(() -> {
                    speechModelButton.setEnabled(true);
                    speechModelButton.setText(success ? "مدل گفتار آماده است • رانی را دوباره روشن کن" : "تلاش دوباره برای دانلود مدل گفتار");
                    addMessage(message, false);
                });
            }
        });
    }

    private void downloadLanguageModel() {
        if (LocalLanguageEngine.isModelDownloaded(this)) {
            addMessage("موتور هوشمند قبلاً دانلود شده؛ اولین پرسش آزاد ممکنه چند ثانیه برای بارگذاری زمان ببره.", false);
            return;
        }
        modelButton.setEnabled(false);
        modelButton.setText("در حال اتصال به سرور...");
        addMessage("دانلود موتور هوشمند حدود ۳۲۹ مگابایت است. بهتره با وای‌فای انجامش بدی؛ پس از دانلود، برای پاسخ‌گویی به اینترنت نیاز نیست.", false);
        LocalLanguageEngine.downloadModel(this, new LocalLanguageEngine.DownloadListener() {
            @Override public void onProgress(int percent) {
                runOnUiThread(() -> modelButton.setText("دانلود موتور هوشمند: " + percent + "%"));
            }
            @Override public void onComplete(boolean success, String message) {
                runOnUiThread(() -> {
                    modelButton.setEnabled(true);
                    modelButton.setText(success ? "موتور هوشمند آماده است" : "تلاش دوباره برای دانلود موتور");
                    addMessage(message, false);
                });
            }
        });
    }

    private void addOfflineButton(LinearLayout parent, String title, String command) {
        Button button = actionButton(title, Color.rgb(38, 51, 75), Color.WHITE);
        button.setOnClickListener(v -> {
            if (command == null) { toggleSettings(); return; }
            toggleSettings();
            runOfflineMessage(command);
        });
        parent.addView(button, params(-1, dp(40), 0, 4, 0, 0));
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
        runOfflineMessage(question);
    }

    private void runOfflineMessage(String question) {
        boolean keepAtBottom = isChatNearBottom();
        ChatMessageStore.append(this, "user", question, false);
        addMessage(question, true);
        TextView thinking = text("رانی داره فکر می‌کنه...", 14, Color.rgb(230, 240, 247), false);
        thinking.setPadding(dp(14), dp(11), dp(14), dp(11));
        thinking.setBackground(round(Color.rgb(35, 48, 72), 18));
        LinearLayout.LayoutParams thinkingParams = new LinearLayout.LayoutParams((int)(getResources().getDisplayMetrics().widthPixels * .82f), -2);
        thinkingParams.gravity = Gravity.START;
        thinkingParams.topMargin = dp(5); thinkingParams.bottomMargin = dp(5);
        messages.addView(thinking, thinkingParams);
        if (keepAtBottom) scrollChatToBottom();
        new Thread(() -> {
            String answer = OfflineBrain.respond(this, question);
            runOnUiThread(() -> {
                if (thinking.getParent() == messages) messages.removeView(thinking);
                ChatMessageStore.append(this, "assistant", answer, false);
                addMessage(answer, false);
                if (speaker != null && prefs.getBoolean("speech_enabled", true)) speaker.speak(answer);
            });
        }, "RaniChatBrain").start();
    }

    private boolean isChatNearBottom() {
        if (chatScroll == null || messages == null) return true;
        int distance = messages.getHeight() - (chatScroll.getScrollY() + chatScroll.getHeight());
        return distance <= dp(56);
    }

    private void scrollChatToBottom() {
        if (chatScroll != null) chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
    }

    private void addMessage(String value, boolean mine) {
        boolean keepAtBottom = isChatNearBottom();
        TextView bubble = text(value, 14, mine ? Color.WHITE : Color.rgb(230, 240, 247), false);
        bubble.setPadding(dp(14), dp(11), dp(14), dp(11));
        bubble.setBackground(round(mine ? Color.rgb(29, 111, 124) : Color.rgb(35, 48, 72), 18));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams((int)(getResources().getDisplayMetrics().widthPixels * .82f), -2);
        p.gravity = mine ? Gravity.END : Gravity.START;
        p.topMargin = dp(5); p.bottomMargin = dp(5);
        messages.addView(bubble, p);
        if (keepAtBottom && !suppressAutoScroll) scrollChatToBottom();
    }

    private void renderConversationHistory(boolean forceBottom) {
        if (messages == null) return;
        boolean keepAtBottom = forceBottom || isChatNearBottom();
        int oldScrollY = chatScroll == null ? 0 : chatScroll.getScrollY();
        suppressAutoScroll = true;
        messages.removeAllViews();
        voiceDraftBubble = null;
        JSONArray history = ChatMessageStore.load(this);
        for (int i = 0; i < history.length(); i++) {
            JSONObject item = history.optJSONObject(i);
            if (item == null) continue;
            String role = item.optString("role", "assistant");
            String value = item.optString("text", "");
            if (!value.isEmpty()) addMessage(value, "user".equals(role));
        }
        suppressAutoScroll = false;
        if (chatScroll != null) chatScroll.post(() -> {
            if (keepAtBottom) scrollChatToBottom();
            else chatScroll.scrollTo(0, Math.min(oldScrollY,
                    Math.max(0, messages.getHeight() - chatScroll.getHeight())));
        });
    }

    private void showVoiceDraft(String value) {
        if (messages == null) return;
        String draft = value == null ? "" : value.trim();
        if (draft.isEmpty()) {
            if (voiceDraftBubble != null && voiceDraftBubble.getParent() == messages) messages.removeView(voiceDraftBubble);
            voiceDraftBubble = null;
            return;
        }
        boolean keepAtBottom = isChatNearBottom();
        String display = "در حال شنیدن: " + draft;
        if (voiceDraftBubble == null || voiceDraftBubble.getParent() != messages) {
            voiceDraftBubble = text(display, 14, Color.WHITE, false);
            voiceDraftBubble.setPadding(dp(14), dp(11), dp(14), dp(11));
            voiceDraftBubble.setBackground(round(Color.rgb(76, 91, 112), 18));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams((int)(getResources().getDisplayMetrics().widthPixels * .82f), -2);
            p.gravity = Gravity.END;
            p.topMargin = dp(5); p.bottomMargin = dp(5);
            messages.addView(voiceDraftBubble, p);
        } else {
            voiceDraftBubble.setText(display);
        }
        if (keepAtBottom) scrollChatToBottom();
    }

    private void requestEndVoiceTurn() {
        if (!assistantEnabled || !prefs.getBoolean("speech_engine_loaded", false)) {
            addMessage("برای پایان‌دادن به نوبت، صبر کن موتور گفتار آماده شود و شنیدن رانی روشن باشد.", false);
            return;
        }
        try {
            Intent intent = new Intent(this, VoiceService.class);
            intent.setAction(VoiceService.ACTION_END_TURN);
            startService(intent);
        } catch (Exception e) {
            addMessage("سرویس شنیدن فعال نیست یا امکان پایان‌دادن به نوبت وجود ندارد.", false);
        }
    }

    private String uiText(String value) {
        if (!isEnglishUi() || value == null) return value;
        switch (value) {
            case "🧠  تنظیمات آفلاین": return "🧠 Offline settings";
            case "مدل گفتار و مغز محلی؛ بدون نیاز به کلید آنلاین": return "Local speech and AI models; no online key required";
            case "🌐  تنظیمات آنلاین": return "🌐 Online settings";
            case "کلید هوشی، مدل، آزمایش اتصال و روشن/خاموش کردن مغز آنلاین": return "API key, model, connection test and online AI switch";
            case "🎙  امضای صدا": return "🎙 Voice identity";
            case "ثبت، بررسی و پاک‌کردن صدای صاحب رانی": return "Enroll, verify and clear the owner's voice";
            case "📱  دسترسی‌ها و کنترل گوشی": return "📱 Phone access and controls";
            case "مجوزها و قابلیت‌های اتصال به امکانات اندروید": return "Permissions and Android integrations";
            case "راهنمای قابلیت‌ها": return "Feature guide";
            case "درصد باتری": return "Battery level";
            case "ساعت": return "Clock";
            case "تست محاسبه": return "Calculation test";
            case "بستن": return "Close";
            case "تموم شد": return "Finish turn";
            case "ارسال تاریخچه اخیر مکالمه به هوش آنلاین (اختیاری)": return "Send recent chat history to online AI (optional)";
            case "موتور آفلاین رانی": return "RANI offline engine";
            case "تشخیص گفتار فارسی و فرمان‌های اصلی روی خود گوشی انجام می‌شوند. برای این قابلیت‌ها اینترنت و کلید API لازم نیست.": return "Persian speech recognition and core commands run on-device. No internet or API key is needed.";
            case "مغز هوشمند آنلاین (اختیاری)": return "Online AI (optional)";
            case "در صورت فعال بودن اینترنت و سرویس، پرسش‌های عمومی را آنلاین پاسخ می‌دهد. کلید در حافظه خصوصی و با Android Keystore رمزگذاری می‌شود، اما چون درخواست مستقیم از گوشی می‌رود، این روش امنیت بک‌اند سروری را ندارد؛ برای استفاده شخصی است. کلید را منتشر نکن و سقف هزینه و محدودیت IP را در کنسول هوشی تنظیم کن.": return "When internet and the service are available, general questions are answered online. The key is encrypted with Android Keystore, but direct mobile API access is less secure than a server backend. Keep the key private and set spending and IP limits in Hooshi.";
            case "ذخیره تنظیمات مغز آنلاین": return "Save online AI settings";
            case "آزمایش اتصال هوشی": return "Test AI connection";
            case "مدیریت دسترسی‌های گوشی": return "Manage phone permissions";
            case "دیکشنری English ⇄ فارسی": return "English ⇄ Persian dictionary";
            case "دانلود جداگانه • ۱۶۴٬۵۲۴ مدخل • جست‌وجوی آفلاین در هر دو جهت": return "Separate download • 164,524 entries • offline search both ways";
            case "باز کردن تنظیمات و دیکشنری": return "Open dictionary settings";
            case "📚  دیکشنری و ترجمه": return "📚 Dictionary and translation";
            case "دانلود، توقف، ادامه و جست‌وجوی فارسی ↔ انگلیسی": return "Download, pause, resume and search Persian ↔ English";
            case "🌐  زبان برنامه / App language": return "🌐 App language";
            case "فعال‌سازی فعالیت پس‌زمینه": return "Enable background operation";
            case "فعال‌سازی کنترل صفحه و دکمه‌ها": return "Enable screen and button control";
            case "مدیریت همه مجوزها و لغو دسترسی‌ها": return "Manage and revoke permissions";
            case "ثبت دوباره صدای صاحب رانی": return "Re-enroll RANI owner's voice";
            case "ثبت صدای خودم برای تشخیص گوینده": return "Enroll my voice";
            case "پاک کردن نمونه صدای ثبت‌شده": return "Delete enrolled voice sample";
            case "پاک کردن کلید آنلاین از گوشی": return "Remove online API key";
            case "فعال‌سازی دسترسی اعلان‌ها": return "Enable notification access";
            default: return value;
        }
    }

    private boolean isEnglishUi() { return prefs != null && prefs.getBoolean("ui_english", false); }

    private void refreshState() {
        assistantEnabled = prefs.getBoolean("assistant_enabled", false) && VoiceService.isRunning();
        speechEnabled = prefs.getBoolean("speech_enabled", true);
        boolean speechEngineReady = prefs.getBoolean("speech_engine_loaded", false);
        statusText.setText(!assistantEnabled
                ? (isEnglishUi() ? "Assistant is OFF • Ready to enable" : "دستیار خاموش است • آماده فعال‌سازی")
                : speechEngineReady
                    ? (isEnglishUi() ? "Assistant is ON • Listening ready" : "دستیار روشن است • آماده شنیدن")
                    : (isEnglishUi() ? "Assistant is ON • Loading speech model" : "دستیار روشن است • در حال آماده‌سازی موتور گفتار"));
        voiceButton.setText(assistantEnabled ? (isEnglishUi() ? "●  Assistant ON • Turn off" : "●  دستیار روشن • خاموش کردن") : (isEnglishUi() ? "●  Assistant OFF • Turn on" : "●  دستیار خاموش • روشن کردن"));
        voiceButton.setBackground(round(assistantEnabled ? Color.rgb(25, 155, 92) : Color.rgb(190, 45, 55), 14));
        voiceButton.setTextColor(Color.WHITE);
        if (endTurnButton != null) endTurnButton.setEnabled(assistantEnabled && speechEngineReady);
        speechButton.setText(speechEnabled ? (isEnglishUi() ? "🔊 Voice ON • Mute" : "🔊 صدا روشن • قطع") : (isEnglishUi() ? "🔇 Voice OFF • Unmute" : "🔇 صدا خاموش • وصل"));
        speechButton.setBackground(round(speechEnabled ? Color.rgb(25, 155, 92) : Color.rgb(190, 45, 55), 14));
        speechButton.setTextColor(Color.WHITE);
        micState.setText(!assistantEnabled ? "دستیار غیرفعال • دکمه سبز/قرمز را بزن" : speechEngineReady ? "دستیار آماده • بگو «سلام رانی»" : "در حال آماده‌سازی موتور گفتار...");
    }

    private void toggleSpeech() {
        speechEnabled = !speechEnabled;
        prefs.edit().putBoolean("speech_enabled", speechEnabled).apply();
        if (!speechEnabled && speaker != null) speaker.stop();
        if (VoiceService.isRunning()) {
            Intent updateSpeech = new Intent(this, VoiceService.class)
                    .setAction(VoiceService.ACTION_RELOAD_TTS_SETTINGS);
            try { startService(updateSpeech); } catch (Exception ignored) { }
        }
        refreshState();
        addMessage(speechEnabled ? "صدای پاسخ‌های رانی روشن شد." : "صدای پاسخ‌های رانی خاموش شد؛ دستیار همچنان می‌شنود و فرمان‌ها را اجرا می‌کند.", false);
    }

    private void toggleAssistant() {
        if (!assistantEnabled && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            startAfterMicPermission = true;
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
                addMessage("سرویس صوتی شروع نشد. مجوز میکروفون و وضعیت سرویس رو بررسی کن.", false);
            }
        } else {
            stopService(intent);
            assistantEnabled = false;
            prefs.edit().putBoolean("assistant_enabled", false).apply();
            addMessage("حالت شنیدن خاموش شد.", false);
        }
        refreshState();
    }

    private void requestBackgroundPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            addMessage("این نسخه اندروید به این اجازه جداگانه نیاز نداره.", false);
            return;
        }
        PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
        if (power != null && power.isIgnoringBatteryOptimizations(getPackageName())) {
            addMessage("اجازه فعالیت بدون محدودیت باتری از قبل فعاله.", false);
            return;
        }
        try {
            Intent request = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName()));
            startActivity(request);
        } catch (Exception e) {
            try { startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); }
            catch (Exception ignored) { addMessage("تنظیمات باتری گوشی رو دستی باز کن و محدودیت رانی رو بردار.", false); }
        }
    }
    private void addPermissionButton(LinearLayout parent, String title, String[] permissions) {
        Button b = actionButton(title + " • درخواست دسترسی", Color.rgb(38, 51, 75), Color.WHITE);
        b.setOnClickListener(v -> {
            java.util.ArrayList<String> missing = new java.util.ArrayList<>();
            for (String permission : permissions) {
                if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) missing.add(permission);
            }
            if (missing.isEmpty()) {
                addMessage("دسترسی «" + title + "» از قبل فعال است. برای لغو آن وارد مدیریت مجوزهای برنامه شو.", false);
            } else {
                requestPermissions(missing.toArray(new String[0]), REQUEST_PERMISSIONS);
            }
        });
        parent.addView(b, params(-1, dp(42), 0, 4, 0, 2));
    }

    private void requestPermissionsIfNeeded() {
        java.util.ArrayList<String> missing = new java.util.ArrayList<>();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) missing.add(Manifest.permission.RECORD_AUDIO);
        if (!missing.isEmpty()) requestPermissions(missing.toArray(new String[0]), REQUEST_PERMISSIONS);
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
        e.setTextColor(Color.WHITE); e.setHintTextColor(Color.GRAY); e.setHint(uiText(hint));
        e.setPadding(dp(10), dp(5), dp(10), dp(5)); e.setBackground(round(Color.rgb(38,51,75), 10));
        return e;
    }
    private TextView label(String value) {
        TextView t = text(value, 12, Color.rgb(180,200,220), false); t.setPadding(0, dp(8), 0, dp(4)); return t;
    }
    private Button actionButton(String value, int bg, int fg) {
        Button b = new Button(this); b.setText(uiText(value)); b.setTextSize(12); b.setTextColor(fg);
        b.setAllCaps(false); b.setBackground(round(bg, 14)); return b;
    }
    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(uiText(value)); t.setTextSize(size); t.setTextColor(color);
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

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    @Override protected void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter();
        filter.addAction(VoiceService.ACTION_CHAT_PARTIAL);
        filter.addAction(VoiceService.ACTION_CHAT_HISTORY_UPDATED);
        filter.addAction(VoiceService.ACTION_SERVICE_STATE_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(chatReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(chatReceiver, filter);
        chatReceiverRegistered = true;
        renderConversationHistory(false);
        showVoiceDraft(ChatMessageStore.getDraft(this));
        if (statusText != null) refreshState();
        if (enrollVoiceButton != null) enrollVoiceButton.setText(
                SpeakerVerifier.isEnrolled(this) ? "ثبت دوباره صدای صاحب رانی" : "ثبت صدای خودم برای تشخیص گوینده");
    }
    @Override protected void onPause() {
        if (chatReceiverRegistered) {
            try { unregisterReceiver(chatReceiver); } catch (Exception ignored) { }
            chatReceiverRegistered = false;
        }
        super.onPause();
    }
    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode != REQUEST_PERMISSIONS) return;
        if (statusText != null) refreshState();
        if (startAfterMicPermission) {
            startAfterMicPermission = false;
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                toggleAssistant();
            } else {
                addMessage("اجازه میکروفون داده نشد؛ دستیار صوتی روشن نشد.", false);
            }
        }
    }
    @Override protected void onDestroy() { if (speaker != null) { speaker.shutdown(); speaker = null; } super.onDestroy(); }
}