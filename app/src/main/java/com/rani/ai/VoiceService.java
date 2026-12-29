package com.rani.ai;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class VoiceService extends Service {
    private static final String TAG = "RANI_AI";
    public static final String ACTION_CHAT_PARTIAL = "com.rani.ai.action.CHAT_PARTIAL";
    public static final String ACTION_PERMISSION_NEEDED = "com.rani.ai.action.PERMISSION_NEEDED";
    public static final String EXTRA_PERMISSION_NAME = "permission_name";
    public static final String EXTRA_PERMISSION_REASON = "permission_reason";
    public static final String ACTION_CHAT_HISTORY_UPDATED = "com.rani.ai.action.CHAT_HISTORY_UPDATED";
    public static final String ACTION_RELOAD_TTS_SETTINGS = "com.rani.ai.action.RELOAD_TTS_SETTINGS";
    public static final String ACTION_ENROLL_OWNER_VOICE = "com.rani.ai.action.ENROLL_OWNER_VOICE";
    public static final String ACTION_OWNER_PROFILE_CHANGED = "com.rani.ai.action.OWNER_PROFILE_CHANGED";
    public static final String ACTION_SERVICE_STATE_CHANGED = "com.rani.ai.action.SERVICE_STATE_CHANGED";
    public static final String EXTRA_SERVICE_STATUS = "service_status";
    public static final String EXTRA_SERVICE_DETAIL = "service_detail";
    public static final String EXTRA_CHAT_TEXT = "chat_text";
    public static final String EXTRA_CHAT_MESSAGE_ID = "chat_message_id";
    private static final String CHANNEL_ID = "rani_voice_channel";
    private static final int NOTIFICATION_ID = 101;
    private static final int MAX_RECENT_AUDIO_BYTES = 16000 * 2 * 3;
    private static final int MAX_COMMAND_AUDIO_BYTES = 16000 * 2 * 12;
    private static final int MAX_ENROLLMENT_AUDIO_BYTES = 16000 * 2 * 10;
    private static final String[] OWNER_ENROLLMENT_SENTENCES = {
            "من صاحب رانی هستم و می‌خواهم صدایم ثبت شود.",
            "رانی دستیار شخصی من است و فقط باید صدای من را بشناسد.",
            "این نمونه برای ثبت صدای من و فعال‌سازی رانی است."
    };

    private HybridSpeechManager speechManager;
    private SpeakerEmbeddingEngine speakerEmbeddingEngine;
    private AudioRecorder audioRecorder;
    private WakeWordManager wakeWordManager;
    private NotificationManager notificationManager;
    private PowerManager.WakeLock wakeLock;
    private RaniTTS raniTTS;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static volatile boolean serviceRunning = false;
    public static boolean isRunning() { return serviceRunning; }
    private volatile boolean wakeWordDetected = false;
    private volatile boolean listeningForCommand = false;
    private volatile boolean commandHandled = false;
    private volatile boolean speechDetectedDuringCommand = false;
    private volatile boolean startupFailed = false;
    private volatile CountDownLatch firstAudioFrameLatch;
    private volatile boolean enrollmentRequested = false;
    private volatile boolean enrollmentMode = false;
    private volatile boolean enrollmentProcessing = false;
    private volatile boolean enrollmentSpeechDetected = false;
    private volatile boolean speakerCheckPending = false;
    private int enrollmentSampleIndex = 0;
    private int enrollmentRetryCount = 0;
    private final ByteArrayOutputStream enrollmentPcm = new ByteArrayOutputStream();
    private final ByteArrayOutputStream commandPcm = new ByteArrayOutputStream();
    private boolean commandAudioOverflow = false;
    private final ArrayDeque<byte[]> recentPcmChunks = new ArrayDeque<>();
    private int recentPcmBytes = 0;
    private final Runnable enrollmentSilenceTimeout = () -> finishOwnerEnrollmentSample();
    private final Runnable enrollmentNoSpeechTimeout = () -> {
        if (enrollmentMode && !enrollmentSpeechDetected && !enrollmentProcessing) retryOwnerEnrollmentSample();
    };

    private final StringBuilder pendingTurn = new StringBuilder();
    private volatile String pendingTurnSnapshot = "";
    private volatile String currentPartialText = "";
    private final Runnable unrecognizedSpeechTimeout = () -> {
        if (serviceRunning && wakeWordDetected && listeningForCommand && !commandHandled && speechDetectedDuringCommand) {
            String finalResult = speechManager == null ? "" : speechManager.finishAudio();
            String finalText = extractFinalText(finalResult);
            commandHandled = true;
            speechDetectedDuringCommand = false;
            if (!finalText.isEmpty()) acceptSpeechSegment(finalText, finalResult);
            else if (!currentPartialText.isEmpty()) acceptSpeechSegment(currentPartialText, finalResult);
            else handleUnrecognizedSpeech();
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        notificationManager = getSystemService(NotificationManager.class);
        createNotificationChannel();
        wakeWordManager = new WakeWordManager();
        raniTTS = new RaniTTS(this);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_ENROLL_OWNER_VOICE.equals(intent.getAction())) {
            if (serviceRunning) {
                mainHandler.post(this::beginOwnerEnrollment);
                return START_STICKY;
            }
            enrollmentRequested = true;
        }
        if (intent != null && ACTION_RELOAD_TTS_SETTINGS.equals(intent.getAction())) {
            if (serviceRunning && raniTTS != null) {
                raniTTS.reloadVoiceSettings();
                updateNotification("تنظیمات صدای پاسخ به‌روز شد");
            } else {
                stopSelf();
            }
            return START_NOT_STICKY;
        }
        if (serviceRunning) return START_STICKY;
        startupFailed = false;
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            startupFailed = true;
            getSharedPreferences("rani_settings", MODE_PRIVATE).edit()
                    .putBoolean("assistant_enabled", false)
                    .putBoolean("speech_engine_loaded", false).apply();
            setServiceStatus("error", "مجوز میکروفون فعال نیست؛ برای شروع شنیدن، اجازه میکروفون را در برنامه تأیید کن.");
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        try {
            startForeground(NOTIFICATION_ID, createNotification("در حال آماده‌سازی رانی آفلاین..."));
        } catch (RuntimeException e) {
            startupFailed = true;
            String detail = "اندروید اجازه شروع سرویس میکروفون را نداد: "
                    + e.getClass().getSimpleName() + ": "
                    + (e.getMessage() == null ? "بدون جزئیات" : e.getMessage());
            getSharedPreferences("rani_settings", MODE_PRIVATE).edit()
                    .putBoolean("assistant_enabled", false)
                    .putBoolean("speech_engine_loaded", false).apply();
            setServiceStatus("error", detail);
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        acquireWakeLock();
        serviceRunning = true;
        getSharedPreferences("rani_settings", MODE_PRIVATE).edit()
                .putBoolean("assistant_enabled", true)
                .putBoolean("speech_engine_loaded", false)
                .apply();
        setServiceStatus("starting", "سرویس صوتی در حال شروع است");
        new Thread(() -> {
                HybridSpeechManager manager = null;
                try {
                    if (!serviceRunning) return;
                    manager = new HybridSpeechManager();
                    speechManager = manager;
                    if (!serviceRunning) {
                        manager.close();
                        if (speechManager == manager) speechManager = null;
                        return;
                    }
                    setServiceStatus("loading_asr", "در حال بارگذاری مدل گفتار فارسی");
                    updateNotification("در حال بارگذاری مدل گفتار بسته‌بندی‌شده...");
                    boolean loaded = manager.loadModel(getApplicationContext());
                    if (!serviceRunning) {
                        manager.close();
                        if (speechManager == manager) speechManager = null;
                        return;
                    }
                    if (!loaded) {
                        String modelError = manager.getLastError();
                        String installError = BundledModelInstaller.getLastErrorMessage();
                        String detail = modelError == null || modelError.trim().isEmpty()
                                ? installError : modelError;
                        if (detail == null || detail.trim().isEmpty()) detail = "مدل گفتار بارگذاری نشد؛ فایل‌های مدل یا سازگاری موتور را بررسی کن";
                        failVoiceService("asr_initialization", detail, null);
                        return;
                    }
                    speakerEmbeddingEngine = new SpeakerEmbeddingEngine();
                    if (!speakerEmbeddingEngine.load(getApplicationContext())) {
                        String detail = speakerEmbeddingEngine.getLastError();
                        if (detail == null || detail.trim().isEmpty()) detail = BundledModelInstaller.getLastErrorMessage();
                        failVoiceService("speaker_model_initialization",
                                detail == null ? "مدل تشخیص صدای صاحب بارگذاری نشد" : detail, null);
                        return;
                    }
                    getSharedPreferences("rani_settings", MODE_PRIVATE).edit()
                            .putBoolean("speech_engine_loaded", true)
                            .apply();
                    setServiceStatus("starting_mic", "مدل آماده شد؛ در حال شروع ضبط میکروفون");
                    if (!serviceRunning) return;
                    speakerCheckPending = enrollmentRequested;
                    audioRecorder = new AudioRecorder(this);
                    if (!startRecorder()) {
                        String detail = audioRecorder == null ? "" : audioRecorder.getLastError();
                        if (detail == null || detail.trim().isEmpty()) detail = "AudioRecord نتوانست ضبط را آغاز کند";
                        failVoiceService("microphone_start", detail, null);
                        return;
                    }
                    setServiceStatus("starting_mic", "ضبط شروع شد؛ در انتظار اولین دادهٔ واقعی میکروفون");
                    if (!awaitFirstAudioFrame(5000L)) {
                        if (serviceRunning) failVoiceService("microphone_no_audio",
                                "AudioRecord شروع شد اما طی ۵ ثانیه هیچ قطعهٔ صوتی به برنامه نرسید", null);
                        return;
                    }
                    if (!serviceRunning) {
                        stopRecorder();
                        manager.close();
                        if (speechManager == manager) speechManager = null;
                        return;
                    }
                    if (enrollmentRequested) {
                        setServiceStatus("ready", "موتور گفتار آماده است؛ ثبت صدای صاحب در حال شروع است");
                        enrollmentRequested = false;
                        mainHandler.post(this::beginOwnerEnrollment);
                    } else if (SpeakerVerifier.isEnrolled(VoiceService.this)) {
                        setServiceStatus("ready", "مدل گفتار و الگوی صدای صاحب آماده‌اند؛ در انتظار «سلام رانی»");
                        updateNotification("رانی آماده است؛ منتظر صدای صاحب هستم");
                    } else {
                        setServiceStatus("ready", "مدل گفتار آماده است؛ برای فعال‌سازی باید صدای صاحب ثبت شود");
                        updateNotification("برای فعال‌شدن رانی، از تنظیمات «ثبت صدای صاحب» را اجرا کن");
                    }
                } catch (Throwable e) {
                    failVoiceService("startup_exception",
                            e.getClass().getSimpleName() + ": " + (e.getMessage() == null ? "بدون جزئیات" : e.getMessage()), e);
                }
            }, "RaniOfflineStartup").start();
        return START_STICKY;
    }

    private void acquireWakeLock() {
        try {
            PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
            if (power != null && (wakeLock == null || !wakeLock.isHeld())) {
                wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "RANI_AI:VoiceService");
                wakeLock.setReferenceCounted(false);
                wakeLock.acquire();
            }
        } catch (Exception e) { Log.w(TAG, "Could not acquire wake lock", e); }
    }

    private void releaseWakeLock() {
        try { if (wakeLock != null && wakeLock.isHeld()) wakeLock.release(); } catch (Exception ignored) { }
        wakeLock = null;
    }
    private boolean startRecorder() {
        if (!serviceRunning || speechManager == null) return false;
        if (audioRecorder == null) audioRecorder = new AudioRecorder(this);
        CountDownLatch firstFrame = new CountDownLatch(1);
        firstAudioFrameLatch = firstFrame;
        boolean started = audioRecorder.start((data, length) -> {
            firstFrame.countDown();
            if (!serviceRunning || speechManager == null) return;
            if (enrollmentMode) {
                handleOwnerEnrollmentAudio(data, length);
                return;
            }
            if (speakerCheckPending) return;
            appendRecentAudio(data, length);
            if (wakeWordDetected && listeningForCommand && !commandHandled) {
                appendCommandAudio(data, length);
                if (hasSpeechEnergy(data, length)) {
                    speechDetectedDuringCommand = true;
                    mainHandler.removeCallbacks(unrecognizedSpeechTimeout);
                } else if (speechDetectedDuringCommand) {
                    mainHandler.removeCallbacks(unrecognizedSpeechTimeout);
                    mainHandler.postDelayed(unrecognizedSpeechTimeout, 1100);
                }
            }
            String result = speechManager.processAudio(data, length);
            String asrError = speechManager.getLastError();
            if (asrError != null && !asrError.trim().isEmpty()) {
                failVoiceService("asr_decode", asrError, null);
                return;
            }
            if (result == null || result.isEmpty()) return;

            if (!wakeWordDetected) {
                if (wakeWordManager.processResult(result)) {
                    String wakeRemainder = extractAfterWakeWord(result);
                    speakerCheckPending = true;
                    byte[] wakeAudio = snapshotRecentAudio();
                    mainHandler.post(() -> verifyWakeOwner(wakeAudio, wakeRemainder));
                    return;
                }
            } else if (listeningForCommand && !commandHandled) {
                String partialText = extractPartialText(result);
                if (!partialText.isEmpty()) {
                    currentPartialText = partialText;
                    broadcastChatPartial(combineTurnText(partialText));
                }
                String finalText = extractFinalText(result);
                if (!finalText.isEmpty()) {
                    commandHandled = true;
                    speechDetectedDuringCommand = false;
                    mainHandler.removeCallbacks(unrecognizedSpeechTimeout);
                    mainHandler.post(() -> acceptSpeechSegment(finalText, result));
                }
            }
        }, (stage, code, error) -> {
            String detail = "AudioRecord/" + stage + " (code=" + code + ")" +
                    (error == null ? "" : ": " + error.getClass().getSimpleName() + ": " + error.getMessage());
            mainHandler.post(() -> failVoiceService("microphone_" + stage, detail, error));
        });
        if (!started) {
            String detail = audioRecorder == null ? "" : audioRecorder.getLastError();
            if (detail == null || detail.trim().isEmpty()) detail = "AudioRecord.start returned false";
            failVoiceService("microphone_start", detail, null);
        }
        return started;
    }

    private void verifyWakeOwner(byte[] audio, String wakeRemainder) {
        if (!serviceRunning) return;
        stopRecorder();
        if (speechManager != null) speechManager.resetRecognizer();
        if (!SpeakerVerifier.isEnrolled(this) || speakerEmbeddingEngine == null) {
            speakerCheckPending = false;
            wakeWordManager.reset();
            updateNotification("ابتدا باید صدای صاحب از تنظیمات ثبت شود");
            if (!startRecorder()) updateNotification("میکروفون برای شنیدن دوباره فعال نشد");
            return;
        }
        SpeakerEmbeddingEngine engine = speakerEmbeddingEngine;
        if (engine == null) {
            speakerCheckPending = false;
            wakeWordManager.reset();
            if (!startRecorder()) updateNotification("میکروفون برای شنیدن دوباره فعال نشد");
            return;
        }
        updateNotification("در حال بررسی صدای بیدارباش...");
        new Thread(() -> {
            float[] embedding = engine.computeEmbedding(audio);
            boolean owner = SpeakerVerifier.verify(VoiceService.this, embedding);
            mainHandler.post(() -> {
                if (!serviceRunning || enrollmentMode) {
                    speakerCheckPending = false;
                    return;
                }
                speakerCheckPending = false;
                clearRecentAudio();
                if (owner) {
                    resetCommandAudio();
                    appendCommandAudio(audio, audio.length);
                    wakeWordDetected = true;
                    listeningForCommand = false;
                    commandHandled = false;
                    ChatMessageStore.append(this, "user", "سلام رانی");
                    beginCommandListening(wakeRemainder);
                } else {
                    wakeWordManager.reset();
                    updateNotification("بیدارباش از صدای صاحب نبود و نادیده گرفته شد");
                    if (!startRecorder()) updateNotification("میکروفون برای ادامه شنیدن فعال نشد");
                }
            });
        }, "RaniVerifyWakeSpeaker").start();
    }

    private void beginOwnerEnrollment() {
        if (!serviceRunning || speakerEmbeddingEngine == null) {
            updateNotification("برای ثبت صدا ابتدا سرویس شنیداری رانی را روشن کن");
            return;
        }
        if (!SpeakerVerifier.beginEnrollment(this)) {
            updateNotification("شروع ثبت صدای صاحب ناموفق بود");
            return;
        }
        enrollmentMode = true;
        wakeWordDetected = false;
        listeningForCommand = false;
        commandHandled = false;
        speakerCheckPending = false;
        enrollmentProcessing = false;
        enrollmentSpeechDetected = false;
        enrollmentSampleIndex = 0;
        enrollmentRetryCount = 0;
        pendingTurn.setLength(0);
        pendingTurnSnapshot = "";
        resetCommandAudio();
        clearRecentAudio();
        clearChatDraft();
        startOwnerEnrollmentPrompt();
    }

    private void startOwnerEnrollmentPrompt() {
        if (!serviceRunning || !enrollmentMode) return;
        stopRecorder();
        if (speechManager != null) speechManager.resetRecognizer();
        enrollmentPcm.reset();
        enrollmentSpeechDetected = false;
        enrollmentProcessing = false;
        mainHandler.removeCallbacks(enrollmentSilenceTimeout);
        mainHandler.removeCallbacks(enrollmentNoSpeechTimeout);
        String sentence = OWNER_ENROLLMENT_SENTENCES[Math.min(enrollmentSampleIndex, OWNER_ENROLLMENT_SENTENCES.length - 1)];
        updateNotification("ثبت صدای صاحب: جمله " + (enrollmentSampleIndex + 1) + " از ۳");
        raniTTS.speak("لطفاً جمله " + (enrollmentSampleIndex + 1) + " را با صدای طبیعی بخوان: " + sentence,
                () -> mainHandler.post(() -> {
                    if (!serviceRunning || !enrollmentMode) return;
                    if (!startRecorder()) {
                        cancelOwnerEnrollment("میکروفون برای ثبت صدا فعال نشد");
                        return;
                    }
                    mainHandler.postDelayed(enrollmentNoSpeechTimeout, 15000);
                }));
    }

    private void handleOwnerEnrollmentAudio(byte[] data, int length) {
        if (!enrollmentMode || enrollmentProcessing || data == null || length <= 0) return;
        if (hasSpeechEnergy(data, length)) {
            enrollmentSpeechDetected = true;
            enrollmentPcm.write(data, 0, length);
            mainHandler.removeCallbacks(enrollmentNoSpeechTimeout);
            mainHandler.removeCallbacks(enrollmentSilenceTimeout);
        } else if (enrollmentSpeechDetected) {
            enrollmentPcm.write(data, 0, length);
            mainHandler.removeCallbacks(enrollmentSilenceTimeout);
            mainHandler.postDelayed(enrollmentSilenceTimeout, 1000);
        }
        if (enrollmentPcm.size() >= MAX_ENROLLMENT_AUDIO_BYTES) {
            mainHandler.post(this::finishOwnerEnrollmentSample);
        }
    }

    private void finishOwnerEnrollmentSample() {
        if (!serviceRunning || !enrollmentMode || enrollmentProcessing || !enrollmentSpeechDetected) return;
        enrollmentProcessing = true;
        mainHandler.removeCallbacks(enrollmentSilenceTimeout);
        mainHandler.removeCallbacks(enrollmentNoSpeechTimeout);
        stopRecorder();
        byte[] audio = enrollmentPcm.toByteArray();
        enrollmentPcm.reset();
        SpeakerEmbeddingEngine engine = speakerEmbeddingEngine;
        new Thread(() -> {
            float[] embedding = engine == null ? null : engine.computeEmbedding(audio);
            int count = SpeakerVerifier.addEnrollmentSample(VoiceService.this, embedding);
            mainHandler.post(() -> {
                if (!serviceRunning || !enrollmentMode) return;
                enrollmentProcessing = false;
                if (count < 0) {
                    retryOwnerEnrollmentSample();
                    return;
                }
                enrollmentRetryCount = 0;
                if (count >= SpeakerVerifier.REQUIRED_SAMPLES) {
                    completeOwnerEnrollment();
                } else {
                    enrollmentSampleIndex = count;
                    startOwnerEnrollmentPrompt();
                }
            });
        }, "RaniOwnerEnrollment").start();
    }

    private void retryOwnerEnrollmentSample() {
        if (!serviceRunning || !enrollmentMode || enrollmentProcessing) return;
        enrollmentRetryCount++;
        if (enrollmentRetryCount > 2) {
            cancelOwnerEnrollment("کیفیت نمونه‌ها کافی نبود؛ ثبت صدا لغو شد");
            return;
        }
        updateNotification("نمونه واضح نبود؛ لطفاً جمله را کمی بلندتر و واضح‌تر بخوان");
        startOwnerEnrollmentPrompt();
    }

    private void completeOwnerEnrollment() {
        enrollmentMode = false;
        enrollmentProcessing = false;
        enrollmentPcm.reset();
        enrollmentSpeechDetected = false;
        mainHandler.removeCallbacks(enrollmentSilenceTimeout);
        mainHandler.removeCallbacks(enrollmentNoSpeechTimeout);
        sendOwnerProfileChanged();
        updateNotification("صدای صاحب رانی ثبت شد؛ اکنون فقط صدای تأییدشده پذیرفته می‌شود");
        raniTTS.speak("صدای تو با موفقیت ثبت شد. از این به بعد فقط صدای تأییدشده تو می‌تواند رانی را بیدار کند.",
                () -> mainHandler.post(() -> {
                    if (!serviceRunning) return;
                    wakeWordManager.reset();
                    wakeWordDetected = false;
                    listeningForCommand = false;
                    clearRecentAudio();
                    if (!startRecorder()) updateNotification("میکروفون برای انتظار فعال نشد");
                }));
    }

    private void cancelOwnerEnrollment(String reason) {
        if (!enrollmentMode) return;
        enrollmentMode = false;
        enrollmentProcessing = false;
        wakeWordDetected = false;
        listeningForCommand = false;
        commandHandled = false;
        if (wakeWordManager != null) wakeWordManager.reset();
        SpeakerVerifier.cancelEnrollment(this);
        enrollmentPcm.reset();
        enrollmentSpeechDetected = false;
        mainHandler.removeCallbacks(enrollmentSilenceTimeout);
        mainHandler.removeCallbacks(enrollmentNoSpeechTimeout);
        sendOwnerProfileChanged();
        updateNotification(reason);
        raniTTS.speak(reason, () -> mainHandler.post(() -> {
            if (serviceRunning) startRecorder();
        }));
    }

    private void sendOwnerProfileChanged() {
        Intent update = new Intent(ACTION_OWNER_PROFILE_CHANGED);
        update.setPackage(getPackageName());
        update.putExtra("owner_voice_enrolled", SpeakerVerifier.isEnrolled(this));
        sendBroadcast(update);
    }

    private synchronized void appendRecentAudio(byte[] data, int length) {
        if (data == null || length <= 0) return;
        byte[] copy = Arrays.copyOf(data, length);
        recentPcmChunks.addLast(copy);
        recentPcmBytes += copy.length;
        while (recentPcmBytes > MAX_RECENT_AUDIO_BYTES && !recentPcmChunks.isEmpty()) {
            byte[] oldest = recentPcmChunks.removeFirst();
            int excess = recentPcmBytes - MAX_RECENT_AUDIO_BYTES;
            if ((excess & 1) != 0) excess++;
            if (oldest.length > excess) {
                byte[] trimmed = Arrays.copyOfRange(oldest, excess, oldest.length);
                recentPcmChunks.addFirst(trimmed);
                recentPcmBytes -= excess;
            } else {
                recentPcmBytes -= oldest.length;
            }
        }
    }

    private synchronized byte[] snapshotRecentAudio() {
        ByteArrayOutputStream output = new ByteArrayOutputStream(recentPcmBytes);
        for (byte[] chunk : recentPcmChunks) output.write(chunk, 0, chunk.length);
        return output.toByteArray();
    }

    private synchronized void clearRecentAudio() {
        recentPcmChunks.clear();
        recentPcmBytes = 0;
    }

    private synchronized void appendCommandAudio(byte[] data, int length) {
        if (commandAudioOverflow || data == null || length <= 0) return;
        if (commandPcm.size() + length > MAX_COMMAND_AUDIO_BYTES) {
            commandAudioOverflow = true;
            return;
        }
        commandPcm.write(data, 0, length);
    }

    private synchronized byte[] takeCommandAudio() {
        byte[] result = commandAudioOverflow ? new byte[0] : commandPcm.toByteArray();
        commandPcm.reset();
        commandAudioOverflow = false;
        return result;
    }

    private synchronized void resetCommandAudio() {
        commandPcm.reset();
        commandAudioOverflow = false;
    }

    private boolean awaitFirstAudioFrame(long timeoutMs) {
        CountDownLatch latch = firstAudioFrameLatch;
        if (latch == null) return false;
        try {
            return latch.await(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private void setServiceStatus(String status, String detail) {
        getSharedPreferences("rani_settings", MODE_PRIVATE).edit()
                .putString("voice_service_status", status)
                .putString("voice_service_detail", detail == null ? "" : detail)
                .apply();
        Intent update = new Intent(ACTION_SERVICE_STATE_CHANGED);
        update.setPackage(getPackageName());
        update.putExtra(EXTRA_SERVICE_STATUS, status);
        update.putExtra(EXTRA_SERVICE_DETAIL, detail == null ? "" : detail);
        sendBroadcast(update);
    }

    private void failVoiceService(String stage, String detail, Throwable error) {
        if (startupFailed || !serviceRunning) return;
        startupFailed = true;
        String safeDetail = detail == null || detail.trim().isEmpty() ? "خطای نامشخص در راه‌اندازی شنیدن" : detail.trim();
        Log.e(TAG, "Voice service failed at " + stage + ": " + safeDetail, error);
        getSharedPreferences("rani_settings", MODE_PRIVATE).edit()
                .putBoolean("assistant_enabled", false)
                .putBoolean("speech_engine_loaded", false)
                .apply();
        setServiceStatus("error", stage + ": " + safeDetail);
        updateNotification("شنیدن رانی فعال نشد: " + safeDetail);
        stopSelf();
    }

    private void broadcastServiceState() {
        Intent update = new Intent(ACTION_SERVICE_STATE_CHANGED);
        update.setPackage(getPackageName());
        sendBroadcast(update);
    }

    private void beginCommandListening() {
        resetCommandAudio();
        beginCommandListening("");
    }

    private void beginCommandListening(String initialText) {
        if (!serviceRunning) return;
        clearRecentAudio();
        pendingTurn.setLength(0);
        String initial = initialText == null ? "" : initialText.trim();
        if (!initial.isEmpty()) pendingTurn.append(initial);
        pendingTurnSnapshot = pendingTurn.toString().trim();

        clearChatDraft();
        if (!pendingTurnSnapshot.isEmpty()) broadcastChatPartial(pendingTurnSnapshot);
        listeningForCommand = false;
        stopRecorder();
        if (speechManager != null) speechManager.resetRecognizer();
        updateNotification("رانی بیدار شد؛ در انتظار گفتار");
        raniTTS.speak("جانم، بگو", () -> mainHandler.post(() -> {
            if (!serviceRunning) return;
            if (speechManager != null) speechManager.resetRecognizer();
            updateNotification("در حال شنیدن نوبت گفتار");
            listeningForCommand = true;
            commandHandled = false;
            speechDetectedDuringCommand = false;
            if (!startRecorder()) {
                listeningForCommand = false;
                updateNotification("میکروفون برای دریافت فرمان فعال نشد");
            }
        }));
    }
    private boolean hasSpeechEnergy(byte[] data, int length) {
        if (data == null || length < 2) return false;
        long sum = 0;
        int samples = 0;
        for (int i = 0; i + 1 < length; i += 2) {
            short sample = (short) (((data[i + 1] & 0xff) << 8) | (data[i] & 0xff));
            sum += (long) sample * sample;
            samples++;
        }
        if (samples == 0) return false;
        double rms = Math.sqrt((double) sum / samples);
        return rms > 350.0;
    }

    private void handleUnrecognizedSpeech() {
        if (!serviceRunning) return;
        listeningForCommand = false;
        stopRecorder();
        if (speechManager != null) speechManager.resetRecognizer();
        byte[] audio = takeCommandAudio();
        SpeakerEmbeddingEngine engine = speakerEmbeddingEngine;
        if (engine == null) {
            resumeAfterRejectedSpeaker();
            return;
        }
        new Thread(() -> {
            float[] embedding = engine.computeEmbedding(audio);
            boolean owner = SpeakerVerifier.verify(VoiceService.this, embedding);
            mainHandler.post(() -> {
                if (!serviceRunning) return;
                if (owner) respondAndResume("متوجه نشدم؛ واضح‌تر ادامه بده یا اگر صحبتت تمام شده بگو «اوکی».");
                else resumeAfterRejectedSpeaker();
            });
        }, "RaniVerifyUnrecognizedSpeaker").start();
    }

    private void acceptSpeechSegment(String text, String resultJson) {
        if (!serviceRunning) return;
        currentPartialText = "";
        boolean endRequested = appendTurnSegment(text, resultJson);
        if (endRequested) { finalizeCurrentTurn(); return; }
        commandHandled = false;
        speechDetectedDuringCommand = false;
        listeningForCommand = true;
        broadcastChatPartial(pendingTurnSnapshot);
        updateNotification("در حال شنیدن؛ برای پایان صحبت «اوکی» را بگو");
    }

    private boolean appendTurnSegment(String text, String resultJson) {
        String value = text == null ? "" : text.trim();
        if (value.isEmpty()) return false;
        // Preserve the user's actual spoken words in chat. IntentNormalizer is
        // command-only and must not rewrite ordinary Persian conversation.
        // Use a narrow suffix check solely to detect the explicit end-of-turn phrase.
        String combined = pendingTurn.length() == 0 ? value : pendingTurn.toString() + " " + value;
        boolean end = VoiceTurnRules.endsWithOk(combined);
        if (end) {
            combined = VoiceTurnRules.stripTrailingOk(combined);
            pendingTurn.setLength(0);
            if (!combined.isEmpty()) pendingTurn.append(combined);
        } else {
            if (pendingTurn.length() > 0) pendingTurn.append(' ');
            pendingTurn.append(value);
        }
        pendingTurnSnapshot = pendingTurn.toString().trim();
        return end;
    }

    private String combineTurnText(String partial) {
        String base = pendingTurnSnapshot;
        if (base.isEmpty()) return partial;
        if (partial == null || partial.trim().isEmpty()) return base;
        return base + " " + partial.trim();
    }

    private void finalizeCurrentTurn() {
        String command = pendingTurn.toString().trim();
        if (command.isEmpty()) {
            commandHandled = false;
            speechDetectedDuringCommand = false;
            listeningForCommand = true;
            clearChatDraft();
            updateNotification("در انتظار ادامه گفتار یا پایان نوبت");
            return;
        }
        pendingTurn.setLength(0);
        pendingTurnSnapshot = "";

        commandHandled = true;
        speechDetectedDuringCommand = false;
        listeningForCommand = false;
        mainHandler.removeCallbacks(unrecognizedSpeechTimeout);
        clearChatDraft();
        handleCommand(command);
    }

    private void broadcastChatPartial(String text) {
        ChatMessageStore.setDraft(this, text);
        Intent update = new Intent(ACTION_CHAT_PARTIAL);
        update.setPackage(getPackageName());
        update.putExtra(EXTRA_CHAT_TEXT, text == null ? "" : text);
        sendBroadcast(update);
    }

    private void clearChatDraft() {
        currentPartialText = "";
        ChatMessageStore.clearDraft(this);
        broadcastChatPartial("");
    }

    private void handleCommand(String command) {
        if (!serviceRunning) return;
        listeningForCommand = false;
        stopRecorder();
        if (speechManager != null) speechManager.resetRecognizer();
        byte[] commandAudio = takeCommandAudio();
        SpeakerEmbeddingEngine engine = speakerEmbeddingEngine;
        if (!SpeakerVerifier.isEnrolled(this) || commandAudio.length == 0 || engine == null) {
            resumeAfterRejectedSpeaker();
            return;
        }
        updateNotification("در حال بررسی صدای صاحب رانی...");
        new Thread(() -> {
            float[] embedding = engine.computeEmbedding(commandAudio);
            boolean owner = SpeakerVerifier.verify(VoiceService.this, embedding);
            mainHandler.post(() -> {
                if (!serviceRunning) return;
                if (!owner) {
                    resumeAfterRejectedSpeaker();
                    return;
                }
                Log.d(TAG, "Owner voice verified; command chars=" + (command == null ? 0 : command.length()));
                if (VoiceTurnRules.isSleepPhrase(command)) {
                    endConversation();
                    return;
                }
                ChatMessageStore.append(this, "user", command);
                String normalized = IntentNormalizer.normalize(command);
                if (normalized.contains("رانی بای") || normalized.contains("بای رانی") || normalized.contains("خداحافظ رانی") || normalized.contains("رانی خداحافظ") || normalized.contains("رانی فعلا") || normalized.contains("رانی فعلاً")) {
                    endConversation();
                    return;
                }
                updateNotification("در حال فهم درخواست و اجرای فرمان");
                new Thread(() -> {
                    String answer = OfflineBrain.respond(this, command);
                    mainHandler.post(() -> {
                        if (serviceRunning) respondAndResume(answer);
                    });
                }, "RaniVoiceBrain").start();
            });
        }, "RaniVerifyOwnerCommand").start();
    }

    private void resumeAfterRejectedSpeaker() {
        if (!serviceRunning) return;
        pendingTurn.setLength(0);
        pendingTurnSnapshot = "";
        clearChatDraft();
        resetCommandAudio();
        commandHandled = false;
        speechDetectedDuringCommand = false;
        listeningForCommand = true;
        updateNotification("صدای تأییدنشده نادیده گرفته شد؛ رانی فقط صدای صاحب را می‌پذیرد");
        if (!startRecorder()) {
            listeningForCommand = false;
            updateNotification("میکروفون برای ادامه شنیدن فعال نشد");
        }
    }

    private void respondAndResume(String answer) {
        if (!serviceRunning) return;
        resetCommandAudio();
        listeningForCommand = false;
        ChatMessageStore.append(this, "assistant", answer);
        updateNotification("پاسخ رانی آماده شد");
        raniTTS.speak(answer, () -> mainHandler.post(() -> {
            if (!serviceRunning) return;
            if (speechManager != null) speechManager.resetRecognizer();
            listeningForCommand = true;
            commandHandled = false;
            updateNotification("در حال شنیدن نوبت بعدی");
            if (!startRecorder()) {
                listeningForCommand = false;
                updateNotification("میکروفون برای ادامه گفتگو فعال نشد");
            }
        }));
    }
    private void endConversation() {
        pendingTurn.setLength(0);
        pendingTurnSnapshot = "";
        currentPartialText = "";

        clearChatDraft();
        wakeWordDetected = false;
        listeningForCommand = false;
        commandHandled = false;
        speakerCheckPending = false;
        resetCommandAudio();
        clearRecentAudio();
        if (speechManager != null) speechManager.resetRecognizer();
        wakeWordManager.reset();
        String farewell = "چشم کاکو، فعلاً می‌رم به حالت انتظار. هر وقت گفتی سلام رانی، دوباره بیدار می‌شم.";
        ChatMessageStore.append(this, "assistant", farewell);
        updateNotification("جلسه مکالمه پایان یافت؛ سرویس در حالت انتظار است");
        raniTTS.speak(farewell, () ->
                mainHandler.post(() -> {
                    if (!serviceRunning) return;
                    if (speechManager != null) speechManager.resetRecognizer();
                    updateNotification("در انتظار عبارت بیدارباش");
                    if (!startRecorder()) updateNotification("میکروفون برای انتظار دوباره فعال نشد");
                }));
    }
    private String extractFinalText(String json) {
        try { return new JSONObject(json).optString("text", "").trim(); }
        catch (Exception e) { return ""; }
    }
    private String extractAfterWakeWord(String json) {
        try {
            JSONObject object = new JSONObject(json);
            String text = object.optString("text", "");
            if (text.isEmpty()) text = object.optString("partial", "");
            return wakeWordManager == null ? "" : wakeWordManager.extractAfterWakePhrase(text);
        } catch (Exception e) {
            return "";
        }
    }

    private String extractPartialText(String json) {
        try { return new JSONObject(json).optString("partial", "").trim(); }
        catch (Exception e) { return ""; }
    }
    private void stopRecorder() {
        if (audioRecorder != null) {
            audioRecorder.stop();
            audioRecorder = null;
        }
    }
    private void updateNotification(String message) {
        if (notificationManager != null) notificationManager.notify(NOTIFICATION_ID, createNotification(message));
    }
    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "RANI AI Voice Service", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("سرویس دستیار صوتی آفلاین رانی");
            notificationManager.createNotificationChannel(channel);
        }
    }
    @SuppressWarnings("deprecation")
    private Notification createNotification(String message) {
        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID) : new Notification.Builder(this);
        return builder.setContentTitle("RANI AI • سرویس صوتی")
                .setContentText(message)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setOngoing(true).build();
    }
    @Override public void onDestroy() {
        serviceRunning = false;
        wakeWordDetected = false;
        listeningForCommand = false;
        getSharedPreferences("rani_settings", MODE_PRIVATE).edit()
                .putBoolean("assistant_enabled", false)
                .putBoolean("speech_engine_loaded", false)
                .apply();
        if (!startupFailed) setServiceStatus("off", "سرویس صوتی خاموش است");
        else broadcastServiceState();
        mainHandler.removeCallbacksAndMessages(null);
        pendingTurn.setLength(0);
        pendingTurnSnapshot = "";

        clearChatDraft();
        mainHandler.removeCallbacks(enrollmentSilenceTimeout);
        mainHandler.removeCallbacks(enrollmentNoSpeechTimeout);
        if (enrollmentMode) SpeakerVerifier.cancelEnrollment(this);
        enrollmentMode = false;
        stopRecorder();
        releaseWakeLock();
        if (raniTTS != null) { raniTTS.shutdown(); raniTTS = null; }
        if (speechManager != null) { speechManager.close(); speechManager = null; }
        if (speakerEmbeddingEngine != null) { speakerEmbeddingEngine.close(); speakerEmbeddingEngine = null; }
        enrollmentPcm.reset();
        resetCommandAudio();
        clearRecentAudio();
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}