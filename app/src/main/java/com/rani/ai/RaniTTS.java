
package com.rani.ai;

import android.content.Context;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import java.util.Locale;

public class RaniTTS implements TextToSpeech.OnInitListener {

    private TextToSpeech tts;
    private boolean ready = false;
    private boolean initialized = false;

    private String pendingText;
    private Runnable pendingCallback;
    private int utteranceId = 0;

    public RaniTTS(Context context) {
        tts = new TextToSpeech(
                context.getApplicationContext(), this
        );

        tts.setOnUtteranceProgressListener(
                new UtteranceProgressListener() {

            @Override
            public void onStart(String id) {
            }

            @Override
            public void onDone(String id) {
                Runnable callback = pendingCallbackFor(id);
                if (callback != null) {
                    callback.run();
                }
            }

            @Override
            public void onError(String id) {
                Runnable callback = pendingCallbackFor(id);
                if (callback != null) {
                    callback.run();
                }
            }
        });
    }

    private Runnable activeCallback;
    private String activeId;

    private synchronized Runnable pendingCallbackFor(String id) {
        if (id != null && id.equals(activeId)) {
            Runnable callback = activeCallback;
            activeCallback = null;
            activeId = null;
            return callback;
        }
        return null;
    }

    @Override
    public synchronized void onInit(int status) {
        initialized = true;

        if (status == TextToSpeech.SUCCESS && tts != null) {
            int result = tts.setLanguage(new Locale("fa", "IR"));
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                result = tts.setLanguage(new Locale("fa"));
            }

            ready = result != TextToSpeech.LANG_MISSING_DATA
                    && result != TextToSpeech.LANG_NOT_SUPPORTED;

            tts.setSpeechRate(0.9f);
            tts.setPitch(1.0f);
        }

        if (pendingText != null) {
            String text = pendingText;
            Runnable callback = pendingCallback;

            pendingText = null;
            pendingCallback = null;

            if (ready) {
                speakNow(text, callback);
            } else if (callback != null) {
                callback.run();
            }
        }
    }

    public synchronized void speak(String text) {
        speak(text, null);
    }

    public synchronized void speak(
            String text, Runnable onDone) {

        if (tts == null || text == null || text.trim().isEmpty()) {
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

    private synchronized void speakNow(
            String text, Runnable onDone) {

        if (tts == null || !ready) {
            if (onDone != null) onDone.run();
            return;
        }

        String id = "RANI_" + (++utteranceId);

        activeId = id;
        activeCallback = onDone;

        int result = tts.speak(
                text,
                TextToSpeech.QUEUE_FLUSH,
                null,
                id
        );

        if (result == TextToSpeech.ERROR) {
            Runnable callback = pendingCallbackFor(id);
            if (callback != null) callback.run();
        }
    }

    public boolean isReady() {
        return ready;
    }

    public void stop() {
        if (tts != null) {
            tts.stop();

            Runnable callback;
            synchronized (this) {
                callback = activeCallback;
                activeCallback = null;
                activeId = null;
            }

            if (callback != null) callback.run();
        }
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
