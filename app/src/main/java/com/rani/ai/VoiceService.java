package com.rani.ai;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;
import org.json.JSONObject;

public class VoiceService extends Service {
    private static final String TAG = "RANI_AI";
    public static final String ACTION_START_SPEAKER_ENROLLMENT = "com.rani.ai.action.START_SPEAKER_ENROLLMENT";
    private static final String CHANNEL_ID = "rani_voice_channel";
    private static final int NOTIFICATION_ID = 101;

    private VoskManager voskManager;
    private AudioRecorder audioRecorder;
    private WakeWordManager wakeWordManager;
    private NotificationManager notificationManager;
    private PowerManager.WakeLock wakeLock;
    private RaniTTS raniTTS;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private volatile boolean serviceRunning = false;
    private volatile boolean wakeWordDetected = false;
    private volatile boolean listeningForCommand = false;
    private volatile boolean commandHandled = false;
    private volatile boolean speechDetectedDuringCommand = false;
    private volatile boolean speakerEnrollmentMode = false;
    private volatile boolean pendingSpeakerEnrollment = false;
    private volatile boolean modelsLoaded = false;
    private long lastNotificationUpdate = 0;
    private final Runnable unrecognizedSpeechTimeout = () -> {
        if (serviceRunning && wakeWordDetected && listeningForCommand && !commandHandled && speechDetectedDuringCommand) {
            String finalResult = voskManager == null ? "" : voskManager.finishAudio();
            String finalText = extractFinalText(finalResult);
            commandHandled = true;
            speechDetectedDuringCommand = false;
            if (!finalText.isEmpty()) {
                handleCommand(finalText, finalResult);
            } else {
                handleUnrecognizedSpeech();
            }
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
        boolean enrollmentAction = intent != null
                && ACTION_START_SPEAKER_ENROLLMENT.equals(intent.getAction());
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Log.w(TAG, "Microphone permission is missing; refusing to start voice foreground service.");
            getSharedPreferences("rani_settings", MODE_PRIVATE).edit().putBoolean("assistant_enabled", false).apply();
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        if (enrollmentAction) pendingSpeakerEnrollment = true;
        try {
            startForeground(NOTIFICATION_ID, createNotification(enrollmentAction
                    ? "درخواست ثبت مستقیم صدای صاحب رانی..." : "در حال آماده‌سازی رانی آفلاین..."));
        } catch (SecurityException e) {
            Log.e(TAG, "Android rejected microphone foreground-service startup", e);
            getSharedPreferences("rani_settings", MODE_PRIVATE).edit().putBoolean("assistant_enabled", false).apply();
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        acquireWakeLock();
        getSharedPreferences("rani_settings", MODE_PRIVATE).edit().putBoolean("assistant_enabled", true).apply();
        if (!serviceRunning) {
            serviceRunning = true;
            new Thread(() -> {
                try {
                    voskManager = new VoskManager();
                    updateNotification("در حال بارگذاری مدل گفتار فارسی...");
                    boolean loaded = voskManager.loadModel(getApplicationContext());
                    if (!serviceRunning) return;
                    if (!loaded) {
                        updateNotification("مدل گفتار فارسی بارگذاری نشد");
                        stopSelf();
                        return;
                    }
                    modelsLoaded = true;
                    audioRecorder = new AudioRecorder();
                    if (!startRecorder()) {
                        updateNotification("میکروفون فعال نشد؛ مجوز را بررسی کن");
                        stopSelf();
                        return;
                    }
                    updateNotification(voskManager.isSpeakerReady()
                            ? "رانی آماده است؛ تشخیص صدای گوینده هم فعال شد"
                            : "رانی آماده است؛ مدل تشخیص گوینده هنوز آماده نیست");
                    if (pendingSpeakerEnrollment) mainHandler.post(this::startSpeakerEnrollment);
                } catch (Exception e) {
                    Log.e(TAG, "Voice service error", e);
                    updateNotification("خطا در راه‌اندازی سرویس آفلاین رانی");
                    stopSelf();
                }
            }, "RaniOfflineStartup").start();
        } else if (enrollmentAction) {
            mainHandler.post(this::startSpeakerEnrollment);
        }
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
        if (!serviceRunning || voskManager == null) return false;
        if (audioRecorder == null) audioRecorder = new AudioRecorder();
        boolean started = audioRecorder.start((data, length) -> {
            if (!serviceRunning || voskManager == null) return;
            if (wakeWordDetected && listeningForCommand && !commandHandled) {
                if (hasSpeechEnergy(data, length)) {
                    speechDetectedDuringCommand = true;
                    mainHandler.removeCallbacks(unrecognizedSpeechTimeout);
                } else if (speechDetectedDuringCommand) {
                    // Vosk emits partial results while the user is still speaking.
                    // Wait for a pause before reporting an unrecognized utterance.
                    mainHandler.removeCallbacks(unrecognizedSpeechTimeout);
                    mainHandler.postDelayed(unrecognizedSpeechTimeout, 1400);
                }
            }
            String result = voskManager.processAudio(data, length);
            if (result == null || result.isEmpty()) return;

            if (!wakeWordDetected) {
                String heard = extractRecognizedText(result);
                if (wakeWordManager.processResult(result)) {
                    wakeWordDetected = true;
                    listeningForCommand = false;
                    commandHandled = false;
                    mainHandler.post(this::beginCommandListening);
                    return;
                }
                long now = System.currentTimeMillis();
                if (!heard.isEmpty() && now - lastNotificationUpdate > 900) {
                    lastNotificationUpdate = now;
                    updateNotification("صدای تشخیص‌داده‌شده: " + heard);
                }
            } else if (listeningForCommand && !commandHandled) {
                String finalText = extractFinalText(result);
                // During owner enrollment, Vosk may produce a valid speaker vector
                // even when its Persian transcript is empty. Do not discard that
                // audio: enrollment needs the x-vector, not recognized words.
                boolean enrollmentVectorReady = speakerEnrollmentMode
                        && SpeakerVerifier.extractVector(result) != null;
                if (!finalText.isEmpty() || enrollmentVectorReady) {
                    commandHandled = true;
                    speechDetectedDuringCommand = false;
                    mainHandler.removeCallbacks(unrecognizedSpeechTimeout);
                    mainHandler.post(() -> handleCommand(finalText, result));
                }
            }
        });
        if (started && pendingSpeakerEnrollment) mainHandler.post(this::startSpeakerEnrollment);
        return started;
    }

    private void startSpeakerEnrollment() {
        if (!serviceRunning || !pendingSpeakerEnrollment) return;
        if (!modelsLoaded || voskManager == null) {
            updateNotification("در حال آماده‌سازی مدل تشخیص گوینده برای ثبت صدا...");
            return;
        }
        if (!voskManager.isSpeakerReady()) {
            pendingSpeakerEnrollment = false;
            SpeakerVerifier.cancelEnrollment(this);
            updateNotification("مدل تشخیص گوینده آماده نیست؛ دانلود یا بارگذاری آن ناموفق بود");
            raniTTS.speak("مدل تشخیص صدای گوینده آماده نیست. اتصال اینترنت و فضای خالی گوشی را بررسی کن و دوباره تلاش کن.");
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
        if (voskManager != null) voskManager.resetRecognizer();
        updateNotification("ثبت صدای صاحب رانی آماده شروع است؛ جمله اول را بگو");
        raniTTS.speak("ثبت صدای تو شروع شد. لطفاً جمله اول را واضح و با صدای طبیعی بگو.", () ->
                mainHandler.post(() -> {
                    if (!serviceRunning || !speakerEnrollmentMode) return;
                    if (voskManager != null) voskManager.resetRecognizer();
                    listeningForCommand = true;
                    commandHandled = false;
                    speechDetectedDuringCommand = false;
                    updateNotification("در حال ضبط نمونه اول از سه نمونه صدا...");
                    if (!startRecorder()) {
                        listeningForCommand = false;
                        updateNotification("میکروفون برای ثبت صدا فعال نشد؛ اجازه میکروفون را بررسی کن");
                        speakerEnrollmentMode = false;
                    }
                }));
    }

    private void beginCommandListening() {
        if (!serviceRunning) return;
        listeningForCommand = false;
        stopRecorder();
        if (voskManager != null) voskManager.resetRecognizer();
        updateNotification("رانی: جانم، بگو ❤️");
        raniTTS.speak("جانم، بگو", () -> mainHandler.post(() -> {
            if (!serviceRunning) return;
            if (voskManager != null) voskManager.resetRecognizer();
            updateNotification("رانی منتظر فرمان توست...");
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
        return rms > 500.0;
    }

    private void handleUnrecognizedSpeech() {
        if (!serviceRunning) return;
        listeningForCommand = false;
        stopRecorder();
        if (voskManager != null) voskManager.resetRecognizer();
        if (speakerEnrollmentMode) {
            respondAndResume("جمله کامل تشخیص داده نشد. کمی شمرده‌تر و واضح‌تر بگو تا نمونه صدا ثبت شود.");
        } else {
            respondAndResume("متوجه نشدم؛ یک بار دیگر بگو.");
        }
    }

    private void handleCommand(String command, String resultJson) {
        if (!serviceRunning) return;
        listeningForCommand = false;
        stopRecorder();
        if (voskManager != null) voskManager.resetRecognizer();
        Log.d(TAG, "OFFLINE COMMAND RECEIVED: " + command);

        if (!speakerEnrollmentMode && SpeakerVerifier.consumeEnrollmentRequest(this)) {
            if (voskManager != null && voskManager.isSpeakerReady()) {
                speakerEnrollmentMode = true;
                updateNotification("ثبت صدای صاحب رانی شروع شد؛ سه جمله با صدای طبیعی بگو");
            } else {
                respondAndResume("مدل تشخیص گوینده هنوز آماده نیست. اینترنت را وصل کن و رانی را یک‌بار خاموش و روشن کن.");
                return;
            }
        }
        float[] speakerVector = SpeakerVerifier.extractVector(resultJson);
        if (speakerEnrollmentMode) {
            int count = SpeakerVerifier.addEnrollmentSample(this, speakerVector);
            if (count < 0) {
                respondAndResume("صدای کافی برای ثبت نشد؛ جمله را واضح‌تر و کمی طولانی‌تر بگو.");
            } else if (count >= 3) {
                speakerEnrollmentMode = false;
                respondAndResume("صدای صاحب رانی ثبت شد. از این به بعد فرمان‌ها با اثرانگشت صوتی مقایسه می‌شوند.");
            } else {
                respondAndResume("نمونه " + count + " از ۳ ثبت شد؛ یک جمله دیگر بگو.");
            }
            return;
        }

        if (SpeakerVerifier.isEnrolled(this)) {
            if (speakerVector == null) {
                respondAndResume("صدای کافی برای تشخیص گوینده دریافت نکردم؛ یک جمله کامل‌تر و واضح‌تر بگو.");
                return;
            }
            if (voskManager == null || !voskManager.isSpeakerReady() || !SpeakerVerifier.verify(this, speakerVector)) {
                respondAndResume("این صدا با نمونه صدای ثبت‌شده مطابقت کافی ندارد.");
                return;
            }
        }
        String normalized = IntentNormalizer.normalize(command);
        if (normalized.contains("رانی بای") || normalized.contains("بای رانی") || normalized.contains("خداحافظ رانی") || normalized.contains("رانی خداحافظ") || normalized.contains("رانی فعلا") || normalized.contains("رانی فعلاً")) {
            endConversation();
            return;
        }
        updateNotification("در حال فهم منظور و اجرای فرمان...");
        new Thread(() -> {
            String answer = OfflineBrain.respond(this, command);
            mainHandler.post(() -> {
                if (serviceRunning) respondAndResume(answer);
            });
        }, "RaniVoiceBrain").start();
    }

    private void respondAndResume(String answer) {
        if (!serviceRunning) return;
        listeningForCommand = false;
        updateNotification(answer);
        raniTTS.speak(answer, () -> mainHandler.post(() -> {
            if (!serviceRunning) return;
            if (voskManager != null) voskManager.resetRecognizer();
            listeningForCommand = true;
            commandHandled = false;
            updateNotification("رانی گوش می‌ده؛ دستور بعدی رو بگو...");
            if (!startRecorder()) {
                listeningForCommand = false;
                updateNotification("میکروفون برای ادامه گفتگو فعال نشد");
            }
        }));
    }
    private void endConversation() {
        wakeWordDetected = false;
        listeningForCommand = false;
        commandHandled = false;
        if (voskManager != null) voskManager.resetRecognizer();
        wakeWordManager.reset();
        updateNotification("رانی: چشم، هر وقت گفتی «سلام رانی» برمی‌گردم.");
        raniTTS.speak("چشم کاکو، فعلاً می‌رم به حالت انتظار. هر وقت گفتی سلام رانی، دوباره بیدار می‌شم.", () ->
                mainHandler.post(() -> {
                    if (!serviceRunning) return;
                    if (voskManager != null) voskManager.resetRecognizer();
                    updateNotification("رانی در حالت انتظار است؛ بگو «سلام رانی»");
                    if (!startRecorder()) updateNotification("میکروفون برای انتظار دوباره فعال نشد");
                }));
    }
    private String extractFinalText(String json) {
        try { return new JSONObject(json).optString("text", "").trim(); }
        catch (Exception e) { return ""; }
    }

    private String extractRecognizedText(String json) {
        try {
            JSONObject object = new JSONObject(json);
            String text = object.optString("partial", "");
            if (text.isEmpty()) text = object.optString("text", "");
            return text.trim();
        } catch (Exception e) { return ""; }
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
        return builder.setContentTitle("RANI AI • آفلاین")
                .setContentText(message)
                .setStyle(new Notification.BigTextStyle().bigText(message))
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
        getSharedPreferences("rani_settings", MODE_PRIVATE).edit().putBoolean("assistant_enabled", false).apply();
        mainHandler.removeCallbacksAndMessages(null);
        stopRecorder();
        releaseWakeLock();
        if (raniTTS != null) { raniTTS.shutdown(); raniTTS = null; }
        if (voskManager != null) { voskManager.close(); voskManager = null; }
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
