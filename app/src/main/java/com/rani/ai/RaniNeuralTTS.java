package com.rani.ai;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.k2fsa.sherpa.onnx.OfflineTts;
import com.k2fsa.sherpa.onnx.OfflineTtsCallback;
import com.k2fsa.sherpa.onnx.OfflineTtsConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig;
import com.k2fsa.sherpa.onnx.GenerationConfig;
import com.github.csukuangfj.piper.phonemize.PiperPhonemizeKt;
import com.github.csukuangfj.piper.phonemize.PiperPhonemizeResult;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Fully offline Persian neural TTS using the already bundled Sherpa-ONNX runtime
 * and the pinned Piper fa_IR-reza_ibrahim-medium model. No Android/network TTS service.
 */
public final class RaniNeuralTTS {
    private static final String TAG = "RaniNeuralTTS";
    private static final String ASSET_ROOT = "tts";
    private static final String MODEL_FILE = "model_fa.onnx";
    private static final String TOKENS_FILE = "tokens_fa.txt";
    private static final String ESPEAK_DIR = "espeak-ng-data";
    private static final int MODEL_ASSET_VERSION = 1;
    private static final Object ASSET_LOCK = new Object();
    private static final Object ENGINE_LOCK = new Object();
    private static final Object PHONEMIZER_LOCK = new Object();
    private static boolean sharedPhonemizerReady = false;
    private static OfflineTts sharedEngine;
    private static int sharedEngineReferences = 0;

    private final Context appContext;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "RaniPersianTTS");
        thread.setPriority(Thread.NORM_PRIORITY - 1);
        return thread;
    });
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final AtomicInteger requestGeneration = new AtomicInteger(0);
    private final AtomicBoolean stopRequested = new AtomicBoolean(false);
    private final Object audioLock = new Object();

    private volatile OfflineTts engine;
    private volatile AudioTrack activeTrack;
    private volatile boolean ready = false;
    private volatile boolean available = false;
    private volatile boolean initializationFinished = false;
    private volatile boolean closed = false;
    private volatile String status = "در حال آماده‌سازی موتور عصبی فارسی رانی...";
    private boolean engineLease = false;

    public RaniNeuralTTS(Context context) {
        appContext = context.getApplicationContext();
        worker.execute(this::initialize);
    }

    private void initialize() {
        try {
            File modelDir = appContext.getFilesDir();
            File model = new File(modelDir, MODEL_FILE);
            File tokens = new File(modelDir, TOKENS_FILE);
            File espeak = new File(modelDir, ESPEAK_DIR);
            synchronized (ASSET_LOCK) { ensureAssets(model, tokens, espeak); }
            if (closed) return;
            if (!model.isFile() || model.length() < 1024L * 1024L
                    || !tokens.isFile() || tokens.length() == 0L
                    || !espeak.isDirectory()) {
                status = "مدل عصبی فارسی در بسته برنامه پیدا نشد؛ موتور جایگزین آفلاین بررسی می‌شود.";
                return;
            }
            available = true;

            synchronized (PHONEMIZER_LOCK) {
                if (!sharedPhonemizerReady) {
                    int phonemizerStatus = PiperPhonemizeKt.piperPhonemizeInitialize(espeak.getAbsolutePath());
                    if (phonemizerStatus < 0) {
                        throw new IllegalStateException("Persian Piper phonemizer initialization failed");
                    }
                    sharedPhonemizerReady = true;
                }
            }

            OfflineTtsVitsModelConfig vits = OfflineTtsVitsModelConfig.builder()
                    .setModel(model.getAbsolutePath())
                    .setTokens(tokens.getAbsolutePath())
                    .setLexicon("")
                    .setNoiseScale(0.5f)
                    .setNoiseScaleW(0.333f)
                    .setLengthScale(1.0f)
                    .build();

            int threads = Math.max(1, Math.min(3,
                    Runtime.getRuntime().availableProcessors() / 2));
            OfflineTtsModelConfig modelConfig = OfflineTtsModelConfig.builder()
                    .setVits(vits)
                    .setNumThreads(threads)
                    .setDebug(false)
                    .setProvider("cpu")
                    .build();

            OfflineTtsConfig ttsConfig = OfflineTtsConfig.builder()
                    .setModel(modelConfig)
                    .setMaxNumSentences(1)
                    .build();

            synchronized (ENGINE_LOCK) {
                if (closed) return;
                if (sharedEngine == null) sharedEngine = new OfflineTts(ttsConfig);
                sharedEngineReferences++;
                engineLease = true;
                engine = sharedEngine;
                ready = true;
                status = "موتور عصبی فارسی آفلاین آماده است؛ صدای مردانهٔ رضا ابراهیم فعال شد.";
                Log.i(TAG, "Offline Persian Piper TTS ready; sampleRate=" + sharedEngine.getSampleRate()
                        + ", threads=" + threads + ", sharedReferences=" + sharedEngineReferences);
            }
        } catch (Throwable error) {
            ready = false;
            status = "راه‌اندازی موتور عصبی فارسی ناموفق بود؛ موتور جایگزین آفلاین بررسی می‌شود.";
            Log.e(TAG, "Could not initialize offline Persian TTS", error);
        } finally {
            initializationFinished = true;
        }
    }

    private void ensureAssets(File model, File tokens, File espeak) throws Exception {
        File marker = new File(appContext.getFilesDir(), ".rani_tts_assets_v" + MODEL_ASSET_VERSION);
        if (marker.isFile() && model.isFile() && tokens.isFile() && espeak.isDirectory()) return;

        File tempModel = new File(model.getAbsolutePath() + ".tmp");
        File tempTokens = new File(tokens.getAbsolutePath() + ".tmp");
        File tempEspeak = new File(espeak.getAbsolutePath() + ".tmp");
        copyAssetIfPresent(MODEL_FILE, tempModel);
        copyAssetIfPresent(TOKENS_FILE, tempTokens);
        deleteRecursively(tempEspeak);
        copyAssetDirectory(ASSET_ROOT + "/" + ESPEAK_DIR, tempEspeak);

        if (tempModel.isFile() && tempTokens.isFile() && tempEspeak.isDirectory()) {
            replaceAtomically(tempModel, model);
            replaceAtomically(tempTokens, tokens);
            deleteRecursively(espeak);
            if (!tempEspeak.renameTo(espeak)) {
                copyDirectory(tempEspeak, espeak);
                deleteRecursively(tempEspeak);
            }
            try (FileOutputStream output = new FileOutputStream(marker)) {
                output.write(Integer.toString(MODEL_ASSET_VERSION).getBytes("UTF-8"));
                output.flush();
                output.getFD().sync();
            }
        } else {
            deleteRecursively(tempModel);
            deleteRecursively(tempTokens);
            deleteRecursively(tempEspeak);
            throw new IllegalStateException("Bundled Persian TTS assets are incomplete");
        }
    }

    private void copyAssetIfPresent(String name, File target) throws Exception {
        try (InputStream input = appContext.getAssets().open(ASSET_ROOT + "/" + name);
             FileOutputStream output = new FileOutputStream(target)) {
            byte[] buffer = new byte[64 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            output.flush();
            output.getFD().sync();
        }
    }

    private void copyAssetDirectory(String assetPath, File target) throws Exception {
        String[] children = appContext.getAssets().list(assetPath);
        if (children == null || children.length == 0) {
            File parent = target.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                throw new IllegalStateException("Cannot create TTS asset directory");
            }
            try (InputStream input = appContext.getAssets().open(assetPath);
                 FileOutputStream output = new FileOutputStream(target)) {
                byte[] buffer = new byte[32 * 1024];
                int count;
                while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            }
            return;
        }
        if (!target.exists() && !target.mkdirs()) {
            throw new IllegalStateException("Cannot create TTS asset directory");
        }
        for (String child : children) {
            copyAssetDirectory(assetPath + "/" + child, new File(target, child));
        }
    }

    private void copyDirectory(File source, File target) throws Exception {
        if (source.isDirectory()) {
            if (!target.exists() && !target.mkdirs()) {
                throw new IllegalStateException("Cannot create TTS directory");
            }
            File[] files = source.listFiles();
            if (files != null) for (File file : files) copyDirectory(file, new File(target, file.getName()));
        } else {
            try (InputStream input = new java.io.FileInputStream(source);
                 FileOutputStream output = new FileOutputStream(target)) {
                byte[] buffer = new byte[32 * 1024];
                int count;
                while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            }
        }
    }

    private void replaceAtomically(File source, File target) throws Exception {
        if (target.exists() && !target.delete()) throw new IllegalStateException("Cannot replace TTS asset");
        if (!source.renameTo(target)) copyDirectory(source, target);
        if (source.exists()) source.delete();
    }

    private void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) for (File child : children) deleteRecursively(child);
        }
        file.delete();
    }

    public boolean isReady() { return ready; }
    public boolean isAvailable() { return available; }
    public boolean isInitializing() { return !initializationFinished; }
    public String getStatus() { return status; }
    public String getVoiceName() { return "رضا ابراهیم — فارسی مردانه، آفلاین"; }

    public void speak(String text, Runnable onDone) {
        if (text == null || text.trim().isEmpty() || closed) {
            finish(onDone);
            return;
        }
        boolean enabled = appContext.getSharedPreferences("rani_settings", Context.MODE_PRIVATE)
                .getBoolean("speech_enabled", true);
        if (!enabled) {
            finish(onDone);
            return;
        }
        final int requestId = requestGeneration.incrementAndGet();
        stopRequested.set(true);
        releaseActiveTrack();
        worker.execute(() -> {
            stopRequested.set(false);
            if (closed || requestId != requestGeneration.get()) {
                finish(onDone);
                return;
            }
            OfflineTts current = engine;
            if (!ready || current == null) {
                finish(onDone);
                return;
            }
            synthesize(current, text, requestId, onDone);
        });
    }

    private void synthesize(OfflineTts current, String rawText, int requestId, Runnable onDone) {
        AudioTrack track = null;
        try {
            String text = normalizeForPersian(rawText);
            if (text.isEmpty()) return;
            int sampleRate = current.getSampleRate();
            int minBuffer = AudioTrack.getMinBufferSize(sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
            if (minBuffer <= 0) minBuffer = sampleRate / 2;
            int bufferSize = Math.max(minBuffer * 2, 16 * 1024);

            AudioAttributes attributes = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build();
            AudioFormat format = new AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build();
            track = new AudioTrack.Builder()
                    .setAudioAttributes(attributes)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(bufferSize)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build();
            float volume = appContext.getSharedPreferences("rani_settings", Context.MODE_PRIVATE)
                    .getFloat("tts_volume", 1.0f);
            track.setVolume(Math.max(0.0f, Math.min(1.0f, volume)));
            track.play();
            synchronized (audioLock) { activeTrack = track; }

            final AudioTrack output = track;
            PiperPhonemizeResult phonemized;
            synchronized (PHONEMIZER_LOCK) {
                phonemized = PiperPhonemizeKt.piperPhonemizeText(text, "fa");
            }
            if (phonemized == null || phonemized.getNumSentences() <= 0) {
                throw new IllegalStateException("Persian text phonemization returned no sentences");
            }

            try {
                int sentenceCount = phonemized.getNumSentences();
                int[][] phonemeCodepoints = new int[sentenceCount][];
                for (int i = 0; i < sentenceCount; i++) {
                    phonemeCodepoints[i] = phonemized.getPhonemes(i);
                }
                GenerationConfig generationConfig = new GenerationConfig();
                generationConfig.setSid(0);
                generationConfig.setSpeed(1.0f);
                generationConfig.setPhonemeCodepoints(phonemeCodepoints);

                synchronized (ENGINE_LOCK) {
                    if (closed || current != sharedEngine) return;
                    current.generateWithConfigAndCallback("", generationConfig, new OfflineTtsCallback() {
                        @Override public Integer invoke(float[] samples) {
                            if (closed || stopRequested.get() || requestId != requestGeneration.get()) return 0;
                            if (samples == null || samples.length == 0) return 1;
                            short[] pcm = new short[samples.length];
                            for (int i = 0; i < samples.length; i++) {
                                float value = Math.max(-1.0f, Math.min(1.0f, samples[i]));
                                pcm[i] = (short) (value * 32767.0f);
                            }
                            int offset = 0;
                            while (offset < pcm.length) {
                                if (closed || stopRequested.get() || requestId != requestGeneration.get()) return 0;
                                int written = output.write(pcm, offset, pcm.length - offset, AudioTrack.WRITE_BLOCKING);
                                if (written <= 0) return 0;
                                offset += written;
                            }
                            return 1;
                        }
                    });
                }
            } finally {
                phonemized.close();
            }
        } catch (Throwable error) {
            Log.e(TAG, "Persian neural synthesis failed", error);
            status = "پخش موتور عصبی با خطا روبه‌رو شد.";
        } finally {
            synchronized (audioLock) {
                if (activeTrack == track) activeTrack = null;
            }
            releaseTrack(track);
            finish(onDone);
        }
    }

    private String normalizeForPersian(String value) {
        String text = value.replace('\u064A', '\u06CC')
                .replace('\u0643', '\u06A9')
                .replace('\u0649', '\u06CC')
                .replace('\u0640', ' ');
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '\u06F0' && c <= '\u06F9') c = (char) ('0' + (c - '\u06F0'));
            else if (c >= '\u0660' && c <= '\u0669') c = (char) ('0' + (c - '\u0660'));
            out.append(c);
        }
        return out.toString().replaceAll("[\\t\\r]+", " ")
                .replaceAll(" {2,}", " ").trim();
    }

    public void stop() {
        requestGeneration.incrementAndGet();
        stopRequested.set(true);
        releaseActiveTrack();
    }

    private void releaseActiveTrack() {
        AudioTrack track;
        synchronized (audioLock) {
            track = activeTrack;
            activeTrack = null;
        }
        releaseTrack(track);
    }

    private void releaseTrack(AudioTrack track) {
        if (track == null) return;
        try { if (track.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) track.pause(); } catch (Exception ignored) { }
        try { track.flush(); } catch (Exception ignored) { }
        try { track.stop(); } catch (Exception ignored) { }
        try { track.release(); } catch (Exception ignored) { }
    }

    private void finish(Runnable callback) {
        if (callback != null) mainHandler.post(callback);
    }

    public void shutdown() {
        if (closed) return;
        closed = true;
        stop();
        worker.execute(() -> {
            synchronized (ENGINE_LOCK) {
                engine = null;
                ready = false;
                if (engineLease) {
                    engineLease = false;
                    sharedEngineReferences = Math.max(0, sharedEngineReferences - 1);
                    if (sharedEngineReferences == 0 && sharedEngine != null) {
                        sharedEngine.release();
                        sharedEngine = null;
                    }
                }
            }
        });
        worker.shutdown();
    }
}
