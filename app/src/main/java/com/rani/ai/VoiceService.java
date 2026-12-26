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
    private long lastNotificationUpdate = 0;

    @Override public void onCreate() {
        super.onCreate();
        notificationManager = getSystemService(NotificationManager.class);
        createNotificationChannel();
        wakeWordManager = new WakeWordManager();
        raniTTS = new RaniTTS(this);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(NOTIFICATION_ID, createNotification("در حال آماده‌سازی رانی آفلاین..."));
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
                    audioRecorder = new AudioRecorder();
                    if (!startRecorder()) {
                        updateNotification("میکروفون فعال نشد؛ مجوز را بررسی کن");
                        stopSelf();
                        return;
                    }
                    updateNotification("رانی آفلاین آماده شنیدن «سلام رانی» است");
                } catch (Exception e) {
                    Log.e(TAG, "Voice service error", e);
                    updateNotification("خطا در راه‌اندازی سرویس آفلاین رانی");
                    stopSelf();
                }
            }, "RaniOfflineStartup").start();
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
        return audioRecorder.start((data, length) -> {
            if (!serviceRunning || voskManager == null) return;
            if (wakeWordDetected && listeningForCommand && !commandHandled && hasSpeechEnergy(data, length)) {
                speechDetectedDuringCommand = true;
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
                if (!finalText.isEmpty()) {
                    commandHandled = true;
                    speechDetectedDuringCommand = false;
                    mainHandler.post(() -> handleCommand(finalText));
                } else if (speechDetectedDuringCommand) {
                    commandHandled = true;
                    speechDetectedDuringCommand = false;
                    mainHandler.post(this::handleUnrecognizedSpeech);
                }
            }
        });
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
        respondAndResume("ببخش، صدات رو دریافت کردم ولی نتونستم کلماتت رو تشخیص بدم. لطفاً کمی واضح‌تر و نزدیک‌تر به گوشی بگو.");
    }

    private void handleCommand(String command) {
        if (!serviceRunning) return;
        listeningForCommand = false;
        stopRecorder();
        if (voskManager != null) voskManager.resetRecognizer();
        Log.d(TAG, "OFFLINE COMMAND RECEIVED: " + command);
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
        wakeWordDetected = false;
        listeningForCommand = false;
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
