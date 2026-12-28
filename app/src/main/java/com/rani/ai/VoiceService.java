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
    public static final String ACTION_CHAT_PARTIAL = "com.rani.ai.action.CHAT_PARTIAL";
    public static final String ACTION_CHAT_HISTORY_UPDATED = "com.rani.ai.action.CHAT_HISTORY_UPDATED";
    public static final String ACTION_END_TURN = "com.rani.ai.action.END_TURN";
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
    private static volatile boolean serviceRunning = false;
    public static boolean isRunning() { return serviceRunning; }
    private volatile boolean wakeWordDetected = false;
    private volatile boolean listeningForCommand = false;
    private volatile boolean commandHandled = false;
    private volatile boolean speechDetectedDuringCommand = false;
    private final StringBuilder pendingTurn = new StringBuilder();
    private volatile String pendingTurnSnapshot = "";
    private volatile String currentPartialText = "";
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
                raniTTS.reloadVoiceSettings();
                updateNotification("تنظیمات صدای پاسخ به‌روز شد");
            } else {
                stopSelf();
            }
            return START_NOT_STICKY;
        }
        if (serviceRunning) return START_STICKY;
        startForeground(NOTIFICATION_ID, createNotification("در حال آماده‌سازی رانی آفلاین..."));
        acquireWakeLock();
        serviceRunning = true;
        getSharedPreferences("rani_settings", MODE_PRIVATE).edit()
                .putBoolean("assistant_enabled", true)
                .putBoolean("speech_engine_loaded", false)
                .apply();
        broadcastServiceState();
        new Thread(() -> {
                try {
                    speechManager = new HybridSpeechManager();
                    updateNotification("در حال بارگذاری مدل گفتار بسته‌بندی‌شده...");
                    boolean loaded = speechManager.loadModel(getApplicationContext());
                    if (!serviceRunning) return;
                    if (!loaded) {
                        String installError = BundledModelInstaller.getLastErrorMessage();
                        updateNotification(installError == null || installError.trim().isEmpty()
                                ? "مدل گفتار بسته‌بندی‌شده بارگذاری نشد؛ نصب برنامه را بررسی کن"
                                : installError);
                        stopSelf();
                        return;
                    }
                    getSharedPreferences("rani_settings", MODE_PRIVATE).edit()
                            .putBoolean("speech_engine_loaded", true)
                            .apply();
                    broadcastServiceState();
                    audioRecorder = new AudioRecorder();
                    if (!startRecorder()) {
                        updateNotification("میکروفون فعال نشد؛ مجوز را بررسی کن");
                        stopSelf();
                        return;
                    }
                    updateNotification("رانی آماده است؛ مدل گفتار فارسی فعال است");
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
        });
        return started;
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
        pendingTurn.setLength(0);
        String initial = initialText == null ? "" : IntentNormalizer.normalize(initialText).trim();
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
        if (pendingTurn.length() == 0) {
            ChatMessageStore.append(this, "user", "[گفتار دریافت شد، اما متن قابل تشخیص نبود]");
        }
        respondAndResume("متوجه نشدم؛ واضح‌تر ادامه بده یا اگر صحبتت تمام شده بگو «تموم شد».");
    }

    private void acceptSpeechSegment(String text, String resultJson) {
        if (!serviceRunning) return;
        currentPartialText = "";
        boolean endRequested = appendTurnSegment(text, resultJson);
        if (endRequested) { finalizeCurrentTurn(); return; }
        commandHandled = false;
        speechDetectedDuringCommand = false;
        listeningForCommand = true;
        broadcastChatPartial(pendingTurnSnapshot);
        updateNotification("در حال شنیدن؛ برای پایان صحبت «تموم شد» را بگو");
    }

    private boolean appendTurnSegment(String text, String resultJson) {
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
            return;
        }
        pendingTurn.setLength(0);
        pendingTurnSnapshot = "";

        commandHandled = true;
        speechDetectedDuringCommand = false;
        listeningForCommand = false;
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
            String answer = OfflineBrain.respond(this, command);
            mainHandler.post(() -> {
                if (serviceRunning) respondAndResume(answer);
            });
        }, "RaniVoiceBrain").start();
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
        wakeWordDetected = false;
        listeningForCommand = false;
        getSharedPreferences("rani_settings", MODE_PRIVATE).edit()
                .putBoolean("assistant_enabled", false)
                .putBoolean("speech_engine_loaded", false)
                .apply();
        broadcastServiceState();
        mainHandler.removeCallbacksAndMessages(null);
        pendingTurn.setLength(0);
        pendingTurnSnapshot = "";

        clearChatDraft();
        stopRecorder();
        releaseWakeLock();
        if (raniTTS != null) { raniTTS.shutdown(); raniTTS = null; }
        if (speechManager != null) { speechManager.close(); speechManager = null; }
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}