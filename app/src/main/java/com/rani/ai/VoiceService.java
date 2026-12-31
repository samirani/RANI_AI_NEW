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
import android.os.SystemClock;
import android.telephony.PhoneStateListener;
import android.telephony.TelephonyManager;
import android.util.Log;
import org.json.JSONObject;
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
    public static final String ACTION_SERVICE_STATE_CHANGED = "com.rani.ai.action.SERVICE_STATE_CHANGED";
    public static final String EXTRA_SERVICE_STATUS = "service_status";
    public static final String EXTRA_SERVICE_DETAIL = "service_detail";
    public static final String EXTRA_CHAT_TEXT = "chat_text";
    public static final String EXTRA_CHAT_MESSAGE_ID = "chat_message_id";
    private static final String CHANNEL_ID = "rani_voice_channel";
    private static final int NOTIFICATION_ID = 101;

    private HybridSpeechManager speechManager;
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
    private volatile boolean processingCommand = false;
    private volatile boolean sleepShutdown = false;
    private volatile long lastValidInteractionElapsedRealtime = 0L;
    private volatile String sleepStatusDetail = "رانی در خواب عمیق است؛ برای بیدارکردن، برنامه را باز کن.";
    private volatile CountDownLatch firstAudioFrameLatch;
    private TelephonyManager telephonyManager;
    private PhoneStateListener callStateListener;
    private volatile boolean callRecoveryPending = false;
    private volatile boolean callWasActive = false;
    private int callRecoveryAttempts = 0;
    private final Runnable callStartTimeout = () -> {
        if (callRecoveryPending && !callWasActive) finishCallHandoff();
    };
    private final Runnable callRecoveryRunnable = new Runnable() {
        @Override public void run() {
            if (!serviceRunning || !callRecoveryPending || callWasActive) return;
            if (speechManager == null || !speechManager.isModelReady()) {
                scheduleCallRecoveryRetry("موتور گفتار برای بازیابی آماده نیست");
                return;
            }
            speechManager.resetRecognizer();
            if (startRecorder()) {
                mainHandler.removeCallbacks(callRecoveryTimeout);
                mainHandler.postDelayed(callRecoveryTimeout, 6000L);
            } else scheduleCallRecoveryRetry("میکروفون هنوز در دسترس نیست");
        }
    };
    private final Runnable callRecoveryTimeout = () -> {
        if (callRecoveryPending && serviceRunning) {
            stopRecorder();
            scheduleCallRecoveryRetry("پس از تماس هنوز داده‌ای از میکروفون دریافت نشد");
        }
    };

    private final StringBuilder pendingTurn = new StringBuilder();
    private volatile String pendingTurnSnapshot = "";
    private volatile String currentPartialText = "";
    private final Runnable idleSleepRunnable = new Runnable() {
        @Override public void run() {
            if (!serviceRunning || sleepShutdown) return;
            if (processingCommand || speechDetectedDuringCommand) {
                mainHandler.postDelayed(this, 30000L);
                return;
            }
            long now = SystemClock.elapsedRealtime();
            if (IdleSleepPolicy.hasExpired(lastValidInteractionElapsedRealtime, now)) {
                Log.i(TAG, "Entering wake-word standby after idle timeout");
                enterWakeWordStandby();
            } else {
                long remaining = IdleSleepPolicy.IDLE_TIMEOUT_MS - Math.max(0L, now - lastValidInteractionElapsedRealtime);
                mainHandler.postDelayed(this, Math.max(1000L, remaining));
            }
        }
    };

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

    // End a recognized utterance after a short silence. Confirmation words are optional.
    private final Runnable endOfUtteranceTimeout = () -> {
        if (serviceRunning && wakeWordDetected && listeningForCommand && !processingCommand
                && !speechDetectedDuringCommand && pendingTurn.length() > 0) {
            finalizeCurrentTurn();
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
                    getSharedPreferences("rani_settings", MODE_PRIVATE).edit()
                            .putBoolean("speech_engine_loaded", true)
                            .apply();
                    setServiceStatus("starting_mic", "مدل آماده شد؛ در حال شروع ضبط میکروفون");
                    if (!serviceRunning) return;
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
                    setServiceStatus("ready", "مدل گفتار آماده است و دادهٔ واقعی میکروفون دریافت می‌شود؛ در انتظار «سلام رانی»");
                    updateNotification("رانی آماده است؛ مدل گفتار و میکروفون فعال‌اند");
                    scheduleIdleSleep();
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

    private void cancelIdleSleep() {
        mainHandler.removeCallbacks(idleSleepRunnable);
    }

    private void scheduleIdleSleep() {
        if (!serviceRunning || sleepShutdown) return;
        cancelIdleSleep();
        lastValidInteractionElapsedRealtime = SystemClock.elapsedRealtime();
        mainHandler.postDelayed(idleSleepRunnable, IdleSleepPolicy.IDLE_TIMEOUT_MS);
    }

    /**
     * Idle timeout is a transition to wake-word standby, not service shutdown.
     * Keep the foreground microphone and existing ASR path alive so that
     * "سلام رانی" can still be heard without reopening the app.
     *
     * This preserves wake-word availability but is not independent low-power
     * keyword spotting; ASR continues to process audio.
     */
    private void enterWakeWordStandby() {
        enterWakeWordStandby(false);
    }

    private void enterWakeWordStandby(boolean explicitSleep) {
        if (!serviceRunning || sleepShutdown) return;
        mainHandler.removeCallbacks(unrecognizedSpeechTimeout);
        mainHandler.removeCallbacks(endOfUtteranceTimeout);
        listeningForCommand = false;
        commandHandled = false;
        speechDetectedDuringCommand = false;
        processingCommand = false;
        wakeWordDetected = false;
        pendingTurn.setLength(0);
        pendingTurnSnapshot = "";
        clearChatDraft();
        if (wakeWordManager != null) wakeWordManager.reset();
        if (speechManager != null) speechManager.resetRecognizer();

        lastValidInteractionElapsedRealtime = SystemClock.elapsedRealtime();
        mainHandler.removeCallbacks(idleSleepRunnable);
        if (explicitSleep) {
            getSharedPreferences("rani_settings", MODE_PRIVATE).edit()
                    .putBoolean("assistant_enabled", true)
                    .putBoolean("speech_engine_loaded", true)
                    .apply();
            setServiceStatus("sleeping",
                    "رانی خواب است؛ گفتار محیط را تایپ یا پاسخ نمی‌دهد و فقط منتظر «سلام رانی» می‌ماند.");
            updateNotification("رانی خواب است؛ فقط با گفتن «سلام رانی» بیدار می‌شود");
            if (audioRecorder == null) startRecorder();
        } else {
            setServiceStatus("ready",
                    "آماده‌باش پس از بی‌تعامل‌ماندن؛ میکروفون و تشخیص «سلام رانی» فعال‌اند.");
            updateNotification("رانی در حالت آماده‌باش است؛ با گفتن «سلام رانی» بیدار می‌شود");
            mainHandler.postDelayed(idleSleepRunnable, IdleSleepPolicy.IDLE_TIMEOUT_MS);
        }
    }

    private void stopForDeepSleep(String detail) {
        if (!serviceRunning || sleepShutdown) return;
        sleepShutdown = true;
        sleepStatusDetail = detail == null || detail.trim().isEmpty()
                ? "رانی در خواب عمیق است؛ برای بیدارکردن، برنامه را باز کن." : detail;
        cancelIdleSleep();
        mainHandler.removeCallbacks(unrecognizedSpeechTimeout);
        listeningForCommand = false;
        commandHandled = false;
        speechDetectedDuringCommand = false;
        processingCommand = false;
        wakeWordDetected = false;
        stopRecorder();
        pendingTurn.setLength(0);
        pendingTurnSnapshot = "";
        clearChatDraft();
        getSharedPreferences("rani_settings", MODE_PRIVATE).edit()
                .putBoolean("assistant_enabled", false)
                .putBoolean("speech_engine_loaded", false)
                .apply();
        setServiceStatus("sleeping", sleepStatusDetail);
        stopSelf();
    }
    private boolean startRecorder() {
        if (!serviceRunning || speechManager == null) return false;
        if (audioRecorder == null) audioRecorder = new AudioRecorder(this);
        CountDownLatch firstFrame = new CountDownLatch(1);
        firstAudioFrameLatch = firstFrame;
        boolean started = audioRecorder.start((data, length) -> {
            firstFrame.countDown();
            if (callRecoveryPending) mainHandler.post(this::completeCallRecovery);
            if (!serviceRunning || speechManager == null) return;
            if (wakeWordDetected && listeningForCommand && !commandHandled) {
                if (hasSpeechEnergy(data, length)) {
                    speechDetectedDuringCommand = true;
                    mainHandler.removeCallbacks(unrecognizedSpeechTimeout);
                    mainHandler.removeCallbacks(endOfUtteranceTimeout);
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
                    cancelIdleSleep();
                    String wakeRemainder = extractAfterWakeWord(result);
                    wakeWordDetected = true;
                    listeningForCommand = false;
                    commandHandled = false;
                    ChatMessageStore.append(this, "user", "سلام رانی");
                    mainHandler.post(() -> beginCommandListening(wakeRemainder));
                    return;
                }
            } else if (listeningForCommand && !commandHandled) {
                cancelIdleSleep();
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
            mainHandler.post(() -> {
                if (callRecoveryPending) scheduleCallRecoveryRetry(detail);
                else failVoiceService("microphone_" + stage, detail, error);
            });
        });
        if (!started) {
            String detail = audioRecorder == null ? "" : audioRecorder.getLastError();
            if (detail == null || detail.trim().isEmpty()) detail = "AudioRecord.start returned false";
            if (callRecoveryPending) scheduleCallRecoveryRetry(detail);
            else failVoiceService("microphone_start", detail, null);
        }
        return started;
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
        beginCommandListening("");
    }

    private void beginCommandListening(String initialText) {
        if (!serviceRunning) return;
        mainHandler.removeCallbacks(endOfUtteranceTimeout);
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
            } else {
                scheduleIdleSleep();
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
        // An ASR miss is not an end-of-turn signal. Stay silent and keep
        // collecting speech until one of the approved trailing confirmation words is recognized.
        listeningForCommand = false;
        commandHandled = false;
        speechDetectedDuringCommand = false;
        currentPartialText = "";
        stopRecorder();
        if (speechManager != null) speechManager.resetRecognizer();
        clearChatDraft();
        updateNotification("گفتار کامل تشخیص داده نشد؛ در انتظار ادامه صحبت یا «ممنون»، «اوکی» یا «اکی»");
        if (!startRecorder()) {
            listeningForCommand = false;
            updateNotification("دریافت ادامه گفتار شروع نشد");
        } else {
            scheduleIdleSleep();
        }
    }

    private void acceptSpeechSegment(String text, String resultJson) {
        if (!serviceRunning) return;
        currentPartialText = "";
        String combinedSleepPhrase = pendingTurn.length() == 0 ? (text == null ? "" : text)
                : pendingTurn.toString() + " " + (text == null ? "" : text);
        cancelIdleSleep();
        if (VoiceTurnRules.isSleepTurn(combinedSleepPhrase)) {
            endConversation();
            return;
        }
        boolean endRequested = appendTurnSegment(text, resultJson);
        if (endRequested) { finalizeCurrentTurn(); return; }
        commandHandled = false;
        speechDetectedDuringCommand = false;
        listeningForCommand = true;
        broadcastChatPartial(pendingTurnSnapshot);
        updateNotification("در حال شنیدن؛ برای پایان سریع‌تر «ممنون»، «اوکی» یا «اکی» را بگو؛ در غیر این صورت رانی پس از سکوت پردازش می‌کند");
        mainHandler.removeCallbacks(endOfUtteranceTimeout);
        mainHandler.postDelayed(endOfUtteranceTimeout, 1300L);
        scheduleIdleSleep();
    }

    private boolean appendTurnSegment(String text, String resultJson) {
        String value = text == null ? "" : text.trim();
        if (value.isEmpty()) return false;
        // Preserve the user's actual spoken words in chat. IntentNormalizer is
        // command-only and must not rewrite ordinary Persian conversation.
        // Use a narrow suffix check solely to detect the explicit end-of-turn phrase.
        String combined = pendingTurn.length() == 0 ? value : pendingTurn.toString() + " " + value;
        boolean end = VoiceTurnRules.endsWithOk(combined);
        // Keep every recognized word (including the optional confirmation phrase) in
        // the original utterance. Silence detection, not a required magic word, ends it.
        pendingTurn.setLength(0);
        pendingTurn.append(combined);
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
        mainHandler.removeCallbacks(endOfUtteranceTimeout);
        String command = pendingTurn.toString().trim();
        if (command.isEmpty()) {
            commandHandled = false;
            speechDetectedDuringCommand = false;
            listeningForCommand = true;
            clearChatDraft();
            updateNotification("در انتظار ادامه گفتار یا پایان نوبت");
            scheduleIdleSleep();
            return;
        }
        pendingTurn.setLength(0);
        pendingTurnSnapshot = "";

        commandHandled = true;
        speechDetectedDuringCommand = false;
        listeningForCommand = false;
        cancelIdleSleep();
        processingCommand = true;
        mainHandler.removeCallbacks(unrecognizedSpeechTimeout);
        clearChatDraft();
        ChatMessageStore.append(this, "user", command);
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
        cancelIdleSleep();
        processingCommand = true;
        listeningForCommand = false;
        stopRecorder();
        if (speechManager != null) speechManager.resetRecognizer();
        Log.d(TAG, "Voice command received; chars=" + (command == null ? 0 : command.length()));
        String normalized = IntentNormalizer.normalize(command);
        if (normalized.contains("رانی بای") || normalized.contains("بای رانی") || normalized.contains("خداحافظ رانی") || normalized.contains("رانی خداحافظ") || normalized.contains("رانی فعلا") || normalized.contains("رانی فعلاً")) {
            endConversation();
            return;
        }
        updateNotification("در حال فهم درخواست و اجرای فرمان");
        new Thread(() -> {
            String answer;
            try {
                answer = OfflineBrain.respond(this, command);
            } catch (Throwable error) {
                Log.e(TAG, "Local brain failed while processing a voice turn", error);
                answer = "هنگام پردازش درخواست خطایی پیش آمد؛ می‌تونی دوباره امتحان کنی.";
            }
            final String finalAnswer = answer;
            mainHandler.post(() -> {
                processingCommand = false;
                if (serviceRunning) respondAndResume(finalAnswer);
            });
        }, "RaniVoiceBrain").start();
    }

    private void respondAndResume(String answer) {
        if (!serviceRunning) return;
        processingCommand = false;
        listeningForCommand = false;

        // Outgoing calls are dispatched only after the short announcement has finished.
        // On success, do not restart microphone capture or play any post-call narration.
        if (DeviceActions.isCallAfterSpeechResult(answer)) {
            String announcement = DeviceActions.callAnnouncement(answer);
            ChatMessageStore.append(this, "assistant", announcement);
            updateNotification("در حال آماده‌سازی تماس");
            raniTTS.speak(announcement, () -> mainHandler.post(() -> {
                if (!serviceRunning) return;
                beginCallHandoff();
                String dispatchError = DeviceActions.dispatchCallAfterSpeech(this);
                if (dispatchError == null) {
                    mainHandler.removeCallbacks(callStartTimeout);
                    mainHandler.postDelayed(callStartTimeout, 60000L);
                    listeningForCommand = false;
                    commandHandled = false;
                    updateNotification("تماس فعال شد؛ رانی پس از پایان تماس خودکار آماده می‌شود");
                } else {
                    unregisterCallStateListener();
                    ChatMessageStore.append(this, "assistant", dispatchError);
                    listeningForCommand = false;
                    updateNotification("تماس برقرار نشد؛ شنیدن رانی در حال بازگشت است");
                    scheduleCallRecoveryRetry("تماس برقرار نشد");
                }
            }));
            return;
        }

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
            } else {
                scheduleIdleSleep();
            }
        }));
    }
    private void beginCallHandoff() {
        callRecoveryPending = true;
        callWasActive = false;
        callRecoveryAttempts = 0;
        cancelIdleSleep();
        mainHandler.removeCallbacks(unrecognizedSpeechTimeout);
        mainHandler.removeCallbacks(callRecoveryRunnable);
        mainHandler.removeCallbacks(callRecoveryTimeout);
        mainHandler.removeCallbacks(callStartTimeout);
        wakeWordDetected = false;
        listeningForCommand = false;
        commandHandled = false;
        speechDetectedDuringCommand = false;
        processingCommand = false;
        pendingTurn.setLength(0);
        pendingTurnSnapshot = "";
        currentPartialText = "";
        clearChatDraft();
        stopRecorder();
        if (speechManager != null) speechManager.resetRecognizer();
        registerCallStateListener();
    }

    @SuppressWarnings("deprecation")
    private void registerCallStateListener() {
        if (checkSelfPermission(android.Manifest.permission.READ_PHONE_STATE)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            Log.e(TAG, "READ_PHONE_STATE missing; cannot monitor call completion");
            return;
        }
        try {
            telephonyManager = (TelephonyManager) getSystemService(TELEPHONY_SERVICE);
            if (telephonyManager == null) return;
            callStateListener = new PhoneStateListener() {
                @Override public void onCallStateChanged(int state, String phoneNumber) {
                    if (!callRecoveryPending || !serviceRunning) return;
                    if (CallRecoveryPolicy.isCallActive(state)) {
                        callWasActive = true;
                        mainHandler.removeCallbacks(callStartTimeout);
                        updateNotification("تماس در جریان است؛ رانی پس از پایان تماس دوباره گوش می‌دهد");
                    } else if (CallRecoveryPolicy.hasCallEnded(callWasActive, state)) {
                        callWasActive = false;
                        Log.i(TAG, "Phone call ended; scheduling RANI microphone recovery");
                        unregisterCallStateListener();
                        finishCallHandoff();
                    }
                }
            };
            telephonyManager.listen(callStateListener, PhoneStateListener.LISTEN_CALL_STATE);
        } catch (RuntimeException error) {
            Log.e(TAG, "Could not register phone state listener", error);
            unregisterCallStateListener();
        }
    }

    @SuppressWarnings("deprecation")
    private void unregisterCallStateListener() {
        try {
            if (telephonyManager != null && callStateListener != null)
                telephonyManager.listen(callStateListener, PhoneStateListener.LISTEN_NONE);
        } catch (Exception error) { Log.w(TAG, "Could not unregister phone state listener", error); }
        callStateListener = null;
        telephonyManager = null;
    }

    private void finishCallHandoff() {
        if (!serviceRunning || !callRecoveryPending || callWasActive) return;
        unregisterCallStateListener();
        mainHandler.removeCallbacks(callStartTimeout);
        mainHandler.removeCallbacks(callRecoveryRunnable);
        mainHandler.postDelayed(callRecoveryRunnable, 1800L);
    }

    private void scheduleCallRecoveryRetry(String reason) {
        if (!serviceRunning || !callRecoveryPending || callWasActive) return;
        mainHandler.removeCallbacks(callRecoveryRunnable);
        mainHandler.removeCallbacks(callRecoveryTimeout);
        callRecoveryAttempts++;
        long delay = CallRecoveryPolicy.retryDelayMillis(callRecoveryAttempts);
        updateNotification("در حال بازگرداندن شنیدن رانی…");
        setServiceStatus("recovering_audio", reason + "؛ تلاش مجدد خودکار شماره " + callRecoveryAttempts);
        mainHandler.postDelayed(callRecoveryRunnable, delay);
    }

    private void completeCallRecovery() {
        if (!callRecoveryPending || !serviceRunning) return;
        callRecoveryPending = false;
        callRecoveryAttempts = 0;
        unregisterCallStateListener();
        mainHandler.removeCallbacks(callRecoveryRunnable);
        mainHandler.removeCallbacks(callRecoveryTimeout);
        mainHandler.removeCallbacks(callStartTimeout);
        listeningForCommand = false;
        wakeWordDetected = false;
        commandHandled = false;
        speechDetectedDuringCommand = false;
        if (wakeWordManager != null) wakeWordManager.reset();
        setServiceStatus("ready", "تماس پایان یافت؛ میکروفون و تشخیص گفتار دوباره فعال‌اند و رانی منتظر «سلام رانی» است.");
        updateNotification("تماس پایان یافت؛ رانی آماده و منتظر «سلام رانی» است");
        scheduleIdleSleep();
    }

    private void endConversation() {
        cancelIdleSleep();
        processingCommand = false;
        pendingTurn.setLength(0);
        pendingTurnSnapshot = "";
        currentPartialText = "";
        clearChatDraft();
        wakeWordDetected = false;
        listeningForCommand = false;
        commandHandled = false;
        speechDetectedDuringCommand = false;
        if (speechManager != null) speechManager.resetRecognizer();
        if (wakeWordManager != null) wakeWordManager.reset();
        // Keep only the wake-phrase path alive. In this state the callback
        // never publishes partial transcripts or handles ordinary speech.
        enterWakeWordStandby(true);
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
        cancelIdleSleep();
        mainHandler.removeCallbacks(callStartTimeout);
        mainHandler.removeCallbacks(callRecoveryRunnable);
        mainHandler.removeCallbacks(callRecoveryTimeout);
        unregisterCallStateListener();
        callRecoveryPending = false;
        wakeWordDetected = false;
        listeningForCommand = false;
        getSharedPreferences("rani_settings", MODE_PRIVATE).edit()
                .putBoolean("assistant_enabled", false)
                .putBoolean("speech_engine_loaded", false)
                .apply();
        if (sleepShutdown) setServiceStatus("sleeping", sleepStatusDetail);
        else if (!startupFailed) setServiceStatus("off", "سرویس صوتی خاموش است");
        else broadcastServiceState();
        mainHandler.removeCallbacksAndMessages(null);
        pendingTurn.setLength(0);
        pendingTurnSnapshot = "";

        clearChatDraft();
        stopRecorder();
        releaseWakeLock();
        if (raniTTS != null) { raniTTS.shutdown(); raniTTS = null; }
        if (speechManager != null) { speechManager.close(); speechManager = null; }
        try { LocalLanguageEngine.release(); }
        catch (Throwable error) { Log.w(TAG, "Could not release local language model", error); }
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}