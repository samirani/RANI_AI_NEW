package com.rani.ai;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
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
    private RaniTTS raniTTS;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private volatile boolean serviceRunning = false;
    private volatile boolean wakeWordDetected = false;
    private volatile boolean commandHandled = false;
    private volatile boolean listeningForCommand = false;
    private Thread startupThread;
    private long lastNotificationUpdate = 0;
    private Runnable commandTimeout;

    @Override public void onCreate() {
        super.onCreate();
        notificationManager = getSystemService(NotificationManager.class);
        createNotificationChannel();
        wakeWordManager = new WakeWordManager();
        raniTTS = new RaniTTS(this);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(NOTIFICATION_ID, createNotification("در حال آماده‌سازی رانی..."));
        getSharedPreferences("rani_settings", MODE_PRIVATE).edit().putBoolean("assistant_enabled", true).apply();
        if (!serviceRunning) {
            serviceRunning = true;
            startupThread = new Thread(() -> {
                try {
                    voskManager = new VoskManager();
                    updateNotification("در حال بارگذاری مدل فارسی...");
                    boolean loaded = voskManager.loadModel(getApplicationContext());
                    if (!serviceRunning) return;
                    if (!loaded) {
                        updateNotification("خطا در بارگذاری مدل گفتار");
                        stopSelf();
                        return;
                    }
                    audioRecorder = new AudioRecorder();
                    if (!startRecorder()) {
                        updateNotification("میکروفون فعال نشد؛ مجوز را بررسی کن");
                        stopSelf();
                        return;
                    }
                    updateNotification("رانی آماده شنیدن «سلام رانی» است");
                } catch (Exception e) {
                    Log.e(TAG, "Voice service error", e);
                    updateNotification("خطا در سرویس رانی");
                    stopSelf();
                }
            }, "RaniStartup");
            startupThread.start();
        }
        return START_STICKY;
    }

    private boolean startRecorder() {
        if (!serviceRunning || voskManager == null) return false;
        if (audioRecorder == null) audioRecorder = new AudioRecorder();
        return audioRecorder.start((data, length) -> {
            if (!serviceRunning || voskManager == null) return;
            String result = voskManager.processAudio(data, length);
            if (result == null || result.isEmpty()) return;
            if (!wakeWordDetected) {
                if (wakeWordManager.processResult(result)) {
                    wakeWordDetected = true;
                    commandHandled = false;
                    mainHandler.post(this::beginCommandListening);
                    return;
                }
                long now = System.currentTimeMillis();
                if (now - lastNotificationUpdate > 2500) {
                    lastNotificationUpdate = now;
                    String heard = extractRecognizedText(result);
                    if (!heard.isEmpty()) updateNotification("در حال شنیدن: " + heard);
                }
            } else if (listeningForCommand) {
                String finalText = extractFinalText(result);
                if (!finalText.isEmpty() && !commandHandled) {
                    commandHandled = true;
                    mainHandler.post(() -> handleCommand(finalText));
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
            if (!startRecorder()) updateNotification("خطا در شروع شنیدن فرمان");
        }));
    }

    private void handleCommand(String command) {
        if (!serviceRunning) return;
        if (commandTimeout != null) mainHandler.removeCallbacks(commandTimeout);
        listeningForCommand = false;
        stopRecorder();
        if (voskManager != null) voskManager.resetRecognizer();
        Log.d(TAG, "OFFLINE COMMAND RECEIVED: " + command);
        updateNotification("پردازش آفلاین: " + command);
        String answer = OfflineBrain.respond(this, command);
        respondAndResume(answer);
    }

    private void respondAndResume(String answer) {
        if (!serviceRunning) return;
        if (commandTimeout != null) mainHandler.removeCallbacks(commandTimeout);
        updateNotification(answer);
        raniTTS.speak(answer, () -> mainHandler.post(() -> {
            if (!serviceRunning) return;
            if (voskManager != null) voskManager.resetRecognizer();
            wakeWordManager.reset();
            wakeWordDetected = false;
            listeningForCommand = false;
            commandHandled = false;
            updateNotification("رانی آماده شنیدن «سلام رانی» است");
            if (!startRecorder()) updateNotification("میکروفون دوباره فعال نشد");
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
            channel.setDescription("سرویس دستیار صوتی رانی");
            notificationManager.createNotificationChannel(channel);
        }
    }

    private Notification createNotification(String message) {
        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID) : new Notification.Builder(this);
        return builder.setContentTitle("RANI AI")
                .setContentText(message)
                .setStyle(new Notification.BigTextStyle().bigText(message))
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setOngoing(true).build();
    }

    @Override public void onDestroy() {
        serviceRunning = false;
        listeningForCommand = false;
        getSharedPreferences("rani_settings", MODE_PRIVATE).edit().putBoolean("assistant_enabled", false).apply();
        mainHandler.removeCallbacksAndMessages(null);
        commandTimeout = null;
        stopRecorder();
        if (raniTTS != null) { raniTTS.shutdown(); raniTTS = null; }
        if (voskManager != null) { voskManager.close(); voskManager = null; }
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}