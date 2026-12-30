package com.rani.ai;

import android.content.Context;
import android.media.AudioAttributes;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;

import java.util.ArrayDeque;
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
    private TextToSpeech tts;
    private volatile boolean ready = false;
    private volatile boolean initialized = false;
    private volatile String voiceStatus = "در حال آماده‌سازی صدای رانی...";
    private volatile String selectedVoiceName = "";
    private volatile String lastPlaybackStatus = "";
    private static final int MAX_PENDING_UTTERANCES = 8;
    private static final class PendingUtterance {
        final String text;
        final Runnable callback;
        PendingUtterance(String text, Runnable callback) {
            this.text = text;
            this.callback = callback;
        }
    }
    private final ArrayDeque<PendingUtterance> pendingQueue = new ArrayDeque<>();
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
                // Sherpa-ONNX's official Persian TTS Engine reports the ISO 639-3
                // language code "fas"; try it after Android's common ISO 639-1 "fa".
                if (result == TextToSpeech.LANG_MISSING_DATA ||
                        result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    result = tts.setLanguage(new Locale("fas"));
                }

                boolean languageAvailable = result != TextToSpeech.LANG_MISSING_DATA
                        && result != TextToSpeech.LANG_NOT_SUPPORTED
                        && result >= TextToSpeech.LANG_AVAILABLE;
                // setLanguage() can succeed even when the only matching voice is network-backed.
                // RANI's offline voice path is ready only after an offline Persian Voice is found
                // and Android accepts it through setVoice().
                ready = languageAvailable && !getPersianVoices().isEmpty();

                if (ready) {
                    Voice selected = chooseInitialPersianVoice();
                    boolean selectedApplied = selected != null && tts.setVoice(selected) != TextToSpeech.ERROR;
                    if (!selectedApplied) {
                        ready = false;
                        voiceStatus = "صدای فارسی آفلاین پیدا شد، اما موتور TTS نتوانست آن را فعال کند؛ متن پاسخ همچنان در گفتگو نمایش داده می‌شود.";
                    } else {
                        selectedVoiceName = selected.getName();
                        boolean male = isMaleVoice(selected);
                        tts.setSpeechRate(0.90f);
                        tts.setPitch(male ? 0.96f : 0.90f);
                        voiceStatus = male
                                ? "صدای فارسی آفلاینی که موتور با برچسب مردانه معرفی کرده انتخاب شد؛ این برچسب به اطلاعات موتور وابسته است."
                                : "صدای فارسی آفلاین آماده است؛ صدای مردانه مشخصی در اطلاعات موتور پیدا نشد.";
                        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                            @Override public void onStart(String id) { }
                            @Override public void onDone(String id) { finishUtterance(id, "پاسخ صوتی با موفقیت پخش شد."); }
                            @Override @SuppressWarnings("deprecation") public void onError(String id) {
                                finishTtsError(id);
                            }
                            @Override public void onError(String id, int errorCode) {
                                finishTtsError(id);
                            }
                            private void finishTtsError(String id) {
                                finishUtterance(id, "پخش صوتی پاسخ با خطا مواجه شد؛ متن پاسخ در گفتگو باقی است.");
                            }
                            @Override public void onStop(String id, boolean interrupted) {
                                finishUtterance(id, "پخش صوتی پاسخ متوقف شد؛ متن پاسخ در گفتگو باقی است.");
                            }
                        });
                    }
                } else {
                    voiceStatus = languageAvailable
                            ? "موتور TTS صدای فارسی آفلاینِ قابل انتخاب ندارد؛ صدای فارسی آفلاین را در موتور گفتار گوشی نصب کن."
                            : "صدای فارسی نصب نیست؛ از تنظیمات تبدیل متن به گفتار، داده فارسی را نصب کن.";
                }
            } catch (Exception e) {
                ready = false;
                voiceStatus = "راه‌اندازی صدای فارسی ناموفق بود";
            }
        } else {
            ready = false;
            voiceStatus = "موتور تبدیل متن به گفتار اندروید در دسترس نیست";
        }

        if (ready) startNextUtterance();
        else drainPendingCallbacks();
    }

    private List<Voice> getPersianVoices() {
        if (tts == null) return Collections.emptyList();
        try {
            Set<Voice> all = tts.getVoices();
            if (all == null) return Collections.emptyList();
            List<Voice> result = new ArrayList<>();
            for (Voice voice : all) {
                if (voice == null || voice.getName() == null || voice.getLocale() == null || voice.isNetworkConnectionRequired()) continue;
                if (isPersianLocale(voice.getLocale())) result.add(voice);
            }
            result.sort(Comparator.comparing(Voice::getName, String.CASE_INSENSITIVE_ORDER));
            return result;
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    // Android engines may expose Persian as ISO 639-1 "fa" or ISO 639-3 "fas"/"per".
    static boolean isPersianLocale(Locale locale) {
        if (locale == null) return false;
        String language = locale.getLanguage();
        return "fa".equalsIgnoreCase(language)
                || "fas".equalsIgnoreCase(language)
                || "per".equalsIgnoreCase(language);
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
        List<String> names = new ArrayList<>();
        for (Voice voice : getPersianVoices()) names.add(voice.getName());
        return names;
    }

    public synchronized String getSelectedVoiceName() { return selectedVoiceName; }

    public synchronized void reloadVoiceSettings() {
        if (!ready || tts == null) return;
        Voice selected = chooseInitialPersianVoice();
        boolean applied = selected != null && tts.setVoice(selected) != TextToSpeech.ERROR;
        if (applied) selectedVoiceName = selected.getName();
        boolean male = applied && isMaleVoice(selected);
        tts.setPitch(male ? 0.96f : 0.90f);
        voiceStatus = male
                ? "صدای فارسی‌ای که موتور با برچسب مردانه معرفی کرده انتخاب شد؛ این برچسب به اطلاعات موتور وابسته است."
                : "صدای فارسی آماده است؛ صدای مردانه آفلاین مشخصی پیدا نشد و زیر و بمی پایین‌تر انتخاب شد.";
    }


    public synchronized boolean setVoiceByName(String name) {
        if (!ready || tts == null || name == null) return false;
        for (Voice voice : getPersianVoices()) {
            if (name.equals(voice.getName())) {
                try {
                    if (tts.setVoice(voice) == TextToSpeech.ERROR) return false;
                    selectedVoiceName = voice.getName();
                    appContext.getSharedPreferences("rani_settings", Context.MODE_PRIVATE)
                            .edit().putString("tts_voice_name", selectedVoiceName).apply();
                    tts.setPitch(isMaleVoice(voice) ? 0.96f : 0.90f);
                    voiceStatus = isMaleVoice(voice)
                            ? "صدای فارسی‌ای که موتور با برچسب مردانه معرفی کرده انتخاب شد؛ این برچسب به اطلاعات موتور وابسته است."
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

    static boolean shouldCompleteCallbackImmediately(boolean speechEnabled, boolean ready,
                                                       boolean engineAvailable, String text) {
        return !speechEnabled || !ready || !engineAvailable || text == null || text.trim().isEmpty();
    }

    public synchronized void speak(String text, Runnable onDone) {
        boolean speechEnabled = appContext.getSharedPreferences("rani_settings", Context.MODE_PRIVATE)
                .getBoolean("speech_enabled", true);
        // Never hold a device action behind a TTS callback when Persian speech is unavailable.
        // In particular, outgoing calls must still dispatch when the offline voice is not ready.
        if (shouldCompleteCallbackImmediately(speechEnabled, ready, tts != null, text)) {
            if (onDone != null) onDone.run();
            return;
        }
        if (pendingQueue.size() >= MAX_PENDING_UTTERANCES) {
            voiceStatus = "صف گفتار پر است؛ درخواست تازه پذیرفته نشد.";
            if (onDone != null) onDone.run();
            return;
        }
        pendingQueue.addLast(new PendingUtterance(text, onDone));
        startNextUtterance();
    }

    /** Starts exactly one utterance; later requests wait until its callback completes. */
    private synchronized void startNextUtterance() {
        if (!initialized || !ready || tts == null || activeId != null || pendingQueue.isEmpty()) return;
        PendingUtterance next = pendingQueue.removeFirst();
        String id = "RANI_" + (++utteranceId);
        activeId = id;
        activeCallback = next.callback;
        lastPlaybackStatus = "";
        float volume = appContext.getSharedPreferences("rani_settings", Context.MODE_PRIVATE)
                .getFloat("tts_volume", 1.0f);
        volume = Math.max(0.1f, Math.min(1.0f, volume));
        Bundle params = new Bundle();
        params.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume);
        int result = tts.speak(next.text, TextToSpeech.QUEUE_FLUSH, params, id);
        if (result == TextToSpeech.ERROR) finishUtterance(id, "موتور TTS نتوانست این پاسخ را پخش کند؛ متن پاسخ در گفتگو باقی است.");
    }

    private void finishUtterance(String id, String playbackStatus) {
        Runnable callback = null;
        synchronized (this) {
            if (id != null && id.equals(activeId)) {
                callback = activeCallback;
                activeCallback = null;
                activeId = null;
                if (playbackStatus != null) lastPlaybackStatus = playbackStatus;
            }
        }
        if (callback != null) callback.run();
        startNextUtterance();
    }

    private void drainPendingCallbacks() {
        List<Runnable> callbacks = new ArrayList<>();
        synchronized (this) {
            while (!pendingQueue.isEmpty()) {
                Runnable callback = pendingQueue.removeFirst().callback;
                if (callback != null) callbacks.add(callback);
            }
        }
        for (Runnable callback : callbacks) callback.run();
    }

    public boolean isReady() { return ready; }
    public String getVoiceStatus() {
        String playback = lastPlaybackStatus;
        return playback == null || playback.isEmpty() ? voiceStatus : voiceStatus + "\n" + playback;
    }

    public void stop() {
        TextToSpeech engine = tts;
        String id;
        List<Runnable> callbacks = new ArrayList<>();
        synchronized (this) {
            id = activeId;
            while (!pendingQueue.isEmpty()) {
                Runnable callback = pendingQueue.removeFirst().callback;
                if (callback != null) callbacks.add(callback);
            }
        }
        if (engine != null) engine.stop();
        if (id != null) finishUtterance(id, "پخش صوتی پاسخ متوقف شد؛ متن پاسخ در گفتگو باقی است.");
        for (Runnable callback : callbacks) callback.run();
    }

    public synchronized void shutdown() {
        TextToSpeech engine = tts;
        tts = null;
        ready = false;
        initialized = true;
        if (engine != null) {
            engine.stop();
            engine.shutdown();
        }
        while (!pendingQueue.isEmpty()) {
            PendingUtterance item = pendingQueue.removeFirst();
            if (item.callback != null) item.callback.run();
        }
        activeCallback = null;
        activeId = null;
    }
}
