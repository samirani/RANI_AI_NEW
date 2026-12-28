package com.rani.ai;

import android.annotation.SuppressLint;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Dedicated three-phrase speaker enrollment screen.
 * Only speaker embeddings are stored; raw enrollment audio is not saved.
 */
public class VoiceEnrollmentActivity extends Activity {
    private static final int REQUEST_MIC = 712;
    private static final int BG = Color.rgb(10, 16, 31);
    private static final int PANEL = Color.rgb(23, 33, 55);
    private static final int TEAL = Color.rgb(31, 205, 190);
    private static final String[] SENTENCES = {
            "سلام رانی، امروز می‌خوام صدای خودم رو برای شناسایی ثبت کنم.",
            "وقتی هوا آرامه، صدای من رو واضح و طبیعی می‌شنوی.",
            "من صاحب این گوشی هستم و اجازه می‌دم رانی صدای من رو تشخیص بده."
    };

    private TextView status, savedState;
    private TextView[] stepViews = new TextView[3];
    private Button startButton, cancelButton, downloadButton;
    private CheckBox consentCheck, speakerToggle;
    private boolean receiverRegistered = false;

    private final BroadcastReceiver enrollmentReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (!VoiceService.ACTION_ENROLLMENT_UPDATE.equals(intent.getAction())) return;
            int count = intent.getIntExtra(VoiceService.EXTRA_ENROLLMENT_COUNT, 0);
            String message = intent.getStringExtra(VoiceService.EXTRA_ENROLLMENT_STATUS);
            boolean done = intent.getBooleanExtra(VoiceService.EXTRA_ENROLLMENT_DONE, false);
            if (status != null && message != null) status.setText(message);
            updateSteps(count);
            updateSavedState();
            if (done) {
                startButton.setEnabled(true);
                startButton.setText(SpeakerVerifier.isEnrolled(VoiceEnrollmentActivity.this)
                        ? "ثبت مجدد امضای صوتی" : "شروع دوباره ثبت");
                cancelButton.setEnabled(false);
            } else {
                startButton.setEnabled(false);
                cancelButton.setEnabled(true);
            }
        }
    };

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        buildScreen();
        updateSteps(SpeakerVerifier.enrollmentCount(this));
        updateSavedState();
        IntentFilter filter = new IntentFilter(VoiceService.ACTION_ENROLLMENT_UPDATE);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(enrollmentReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(enrollmentReceiver, filter);
        }
        receiverRegistered = true;
    }

    private void buildScreen() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(20), dp(20), dp(24));
        scroll.addView(root);

        TextView title = text("امضای صوتی من", 24, Color.WHITE, true);
        root.addView(title);
        TextView intro = text("برای اینکه رانی صدای تو را از صدای دیگران تشخیص بدهد، سه جمله را به ترتیب و با صدای معمولی بخوان. در محیط آرام و بدون عجله صحبت کن.", 14, Color.rgb(190, 205, 224), false);
        intro.setPadding(0, dp(10), 0, dp(16));
        root.addView(intro);

        LinearLayout info = panel();
        info.setOrientation(LinearLayout.VERTICAL);
        info.addView(text("حریم خصوصی", 16, TEAL, true));
        info.addView(text("صدای خام ذخیره یا ارسال نمی‌شود. فقط بردار ویژگی صوتی برای تشخیص گوینده در حافظه خصوصی همین گوشی نگهداری می‌شود. این قابلیت تشخیص زنده‌بودن صدا نیست و به‌تنهایی قفل امنیتی محسوب نمی‌شود.", 13, Color.rgb(190, 205, 224), false));
        root.addView(info, margin(-1, -2, 0, 0, 0, 14));

        consentCheck = new CheckBox(this);
        consentCheck.setText("با ضبط سه نمونه موافقم. صدای خام ذخیره نمی‌شود؛ بردار ویژگی صوتی با Android Keystore رمزگذاری و فقط روی همین گوشی نگهداری می‌شود و نمونه‌های ناقص فقط موقتاً در حافظه موقت هستند.");
        consentCheck.setTextColor(Color.WHITE);
        consentCheck.setTextSize(13);
        root.addView(consentCheck, margin(-1, -2, 0, 0, 0, 8));

        speakerToggle = new CheckBox(this);
        speakerToggle.setText("فعال‌سازی مستقل شناسایی گوینده (اختیاری)");
        speakerToggle.setTextColor(Color.WHITE);
        speakerToggle.setTextSize(13);
        boolean savedSpeakerToggle = getSharedPreferences("rani_settings", MODE_PRIVATE)
                .getBoolean("speaker_recognition_enabled", false);
        speakerToggle.setChecked(savedSpeakerToggle);
        speakerToggle.setOnCheckedChangeListener((button, checked) -> {
            if (checked && !SpeakerVerifier.isEnrolled(this)) {
                button.setChecked(false);
                status.setText("برای روشن‌کردن شناسایی گوینده، ابتدا امضای صوتی را ثبت کن.");
                return;
            }
            if (checked && !HybridSpeechManager.isSpeakerModelDownloaded(this)) {
                button.setChecked(false);
                status.setText("مدل تشخیص گوینده هنوز دانلود نشده است.");
                return;
            }
            getSharedPreferences("rani_settings", MODE_PRIVATE).edit()
                    .putBoolean("speaker_recognition_enabled", checked).apply();
            status.setText(checked
                    ? "شناسایی گوینده روشن شد؛ ASR مستقل باقی می‌ماند."
                    : "شناسایی گوینده خاموش شد؛ تشخیص گفتار عادی ادامه دارد.");
        });
        root.addView(speakerToggle, margin(-1, -2, 0, 0, 0, 8));

        downloadButton = button(HybridSpeechManager.isSpeakerModelDownloaded(this)
                ? "مدل تشخیص گوینده آماده است • بارگذاری دوباره"
                : "دانلود مدل اختیاری تشخیص گوینده • حدود ۲۸ مگابایت", Color.rgb(38, 125, 95), Color.WHITE);
        downloadButton.setOnClickListener(v -> downloadSpeakerModel());
        root.addView(downloadButton, margin(-1, dp(46), 0, 0, 0, 10));

        LinearLayout sentences = panel();
        sentences.setOrientation(LinearLayout.VERTICAL);
        sentences.addView(text("سه جمله ثبت صدا", 17, Color.WHITE, true));
        for (int i = 0; i < SENTENCES.length; i++) {
            TextView step = text((i + 1) + ". " + SENTENCES[i], 15, Color.WHITE, false);
            step.setPadding(dp(12), dp(12), dp(12), dp(12));
            step.setBackground(round(Color.rgb(37, 49, 72), 12));
            LinearLayout.LayoutParams lp = margin(-1, -2, 0, 8, 0, 0);
            sentences.addView(step, lp);
            stepViews[i] = step;
        }
        root.addView(sentences, margin(-1, -2, 0, 0, 0, 14));

        LinearLayout statusPanel = panel();
        statusPanel.setOrientation(LinearLayout.VERTICAL);
        statusPanel.addView(text("وضعیت ثبت", 16, TEAL, true));
        status = text("برای شروع دکمه زیر را بزن؛ رانی جمله‌ها را یکی‌یکی اعلام می‌کند.", 14, Color.WHITE, false);
        status.setPadding(0, dp(8), 0, dp(8));
        statusPanel.addView(status);
        savedState = text("", 12, Color.rgb(155, 190, 180), false);
        statusPanel.addView(savedState);
        root.addView(statusPanel, margin(-1, -2, 0, 0, 0, 14));

        startButton = button(SpeakerVerifier.isEnrolled(this) ? "ثبت مجدد امضای صوتی" : "شروع ثبت سه جمله", TEAL, BG);
        startButton.setOnClickListener(v -> beginEnrollment());
        root.addView(startButton, margin(-1, dp(50), 0, 0, 0, 8));

        cancelButton = button("لغو ثبت", Color.rgb(145, 65, 65), Color.WHITE);
        cancelButton.setEnabled(false);
        cancelButton.setOnClickListener(v -> cancelEnrollment());
        root.addView(cancelButton, margin(-1, dp(46), 0, 0, 0, 8));

        Button clearButton = button("پاک کردن امضای صوتی ذخیره‌شده", Color.rgb(80, 90, 110), Color.WHITE);
        clearButton.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("پاک‌کردن امضای صوتی")
                .setMessage("پروفایل صوتی ذخیره‌شده و نمونه‌های نیمه‌تمام از این گوشی پاک می‌شوند. ادامه می‌دهی؟")
                .setNegativeButton("انصراف", null)
                .setPositiveButton("پاک کن", (dialog, which) -> {
                    SpeakerVerifier.clear(this);
                    getSharedPreferences("rani_settings", MODE_PRIVATE).edit()
                            .putBoolean("speaker_recognition_enabled", false).apply();
                    if (speakerToggle != null) speakerToggle.setChecked(false);
                    updateSteps(0);
                    updateSavedState();
                    status.setText("امضای صوتی و نمونه‌های نیمه‌تمام از حافظه این گوشی پاک شدند.");
                    startButton.setEnabled(true);
                    cancelButton.setEnabled(false);
                }).show());
        root.addView(clearButton, margin(-1, dp(46), 0, 0, 0, 8));

        Button back = button("بازگشت", Color.rgb(37, 49, 72), Color.WHITE);
        back.setOnClickListener(v -> finish());
        root.addView(back, margin(-1, dp(46), 0, 0, 0, 0));
        if (savedSpeakerToggle && !SpeakerVerifier.isEnrolled(this)) {
            status.setText("شناسایی گوینده روشن است اما امضای صوتی در دسترس نیست؛ فرمان‌ها تا ثبت دوباره امضا اجرا نمی‌شوند. می‌توانی این گزینه را خاموش کنی.");
        } else if (savedSpeakerToggle && !HybridSpeechManager.isSpeakerModelDownloaded(this)) {
            status.setText("شناسایی گوینده روشن است اما مدل CAM++ دانلود نشده؛ فرمان‌ها تا دانلود مدل اجرا نمی‌شوند.");
        }
        setContentView(scroll);
    }

    private void beginEnrollment() {
        if (consentCheck == null || !consentCheck.isChecked()) {
            status.setText("برای شروع، رضایت آگاهانه درباره ضبط سه نمونه و ذخیره بردار صوتی را تأیید کن.");
            return;
        }
        if (!HybridSpeechManager.isSpeakerModelDownloaded(this)) {
            status.setText("ابتدا مدل اختیاری تشخیص گوینده را با دکمه دانلود آماده کن.");
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQUEST_MIC);
            status.setText("برای ثبت امضای صوتی باید اجازه میکروفون را تأیید کنی.");
            return;
        }
        try {
            Intent service = new Intent(this, VoiceService.class);
            service.setAction(VoiceService.ACTION_START_SPEAKER_ENROLLMENT);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(service);
            else startService(service);
            startButton.setEnabled(false);
            cancelButton.setEnabled(true);
            status.setText("در حال آماده‌سازی موتور تشخیص گوینده...");
        } catch (Exception e) {
            startButton.setEnabled(true);
            cancelButton.setEnabled(false);
            status.setText("شروع ثبت ممکن نشد. اجازه میکروفون و اعلان‌های برنامه را بررسی کن.");
        }
    }

    private void downloadSpeakerModel() {
        downloadButton.setEnabled(false);
        downloadButton.setText("در حال آماده‌سازی مدل تشخیص گوینده...");
        HybridSpeechManager.downloadSpeakerModel(this, new HybridSpeechManager.DownloadListener() {
            @Override public void onProgress(int percent) {
                runOnUiThread(() -> downloadButton.setText("دانلود مدل تشخیص گوینده: " + percent + "%"));
            }
            @Override public void onComplete(boolean success, String message) {
                runOnUiThread(() -> {
                    downloadButton.setEnabled(true);
                    downloadButton.setText(success
                            ? "مدل تشخیص گوینده آماده است • بارگذاری دوباره"
                            : "تلاش دوباره برای دانلود مدل تشخیص گوینده");
                    status.setText(message);
                    if (success && getSharedPreferences("rani_settings", MODE_PRIVATE)
                            .getBoolean("assistant_enabled", false)) {
                        Intent reload = new Intent(VoiceEnrollmentActivity.this, VoiceService.class);
                        reload.setAction(VoiceService.ACTION_RELOAD_SPEAKER_MODEL);
                        startService(reload);
                    }
                });
            }
        });
    }

    private void cancelEnrollment() {
        try {
            Intent service = new Intent(this, VoiceService.class);
            service.setAction(VoiceService.ACTION_CANCEL_SPEAKER_ENROLLMENT);
            startService(service);
        } catch (Exception ignored) {
            SpeakerVerifier.cancelEnrollment(this);
        }
        startButton.setEnabled(true);
        cancelButton.setEnabled(false);
        status.setText("درخواست لغو ثبت ارسال شد. امضای قبلی، در صورت وجود، حفظ می‌شود.");
    }

    private void updateSteps(int count) {
        for (int i = 0; i < stepViews.length; i++) {
            boolean complete = i < count || SpeakerVerifier.isEnrolled(this);
            stepViews[i].setBackground(round(complete ? Color.rgb(24, 95, 78) : Color.rgb(37, 49, 72), 12));
            stepViews[i].setTypeface(complete ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        }
    }

    private void updateSavedState() {
        if (savedState == null) return;
        boolean enrolled = SpeakerVerifier.isEnrolled(this);
        savedState.setText(enrolled
                ? "امضای صوتی ذخیره شده است ✓"
                : "هنوز امضای صوتی کاملی ذخیره نشده است.");
        if (startButton != null && startButton.isEnabled()) {
            startButton.setText(enrolled ? "ثبت مجدد امضای صوتی" : "شروع ثبت سه جمله");
        }
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQUEST_MIC && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            beginEnrollment();
        } else if (requestCode == REQUEST_MIC) {
            status.setText("بدون اجازه میکروفون امکان ثبت صدای تو وجود ندارد.");
        }
    }

    @Override protected void onResume() {
        super.onResume();
        updateSavedState();
        updateSteps(SpeakerVerifier.enrollmentCount(this));
    }

    @Override protected void onDestroy() {
        if (receiverRegistered) {
            try { unregisterReceiver(enrollmentReceiver); } catch (Exception ignored) { }
        }
        super.onDestroy();
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private LinearLayout panel() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(14), dp(14), dp(14));
        box.setBackground(round(PANEL, 16));
        return box;
    }

    private Button button(String label, int background, int foreground) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextColor(foreground);
        b.setAllCaps(false);
        b.setBackground(round(background, 14));
        return b;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private LinearLayout.LayoutParams margin(int width, int height, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(width, height);
        p.setMargins(l == 0 ? 0 : dp(l), dp(t), r == 0 ? 0 : dp(r), dp(b));
        return p;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
