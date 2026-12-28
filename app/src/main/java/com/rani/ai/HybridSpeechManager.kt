package com.rani.ai

import android.content.Context
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import org.json.JSONObject
import java.io.File

/**
 * Vosk-free Persian streaming ASR.
 * Model weights are bundled in the APK and copied locally by BundledModelInstaller.
 * This class has no network/download implementation.
 */
class HybridSpeechManager {
    private var recognizer: OnlineRecognizer? = null
    private var asrStream: OnlineStream? = null
    private var modelReady = false

    // Temporary compatibility surface while obsolete UI/service call sites are removed.
    interface DownloadListener {
        fun onProgress(percent: Int)
        fun onComplete(success: Boolean, message: String)
    }

    @Synchronized
    fun loadModel(context: Context): Boolean {
        close()
        if (!BundledModelInstaller.ensureAsrInstalled(context)) return false
        if (!BundledModelInstaller.isAsrReady(context)) return false
        return try {
            val dir = BundledModelInstaller.getAsrDirectory(context)
            val modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(
                    encoder = File(dir, "encoder.int8.onnx").absolutePath,
                    decoder = File(dir, "decoder.int8.onnx").absolutePath,
                    joiner = File(dir, "joiner.int8.onnx").absolutePath
                ),
                tokens = File(dir, "tokens.txt").absolutePath,
                numThreads = 3,
                provider = "cpu",
                modelType = "zipformer2"
            )
            val asrConfig = OnlineRecognizerConfig(
                featConfig = FeatureConfig(sampleRate = 16000, featureDim = 80, dither = 0.0f),
                modelConfig = modelConfig,
                enableEndpoint = true,
                decodingMethod = "modified_beam_search",
                maxActivePaths = 4
            )
            recognizer = OnlineRecognizer(config = asrConfig)
            asrStream = recognizer!!.createStream()
            modelReady = true
            true
        } catch (_: Throwable) {
            close()
            false
        }
    }

    @Synchronized
    fun processAudio(audioData: ByteArray, length: Int): String {
        if (!modelReady || length <= 1 || length > audioData.size) return ""
        val activeRecognizer = recognizer ?: return ""
        val activeStream = asrStream ?: return ""
        return try {
            val sampleCount = length / 2
            val samples = FloatArray(sampleCount)
            var energy = 0.0
            for (i in 0 until sampleCount) {
                val lo = audioData[i * 2].toInt() and 0xff
                val hi = audioData[i * 2 + 1].toInt()
                val sample = ((hi shl 8) or lo).toShort()
                val value = sample / 32768.0f
                samples[i] = value
                energy += value * value
            }
            val rms = if (sampleCount > 0) kotlin.math.sqrt(energy / sampleCount).toFloat() else 0.0f
            val gain = if (rms > 0.004f) (0.105f / rms).coerceIn(0.75f, 3.0f) else 1.0f
            for (i in samples.indices) samples[i] = (samples[i] * gain).coerceIn(-0.98f, 0.98f)

            activeStream.acceptWaveform(samples, 16000)
            while (activeRecognizer.isReady(activeStream)) activeRecognizer.decode(activeStream)

            val text = activeRecognizer.getResult(activeStream).text.trim()
            if (activeRecognizer.isEndpoint(activeStream)) {
                activeRecognizer.reset(activeStream)
                return buildResult(text, true)
            }
            if (text.isEmpty()) "" else buildResult(text, false)
        } catch (_: Throwable) {
            ""
        }
    }

    @Synchronized
    fun finishAudio(): String {
        if (!modelReady) return ""
        val activeRecognizer = recognizer ?: return ""
        val activeStream = asrStream ?: return ""
        return try {
            activeStream.inputFinished()
            while (activeRecognizer.isReady(activeStream)) activeRecognizer.decode(activeStream)
            val text = activeRecognizer.getResult(activeStream).text.trim()
            activeRecognizer.reset(activeStream)
            if (text.isEmpty()) "" else buildResult(text, true)
        } catch (_: Throwable) {
            ""
        }
    }

    private fun buildResult(text: String, final: Boolean): String {
        val result = JSONObject()
        if (text.isNotEmpty()) result.put(if (final) "text" else "partial", text)
        return result.toString()
    }

    fun isModelReady(): Boolean = modelReady
    fun isShenavaReady(): Boolean = modelReady
    fun isSpeakerReady(): Boolean = false

    @Synchronized
    fun loadSpeakerModel(context: Context): Boolean = false

    @JvmStatic
    fun isModelDownloaded(context: Context): Boolean = BundledModelInstaller.isAsrReady(context)

    @JvmStatic
    fun isSpeakerModelDownloaded(context: Context): Boolean = false

    @JvmStatic
    fun downloadModel(context: Context, listener: DownloadListener) {
        Thread({
            val success = BundledModelInstaller.ensureAsrInstalled(context)
            listener.onProgress(if (success) 100 else 0)
            listener.onComplete(success, if (success)
                "مدل گفتار بسته‌بندی‌شده و روی گوشی آماده است."
            else
                "فایل مدل گفتار داخل بسته برنامه کامل یا معتبر نیست؛ برنامه را دوباره نصب کن.")
        }, "RaniBundledAsrInstall").start()
    }

    @JvmStatic
    fun downloadSpeakerModel(context: Context, listener: DownloadListener) {
        listener.onComplete(false, "قابلیت تشخیص هویت گوینده در نسخه فعلی غیرفعال است.")
    }

    @Synchronized
    fun resetRecognizer() {
        try { asrStream?.let { recognizer?.reset(it) } } catch (_: Throwable) {}
    }

    @Synchronized
    fun close() {
        try { asrStream?.release() } catch (_: Throwable) {}
        try { recognizer?.release() } catch (_: Throwable) {}
        asrStream = null
        recognizer = null
        modelReady = false
    }
}
