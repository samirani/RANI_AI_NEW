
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

    private volatile boolean serviceRunning = false;
    private volatile boolean wakeWordDetected = false;

    private Thread startupThread;

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        wakeWordManager = new WakeWordManager();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {

        startForeground(NOTIFICATION_ID, createNotification());

        if (!serviceRunning) {
            serviceRunning = true;

            startupThread = new Thread(() -> {
                try {
                    voskManager = new VoskManager();

                    Log.d(TAG, "Loading Persian Vosk model...");

                    boolean loaded = voskManager.loadModel(
                            getApplicationContext()
                    );

                    if (!serviceRunning) return;

                    if (!loaded) {
                        Log.e(TAG, "Vosk model loading failed");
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

                                if (!wakeWordDetected &&
                                        wakeWordManager.processResult(result)) {

                                    wakeWordDetected = true;

                                    Log.d(TAG,
                                            "WAKE WORD DETECTED: SALAM RANI");

                                    Log.d(TAG,
                                            "RANI conversation mode activated");
                                }
                            }
                    );

                    if (!started) {
                        Log.e(TAG, "Microphone recording failed");
                        stopSelf();
                        return;
                    }

                    Log.d(TAG,
                            "RANI voice recognition started");

                } catch (Exception e) {
                    Log.e(TAG, "Voice service error", e);
                    stopSelf();
                }
            }, "RaniStartup");

            startupThread.start();
        }

        return START_STICKY;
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

            NotificationManager manager =
                    getSystemService(NotificationManager.class);

            manager.createNotificationChannel(channel);
        }
    }

    private Notification createNotification() {

        Notification.Builder builder;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(this, CHANNEL_ID);
        } else {
            builder = new Notification.Builder(this);
        }

        return builder
                .setContentTitle("RANI AI")
                .setContentText("رانی آماده شنیدن عبارت سلام رانی است")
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
