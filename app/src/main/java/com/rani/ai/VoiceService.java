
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

    private final Handler mainHandler =
            new Handler(Looper.getMainLooper());

    private volatile boolean serviceRunning = false;
    private volatile boolean wakeWordDetected = false;
    private volatile boolean commandHandled = false;

    private Thread startupThread;
    private long lastNotificationUpdate = 0;

    @Override
    public void onCreate() {
        super.onCreate();

        notificationManager =
                getSystemService(NotificationManager.class);

        createNotificationChannel();

        wakeWordManager = new WakeWordManager();
        raniTTS = new RaniTTS(this);
    }

    @Override
    public int onStartCommand(
            Intent intent, int flags, int startId) {

        startForeground(
                NOTIFICATION_ID,
                createNotification("در حال آماده‌سازی رانی...")
        );

        if (!serviceRunning) {
            serviceRunning = true;

            startupThread = new Thread(() -> {
                try {
                    voskManager = new VoskManager();

                    updateNotification(
                            "در حال بارگذاری مدل فارسی..."
                    );

                    boolean loaded = voskManager.loadModel(
                            getApplicationContext()
                    );

                    if (!serviceRunning) return;

                    if (!loaded) {
                        updateNotification(
                                "خطا در بارگذاری مدل Vosk"
                        );
                        stopSelf();
                        return;
                    }

                    audioRecorder = new AudioRecorder();

                    if (!startRecorder()) {
                        updateNotification(
                                "خطا در فعال‌سازی میکروفون"
                        );
                        stopSelf();
                        return;
                    }

                    Log.d(TAG, "RANI voice recognition started");

                    updateNotification(
                            "رانی آماده شنیدن سلام رانی است"
                    );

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

        if (!serviceRunning || voskManager == null) {
            return false;
        }

        if (audioRecorder == null) {
            audioRecorder = new AudioRecorder();
        }

        return audioRecorder.start((data, length) -> {

            if (!serviceRunning || voskManager == null) {
                return;
            }

            String result =
                    voskManager.processAudio(data, length);

            if (result == null || result.isEmpty()) {
                return;
            }

            Log.d(TAG, "VOSK RESULT: " + result);

            if (!wakeWordDetected) {

                if (wakeWordManager.processResult(result)) {

                    wakeWordDetected = true;
                    commandHandled = false;

                    Log.d(TAG, "WAKE WORD DETECTED");

                    mainHandler.post(
                            this::beginCommandListening
                    );

                    return;
                }

                long now = System.currentTimeMillis();

                if (now - lastNotificationUpdate > 1500) {
                    lastNotificationUpdate = now;

                    String recognized =
                            extractRecognizedText(result);

                    if (!recognized.isEmpty()) {
                        updateNotification(
                                "رانی می‌شنود: " + recognized
                        );
                    }
                }

            } else {

                String finalText =
                        extractFinalText(result);

                if (!finalText.isEmpty() && !commandHandled) {

                    commandHandled = true;

                    mainHandler.post(
                            () -> handleCommand(finalText)
                    );
                }
            }
        });
    }

    private void beginCommandListening() {

        if (!serviceRunning) return;

        stopRecorder();

        if (voskManager != null) {
            voskManager.resetRecognizer();
        }

        updateNotification("رانی: جانم، بگو ❤️");

        raniTTS.speak("جانم، بگو", () -> {

            mainHandler.post(() -> {

                if (!serviceRunning) return;

                if (voskManager != null) {
                    voskManager.resetRecognizer();
                }

                updateNotification(
                        "رانی منتظر فرمان توست..."
                );

                if (!startRecorder()) {
                    updateNotification(
                            "خطا در شروع شنیدن فرمان"
                    );
                }
            });
        });
    }

    private void handleCommand(String command) {

        if (!serviceRunning) return;

        stopRecorder();

        if (voskManager != null) {
            voskManager.resetRecognizer();
        }

        Log.d(TAG, "COMMAND RECEIVED: " + command);

        updateNotification(
                "فرمان دریافت شد: " + command
        );

        raniTTS.speak(
                "فرمانت رو شنیدم",
                () -> mainHandler.post(() -> {

                    if (!serviceRunning) return;

                    if (voskManager != null) {
                        voskManager.resetRecognizer();
                    }

                    wakeWordManager.reset();
                    wakeWordDetected = false;
                    commandHandled = false;

                    updateNotification(
                            "رانی آماده شنیدن سلام رانی است"
                    );

                    if (!startRecorder()) {
                        updateNotification(
                                "خطا در فعال‌سازی دوباره میکروفون"
                        );
                    }
                })
        );
    }

    private String extractFinalText(String json) {
        try {
            JSONObject object = new JSONObject(json);
            return object.optString("text", "").trim();
        } catch (Exception e) {
            return "";
        }
    }

    private String extractRecognizedText(String json) {
        try {
            JSONObject object = new JSONObject(json);

            String text = object.optString("partial", "");

            if (text.isEmpty()) {
                text = object.optString("text", "");
            }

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

            channel.setDescription(
                    "سرویس دستیار صوتی رانی"
            );

            notificationManager.createNotificationChannel(
                    channel
            );
        }
    }

    private Notification createNotification(String message) {

        Notification.Builder builder;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(
                    this, CHANNEL_ID
            );
        } else {
            builder = new Notification.Builder(this);
        }

        return builder
                .setContentTitle("RANI AI")
                .setContentText(message)
                .setStyle(
                        new Notification.BigTextStyle()
                                .bigText(message)
                )
                .setSmallIcon(
                        android.R.drawable.ic_btn_speak_now
                )
                .setOngoing(true)
                .build();
    }

    @Override
    public void onDestroy() {

        serviceRunning = false;

        mainHandler.removeCallbacksAndMessages(null);

        stopRecorder();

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

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
