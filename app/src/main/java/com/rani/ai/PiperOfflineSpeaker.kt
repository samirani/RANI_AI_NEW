package com.rani.ai

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import dev.ihorshevchuk.piper.engine.PiperCreateOptions
import dev.ihorshevchuk.piper.engine.PiperEngine
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Fully local Persian Piper voice for RANI.
 * The model and eSpeak data are bundled in the APK and copied to app-private
 * storage on first launch. Speech synthesis never uses the network.
 */
class PiperOfflineSpeaker(context: Context) {
    private val appContext = context.applicationContext
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val stopped = AtomicBoolean(false)

    @Volatile private var engine: PiperEngine? = null
    @Volatile private var currentTrack: AudioTrack? = null
    @Volatile private var ready = false
    @Volatile private var status = "در حال آماده‌سازی موتور صدای فارسی آفلاین..."

    init {
        worker.execute { initialize() }
    }

    private fun initialize() {
        try {
            val root = File(appContext.filesDir, "rani-voice")
            val model = File(root, "fa_IR-mana-medium.onnx")
            val config = File(root, "fa_IR-mana-medium.onnx.json")
            val espeak = File(appContext.filesDir, "espeak-ng-data")

            if (!model.isFile || !config.isFile) {
                copyAssetFile("rani-voice/fa_IR-mana-medium.onnx", model)
                copyAssetFile("rani-voice/fa_IR-mana-medium.onnx.json", config)
            }
            if (!File(espeak, "phondata").isFile) {
                copyAssetTree("espeak-ng-data", espeak)
            }

            val options = PiperCreateOptions(
                modelPath = model.absolutePath,
                configPath = config.absolutePath,
                espeakDataPath = espeak.absolutePath
            )
            engine = PiperEngine(options, appContext.filesDir)
            ready = true
            status = "صدای فارسی آفلاین رانی آماده است"
        } catch (e: Exception) {
            ready = false
            status = "راه‌اندازی صدای فارسی ناموفق بود: ${e.message ?: "خطای نامشخص"}"
        }
    }

    fun speak(text: String, onDone: Runnable? = null) {
        if (text.isBlank()) {
            onDone?.run()
            return
        }
        worker.execute {
            val piper = engine
            if (!ready || piper == null) {
                main.post { onDone?.run() }
                return@execute
            }

            stopped.set(false)
            var track: AudioTrack? = null
            var totalFrames = 0L
            try {
                val sampleRate = 22050
                val minBuffer = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_FLOAT
                ).coerceAtLeast(8192)
                val audioTrack = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuffer * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                track = audioTrack
                currentTrack = audioTrack
                audioTrack.play()

                piper.synthesize(text, onSamples = { samples ->
                    if (!stopped.get() && samples.isNotEmpty()) {
                        val written = audioTrack.write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING)
                        if (written > 0) totalFrames += written
                    }
                })

                while (!stopped.get() && audioTrack.playbackHeadPosition.toLong() < totalFrames) {
                    Thread.sleep(25)
                }
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            } catch (e: Exception) {
                status = "خطا در پخش صدای فارسی"
            } finally {
                try { track?.pause() } catch (_: Exception) {}
                try { track?.flush() } catch (_: Exception) {}
                try { track?.release() } catch (_: Exception) {}
                currentTrack = null
                main.post { onDone?.run() }
            }
        }
    }

    fun stop() {
        stopped.set(true)
        try {
            currentTrack?.pause()
            currentTrack?.flush()
        } catch (_: Exception) {}
        try { engine?.cancel() } catch (_: Exception) {}
    }

    fun isReady(): Boolean = ready
    fun getStatus(): String = status

    fun shutdown() {
        stop()
        worker.execute {
            try { engine?.close() } catch (_: Exception) {}
            engine = null
        }
        worker.shutdown()
    }

    private fun copyAssetFile(assetPath: String, destination: File) {
        destination.parentFile?.mkdirs()
        appContext.assets.open(assetPath).use { input ->
            FileOutputStream(destination).use { output -> input.copyTo(output) }
        }
    }

    private fun copyAssetTree(assetPath: String, destination: File) {
        destination.mkdirs()
        val children = appContext.assets.list(assetPath) ?: emptyArray()
        for (child in children) {
            val childAsset = "$assetPath/$child"
            val childFile = File(destination, child)
            val nested = appContext.assets.list(childAsset) ?: emptyArray()
            if (nested.isNotEmpty()) copyAssetTree(childAsset, childFile)
            else copyAssetFile(childAsset, childFile)
        }
    }
}
