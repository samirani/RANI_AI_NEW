
package com.rani.ai;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

public class VoiceService extends Service {

    private static final String TAG = "RANI_AI";
    private static final String CHANNEL_ID = "rani_voice_channel";
    private static final int NOTIFICATION_ID = 101;

    private VoskManager voskManager;
    private AudioRecorder audioRecorder;
    private WakeWordManager wakeWordManager;
    private NotificationManager notificationManager;

    private volatile boolean serviceRunning = false;
    private volatile boolean wakeWordDetected = false;

    private Thread startupThread;
    private long lastNotificationUpdate = 0;

    @Override
    public void onCreate() {
        super.onCreate();

        notificationManager =
                getSystemService(NotificationManager.class);

        createNotificationChannel();
        wakeWordManager = new WakeWordManager();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {

        startForeground(NOTIFICATION_ID, createNotification(
                "در حال آماده‌سازی رانی..."
        ));

        if (!serviceRunning) {
            serviceRunning = true;

            startupThread = new Thread(() -> {
                try {
                    voskManager = new VoskManager();

                    Log.d(TAG, "Loading Persian Vosk model");

                    updateNotification("در حال بارگذاری مدل فارسی...");

                    boolean loaded = voskManager.loadModel(
                            getApplicationContext()
                    );

                    if (!serviceRunning) return;

                    if (!loaded) {
                        Log.e(TAG, "Vosk model loading failed");
                        updateNotification("خطا در بارگذاری مدل Vosk");
                        stopSelf();
                        return;
                    }

                    Log.d(TAG, "Vosk model loaded successfully");

                    audioRecorder = new AudioRecorder();

                    boolean started = audioRecorder.start(
                            (data, length) -> {

                                if (!serviceRunning ||
                                        voskManager == null) {
                                    return;
                                }

                                String result =
                                        voskManager.processAudio(data, length);

                                if (result == null || result.isEmpty()) {
                                    return;
                                }

                                Log.d(TAG, "VOSK RESULT: " + result);

                                if (!wakeWordDetected &&
                                        wakeWordManager.processResult(result)) {

                                    wakeWordDetected = true;

                                    Log.d(TAG,
                                            "WAKE WORD DETECTED: SALAM RANI");

                                    updateNotification(
                                            "سلام! رانی صدات رو شنید ❤️"
                                    );

                                    return;
                                }

                                long now = System.currentTimeMillis();

                                if (!wakeWordDetected &&
                                        now - lastNotificationUpdate > 1500) {

                                    lastNotificationUpdate = now;

                                    String recognized =
                                            extractRecognizedText(result);

                                    if (!recognized.isEmpty()) {
                                        updateNotification(
                                                "رانی می‌شنود: " + recognized
                                        );
                                    }
                                }
                            }
                    );

                    if (!started) {
                        Log.e(TAG, "Microphone recording failed");
                        updateNotification("خطا در فعال‌سازی میکروفون");
                        stopSelf();
                        return;
                    }

                    Log.d(TAG, "RANI voice recognition started");

                    updateNotification(
                            "رانی آماده شنیدن سلام رانی است"
                    );

                } catch (Exception e) {
                    Log.e(TAG, "Voice service error", e);
                    updateNotification("خطا: " + e.getMessage());
                    stopSelf();
                }
            }, "RaniStartup");

            startupThread.start();
        }

        return START_STICKY;
    }

    private String extractRecognizedText(String json) {
        try {
            org.json.JSONObject object =
                    new org.json.JSONObject(json);

            String text = object.optString("partial", "");

            if (text.isEmpty()) {
                text = object.optString("text", "");
            }

            return text.trim();

        } catch (Exception e) {
            return "";
        }
    }

    private void updateNotification(String message) {
        if (notificationManager == null) return;

        notificationManager.notify(
                NOTIFICATION_ID,
                createNotification(message)
        );
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {

            NotificationChannel channel =
                    new NotificationChannel(
                            CHANNEL_ID,
                            "RANI AI Voice Service",
                            NotificationManager.IMPORTANCE_LOW
                    );

            channel.setDescription("سرویس دستیار صوتی رانی");

            notificationManager.createNotificationChannel(channel);
        }
    }

    private Notification createNotification(String message) {

        Notification.Builder builder;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(this, CHANNEL_ID);
        } else {
            builder = new Notification.Builder(this);
        }

        return builder
                .setContentTitle("RANI AI")
                .setContentText(message)
                .setStyle(new Notification.BigTextStyle().bigText(message))
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setOngoing(true)
                .build();
    }

    @Override
    public void onDestroy() {

        serviceRunning = false;

        if (audioRecorder != null) {
            audioRecorder.stop();
            audioRecorder = null;
        }

        if (voskManager != null) {
            voskManager.close();
            voskManager = null;
        }

        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
