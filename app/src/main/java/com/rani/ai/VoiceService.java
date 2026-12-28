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
import org.json.JSONArray;

public class VoiceService extends Service {
    private static final String TAG = "RANI_AI";
    // Three fixed, varied Persian phrases make the owner's voice profile more consistent.
    private static final String[] ENROLLMENT_SENTENCES = {
            "سلام رانی، امروز می‌خوام صدای خودم رو برای شناسایی ثبت کنم.",
            "وقتی هوا آرامه، صدای من رو واضح و طبیعی می‌شنوی.",
            "من صاحب این گوشی هستم و اجازه می‌دم رانی صدای من رو تشخیص بده."
    };
    public static final String ACTION_START_SPEAKER_ENROLLMENT = "com.rani.ai.action.START_SPEAKER_ENROLLMENT";
    public static final String ACTION_CANCEL_SPEAKER_ENROLLMENT = "com.rani.ai.action.CANCEL_SPEAKER_ENROLLMENT";
    public static final String ACTION_ENROLLMENT_UPDATE = "com.rani.ai.action.ENROLLMENT_UPDATE";
    public static final String EXTRA_ENROLLMENT_COUNT = "enrollment_count";
    public static final String EXTRA_ENROLLMENT_STATUS = "enrollment_status";
    public static final String EXTRA_ENROLLMENT_DONE = "enrollment_done";
    public static final String ACTION_CHAT_PARTIAL = "com.rani.ai.action.CHAT_PARTIAL";
    public static final String ACTION_CHAT_HISTORY_UPDATED = "com.rani.ai.action.CHAT_HISTORY_UPDATED";
    public static final String ACTION_END_TURN = "com.rani.ai.action.END_TURN";
    public static final String ACTION_RELOAD_SPEAKER_MODEL = "com.rani.ai.action.RELOAD_SPEAKER_MODEL";
    public static final String ACTION_RELOAD_TTS_SETTINGS = "com.rani.ai.action.RELOAD_TTS_SETTINGS";
    public static final String ACTION_SERVICE_STATE_CHANGED = "com.rani.ai.action.SERVICE_STATE_CHANGED";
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
    private final Runnable wakeLockRenewal = new Runnable() {
        @Override public void run() {
            if (!serviceRunning || wakeLock == null) return;
            try {
                if (wakeLock.isHeld()) wakeLock.release();
                wakeLock.acquire(10 * 60 * 1000L);
            } catch (Exception e) {
                Log.w(TAG, "Could not renew wake lock", e);
            }
            if (serviceRunning) mainHandler.postDelayed(this, 5 * 60 * 1000L);
        }
    };
    private static volatile boolean serviceRunning = false;
    public static boolean isRunning() { return serviceRunning; }
    private volatile boolean wakeWordDetected = false;
    private volatile boolean listeningForCommand = false;
    private volatile boolean commandHandled = false;
    private volatile boolean speechDetectedDuringCommand = false;
    private volatile boolean speakerEnrollmentMode = false;
    private volatile boolean pendingSpeakerEnrollment = false;
    private volatile boolean modelsLoaded = false;
    private volatile int audioRecoveryAttempts = 0;
    private volatile long lastAudioRecoveryAt = 0L;
    private final StringBuilder pendingTurn = new StringBuilder();
    private volatile String pendingTurnSnapshot = "";
    private volatile String currentPartialText = "";
    private float[] speakerVectorSum;
    private int speakerVectorCount;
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
        if (intent != null && ACTION_END_TURN.equals(intent.getAction())) {
            if (serviceRunning) mainHandler.post(this::finishCurrentTurn);
            else stopSelf();
            return START_NOT_STICKY;
        }
        if (intent != null && ACTION_RELOAD_TTS_SETTINGS.equals(intent.getAction())) {
            if (serviceRunning && raniTTS != null) {
                boolean enabled = getSharedPreferences("rani_settings", MODE_PRIVATE)
                        .getBoolean("speech_enabled", true);
                if (enabled) {
                    raniTTS.reloadVoiceSettings();
                    updateNotification("تنظیمات صدای پاسخ به‌روز شد");
                } else {
                    raniTTS.stop();
                    updateNotification("صدای پاسخ رانی خاموش است؛ شنیدن و فرمان‌ها فعال می‌مانند");
                }
            } else {
                stopSelf();
            }
            return START_NOT_STICKY;
        }
        if (intent != null && ACTION_RELOAD_SPEAKER_MODEL.equals(intent.getAction())) {
            if (serviceRunning) {
                new Thread(() -> {
                    boolean ready = speechManager != null && speechManager.loadSpeakerModel(getApplicationContext());
                    getSharedPreferences("rani_settings", MODE_PRIVATE).edit()
                            .putBoolean("speaker_engine_loaded", ready).apply();
                    broadcastServiceState();
                    mainHandler.post(() -> updateNotification(ready
                            ? "مدل اختیاری تشخیص گوینده بارگذاری شد"
                            : "مدل تشخیص گوینده بارگذاری نشد؛ ASR همچنان فعال است"));
                }, "RaniSpeakerModelReload").start();
            } else stopSelf();
            return START_NOT_STICKY;
        }
        boolean cancelEnrollmentAction = intent != null
                && ACTION_CANCEL_SPEAKER_ENROLLMENT.equals(intent.getAction());
        if (cancelEnrollmentAction) {
            if (serviceRunning) cancelSpeakerEnrollment();
            else {
                SpeakerVerifier.cancelEnrollment(this);
                stopSelf();
            }
            return START_NOT_STICKY;
        }
        boolean enrollmentAction = intent != null
                && ACTION_START_SPEAKER_ENROLLMENT.equals(intent.getAction());
        if (enrollmentAction) {
            pendingSpeakerEnrollment = true;
            if (serviceRunning) {
                if (modelsLoaded) mainHandler.post(this::startSpeakerEnrollment);
                return START_STICKY;
            }
        }
        if (serviceRunning) return START_STICKY;
        startForeground(NOTIFICATION_ID, createNotification(enrollmentAction
                ? "درخواست ثبت مستقیم صدای صاحب رانی..." : "در حال آماده‌سازی رانی آفلاین..."));
        acquireWakeLock();
        serviceRunning = true;
        getSharedPreferences("rani_settings", MODE_PRIVATE).edit()
                .putBoolean("assistant_enabled", true)
                .putBoolean("speech_engine_loaded", false)
                .putBoolean("speaker_engine_loaded", false)
                .apply();
        broadcastServiceState();
        new Thread(() -> {
                try {
                    speechManager = new HybridSpeechManager();
                    updateNotification("در حال بارگذاری موتور گفتار؛ شناسایی گوینده اختیاری است");
                    boolean loaded = speechManager.loadModel(getApplicationContext());
                    if (!serviceRunning) return;
                    if (!loaded) {
                        updateNotification("مدل گفتار شنوا ریزه بارگذاری نشد");
                        stopSelf();
                        return;
                    }
                    modelsLoaded = true;
                    getSharedPreferences("rani_settings", MODE_PRIVATE).edit()
                            .putBoolean("speech_engine_loaded", true)
                            .putBoolean("speaker_engine_loaded", speechManager.isSpeakerReady())
                            .apply();
                    broadcastServiceState();
                    audioRecorder = new AudioRecorder(this);
                    if (!startRecorder()) {
                        updateNotification("میکروفون فعال نشد؛ مجوز را بررسی کن");
                        stopSelf();
                        return;
                    }
                    updateNotification(speechManager.isSpeakerReady()
                            ? "رانی آماده است؛ موتور گفتار و مدل اختیاری گوینده بارگذاری شدند"
                            : "رانی آماده است؛ موتور گفتار مستقل فعال است");
                    if (pendingSpeakerEnrollment) mainHandler.post(this::startSpeakerEnrollment);
                } catch (Exception e) {
                    Log.e(TAG, "Voice service error", e);
                    updateNotification("خطا در راه‌اندازی سرویس آفلاین رانی");
                    stopSelf();
                }
            }, "RaniOfflineStartup").start();
        return START_STICKY;
    }

    private void acquireWakeLock() {
        try {
            PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
            if (power != null) {
                if (wakeLock == null) {
                    wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "RANI_AI:VoiceService");
                    wakeLock.setReferenceCounted(false);
                }
                if (!wakeLock.isHeld()) wakeLock.acquire(10 * 60 * 1000L);
                mainHandler.removeCallbacks(wakeLockRenewal);
                mainHandler.postDelayed(wakeLockRenewal, 5 * 60 * 1000L);
            }
        } catch (Exception e) { Log.w(TAG, "Could not acquire wake lock", e); }
    }

    private void releaseWakeLock() {
        mainHandler.removeCallbacks(wakeLockRenewal);
        try { if (wakeLock != null && wakeLock.isHeld()) wakeLock.release(); } catch (Exception ignored) { }
        wakeLock = null;
    }
    private boolean startRecorder() {
        if (!serviceRunning || speechManager == null) return false;
        if (audioRecorder == null) audioRecorder = new AudioRecorder(this);
        boolean started = audioRecorder.start(new AudioRecorder.AudioCallback() {
            @Override public void onAudioData(byte[] data, int length) {
                processAudioChunk(data, length);
            }

            @Override public void onError(int errorCode) {
                handleAudioRecorderError(errorCode);
            }
        });
        if (started && pendingSpeakerEnrollment) mainHandler.post(this::startSpeakerEnrollment);
        return started;
    }

    private void processAudioChunk(byte[] data, int length) {
        if (!serviceRunning || speechManager == null || data == null || length <= 0) return;
        long audioNow = System.currentTimeMillis();
        if (audioRecoveryAttempts > 0 && lastAudioRecoveryAt > 0L
                && audioNow - lastAudioRecoveryAt > 60000L) audioRecoveryAttempts = 0;
        if (wakeWordDetected && listeningForCommand && !commandHandled) {
            if (hasSpeechEnergy(data, length)) {
                speechDetectedDuringCommand = true;
                mainHandler.removeCallbacks(unrecognizedSpeechTimeout);
            } else if (speechDetectedDuringCommand) {
                mainHandler.removeCallbacks(unrecognizedSpeechTimeout);
                mainHandler.postDelayed(unrecognizedSpeechTimeout, 1100);
            }
        }
        String result = speechManager.processAudio(data, length);
        if (result == null || result.isEmpty()) return;

        if (!wakeWordDetected) {
            if (wakeWordManager.processResult(result)) {
                String wakeRemainder = extractAfterWakeWord(result);
                wakeWordDetected = true;
                listeningForCommand = false;
                commandHandled = false;
                ChatMessageStore.append(this, "user", "سلام رانی");
                mainHandler.post(() -> beginCommandListening(wakeRemainder));
                return;
            }
        } else if (listeningForCommand && !commandHandled) {
            String partialText = extractPartialText(result);
            if (!partialText.isEmpty() && !speakerEnrollmentMode) {
                currentPartialText = partialText;
                broadcastChatPartial(combineTurnText(partialText));
            }
            String finalText = extractFinalText(result);
            boolean enrollmentVectorReady = speakerEnrollmentMode
                    && SpeakerVerifier.extractVector(result) != null;
            if (!finalText.isEmpty() || enrollmentVectorReady) {
                commandHandled = true;
                speechDetectedDuringCommand = false;
                mainHandler.removeCallbacks(unrecognizedSpeechTimeout);
                mainHandler.post(() -> {
                    if (speakerEnrollmentMode) handleCommand(finalText, result);
                    else acceptSpeechSegment(finalText, result);
                });
            }
        }
    }

    private void handleAudioRecorderError(int errorCode) {
        boolean resumeCommandListening = listeningForCommand;
        mainHandler.post(() -> {
            if (!serviceRunning) return;
            listeningForCommand = false;
            if (audioRecoveryAttempts >= 2) {
                updateNotification("میکروفون چند بار قطع شد؛ اجازه میکروفون و تنظیمات باتری گوشی را بررسی کن.");
                return;
            }
            audioRecoveryAttempts++;
            lastAudioRecoveryAt = System.currentTimeMillis();
            updateNotification("اتصال میکروفون قطع شد؛ رانی در حال تلاش برای بازیابی است...");
            mainHandler.postDelayed(() -> {
                if (!serviceRunning) return;
                if (speechManager != null) speechManager.resetRecognizer();
                if (startRecorder()) {
                    listeningForCommand = resumeCommandListening;
                    updateNotification(wakeWordDetected
                            ? (resumeCommandListening ? "شنیدن گفتار دوباره فعال شد" : "در انتظار گفتار")
                            : "در انتظار عبارت بیدارباش");
                } else {
                    listeningForCommand = false;
                    updateNotification("میکروفون فعال نشد؛ اجازه میکروفون و تنظیمات MIUI را بررسی کن.");
                }
            }, 800);
        });
    }

    private void broadcastServiceState() {
        Intent update = new Intent(ACTION_SERVICE_STATE_CHANGED);
        update.setPackage(getPackageName());
        sendBroadcast(update);
    }

    private void broadcastEnrollment(String status, int count, boolean done) {
        Intent update = new Intent(ACTION_ENROLLMENT_UPDATE);
        update.setPackage(getPackageName());
        update.putExtra(EXTRA_ENROLLMENT_STATUS, status);
        update.putExtra(EXTRA_ENROLLMENT_COUNT, count);
        update.putExtra(EXTRA_ENROLLMENT_DONE, done);
        sendBroadcast(update);
    }

    private void cancelSpeakerEnrollment() {
        pendingSpeakerEnrollment = false;
        speakerEnrollmentMode = false;
        listeningForCommand = false;
        commandHandled = false;
        stopRecorder();
        SpeakerVerifier.cancelEnrollment(this);
        if (speechManager != null) speechManager.resetRecognizer();
        broadcastEnrollment("ثبت صدا لغو شد. نمونه قبلی، در صورت وجود، حفظ شد.", 0, true);
        if (serviceRunning) beginCommandListening();
    }

    private void startSpeakerEnrollment() {
        if (!serviceRunning || !pendingSpeakerEnrollment) return;
        if (!modelsLoaded || speechManager == null) {
            updateNotification("در حال آماده‌سازی موتور تشخیص گوینده برای ثبت صدا...");
            return;
        }
        if (!speechManager.isSpeakerReady()) {
            pendingSpeakerEnrollment = false;
            SpeakerVerifier.cancelEnrollment(this);
            updateNotification("مدل اختیاری تشخیص گوینده آماده نیست؛ ASR همچنان فعال است");
            broadcastEnrollment("ابتدا مدل تشخیص گوینده را از همین صفحه دانلود کن.", 0, true);
            raniTTS.speak("مدل اختیاری تشخیص گوینده هنوز آماده نیست. از صفحه امضای صوتی آن را دانلود کن.");
            return;
        }
        pendingSpeakerEnrollment = false;
        stopRecorder();
        SpeakerVerifier.beginEnrollment(this);
        speakerEnrollmentMode = true;
        wakeWordDetected = true;
        listeningForCommand = false;
        commandHandled = false;
        speechDetectedDuringCommand = false;
        if (speechManager != null) speechManager.resetRecognizer();
        updateNotification("ثبت صدای صاحب رانی آماده شروع است؛ جمله اول را بخوان");
        broadcastEnrollment("برای شروع، جمله اول را واضح و با صدای معمولی بخوان.", 0, false);
        raniTTS.speak("ثبت صدای تو شروع شد. سه جمله روی صفحه و با صدای رانی بهت گفته می‌شه. جمله اول رو واضح و طبیعی بخون: " + ENROLLMENT_SENTENCES[0], () ->
                mainHandler.post(() -> {
                    if (!serviceRunning || !speakerEnrollmentMode) return;
                    if (speechManager != null) speechManager.resetRecognizer();
                    listeningForCommand = true;
                    commandHandled = false;
                    speechDetectedDuringCommand = false;
                    updateNotification("در حال ثبت نمونه صوتی ۱ از ۳");
                    broadcastEnrollment("در حال ضبط جمله ۱ از ۳", 0, false);
                    if (!startRecorder()) {
                        listeningForCommand = false;
                        updateNotification("میکروفون برای ثبت صدا فعال نشد؛ اجازه میکروفون را بررسی کن");
                        speakerEnrollmentMode = false;
                        broadcastEnrollment("میکروفون فعال نشد؛ اجازه میکروفون را بررسی کن.", 0, true);
                    }
                }));
    }

    private void beginCommandListening() {
        beginCommandListening("");
    }

    private void beginCommandListening(String initialText) {
        if (!serviceRunning) return;
        pendingTurn.setLength(0);
        String initial = initialText == null ? "" : IntentNormalizer.normalize(initialText).trim();
        if (!initial.isEmpty()) pendingTurn.append(initial);
        pendingTurnSnapshot = pendingTurn.toString().trim();
        speakerVectorSum = null;
        speakerVectorCount = 0;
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
        if (speakerEnrollmentMode) {
            broadcastEnrollment("صدای کافی یا واضح دریافت نشد؛ همین جمله را دوباره بخوان.", SpeakerVerifier.enrollmentCount(this), false);
            respondAndResume("این جمله واضح ثبت نشد. دوباره همین جمله رو بخون: " + enrollmentSentence(SpeakerVerifier.enrollmentCount(this)));
        } else {
            if (pendingTurn.length() == 0) {
                ChatMessageStore.append(this, "user", "[گفتار دریافت شد، اما متن قابل تشخیص نبود]");
            }
            respondAndResume("متوجه نشدم؛ واضح‌تر ادامه بده یا اگر صحبتت تمام شده بگو «تموم شد».");
        }
    }

    private void acceptSpeechSegment(String text, String resultJson) {
        if (!serviceRunning) return;
        currentPartialText = "";
        if (speakerEnrollmentMode) { handleCommand(text, resultJson); return; }
        boolean endRequested = appendTurnSegment(text, resultJson);
        if (endRequested) { finalizeCurrentTurn(); return; }
        commandHandled = false;
        speechDetectedDuringCommand = false;
        listeningForCommand = true;
        broadcastChatPartial(pendingTurnSnapshot);
        updateNotification("در حال شنیدن؛ برای پایان صحبت «تموم شد» را بگو");
    }

    private boolean appendTurnSegment(String text, String resultJson) {
        accumulateSpeakerVector(resultJson);
        String value = text == null ? "" : text.trim();
        if (value.isEmpty()) return false;
        String normalized = IntentNormalizer.normalize(value);
        String[] endings = {"تموم شد", "تمام شد", "تمومش کن", "پایان صحبت"};
        boolean end = false;
        for (String ending : endings) {
            if (normalized.endsWith(ending)) {
                normalized = normalized.substring(0, normalized.length() - ending.length()).trim();
                end = true;
                break;
            }
        }
        if (!normalized.isEmpty()) {
            if (pendingTurn.length() > 0) pendingTurn.append(' ');
            pendingTurn.append(normalized);
        }
        pendingTurnSnapshot = pendingTurn.toString().trim();
        return end;
    }

    private void accumulateSpeakerVector(String resultJson) {
        float[] vector = SpeakerVerifier.extractVector(resultJson);
        if (vector == null) return;
        if (speakerVectorSum == null || speakerVectorSum.length != vector.length) {
            speakerVectorSum = vector.clone();
            speakerVectorCount = 1;
            return;
        }
        for (int i = 0; i < vector.length; i++) speakerVectorSum[i] += vector[i];
        speakerVectorCount++;
    }

    private String combinedSpeakerResult() {
        JSONObject result = new JSONObject();
        if (speakerVectorSum != null && speakerVectorCount > 0) {
            JSONArray vector = new JSONArray();
            try {
                for (float value : speakerVectorSum) {
                    vector.put((double) (value / speakerVectorCount));
                }
                result.put("spk", vector);
            } catch (Exception ignored) { }
        }
        return result.toString();
    }

    private String combineTurnText(String partial) {
        String base = pendingTurnSnapshot;
        if (base.isEmpty()) return partial;
        if (partial == null || partial.trim().isEmpty()) return base;
        return base + " " + partial.trim();
    }

    private void finishCurrentTurn() {
        if (!serviceRunning || !wakeWordDetected || !listeningForCommand) return;
        if (commandHandled) {
            mainHandler.postDelayed(this::finishCurrentTurn, 150);
            return;
        }
        // Stop new microphone chunks before finalizing the active Sherpa stream.
        listeningForCommand = false;
        stopRecorder();
        mainHandler.removeCallbacks(unrecognizedSpeechTimeout);
        String finalResult = speechManager == null ? "" : speechManager.finishAudio();
        String finalText = extractFinalText(finalResult);
        if (finalText.isEmpty()) finalText = currentPartialText;
        if (!finalText.isEmpty()) appendTurnSegment(finalText, finalResult);
        currentPartialText = "";
        finalizeCurrentTurn();
    }

    private void finalizeCurrentTurn() {
        String command = pendingTurn.toString().trim();
        if (command.isEmpty()) {
            commandHandled = false;
            speechDetectedDuringCommand = false;
            listeningForCommand = true;
            clearChatDraft();
            updateNotification("در انتظار ادامه گفتار یا پایان نوبت");
            if (!startRecorder()) updateNotification("میکروفون برای ادامه گفتار فعال نشد");
            return;
        }
        String resultJson = combinedSpeakerResult();
        pendingTurn.setLength(0);
        pendingTurnSnapshot = "";
        speakerVectorSum = null;
        speakerVectorCount = 0;
        commandHandled = true;
        speechDetectedDuringCommand = false;
        listeningForCommand = false;
        mainHandler.removeCallbacks(unrecognizedSpeechTimeout);
        clearChatDraft();
        ChatMessageStore.append(this, "user", command);
        handleCommand(command, resultJson);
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

    private void handleCommand(String command, String resultJson) {
        if (!serviceRunning) return;
        listeningForCommand = false;
        stopRecorder();
        if (speechManager != null) speechManager.resetRecognizer();
        Log.d(TAG, "Voice command received; chars=" + (command == null ? 0 : command.length()));
        if (!speakerEnrollmentMode && SpeakerVerifier.consumeEnrollmentRequest(this)) {
            if (speechManager != null && speechManager.isSpeakerReady()) {
                speakerEnrollmentMode = true;
                updateNotification("ثبت صدای صاحب رانی شروع شد؛ سه جمله با صدای طبیعی بگو");
            } else {
                respondAndResume("مدل اختیاری تشخیص گوینده آماده نیست. از صفحه امضای صوتی آن را دانلود کن.");
                return;
            }
        }
        float[] speakerVector = SpeakerVerifier.extractVector(resultJson);
        if (speakerEnrollmentMode) {
            int count = SpeakerVerifier.addEnrollmentSample(this, speakerVector);
            if (count == -2) {
                String storageError = SpeakerVerifier.getLastError();
                String message = storageError == null ? "ذخیره امن امضای صوتی ناموفق بود." : storageError;
                broadcastEnrollment(message, SpeakerVerifier.enrollmentCount(this), false);
                respondAndResume(message + " ثبت را دوباره شروع کن یا بعداً امتحان کن.");
            } else if (count < 0) {
                broadcastEnrollment("نمونه صدا کیفیت کافی نداشت؛ لطفاً همین جمله را دوباره بخوان.", SpeakerVerifier.enrollmentCount(this), false);
                respondAndResume("صدای کافی ثبت نشد. یک بار دیگه همین جمله رو واضح و با صدای طبیعی بخون: " + enrollmentSentence(SpeakerVerifier.enrollmentCount(this)));
            } else if (count >= 3) {
                speakerEnrollmentMode = false;
                broadcastEnrollment("امضای صوتی با موفقیت ذخیره شد.", 3, true);
                respondAndResume("صدای صاحب رانی ثبت شد. از این به بعد فرمان‌ها با اثرانگشت صوتی مقایسه می‌شوند.");
            } else {
                broadcastEnrollment("جمله " + count + " از ۳ ثبت شد؛ برای جمله بعدی آماده شو.", count, false);
                respondAndResume("جمله " + count + " از ۳ ثبت شد. حالا جمله بعدی رو بخون: " + enrollmentSentence(count));
            }
            return;
        }
        boolean speakerRecognitionEnabled = getSharedPreferences("rani_settings", MODE_PRIVATE)
                .getBoolean("speaker_recognition_enabled", false);
        if (speakerRecognitionEnabled) {
            if (!SpeakerVerifier.isEnrolled(this)) {
                String profileError = SpeakerVerifier.getLastError();
                respondAndResume(profileError == null
                        ? "امضای صوتی ثبت‌شده در دسترس نیست؛ فرمان اجرا نشد. دوباره ثبت کن یا شناسایی گوینده را از صفحه امضای صوتی خاموش کن."
                        : profileError + " برای امنیت، فرمان اجرا نشد. امضا را دوباره ثبت کن یا شناسایی گوینده را خاموش کن.");
                return;
            }
            if (speechManager == null || !speechManager.isSpeakerReady()) {
                respondAndResume("مدل اختیاری تشخیص گوینده آماده نیست؛ فرمان اجرا نشد. مدل را دانلود کن یا شناسایی گوینده را از صفحه امضای صوتی خاموش کن.");
                return;
            }
            if (speakerVector == null) {
                respondAndResume("صدای کافی برای تشخیص گوینده دریافت نکردم؛ فرمان اجرا نشد. یک جمله کامل‌تر و واضح‌تر بگو یا شناسایی گوینده را خاموش کن.");
                return;
            }
            if (!SpeakerVerifier.verify(this, speakerVector)) {
                String profileError = SpeakerVerifier.getLastError();
                respondAndResume(profileError == null
                        ? "این صدا با نمونه صدای ثبت‌شده مطابقت کافی ندارد؛ فرمان اجرا نشد."
                        : profileError + " برای امنیت، فرمان اجرا نشد.");
                return;
            }
        }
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
    }

    private String enrollmentSentence(int completedSamples) {
        int index = Math.max(0, Math.min(ENROLLMENT_SENTENCES.length - 1, completedSamples));
        return ENROLLMENT_SENTENCES[index];
    }

    private void respondAndResume(String answer) {
        if (!serviceRunning) return;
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
        speakerVectorSum = null;
        speakerVectorCount = 0;
        clearChatDraft();
        wakeWordDetected = false;
        listeningForCommand = false;
        commandHandled = false;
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
            String normalized = IntentNormalizer.normalize(text);
            int index = normalized.indexOf("رانی");
            if (index < 0) return "";
            return normalized.substring(index + "رانی".length()).trim();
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
        modelsLoaded = false;
        wakeWordDetected = false;
        listeningForCommand = false;
        pendingSpeakerEnrollment = false;
        speakerEnrollmentMode = false;
        SpeakerVerifier.cancelEnrollment(this);
        getSharedPreferences("rani_settings", MODE_PRIVATE).edit()
                .putBoolean("assistant_enabled", false)
                .putBoolean("speech_engine_loaded", false)
                .putBoolean("speaker_engine_loaded", false)
                .apply();
        broadcastServiceState();
        mainHandler.removeCallbacksAndMessages(null);
        pendingTurn.setLength(0);
        pendingTurnSnapshot = "";
        speakerVectorSum = null;
        speakerVectorCount = 0;
        clearChatDraft();
        stopRecorder();
        releaseWakeLock();
        if (raniTTS != null) { raniTTS.shutdown(); raniTTS = null; }
        if (speechManager != null) { speechManager.close(); speechManager = null; }
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}