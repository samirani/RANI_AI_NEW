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
    private static final long COMMAND_TIMEOUT_MS = 12000L;
    private static final long PARTIAL_COMMAND_DELAY_MS = 1400L;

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
    private long lastNotificationUpdate = 0;
    private String pendingPartialCommand = "";
    private Runnable commandTimeout;
    private Runnable partialCommandRunnable;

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
                        updateNotification("مدل فارسی بارگذاری نشد؛ فایل‌های مدل را بررسی می‌کنم.");
                        stopSelf();
                        return;
                    }
                    audioRecorder = new AudioRecorder();
                    if (!startRecorder()) {
                        updateNotification("میکروفون فعال نشد؛ مجوز و ورودی صدا را بررسی کن.");
                        stopSelf();
                        return;
                    }
                    updateNotification("رانی آماده است؛ بگو «سلام رانی».");
                } catch (Exception e) {
                    Log.e(TAG, "Voice service startup failed.", e);
                    updateNotification("خطا در راه‌اندازی سرویس صوتی رانی");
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
        } catch (Exception e) {
            Log.w(TAG, "Could not acquire wake lock", e);
        }
    }

    private void releaseWakeLock() {
        try {
            if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        } catch (Exception ignored) { }
        wakeLock = null;
    }

    private boolean startRecorder() {
        if (!serviceRunning || voskManager == null) return false;
        if (audioRecorder == null) audioRecorder = new AudioRecorder();
        return audioRecorder.start((data, length) -> {
            if (!serviceRunning || voskManager == null) return;
            String result = voskManager.processAudio(data, length);
            if (result == null || result.isEmpty()) return;

            String heard = extractRecognizedText(result);
            if (!heard.isEmpty()) {
                long now = System.currentTimeMillis();
                if (now - lastNotificationUpdate > 900) {
                    lastNotificationUpdate = now;
                    updateNotification((wakeWordDetected ? "فرمان دریافتی: " : "صدای تشخیص‌داده‌شده: ") + heard);
                }
            }

            if (!wakeWordDetected) {
                if (wakeWordManager.processResult(result)) {
                    Log.i(TAG, "Wake word detected: " + heard);
                    wakeWordDetected = true;
                    listeningForCommand = false;
                    commandHandled = false;
                    pendingPartialCommand = "";
                    mainHandler.post(this::beginCommandListening);
                    return;
                }
            } else if (listeningForCommand && !commandHandled) {
                String finalText = extractFinalText(result);
                if (!finalText.isEmpty()) {
                    commandHandled = true;
                    cancelPartialCommand();
                    mainHandler.post(() -> handleCommand(finalText));
                } else {
                    String partial = extractPartialText(result);
                    if (!partial.isEmpty() && !partial.equals(pendingPartialCommand)) {
                        pendingPartialCommand = partial;
                        if (partialCommandRunnable != null) mainHandler.removeCallbacks(partialCommandRunnable);
                        partialCommandRunnable = () -> {
                            if (serviceRunning && listeningForCommand && !commandHandled
                                    && !pendingPartialCommand.trim().isEmpty()) {
                                commandHandled = true;
                                String stableCommand = pendingPartialCommand;
                                handleCommand(stableCommand);
                            }
                        };
                        mainHandler.postDelayed(partialCommandRunnable, PARTIAL_COMMAND_DELAY_MS);
                    }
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
            pendingPartialCommand = "";
            updateNotification("رانی منتظر فرمان توست...");
            listeningForCommand = true;
            if (!startRecorder()) {
                listeningForCommand = false;
                updateNotification("میکروفون برای دریافت فرمان فعال نشد");
                return;
            }
            if (commandTimeout != null) mainHandler.removeCallbacks(commandTimeout);
            commandTimeout = () -> {
                if (serviceRunning && wakeWordDetected && listeningForCommand && !commandHandled) {
                    commandHandled = true;
                    listeningForCommand = false;
                    cancelPartialCommand();
                    stopRecorder();
                    respondAndResume("فرمانت رو نشنیدم کاکو؛ دوباره بگو «سلام رانی» و بعد فرمانت رو بگو.");
                }
            };
            mainHandler.postDelayed(commandTimeout, COMMAND_TIMEOUT_MS);
        }));
    }

    private void handleCommand(String command) {
        if (!serviceRunning) return;
        if (commandTimeout != null) mainHandler.removeCallbacks(commandTimeout);
        cancelPartialCommand();
        listeningForCommand = false;
        stopRecorder();
        if (voskManager != null) voskManager.resetRecognizer();
        Log.i(TAG, "OFFLINE COMMAND RECEIVED: " + command);
        updateNotification("فرمان تشخیص داده شد: " + command);
        String answer = OfflineBrain.respond(this, command);
        respondAndResume(answer);
    }

    private void respondAndResume(String answer) {
        if (!serviceRunning) return;
        if (commandTimeout != null) mainHandler.removeCallbacks(commandTimeout);
        cancelPartialCommand();
        listeningForCommand = false;
        updateNotification(answer);
        raniTTS.speak(answer, () -> mainHandler.post(() -> {
            if (!serviceRunning) return;
            if (voskManager != null) voskManager.resetRecognizer();
            wakeWordManager.reset();
            wakeWordDetected = false;
            listeningForCommand = false;
            commandHandled = false;
            pendingPartialCommand = "";
            updateNotification("رانی آماده است؛ بگو «سلام رانی».");
            if (!startRecorder()) updateNotification("میکروفون دوباره فعال نشد");
        }));
    }

    private void cancelPartialCommand() {
        if (partialCommandRunnable != null) {
            mainHandler.removeCallbacks(partialCommandRunnable);
            partialCommandRunnable = null;
        }
        pendingPartialCommand = "";
    }

    private String extractFinalText(String json) {
        try { return new JSONObject(json).optString("text", "").trim(); }
        catch (Exception e) { return ""; }
    }

    private String extractPartialText(String json) {
        try { return new JSONObject(json).optString("partial", "").trim(); }
        catch (Exception e) { return ""; }
    }

    private String extractRecognizedText(String json) {
        try {
            JSONObject object = new JSONObject(json);
            String text = object.optString("text", "");
            if (text.isEmpty()) text = object.optString("partial", "");
            return text.trim();
        } catch (Exception e) {
            return "";
        }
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
        commandTimeout = null;
        partialCommandRunnable = null;
        pendingPartialCommand = "";
        stopRecorder();
        releaseWakeLock();
        if (raniTTS != null) {
            raniTTS.shutdown();
            raniTTS = null;
        }
        if (voskManager != null) {
            voskManager.close();
            voskManager = null;
        }
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}