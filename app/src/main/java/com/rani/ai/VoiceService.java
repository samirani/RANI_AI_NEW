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
    private static final String CHANNEL_ID = "rani_voice_channel";
    private static final int NOTIFICATION_ID = 101;

    private HybridSpeechManager speechManager;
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
            String finalResult = speechManager == null ? "" : speechManager.finishAudio();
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
        boolean cancelEnrollmentAction = intent != null
                && ACTION_CANCEL_SPEAKER_ENROLLMENT.equals(intent.getAction());
        if (cancelEnrollmentAction) {
            cancelSpeakerEnrollment();
            return START_STICKY;
        }
        boolean enrollmentAction = intent != null
                && ACTION_START_SPEAKER_ENROLLMENT.equals(intent.getAction());
        if (enrollmentAction) pendingSpeakerEnrollment = true;
        startForeground(NOTIFICATION_ID, createNotification(enrollmentAction
                ? "درخواست ثبت مستقیم صدای صاحب رانی..." : "در حال آماده‌سازی رانی آفلاین..."));
        acquireWakeLock();
        getSharedPreferences("rani_settings", MODE_PRIVATE).edit().putBoolean("assistant_enabled", true).apply();
        if (!serviceRunning) {
            serviceRunning = true;
            new Thread(() -> {
                try {
                    speechManager = new HybridSpeechManager();
                    updateNotification("در حال بارگذاری موتور شنوا ریزه و تشخیص گوینده...");
                    boolean loaded = speechManager.loadModel(getApplicationContext());
                    if (!serviceRunning) return;
                    if (!loaded) {
                        updateNotification("مدل گفتار شنوا ریزه بارگذاری نشد");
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
                    updateNotification(speechManager.isSpeakerReady()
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
        if (!serviceRunning || speechManager == null) return false;
        if (audioRecorder == null) audioRecorder = new AudioRecorder();
        boolean started = audioRecorder.start((data, length) -> {
            if (!serviceRunning || speechManager == null) return;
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
            updateNotification("مدل تشخیص گوینده آماده نیست؛ دانلود یا بارگذاری آن ناموفق بود");
            broadcastEnrollment("مدل تشخیص گوینده آماده نیست. ابتدا مدل گفتار را دانلود کن.", 0, true);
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
                    updateNotification("جمله ۱ از ۳: " + ENROLLMENT_SENTENCES[0]);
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
        if (!serviceRunning) return;
        listeningForCommand = false;
        stopRecorder();
        if (speechManager != null) speechManager.resetRecognizer();
        updateNotification("رانی: جانم، بگو ❤️");
        raniTTS.speak("جانم، بگو", () -> mainHandler.post(() -> {
            if (!serviceRunning) return;
            if (speechManager != null) speechManager.resetRecognizer();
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
            respondAndResume("متوجه نشدم؛ یک بار دیگر بگو.");
        }
    }

    private void handleCommand(String command, String resultJson) {
        if (!serviceRunning) return;
        listeningForCommand = false;
        stopRecorder();
        if (speechManager != null) speechManager.resetRecognizer();
        Log.d(TAG, "OFFLINE COMMAND RECEIVED: " + command);
        if (!speakerEnrollmentMode && SpeakerVerifier.consumeEnrollmentRequest(this)) {
            if (speechManager != null && speechManager.isSpeakerReady()) {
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
        if (SpeakerVerifier.isEnrolled(this)) {
            if (speakerVector == null) {
                respondAndResume("صدای کافی برای تشخیص گوینده دریافت نکردم؛ یک جمله کامل‌تر و واضح‌تر بگو.");
                return;
            }
            if (speechManager == null || !speechManager.isSpeakerReady() || !SpeakerVerifier.verify(this, speakerVector)) {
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

    private String enrollmentSentence(int completedSamples) {
        int index = Math.max(0, Math.min(ENROLLMENT_SENTENCES.length - 1, completedSamples));
        return ENROLLMENT_SENTENCES[index];
    }

    private void respondAndResume(String answer) {
        if (!serviceRunning) return;
        listeningForCommand = false;
        updateNotification(answer);
        raniTTS.speak(answer, () -> mainHandler.post(() -> {
            if (!serviceRunning) return;
            if (speechManager != null) speechManager.resetRecognizer();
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
        if (speechManager != null) speechManager.resetRecognizer();
        wakeWordManager.reset();
        updateNotification("رانی: چشم، هر وقت گفتی «سلام رانی» برمی‌گردم.");
        raniTTS.speak("چشم کاکو، فعلاً می‌رم به حالت انتظار. هر وقت گفتی سلام رانی، دوباره بیدار می‌شم.", () ->
                mainHandler.post(() -> {
                    if (!serviceRunning) return;
                    if (speechManager != null) speechManager.resetRecognizer();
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
        if (speechManager != null) { speechManager.close(); speechManager = null; }
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}