package com.rani.ai;

import android.content.Context;
import android.media.AudioAttributes;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import java.util.Locale;

/**
 * Persian speech output for RANI.
 * Uses the Android TTS engine installed on the device; Persian voice data
 * must be installed in that engine for native Persian pronunciation.
 */
public class RaniTTS implements TextToSpeech.OnInitListener {
    private final Context appContext;
    private TextToSpeech tts;
    private volatile boolean ready = false;
    private volatile boolean initialized = false;
    private volatile String voiceStatus = "در حال آماده‌سازی صدای رانی...";
    private String pendingText;
    private Runnable pendingCallback;
    private Runnable activeCallback;
    private String activeId;
    private int utteranceId = 0;

    public RaniTTS(Context context) {
        appContext = context.getApplicationContext();
        tts = new TextToSpeech(appContext, this);
    }

    @Override
    public synchronized void onInit(int status) {
        initialized = true;
        if (status == TextToSpeech.SUCCESS && tts != null) {
            try {
                tts.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build());

                int result = tts.setLanguage(new Locale("fa", "IR"));
                if (result == TextToSpeech.LANG_MISSING_DATA ||
                        result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    result = tts.setLanguage(new Locale("fa"));
                }

                ready = result != TextToSpeech.LANG_MISSING_DATA
                        && result != TextToSpeech.LANG_NOT_SUPPORTED
                        && result >= TextToSpeech.LANG_AVAILABLE;

                if (ready) {
                    tts.setSpeechRate(0.88f);
                    tts.setPitch(1.02f);
                    voiceStatus = "صدای فارسی رانی آماده است";
                    tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                        @Override public void onStart(String id) { }
                        @Override public void onDone(String id) { finishUtterance(id); }
                        @Override public void onError(String id) { finishUtterance(id); }
                        @Override public void onStop(String id, boolean interrupted) {
                            finishUtterance(id);
                        }
                    });
                } else {
                    voiceStatus = "صدای فارسی نصب نیست؛ از تنظیمات تبدیل متن به گفتار، داده فارسی را نصب کن";
                }
            } catch (Exception e) {
                ready = false;
                voiceStatus = "راه‌اندازی صدای فارسی ناموفق بود";
            }
        } else {
            ready = false;
            voiceStatus = "موتور تبدیل متن به گفتار اندروید در دسترس نیست";
        }

        if (pendingText != null) {
            String text = pendingText;
            Runnable callback = pendingCallback;
            pendingText = null;
            pendingCallback = null;
            if (ready) speakNow(text, callback);
            else if (callback != null) callback.run();
        }
    }

    public synchronized void speak(String text) { speak(text, null); }

    public synchronized void speak(String text, Runnable onDone) {
        boolean speechEnabled = appContext.getSharedPreferences("rani_settings", Context.MODE_PRIVATE)
                .getBoolean("speech_enabled", true);
        if (!speechEnabled || text == null || text.trim().isEmpty() || tts == null) {
            if (onDone != null) onDone.run();
            return;
        }
        if (!initialized) {
            pendingText = text;
            pendingCallback = onDone;
            return;
        }
        if (!ready) {
            if (onDone != null) onDone.run();
            return;
        }
        speakNow(text, onDone);
    }

    private synchronized void speakNow(String text, Runnable onDone) {
        if (tts == null || !ready) {
            if (onDone != null) onDone.run();
            return;
        }
        String id = "RANI_" + (++utteranceId);
        activeId = id;
        activeCallback = onDone;
        Bundle params = new Bundle();
        params.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f);
        int result = tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, id);
        if (result == TextToSpeech.ERROR) finishUtterance(id);
    }

    private void finishUtterance(String id) {
        Runnable callback = null;
        synchronized (this) {
            if (id != null && id.equals(activeId)) {
                callback = activeCallback;
                activeCallback = null;
                activeId = null;
            }
        }
        if (callback != null) callback.run();
    }

    public boolean isReady() { return ready; }
    public String getVoiceStatus() { return voiceStatus; }

    public void stop() {
        TextToSpeech engine = tts;
        if (engine != null) engine.stop();
        String id;
        synchronized (this) { id = activeId; }
        if (id != null) finishUtterance(id);
    }

    public synchronized void shutdown() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
            tts = null;
        }
        ready = false;
        initialized = true;
        pendingText = null;
        pendingCallback = null;
        activeCallback = null;
        activeId = null;
    }
}
