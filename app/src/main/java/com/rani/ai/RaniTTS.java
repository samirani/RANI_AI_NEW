
package com.rani.ai;

import android.content.Context;
import android.speech.tts.TextToSpeech;
import java.util.Locale;

public class RaniTTS implements TextToSpeech.OnInitListener {

    private TextToSpeech tts;
    private boolean ready = false;

    public RaniTTS(Context context) {
        tts = new TextToSpeech(
                context.getApplicationContext(), this
        );
    }

    @Override
    public void onInit(int status) {
        if (status == TextToSpeech.SUCCESS) {
            int result = tts.setLanguage(
                    new Locale("fa", "IR")
            );

            ready = result != TextToSpeech.LANG_MISSING_DATA
                    && result != TextToSpeech.LANG_NOT_SUPPORTED;

            tts.setSpeechRate(0.9f);
            tts.setPitch(1.0f);
        }
    }

    public void speak(String text) {
        if (ready && tts != null) {
            tts.speak(
                    text,
                    TextToSpeech.QUEUE_FLUSH,
                    null,
                    "RANI_SPEECH"
            );
        }
    }

    public boolean isReady() {
        return ready;
    }

    public void stop() {
        if (tts != null) {
            tts.stop();
        }
    }

    public void shutdown() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
            tts = null;
            ready = false;
        }
    }
}
