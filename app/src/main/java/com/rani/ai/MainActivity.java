package com.rani.ai;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.Context;
import androidx.core.content.ContextCompat;
import android.content.BroadcastReceiver;
import android.content.IntentFilter;
import android.net.Uri;
import android.net.ConnectivityManager;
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
import android.view.View;
import android.widget.Button;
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
    private static final int REQUEST_KNOWLEDGE_FOLDER = 701;
    private static final int BG = Color.rgb(10, 16, 31);
    private static final int PANEL = Color.rgb(23, 33, 55);
    private static final int TEAL = Color.rgb(31, 205, 190);
    private SharedPreferences prefs;
    private LinearLayout messages;
    private ScrollView chatScroll;
    private EditText messageInput;
    private TextView statusText, micState, voiceDraftBubble;
    private TextView internetStatusText, internetStatusDot;
    private ConnectivityManager internetConnectivityManager;
    private ConnectivityManager.NetworkCallback internetNetworkCallback;
    private boolean internetCallbackRegistered = false;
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
            } else if (VoiceService.ACTION_PERMISSION_NEEDED.equals(action)) {
                requestPermissionFromVoice(
                        intent.getStringExtra(VoiceService.EXTRA_PERMISSION_NAME),
                        intent.getStringExtra(VoiceService.EXTRA_PERMISSION_REASON));
            }
        }
    };
    private Button voiceButton, speechButton;
    private boolean speechEnabled = true;
    private RaniTTS speaker;
    private boolean assistantEnabled;
    private boolean settingsVisible = false;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("rani_settings", MODE_PRIVATE);
        clearLegacyOnlineSettings();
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

    private void clearLegacyOnlineSettings() {
        // Remove credentials and preferences left by pre-offline-only versions.
        prefs.edit()
                .remove("online_key_iv")
                .remove("online_key_cipher")
                .remove("online_model")
                .remove("online_brain_enabled")
                .remove("online_history_enabled")
                .apply();
        try {
            java.security.KeyStore store = java.security.KeyStore.getInstance("AndroidKeyStore");
            store.load(null);
            if (store.containsAlias("RANI_HOOSHI_AES")) store.deleteEntry("RANI_HOOSHI_AES");
        } catch (Exception ignored) {
            // The online feature is already absent; cleanup failure must not block app startup.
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
        TextView sub = text(isEnglishUi() ? "Bilingual assistant • Offline" : "دستیار فارسی و انگلیسی • هسته محلی + وب اختیاری", 12, Color.rgb(155, 180, 205), false);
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
        root.addView(statusCard, params(-1, -2, 0, 0, 0, 8));

        LinearLayout internetCard = panel();
        LinearLayout internetRow = new LinearLayout(this);
        internetRow.setGravity(Gravity.CENTER_VERTICAL);
        internetStatusDot = text("●", 16, Color.rgb(220, 65, 75), true);
        internetRow.addView(internetStatusDot);
        internetStatusText = text("در حال بررسی اتصال اینترنت…", 13, Color.WHITE, true);
        internetStatusText.setPadding(dp(9), 0, 0, 0);
        internetRow.addView(internetStatusText);
        internetCard.addView(internetRow);
        TextView internetHint = text("وضعیت دسترسی اینترنت گوشی؛ مستقل از روشن یا خاموش بودن دستیار", 10,
                Color.rgb(155, 175, 200), false);
        internetHint.setPadding(dp(25), dp(4), 0, 0);
        internetCard.addView(internetHint);
        root.addView(internetCard, params(-1, -2, 0, 0, 0, 12));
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

        TextView footer = text("RANI AI  •  نسخه 2.10.0 آزمایشی", 10, Color.rgb(105, 125, 155), false);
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
        LinearLayout voiceSection = new LinearLayout(this);
        voiceSection.setOrientation(LinearLayout.VERTICAL);
        LinearLayout phoneSection = new LinearLayout(this);
        phoneSection.setOrientation(LinearLayout.VERTICAL);

        offlineSection.addView(text("موتور آفلاین رانی", 16, Color.WHITE, true));
        TextView note = text("تشخیص گفتار فارسی و فرمان‌های پشتیبانی‌شده روی خود گوشی انجام می‌شوند و برای کارکرد اصلی رانی به اتصال اینترنت نیاز نیست.", 13, Color.rgb(190, 205, 224), false);
        note.setPadding(0, dp(7), 0, dp(10));
        offlineSection.addView(note);
        TextView bundledModelsNote = text(
                "مدل گفتار فارسی و مغز هوشمند آفلاین همراه برنامه نصب می‌شوند و برای آماده‌سازی اولیه به دانلود جداگانه نیاز ندارند.",
                13, Color.rgb(190, 205, 224), false);
        bundledModelsNote.setPadding(0, dp(7), 0, dp(10));
        offlineSection.addView(bundledModelsNote);
        offlineSection.addView(text("بانک‌های دانش آفلاین قابل دانلود", 16, Color.WHITE, true),
                params(-1, -2, 0, 8, 0, 4));
        TextView knowledgeNote = text(
                "رانی ابتدا منابع نصب‌شده روی گوشی را جست‌وجو می‌کند. برای شروع، اطلس شهرهای جهان GeoNames قابل دانلود است؛ پس از نصب و ایندکس، جست‌وجوی مکان‌ها بدون اینترنت انجام می‌شود.",
                12, Color.rgb(190, 205, 224), false);
        knowledgeNote.setPadding(0, dp(4), 0, dp(8));
        offlineSection.addView(knowledgeNote);
        TextView storageStatus = text(OfflineSourceManager.getStorageStatus(this),
                12, Color.rgb(190, 205, 224), false);
        storageStatus.setPadding(0, dp(4), 0, dp(5));
        offlineSection.addView(storageStatus);
        Button downloadsStorageButton = actionButton(
                "ذخیره در پوشه دانلودهای برنامه", Color.rgb(38, 51, 75), Color.WHITE);
        downloadsStorageButton.setOnClickListener(v -> {
            OfflineSourceManager.setStorageChoice(this, android.os.Environment.DIRECTORY_DOWNLOADS);
            storageStatus.setText(OfflineSourceManager.getStorageStatus(this));
            addMessage("محل ذخیره بسته‌های دانش روی دانلودهای اختصاصی رانی تنظیم شد. این انتخاب برای دانلودهای بعدی اعمال می‌شود.", false);
        });
        offlineSection.addView(downloadsStorageButton, params(-1, dp(40), 0, 1, 0, 3));
        Button documentsStorageButton = actionButton(
                "ذخیره در پوشه اسناد برنامه", Color.rgb(38, 51, 75), Color.WHITE);
        documentsStorageButton.setOnClickListener(v -> {
            OfflineSourceManager.setStorageChoice(this, android.os.Environment.DIRECTORY_DOCUMENTS);
            storageStatus.setText(OfflineSourceManager.getStorageStatus(this));
            addMessage("محل ذخیره بسته‌های دانش روی اسناد اختصاصی رانی تنظیم شد. این انتخاب برای دانلودهای بعدی اعمال می‌شود.", false);
        });
        offlineSection.addView(documentsStorageButton, params(-1, dp(40), 0, 1, 0, 5));
        TextView packageFolderStatus = text(OfflineSourceManager.getPackageDirectoryLabel(this),
                11, Color.rgb(190, 205, 224), false);
        packageFolderStatus.setPadding(0, dp(4), 0, dp(4));
        offlineSection.addView(packageFolderStatus);
        Button choosePackageFolder = actionButton("انتخاب پوشه مستقل فایل‌های بانک دانش", Color.rgb(38, 51, 75), Color.WHITE);
        choosePackageFolder.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(intent, REQUEST_KNOWLEDGE_FOLDER);
        });
        offlineSection.addView(choosePackageFolder, params(-1, dp(42), 0, 1, 0, 5));
        TextView sourceCatalogTitle = text("وضعیت پنج بانک دانش", 14, Color.WHITE, true);
        offlineSection.addView(sourceCatalogTitle, params(-1, -2, 0, 4, 0, 4));
        for (OfflineSourceCatalogEntry source : OfflineKnowledgeCatalog.all(this)) {
            String stateLabel;
            switch (source.getState()) {
                case INSTALLED: stateLabel = "نصب‌شده"; break;
                case READY_TO_DOWNLOAD: stateLabel = "آماده دانلود"; break;
                case DOWNLOADING: stateLabel = "در حال دانلود"; break;
                case DOWNLOADED: stateLabel = "دانلود کامل؛ آماده نصب"; break;
                case INSTALLING: stateLabel = "در حال نصب"; break;
                case ERROR: stateLabel = "خطا"; break;
                default: stateLabel = "هنوز آماده دانلود نیست"; break;
            }
            TextView sourceRow = text(source.getDisplayName() + " — " + stateLabel,
                    12, Color.rgb(190, 205, 224), false);
            sourceRow.setPadding(0, dp(3), 0, dp(3));
            offlineSection.addView(sourceRow);
        }
        Button downloadGeoNamesButton = actionButton("دانلود اطلس شهرهای جهان (GeoNames)", Color.rgb(38, 125, 95), Color.WHITE);
        downloadGeoNamesButton.setOnClickListener(v -> {
            try {
                long downloadId = OfflineSourceManager.enqueueGeoNames(this);
                addMessage("دانلود GeoNames آغاز شد یا از قبل در حال انجام است. شناسه: " + downloadId
                        + "؛ می‌توانی پیشرفت را از دکمهٔ وضعیت بررسی کنی.", false);
            } catch (Exception error) {
                addMessage("شروع دانلود GeoNames ناموفق بود: " + error.getMessage(), false);
            }
        });
        offlineSection.addView(downloadGeoNamesButton, params(-1, dp(42), 0, 2, 0, 5));
        Button geoNamesStatusButton = actionButton("وضعیت و پیشرفت دانلود دانش", Color.rgb(38, 51, 75), Color.WHITE);
        geoNamesStatusButton.setOnClickListener(v ->
                addMessage(OfflineSourceManager.getGeoNamesStatus(this), false));
        offlineSection.addView(geoNamesStatusButton, params(-1, dp(42), 0, 2, 0, 5));
        Button installGeoNamesButton = actionButton("نصب و ایندکس پایگاه GeoNames", Color.rgb(38, 125, 95), Color.WHITE);
        installGeoNamesButton.setOnClickListener(v -> {
            installGeoNamesButton.setEnabled(false);
            installGeoNamesButton.setText("در حال نصب و ساخت ایندکس...");
            new Thread(() -> {
                String result = OfflineSourceManager.installGeoNames(MainActivity.this);
                runOnUiThread(() -> {
                    installGeoNamesButton.setEnabled(true);
                    installGeoNamesButton.setText("نصب و ایندکس پایگاه GeoNames");
                    addMessage(result, false);
                });
            }, "RaniGeoNamesImport").start();
        });
        offlineSection.addView(installGeoNamesButton, params(-1, dp(42), 0, 2, 0, 5));
        boolean offlineKnowledgeEnabled = prefs.getBoolean("offline_knowledge_enabled", true);
        Button offlineKnowledgeToggle = actionButton(
                offlineKnowledgeEnabled ? "استفاده از دانش آفلاین: روشن" : "استفاده از دانش آفلاین: خاموش",
                Color.rgb(38, 51, 75), Color.WHITE);
        offlineKnowledgeToggle.setOnClickListener(v -> {
            boolean nextEnabled = !prefs.getBoolean("offline_knowledge_enabled", true);
            prefs.edit().putBoolean("offline_knowledge_enabled", nextEnabled).apply();
            offlineKnowledgeToggle.setText(nextEnabled
                    ? "استفاده از دانش آفلاین: روشن" : "استفاده از دانش آفلاین: خاموش");
            addMessage(nextEnabled
                    ? "رانی از این پس ابتدا منابع دانش دانلودشده را جست‌وجو می‌کند."
                    : "جست‌وجوی منابع دانش دانلودشده خاموش شد؛ پاسخ‌گویی محلی مدل و تنظیم جست‌وجوی وب جداگانه باقی می‌مانند.", false);
        });
        offlineSection.addView(offlineKnowledgeToggle, params(-1, dp(42), 0, 2, 0, 5));
        String[][] topicPacks = new String[][] {
                {"history_fa", "دانلود و نصب بانک تاریخی"},
                {"geography_fa", "دانلود و نصب بانک جغرافیایی"},
                {"technology_fa", "دانلود و نصب بانک فناوری"},
                {"science_fa", "دانلود و نصب بانک علمی"}
        };
        for (String[] pack : topicPacks) {
            TextView topicStatus = text(OfflineSourceManager.getTopicStatus(this, pack[0]),
                    11, Color.rgb(190, 205, 224), false);
            topicStatus.setPadding(0, 0, 0, dp(5));
            Button topicButton = actionButton(pack[1], Color.rgb(38, 125, 95), Color.WHITE);
            topicButton.setOnClickListener(v -> {
                topicButton.setEnabled(false);
                topicButton.setText("در حال دریافت و ایندکس...");
                new Thread(() -> {
                    String result = OfflineSourceManager.downloadAndInstallTopic(MainActivity.this, pack[0]);
                    runOnUiThread(() -> {
                        topicButton.setEnabled(true);
                        topicButton.setText(pack[1]);
                        topicStatus.setText(OfflineSourceManager.getTopicStatus(MainActivity.this, pack[0]));
                        addMessage(result, false);
                    });
                }, "RaniKnowledge-" + pack[0]).start();
            });
            offlineSection.addView(topicButton, params(-1, dp(44), 0, 2, 0, 3));
            offlineSection.addView(topicStatus);
        }
        TextView topicPackNote = text(
                "چهار بانک مستقل از ویکی‌پدیای فارسی دریافت می‌شوند. هر بانک پس از دریافت، به‌صورت تراکنشی در شاخص جست‌وجوی آفلاین رانی نصب می‌شود؛ اتصال اینترنت فقط برای دانلود اولیه لازم است. متن‌ها با مجوز CC BY-SA 4.0 و پیوند صفحهٔ منبع نگهداری می‌شوند.",
                11, Color.rgb(190, 205, 224), false);
        topicPackNote.setPadding(0, dp(4), 0, dp(8));
        offlineSection.addView(topicPackNote);


        Button onlineSearchToggle = actionButton("", Color.rgb(38, 125, 95), Color.WHITE);
        Runnable refreshOnlineLabel = () -> {
            boolean enabled = prefs.getBoolean("online_search_enabled", true);
            onlineSearchToggle.setText(enabled ? "جست‌وجوی وب در صورت نیاز: روشن" : "جست‌وجوی وب در صورت نیاز: خاموش");
            onlineSearchToggle.setBackground(round(enabled ? Color.rgb(38, 125, 95) : Color.rgb(65, 75, 92), 14));
        };
        refreshOnlineLabel.run();
        onlineSearchToggle.setOnClickListener(v -> {
            boolean enabled = !prefs.getBoolean("online_search_enabled", true);
            prefs.edit().putBoolean("online_search_enabled", enabled).apply();
            refreshOnlineLabel.run();
            addMessage(enabled
                    ? "جست‌وجوی وب در صورت ناکافی بودن شواهد آفلاین فعال شد؛ فقط عبارت امن جست‌وجو ارسال و پاسخ نهایی با مدل محلی ساخته می‌شود."
                    : "جست‌وجوی آنلاین غیرفعال شد؛ درخواست تازه‌ای به موتور جست‌وجو ارسال نمی‌شود.", false);
        });
        offlineSection.addView(onlineSearchToggle, params(-1, dp(42), 0, 3, 0, 5));

        TextView gatewayTitle = text("درگاه امن جست‌وجوی هوشمند (Brave + Exa)", 14, Color.WHITE, true);
        offlineSection.addView(gatewayTitle, params(-1, -2, 0, 8, 0, 4));
        EditText gatewayUrlInput = new EditText(this);
        gatewayUrlInput.setSingleLine(true);
        gatewayUrlInput.setTextColor(Color.WHITE);
        gatewayUrlInput.setHintTextColor(Color.rgb(135, 150, 175));
        gatewayUrlInput.setHint("نشانی Worker پس از استقرار؛ نمونه: https://rani-search.example.workers.dev");
        gatewayUrlInput.setText(prefs.getString("rani_search_gateway_url", ""));
        gatewayUrlInput.setPadding(dp(10), dp(8), dp(10), dp(8));
        gatewayUrlInput.setBackground(round(Color.rgb(37, 49, 72), 12));
        offlineSection.addView(gatewayUrlInput, params(-1, dp(46), 0, 2, 0, 4));
        EditText gatewayTokenInput = new EditText(this);
        gatewayTokenInput.setSingleLine(true);
        gatewayTokenInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        gatewayTokenInput.setTextColor(Color.WHITE);
        gatewayTokenInput.setHintTextColor(Color.rgb(135, 150, 175));
        gatewayTokenInput.setHint("توکن اختصاصی RANI_CLIENT_TOKEN");
        gatewayTokenInput.setPadding(dp(10), dp(8), dp(10), dp(8));
        gatewayTokenInput.setBackground(round(Color.rgb(37, 49, 72), 12));
        offlineSection.addView(gatewayTokenInput, params(-1, dp(46), 0, 2, 0, 4));
        Button saveGatewayButton = actionButton("ذخیره تنظیمات درگاه امن", Color.rgb(38, 125, 95), Color.WHITE);
        saveGatewayButton.setOnClickListener(v -> {
            String endpoint = gatewayUrlInput.getText().toString().trim();
            String token = gatewayTokenInput.getText().toString().trim();
            if (!OnlineSearchGatewayClient.saveConfig(this, endpoint, token)) {
                addMessage("نشانی باید HTTPS معتبر باشد و ذخیره امن توکن نیز باید موفق شود.", false);
                return;
            }
            gatewayTokenInput.setText("");
            addMessage(endpoint.isEmpty()
                    ? "نشانی درگاه و توکن ذخیره‌شده پاک شدند."
                    : token.isEmpty()
                        ? "نشانی ذخیره شد؛ توکن قبلی در صورت وجود حفظ شد. اگر هنوز توکنی وارد نکرده‌ای، درگاه تا واردکردن آن فعال نمی‌شود."
                        : "نشانی ذخیره و توکن با Android Keystore رمزنگاری شد. کلیدهای Brave و Exa فقط روی سرور نگهداری می‌شوند.", false);
        });
        offlineSection.addView(saveGatewayButton, params(-1, dp(42), 0, 2, 0, 6));
        offlineSection.addView(text("برای فعال‌شدن این مسیر، Worker باید روی حساب Cloudflare مستقر شود و سه Secret سروری BRAVE_API_KEY، EXA_API_KEY و RANI_CLIENT_TOKEN تنظیم شوند. کلیدهای ارائه‌دهنده را هرگز در این برنامه یا مخزن وارد نکن.", 11, Color.rgb(190, 170, 150), false), params(-1, -2, 0, 0, 0, 7));

        Button searchTestButton = actionButton("آزمایش اتصال درگاه آنلاین", Color.rgb(38, 51, 75), Color.WHITE);
        searchTestButton.setOnClickListener(v -> {
            if (!prefs.getBoolean("online_search_enabled", true)) {
                addMessage("ابتدا جست‌وجوی آنلاین را روشن کن.", false);
                return;
            }
            searchTestButton.setEnabled(false);
            searchTestButton.setText("در حال آزمایش...");
            new Thread(() -> {
                String result = OnlineSearchGatewayClient.search(MainActivity.this, "RANI online search connectivity test");
                if (result == null) result = SearxngSearchClient.search(MainActivity.this, "RANI online search connectivity test");
                final boolean connected = result != null && !result.trim().isEmpty();
                runOnUiThread(() -> {
                    searchTestButton.setEnabled(true);
                    searchTestButton.setText("آزمایش اتصال درگاه آنلاین");
                    addMessage(connected
                            ? "یک مسیر جست‌وجو پاسخ قابل‌استفاده داد. برای اطمینان از Brave/Exa، درگاه امن را جداگانه بررسی کن."
                            : "درگاه Brave/Exa یا مسیرهای عمومی فعلاً پاسخ قابل‌استفاده ندادند؛ پاسخ‌گویی آفلاین همچنان فعال است.", false);
                });
            }, "RaniSearchProbe").start();
        });
        offlineSection.addView(searchTestButton, params(-1, dp(42), 0, 2, 0, 6));
        EditText searchEndpointInput = new EditText(this);
        searchEndpointInput.setSingleLine(true);
        searchEndpointInput.setTextColor(Color.WHITE);
        searchEndpointInput.setHintTextColor(Color.rgb(135, 150, 175));
        searchEndpointInput.setHint("نشانی سرور SearXNG شخصی/مورداعتماد (اختیاری)");
        searchEndpointInput.setText(prefs.getString("searxng_custom_endpoint", ""));
        searchEndpointInput.setPadding(dp(10), dp(8), dp(10), dp(8));
        searchEndpointInput.setBackground(round(Color.rgb(37, 49, 72), 12));
        offlineSection.addView(searchEndpointInput, params(-1, dp(46), 0, 3, 0, 4));
        Button saveEndpointButton = actionButton("ذخیره نشانی موتور جست‌وجو", Color.rgb(38, 51, 75), Color.WHITE);
        saveEndpointButton.setOnClickListener(v -> {
            String endpoint = searchEndpointInput.getText().toString().trim().replaceAll("/+$", "");
            if (!endpoint.isEmpty()) {
                Uri parsed = Uri.parse(endpoint);
                String endpointPath = parsed.getPath();
                if (!"https".equalsIgnoreCase(parsed.getScheme()) || parsed.getHost() == null
                        || (endpointPath != null && !endpointPath.isEmpty() && !"/".equals(endpointPath))
                        || parsed.getUserInfo() != null || parsed.getQuery() != null || parsed.getFragment() != null) {
                    addMessage("نشانی باید یک آدرس HTTPS معتبرِ بدون مسیر یا پارامتر باشد؛ نمونه: https://search.example.org", false);
                    return;
                }
            }
            prefs.edit().putString("searxng_custom_endpoint", endpoint).apply();
            addMessage(endpoint.isEmpty() ? "نشانی سفارشی پاک شد؛ فقط نامزدهای پیش‌فرض امتحان می‌شوند."
                    : "نشانی سفارشی ذخیره شد و در آزمایش بعدی اول امتحان می‌شود.", false);
        });
        offlineSection.addView(saveEndpointButton, params(-1, dp(42), 0, 0, 0, 6));
        offlineSection.addView(text("حریم خصوصی: در حالت روشن، فقط وقتی دانش آفلاین پاسخ کافی نداشته باشد، عبارت جست‌وجوی عمومی و غیرشخصی به سرور جست‌وجو فرستاده می‌شود؛ گردانندهٔ سرور ممکن است آن را ببیند یا ثبت کند. اطلاعات شخصی، شماره تلفن، متن کامل گفتگو و صدای تو ارسال نمی‌شوند. اگر قبلاً این گزینه را خاموش نکرده باشی، روشن است و هر زمان خواستی می‌توانی خاموشش کنی.", 11, Color.rgb(190, 170, 150), false), params(-1, -2, 0, 0, 0, 8));

        TextView memoryNote = text("حافظهٔ محلی به‌صورت پیش‌فرض روشن است. فقط مواردی که صریحاً با «یادت باشه…» می‌گویی ذخیره می‌شوند؛ داده‌ها رمزنگاری‌شده و فقط روی همین گوشی نگهداری می‌شوند. هر زمان بخواهی می‌توانی حافظه را خاموش کنی.", 12, Color.rgb(190, 205, 224), false);
        memoryNote.setPadding(0, dp(8), 0, dp(6));
        offlineSection.addView(memoryNote);
        Button memoryToggle = actionButton("", Color.rgb(38, 125, 95), Color.WHITE);
        Runnable refreshMemoryLabel = () -> {
            boolean enabled = LocalMemoryStore.isEnabled(this);
            memoryToggle.setText(enabled ? "حافظهٔ محلی: روشن" : "حافظهٔ محلی: خاموش");
            memoryToggle.setBackground(round(enabled ? Color.rgb(38, 125, 95) : Color.rgb(65, 75, 92), 14));
        };
        refreshMemoryLabel.run();
        memoryToggle.setOnClickListener(v -> {
            boolean enabled = !LocalMemoryStore.isEnabled(this);
            LocalMemoryStore.setEnabled(this, enabled);
            refreshMemoryLabel.run();
            addMessage(enabled ? "حافظهٔ محلی روشن شد؛ فقط یادآوری‌های صریح تو ذخیره می‌شوند."
                    : "حافظهٔ محلی خاموش شد؛ اطلاعات ذخیره‌شده پاک نشده‌اند و تا روشن‌کردن دوباره استفاده نمی‌شوند.", false);
        });
        offlineSection.addView(memoryToggle, params(-1, dp(42), 0, 2, 0, 5));
        Button clearMemory = actionButton("پاک‌کردن همهٔ یادآوری‌های محلی", Color.rgb(145, 65, 65), Color.WHITE);
        clearMemory.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("پاک‌کردن حافظهٔ محلی")
                .setMessage("همهٔ یادآوری‌های رمزنگاری‌شدهٔ رانی از همین گوشی حذف شوند؟ این کار برگشت‌پذیر نیست.")
                .setPositiveButton("پاک کن", (dialog, which) -> {
                    addMessage(LocalMemoryStore.clear(this) ? "حافظهٔ شخصی رانی پاک شد." : "پاک‌کردن حافظهٔ شخصی ناموفق بود.", false);
                })
                .setNegativeButton("لغو", null).show());
        offlineSection.addView(clearMemory, params(-1, dp(42), 0, 2, 0, 7));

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
        TextView accessNote = text("هر دسترسی فقط هنگام نیاز و با تأیید تو درخواست می‌شود. برای لغو هر مجوز از تنظیمات برنامه استفاده کن.", 12, Color.rgb(190,205,224), false);
        accessNote.setPadding(0, dp(4), 0, dp(8));
        phoneSection.addView(accessNote);
        Button diagnosticsButton = actionButton("گزارش عیب‌یابی رانی", Color.rgb(38, 125, 95), Color.WHITE);
        diagnosticsButton.setOnClickListener(v -> {
            try { startActivity(new Intent(this, DiagnosticsActivity.class)); }
            catch (Exception e) { addMessage("باز کردن صفحه عیب‌یابی ممکن نشد.", false); }
        });
        phoneSection.addView(diagnosticsButton, params(-1, dp(42), 0, 3, 0, 6));
        Button appSettingsButton = actionButton("مدیریت همه مجوزها و لغو دسترسی‌ها", Color.rgb(145, 65, 65), Color.WHITE);
        appSettingsButton.setOnClickListener(v -> {
            try { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))); }
            catch (Exception e) { addMessage("تنظیمات برنامه باز نشد؛ از تنظیمات گوشی وارد برنامه‌ها و RANI AI شو.", false); }
        });
        phoneSection.addView(appSettingsButton, params(-1, dp(42), 0, 4, 0, 7));
        Button statusNotificationButton = actionButton("فعال‌سازی اعلان وضعیت رانی (اختیاری)", Color.rgb(38, 125, 95), Color.WHITE);
        statusNotificationButton.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
                addMessage("اجازه اعلان وضعیت رانی از قبل فعال است یا به این نسخه اندروید نیاز ندارد.", false);
                return;
            }
            String permission = Manifest.permission.POST_NOTIFICATIONS;
            boolean requested = prefs.getBoolean("requested_permission_" + permission, false);
            if (requested && !shouldShowRequestPermissionRationale(permission)) {
                new AlertDialog.Builder(this).setTitle("اجازه اعلان وضعیت رانی")
                        .setMessage("این مجوز قبلاً رد شده است. برای نمایش اعلان وضعیت، آن را از تنظیمات برنامه فعال کن. این مجوز برای خودِ شنیدن میکروفون لازم نیست.")
                        .setPositiveButton("باز کردن تنظیمات", (dialog, which) ->
                                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.parse("package:" + getPackageName()))))
                        .setNegativeButton("فعلاً نه", null).show();
                return;
            }
            prefs.edit().putBoolean("requested_permission_" + permission, true).apply();
            requestPermissions(new String[]{permission}, REQUEST_PERMISSIONS);
        });
        phoneSection.addView(statusNotificationButton, params(-1, dp(42), 0, 4, 0, 7));
        Button notificationAccessButton = actionButton("دسترسی خواندن اعلان‌ها (اختیاری)", Color.rgb(38, 125, 95), Color.WHITE);
        notificationAccessButton.setOnClickListener(v -> {
            try { startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")); }
            catch (Exception e) { addMessage("تنظیمات دسترسی اعلان‌ها باز نشد.", false); }
        });
        phoneSection.addView(notificationAccessButton, params(-1, dp(42), 0, 4, 0, 7));
        phoneSection.addView(text("با فعال‌کردن این دسترسی، رانی حداکثر ۱۲ اعلان اخیر را فقط روی گوشی نگه می‌دارد؛ متن اعلان‌ها ممکن است خصوصی باشد.", 11, Color.rgb(170, 190, 210), false), params(-1, -2, 0, 0, 0, 6));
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
        TextView ttsProviderNote = text("برای صدای فارسی آفلاین، یک موتور سازگار مثل AvaCore باید در تنظیمات گفتار اندروید انتخاب شده و صدای فارسی آفلاین آن نصب باشد.", 12, Color.rgb(170, 190, 210), false);
        voiceSection.addView(ttsProviderNote, params(-1, -2, 0, 0, 0, 5));
        Button ttsSystemSettingsButton = actionButton("تنظیم موتور گفتار اندروید (AvaCore)", Color.rgb(38, 125, 95), Color.WHITE);
        ttsSystemSettingsButton.setOnClickListener(v -> {
            try {
                Intent ttsSettings = new Intent("com.android.settings.TTS_SETTINGS");
                if (ttsSettings.resolveActivity(getPackageManager()) != null) startActivity(ttsSettings);
                else startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (Exception e) {
                addMessage("تنظیمات موتور گفتار باز نشد؛ از تنظیمات گوشی وارد بخش تبدیل متن به گفتار شو.", false);
            }
        });
        voiceSection.addView(ttsSystemSettingsButton, params(-1, dp(42), 0, 0, 0, 7));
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


        LinearLayout languageSection = new LinearLayout(this);
        languageSection.setOrientation(LinearLayout.VERTICAL);
        languageSection.addView(text("رابط کاربری فارسی و انگلیسی / App language", 14, Color.WHITE, true));
        Button languageToggle = actionButton(isEnglishUi() ? "Switch to فارسی" : "Switch to English", Color.rgb(38, 125, 95), Color.WHITE);
        languageToggle.setOnClickListener(v -> { prefs.edit().putBoolean("ui_english", !isEnglishUi()).apply(); recreate(); });
        languageSection.addView(languageToggle, params(-1, dp(42), 0, 5, 0, 6));
        addSettingsCategory(settings, "🧠  موتور آفلاین", "مدل‌های گفتار و هوش محلی همراه برنامه", offlineSection, false);
        addSettingsCategory(settings, "🌐  زبان برنامه / App language", "انتخاب زبان رابط کاربری", languageSection, false);

        addSettingsCategory(settings, "🔊  صدای پاسخ رانی", "انتخاب صدای فارسی و تنظیم بلندی پاسخ", voiceSection, false);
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
        String typedText = messageInput.getText().toString().trim();
        if (typedText.isEmpty()) return;

        // Sending is not an end-of-turn signal. Keep the draft untouched and
        // do not store/process it until the user explicitly types trailing «اوکی».
        if (!VoiceTurnRules.endsWithOk(typedText)) return;

        String question = VoiceTurnRules.stripTrailingOk(typedText).trim();
        messageInput.setText("");
        if (question.isEmpty()) return;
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
        thinkingParams.gravity = Gravity.LEFT;
        thinkingParams.topMargin = dp(5); thinkingParams.bottomMargin = dp(5);
        messages.addView(thinking, thinkingParams);
        if (keepAtBottom) scrollChatToBottom();
        new Thread(() -> {
            String answer = OfflineBrain.respond(this, question);
            runOnUiThread(() -> {
                if (thinking.getParent() == messages) messages.removeView(thinking);
                if (DeviceActions.isCallAfterSpeechResult(answer)) {
                    String announcement = DeviceActions.callAnnouncement(answer);
                    ChatMessageStore.append(this, "assistant", announcement, false);
                    addMessage(announcement, false);
                    Runnable dispatch = () -> {
                        String error = DeviceActions.dispatchCallAfterSpeech(this);
                        if (error != null) {
                            ChatMessageStore.append(this, "assistant", error, false);
                            addMessage(error, false);
                        }
                    };
                    if (speaker != null) speaker.speak(announcement, dispatch);
                    else dispatch.run();
                    return;
                }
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
        p.gravity = mine ? Gravity.RIGHT : Gravity.LEFT;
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
            p.gravity = Gravity.RIGHT;
            p.topMargin = dp(5); p.bottomMargin = dp(5);
            messages.addView(voiceDraftBubble, p);
        } else {
            voiceDraftBubble.setText(display);
        }
        if (keepAtBottom) scrollChatToBottom();
    }

    private String uiText(String value) {
        if (!isEnglishUi() || value == null) return value;
        switch (value) {
            case "🧠  تنظیمات آفلاین": return "🧠 Offline settings";
            case "🔊  صدای پاسخ رانی": return "🔊 RANI voice replies";
            case "📱  دسترسی‌ها و کنترل گوشی": return "📱 Phone access and controls";
            case "مجوزها و قابلیت‌های اتصال به امکانات اندروید": return "Permissions and Android integrations";
            case "راهنمای قابلیت‌ها": return "Feature guide";
            case "درصد باتری": return "Battery level";
            case "ساعت": return "Clock";
            case "تست محاسبه": return "Calculation test";
            case "بستن": return "Close";
            case "🧠  موتور آفلاین": return "🧠 Offline engine";
            case "مدل‌های گفتار و هوش محلی همراه برنامه": return "Bundled local speech and intelligence models";
            case "تشخیص گفتار فارسی و فرمان‌های پشتیبانی‌شده روی خود گوشی انجام می‌شوند و برای کارکرد اصلی رانی به اتصال اینترنت نیاز نیست.": return "Persian speech recognition and supported RANI commands run on-device without an internet connection.";

            case "انتخاب صدای فارسی و تنظیم بلندی پاسخ": return "Choose Persian voice and adjust reply volume";
            case "موتور آفلاین رانی": return "RANI offline engine";
            case "مدل گفتار فارسی و مغز هوشمند آفلاین همراه برنامه نصب می‌شوند و برای آماده‌سازی اولیه به دانلود جداگانه نیاز ندارند.": return "Persian speech and offline AI models are included in the app; no separate first-run download is needed.";
            case "مدیریت دسترسی‌های گوشی": return "Manage phone permissions";
            case "🌐  زبان برنامه / App language": return "🌐 App language";
            case "فعال‌سازی فعالیت پس‌زمینه": return "Enable background operation";
            case "فعال‌سازی کنترل صفحه و دکمه‌ها": return "Enable screen and button control";
            case "مدیریت همه مجوزها و لغو دسترسی‌ها": return "Manage and revoke permissions";
            case "فعال‌سازی اعلان وضعیت رانی (اختیاری)": return "Enable RANI status notifications (optional)";
            case "تنظیم موتور گفتار اندروید (AvaCore)": return "Android speech engine settings (AvaCore)";
            case "برای صدای فارسی آفلاین، یک موتور سازگار مثل AvaCore باید در تنظیمات گفتار اندروید انتخاب شده و صدای فارسی آفلاین آن نصب باشد.": return "For offline Persian speech, choose a compatible engine such as AvaCore in Android TTS settings and install its offline Persian voice.";
            case "فعال‌سازی دسترسی اعلان‌ها": return "Enable notification access";
            default: return value;
        }
    }

    private boolean isEnglishUi() { return prefs != null && prefs.getBoolean("ui_english", false); }

    private void updateInternetStatus() {
        if (internetStatusText == null || internetStatusDot == null) return;
        boolean available = InternetConnectionStatus.isValidatedInternet(this);
        if (available) {
            internetStatusText.setText(isEnglishUi() ? "Internet access available" : "اینترنت در دسترس است");
            internetStatusDot.setTextColor(Color.rgb(45, 205, 115));
        } else {
            internetStatusText.setText(isEnglishUi() ? "Internet access unavailable" : "اینترنت در دسترس نیست");
            internetStatusDot.setTextColor(Color.rgb(235, 70, 80));
        }
    }

    private void startInternetMonitoring() {
        updateInternetStatus();
        if (internetCallbackRegistered || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return;
        try {
            internetConnectivityManager = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (internetConnectivityManager == null) return;
            internetNetworkCallback = new ConnectivityManager.NetworkCallback() {
                @Override public void onAvailable(android.net.Network network) {
                    runOnUiThread(() -> updateInternetStatus());
                }
                @Override public void onLost(android.net.Network network) {
                    runOnUiThread(() -> updateInternetStatus());
                }
                @Override public void onCapabilitiesChanged(android.net.Network network,
                        android.net.NetworkCapabilities capabilities) {
                    runOnUiThread(() -> updateInternetStatus());
                }
            };
            internetConnectivityManager.registerDefaultNetworkCallback(internetNetworkCallback);
            internetCallbackRegistered = true;
        } catch (RuntimeException ignored) {
            updateInternetStatus();
        }
    }

    private void stopInternetMonitoring() {
        if (!internetCallbackRegistered || internetConnectivityManager == null || internetNetworkCallback == null) return;
        try { internetConnectivityManager.unregisterNetworkCallback(internetNetworkCallback); }
        catch (RuntimeException ignored) { }
        internetCallbackRegistered = false;
        internetNetworkCallback = null;
    }

    private void refreshState() {
        String serviceStatus = prefs.getString("voice_service_status", "off");
        String serviceDetail = prefs.getString("voice_service_detail", "");
        boolean serviceActive = VoiceService.isRunning();
        boolean sleeping = !serviceActive && "sleeping".equals(serviceStatus);
        boolean starting = serviceActive && ("starting".equals(serviceStatus)
                || "loading_asr".equals(serviceStatus) || "starting_mic".equals(serviceStatus));
        boolean speechEngineReady = serviceActive && "ready".equals(serviceStatus)
                && prefs.getBoolean("speech_engine_loaded", false);
        assistantEnabled = serviceActive;
        speechEnabled = prefs.getBoolean("speech_enabled", true);

        if ("error".equals(serviceStatus)) {
            String detail = serviceDetail == null || serviceDetail.trim().isEmpty()
                    ? "خطای نامشخص در راه‌اندازی شنیدن" : serviceDetail;
            statusText.setText(isEnglishUi() ? "Listening failed • " + detail : "شنیدن فعال نشد • " + detail);
        } else if (sleeping) {
            statusText.setText(isEnglishUi() ? "Assistant is asleep • Tap to wake" : "رانی در خواب عمیق است • برای بیدارکردن برنامه را باز کن");
        } else if (speechEngineReady) {
            statusText.setText(isEnglishUi() ? "Assistant is ON • Microphone ready" : "دستیار روشن است • میکروفون آماده شنیدن");
        } else if (starting || serviceActive) {
            statusText.setText(isEnglishUi() ? "Starting assistant • Preparing microphone" : "در حال آماده‌سازی • هنوز آماده شنیدن نیست");
        } else {
            statusText.setText(isEnglishUi() ? "Assistant is OFF • Ready to enable" : "دستیار خاموش است • آماده فعال‌سازی");
        }

        voiceButton.setText(sleeping
                ? (isEnglishUi() ? "🌙 Wake RANI" : "🌙 بیدار کردن رانی")
                : speechEngineReady
                ? (isEnglishUi() ? "● Assistant ON • Turn off" : "● دستیار روشن • خاموش کردن")
                : (starting || serviceActive)
                    ? (isEnglishUi() ? "◌ Starting assistant..." : "◌ در حال روشن شدن...")
                    : (isEnglishUi() ? "● Assistant OFF • Turn on" : "● دستیار خاموش • روشن کردن"));
        voiceButton.setBackground(round(sleeping ? Color.rgb(58, 91, 125)
                : speechEngineReady ? Color.rgb(25, 155, 92)
                : (starting || serviceActive) ? Color.rgb(180, 125, 35) : Color.rgb(190, 45, 55), 14));
        voiceButton.setTextColor(Color.WHITE);
        speechButton.setText(speechEnabled ? (isEnglishUi() ? "🔊 Voice ON • Mute" : "🔊 صدا روشن • قطع") : (isEnglishUi() ? "🔇 Voice OFF • Unmute" : "🔇 صدا خاموش • وصل"));
        speechButton.setBackground(round(speechEnabled ? Color.rgb(25, 155, 92) : Color.rgb(190, 45, 55), 14));
        speechButton.setTextColor(Color.WHITE);
        micState.setText("error".equals(serviceStatus)
                ? "خطای شنیدن: " + serviceDetail
                : sleeping ? "خواب عمیق • میکروفون و پردازش پس‌زمینه متوقف‌اند؛ برای بیداری دکمه را بزن"
                : speechEngineReady ? "میکروفون آماده • بگو «سلام رانی»"
                : (starting || serviceActive) ? "مدل و میکروفون هنوز در حال آماده‌سازی‌اند..."
                : "دستیار غیرفعال • برای شروع دکمه را بزن");
    }

    private void toggleSpeech() {
        speechEnabled = !speechEnabled;
        prefs.edit().putBoolean("speech_enabled", speechEnabled).apply();
        if (!speechEnabled && speaker != null) speaker.stop();
        refreshState();
        addMessage(speechEnabled ? "صدای پاسخ‌های رانی روشن شد." : "صدای پاسخ‌های رانی خاموش شد؛ دستیار همچنان می‌شنود و فرمان‌ها را اجرا می‌کند.", false);
    }

    private void toggleAssistant() {
        if (!assistantEnabled && requestPermissionsIfNeeded()) {
            addMessage("برای روشن شدن دستیار، مجوزهای لازم را در پنجره اندروید تأیید کن؛ سپس دوباره دکمه روشن‌کردن را بزن.", false);
            return;
        }
        Intent intent = new Intent(this, VoiceService.class);
        if (!assistantEnabled) {
            prefs.edit()
                    .putString("voice_service_status", "starting")
                    .putString("voice_service_detail", "درخواست شروع سرویس صوتی ارسال شد")
                    .putBoolean("assistant_enabled", false)
                    .apply();
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent); else startService(intent);
                addMessage("درخواست روشن‌شدن رانی ارسال شد؛ تا آماده‌شدن مدل و میکروفون صبر کن. فقط بعد از آماده‌شدن واقعی می‌توانی «سلام رانی» بگویی.", false);
            } catch (Exception e) {
                String detail = "شروع سرویس ناموفق بود: " + e.getClass().getSimpleName() + ": " + e.getMessage();
                prefs.edit().putString("voice_service_status", "error")
                        .putString("voice_service_detail", detail)
                        .putBoolean("assistant_enabled", false).apply();
                addMessage("شنیدن رانی فعال نشد: " + detail, false);
            }
        } else {
            stopService(intent);
            assistantEnabled = false;
            prefs.edit().putBoolean("assistant_enabled", false)
                    .putString("voice_service_status", "off")
                    .putString("voice_service_detail", "سرویس صوتی خاموش شد").apply();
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
    private void requestPermissionFromVoice(String permission, String reason) {
        if (prefs != null) prefs.edit()
                .remove("pending_voice_permission")
                .remove("pending_voice_permission_reason")
                .apply();
        if (permission == null || permission.trim().isEmpty()) return;
        if (Build.VERSION.SDK_INT < 23 || checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) return;
        String title = Manifest.permission.READ_CONTACTS.equals(permission)
                ? "اجازه دسترسی به مخاطبین"
                : Manifest.permission.CAMERA.equals(permission)
                ? "اجازه دسترسی به دوربین"
                : Manifest.permission.READ_PHONE_STATE.equals(permission)
                ? "اجازه بررسی وضعیت تماس"
                : "اجازه تماس تلفنی";
        boolean previouslyRequested = prefs.getBoolean("requested_permission_" + permission, false);
        if (previouslyRequested && !shouldShowRequestPermissionRationale(permission)) {
            AlertDialog.Builder settingsDialog = new AlertDialog.Builder(this)
                    .setTitle(title)
                    .setMessage("این مجوز قبلاً رد شده است. برای فعال‌کردن آن، تنظیمات مجوزهای برنامه را باز کن.")
                    .setPositiveButton("باز کردن تنظیمات", (dialog, which) -> {
                        Intent settings = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:" + getPackageName()));
                        startActivity(settings);
                    })
                    .setNegativeButton("فعلاً نه", (dialog, which) -> {
                        if (Manifest.permission.CALL_PHONE.equals(permission)) {
                            addMessage(DeviceActions.cancelPendingCall(), false);
                        }
                    });
            if (Manifest.permission.CALL_PHONE.equals(permission)) {
                settingsDialog.setNeutralButton("شماره‌گیر دستی", (dialog, which) ->
                        addMessage(DeviceActions.openPendingCallInDialer(this), false));
            }
            settingsDialog.show();
            return;
        }
        AlertDialog.Builder requestDialog = new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(reason == null ? "برای اجرای فرمان صوتی این دسترسی لازم است." : reason)
                .setPositiveButton("ادامه و درخواست اجازه", (dialog, which) -> {
                    prefs.edit().putBoolean("requested_permission_" + permission, true).apply();
                    requestPermissions(new String[]{permission}, REQUEST_PERMISSIONS);
                })
                .setNegativeButton("فعلاً نه", (dialog, which) -> {
                    if (Manifest.permission.CALL_PHONE.equals(permission)) {
                        addMessage(DeviceActions.cancelPendingCall(), false);
                    } else {
                        addMessage("درخواست این دسترسی لغو شد؛ بدون اجازه، رانی این فرمان را اجرا نمی‌کند.", false);
                    }
                });
        if (Manifest.permission.CALL_PHONE.equals(permission)) {
            requestDialog.setNeutralButton("شماره‌گیر دستی", (dialog, which) ->
                    addMessage(DeviceActions.openPendingCallInDialer(this), false));
        }
        requestDialog.show();
    }

    private boolean requestPermissionsIfNeeded() {
        String permission = Manifest.permission.RECORD_AUDIO;
        if (checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) return false;
        boolean requested = prefs.getBoolean("requested_permission_" + permission, false);
        if (requested && !shouldShowRequestPermissionRationale(permission)) {
            new AlertDialog.Builder(this).setTitle("اجازه دسترسی به میکروفون")
                    .setMessage("برای شنیدن فرمان «سلام رانی»، اجازه میکروفون لازم است. این مجوز قبلاً رد شده؛ از تنظیمات برنامه فعالش کن.")
                    .setPositiveButton("باز کردن تنظیمات", (dialog, which) ->
                            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.parse("package:" + getPackageName()))))
                    .setNegativeButton("فعلاً نه", null).show();
            return true;
        }
        prefs.edit().putBoolean("requested_permission_" + permission, true).apply();
        requestPermissions(new String[]{permission}, REQUEST_PERMISSIONS);
        return true;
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

    @Override protected void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter();
        filter.addAction(VoiceService.ACTION_CHAT_PARTIAL);
        filter.addAction(VoiceService.ACTION_CHAT_HISTORY_UPDATED);
        filter.addAction(VoiceService.ACTION_SERVICE_STATE_CHANGED);
        filter.addAction(VoiceService.ACTION_PERMISSION_NEEDED);
        ContextCompat.registerReceiver(this, chatReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED);
        chatReceiverRegistered = true;
        renderConversationHistory(false);
        showVoiceDraft(ChatMessageStore.getDraft(this));
        if (statusText != null) refreshState();
        startInternetMonitoring();
        String pendingPermission = prefs.getString("pending_voice_permission", null);
        if (pendingPermission != null && !pendingPermission.trim().isEmpty()) {
            requestPermissionFromVoice(pendingPermission,
                    prefs.getString("pending_voice_permission_reason", "برای اجرای فرمان صوتی این دسترسی لازم است."));
        }
    }
    @Override protected void onPause() {
        stopInternetMonitoring();
        if (chatReceiverRegistered) {
            try { unregisterReceiver(chatReceiver); } catch (Exception ignored) { }
            chatReceiverRegistered = false;
        }
        super.onPause();
    }
    @android.annotation.SuppressLint("WrongConstant")
    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_KNOWLEDGE_FOLDER && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri treeUri = data.getData();
            int flags = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            try {
                getContentResolver().takePersistableUriPermission(treeUri, flags);
                OfflineSourceManager.setPackageDirectoryUri(this, treeUri);
                addMessage("پوشهٔ مستقل فایل‌های بانک دانش انتخاب شد. بسته‌های بعدی در این پوشه نیز نگهداری می‌شوند و رانی از طریق مجوز پایدار به آن‌ها دسترسی دارد.", false);
            } catch (Exception error) {
                addMessage("ذخیرهٔ دسترسی پوشه ناموفق بود: " + error.getMessage(), false);
            }
        }
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQUEST_PERMISSIONS) {
            if (permissions != null && results != null) {
                for (int i = 0; i < Math.min(permissions.length, results.length); i++) {
                    if (Manifest.permission.RECORD_AUDIO.equals(permissions[i])
                            && results[i] != PackageManager.PERMISSION_GRANTED) {
                        addMessage("بدون اجازه میکروفون، رانی نمی‌تواند فرمان صوتی را بشنود. می‌توانی بعداً از تنظیمات برنامه اجازه بدهی.", false);
                    }
                }
            }
            if (statusText != null) refreshState();
        }
    }
    @Override protected void onDestroy() {
        stopInternetMonitoring();
        if (speaker != null) { speaker.shutdown(); speaker = null; }
        super.onDestroy();
    }
}