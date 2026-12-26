package com.rani.ai;

import android.content.Context;

/**
 * Persian speech output backed by the bundled, fully offline Piper voice.
 */
public class RaniTTS {
    private final PiperOfflineSpeaker speaker;

    public RaniTTS(Context context) {
        speaker = new PiperOfflineSpeaker(context);
    }

    public void speak(String text) {
        speak(text, null);
    }

    public void speak(String text, Runnable onDone) {
        speaker.speak(text, onDone);
    }

    public boolean isReady() {
        return speaker.isReady();
    }

    public String getVoiceStatus() {
        return speaker.getStatus();
    }

    public void stop() {
        speaker.stop();
    }

    public void shutdown() {
        speaker.shutdown();
    }
}
