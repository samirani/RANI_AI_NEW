package com.rani.ai;

import android.content.Context;
import android.media.AudioAttributes;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Persian speech output for RANI.
 * Selects an installed Persian male voice when the engine exposes one.
 * Actual loudness remains bounded by Android's system volume.
 */
public class RaniTTS implements TextToSpeech.OnInitListener {
    private final Context appContext;
    private final RaniNeuralTTS neuralTts;
    private TextToSpeech tts;
    private volatile boolean ready = false;
    private volatile boolean initialized = false;
    private volatile String voiceStatus = "در حال آماده‌سازی صدای رانی...";
    private volatile String selectedVoiceName = "";
    private String pendingText;
    private Runnable pendingCallback;
    private Runnable activeCallback;
    private String activeId;
    private int utteranceId = 0;

    public RaniTTS(Context context) {
        appContext = context.getApplicationContext();
        neuralTts = new RaniNeuralTTS(appContext);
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

                boolean languageAvailable = result != TextToSpeech.LANG_MISSING_DATA
                        && result != TextToSpeech.LANG_NOT_SUPPORTED
                        && result >= TextToSpeech.LANG_AVAILABLE;

                if (languageAvailable) {
                    Voice selected = chooseInitialPersianVoice();
                    boolean selectedApplied = selected != null && tts.setVoice(selected) != TextToSpeech.ERROR;
                    // Never let the system silently fall back to a network voice.
                    ready = selectedApplied && !selected.isNetworkConnectionRequired();
                    if (ready) {
                        selectedVoiceName = selected.getName();
                        boolean male = isMaleVoice(selected);
                        tts.setSpeechRate(0.90f);
                        tts.setPitch(male ? 0.96f : 0.90f);
                        voiceStatus = male
                                ? "صدای جایگزین فارسی مردانه و آفلاین آماده است."
                                : "صدای جایگزین فارسی آفلاین آماده است.";
                        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                            @Override public void onStart(String id) { }
                            @Override public void onDone(String id) { finishUtterance(id); }
                            @Override public void onError(String id) { finishUtterance(id); }
                            @Override public void onStop(String id, boolean interrupted) {
                                finishUtterance(id);
                            }
                        });
                    } else {
                        voiceStatus = "صدای جایگزین فارسی آفلاین نصب نیست؛ رانی فقط از موتور عصبی بسته‌بندی‌شده استفاده می‌کند.";
                    }
                } else {
                    ready = false;
                    voiceStatus = "صدای فارسی آفلاین در موتور جایگزین موجود نیست.";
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

    private List<Voice> getPersianVoices() {
        if (tts == null) return Collections.emptyList();
        try {
            Set<Voice> all = tts.getVoices();
            if (all == null) return Collections.emptyList();
            List<Voice> result = new ArrayList<>();
            for (Voice voice : all) {
                if (voice == null || voice.getName() == null || voice.getLocale() == null || voice.isNetworkConnectionRequired()) continue;
                if ("fa".equalsIgnoreCase(voice.getLocale().getLanguage())) result.add(voice);
            }
            result.sort(Comparator.comparing(Voice::getName, String.CASE_INSENSITIVE_ORDER));
            return result;
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    private Voice chooseInitialPersianVoice() {
        List<Voice> voices = getPersianVoices();
        if (voices.isEmpty()) return null;
        String saved = appContext.getSharedPreferences("rani_settings", Context.MODE_PRIVATE)
                .getString("tts_voice_name", "");
        if (saved != null && !saved.isEmpty()) {
            for (Voice voice : voices) if (saved.equals(voice.getName())) return voice;
        }
        for (Voice voice : voices) if (isMaleVoice(voice)) return voice;
        return voices.get(0);
    }

    private boolean isMaleVoice(Voice voice) {
        if (voice == null) return false;
        String name = voice.getName() == null ? "" : voice.getName().toLowerCase(Locale.ROOT);
        if (name.contains("female")) return false;
        if (name.startsWith("male") || name.endsWith("-male") || name.endsWith("_male")
                || name.contains("-male-") || name.contains("_male_")) return true;
        try {
            Set<String> features = voice.getFeatures();
            if (features != null) {
                for (String feature : features) {
                    if (feature != null && ("male".equalsIgnoreCase(feature)
                            || "gender=male".equalsIgnoreCase(feature))) return true;
                }
            }
        } catch (Exception ignored) { }
        return false;
    }

    public synchronized List<String> getAvailablePersianVoiceNames() {
        if (neuralTts.isReady() || (neuralTts.isAvailable() && neuralTts.isInitializing())) {
            return Collections.singletonList(neuralTts.getVoiceName());
        }
        List<String> names = new ArrayList<>();
        for (Voice voice : getPersianVoices()) names.add(voice.getName());
        return names;
    }

    public synchronized String getSelectedVoiceName() {
        return neuralTts.isReady() ? neuralTts.getVoiceName() : selectedVoiceName;
    }

    public synchronized void reloadVoiceSettings() {
        if (neuralTts.isReady()) return;
        if (!ready || tts == null) return;
        Voice selected = chooseInitialPersianVoice();
        boolean applied = selected != null && tts.setVoice(selected) != TextToSpeech.ERROR;
        if (applied) selectedVoiceName = selected.getName();
        boolean male = applied && isMaleVoice(selected);
        tts.setPitch(male ? 0.96f : 0.90f);
        voiceStatus = male
                ? "صدای فارسی مردانه انتخاب شد؛ بلندی خروجی روی حداکثر مجاز TTS است."
                : "صدای فارسی آماده است؛ صدای مردانه آفلاین مشخصی پیدا نشد و زیر و بمی پایین‌تر انتخاب شد.";
    }


    public synchronized boolean setVoiceByName(String name) {
        if (name == null) return false;
        if (name.equals(neuralTts.getVoiceName())) return neuralTts.isReady() || neuralTts.isInitializing();
        if (!ready || tts == null) return false;
        for (Voice voice : getPersianVoices()) {
            if (name.equals(voice.getName())) {
                try {
                    if (tts.setVoice(voice) == TextToSpeech.ERROR) return false;
                    selectedVoiceName = voice.getName();
                    appContext.getSharedPreferences("rani_settings", Context.MODE_PRIVATE)
                            .edit().putString("tts_voice_name", selectedVoiceName).apply();
                    tts.setPitch(isMaleVoice(voice) ? 0.96f : 0.90f);
                    voiceStatus = isMaleVoice(voice)
                            ? "صدای فارسی مردانه انتخاب شد؛ بلندی خروجی روی حداکثر مجاز TTS است."
                            : "صدای فارسی انتخاب شد؛ برای صدای مردانه، یک صدای مردانه نصب‌شده را انتخاب کن.";
                    return true;
                } catch (Exception e) {
                    return false;
                }
            }
        }
        return false;
    }

    public synchronized void speak(String text) { speak(text, null); }

    public synchronized void speak(String text, Runnable onDone) {
        boolean speechEnabled = appContext.getSharedPreferences("rani_settings", Context.MODE_PRIVATE)
                .getBoolean("speech_enabled", true);
        if (!speechEnabled || text == null || text.trim().isEmpty()) {
            if (onDone != null) onDone.run();
            return;
        }
        if (neuralTts.isReady() || (neuralTts.isAvailable() && neuralTts.isInitializing())) {
            neuralTts.speak(text, onDone);
            return;
        }
        if (tts == null) {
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
        float volume = appContext.getSharedPreferences("rani_settings", Context.MODE_PRIVATE)
                .getFloat("tts_volume", 1.0f);
        volume = Math.max(0.1f, Math.min(1.0f, volume));
        Bundle params = new Bundle();
        params.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume);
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

    public boolean isReady() { return neuralTts.isReady() || ready; }
    public String getVoiceStatus() {
        if (neuralTts.isReady() || (neuralTts.isAvailable() && neuralTts.isInitializing())) {
            return neuralTts.getStatus();
        }
        return voiceStatus;
    }

    public void stop() {
        neuralTts.stop();
        TextToSpeech engine = tts;
        if (engine != null) engine.stop();
        String id;
        synchronized (this) { id = activeId; }
        if (id != null) finishUtterance(id);
    }

    public synchronized void shutdown() {
        neuralTts.shutdown();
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
