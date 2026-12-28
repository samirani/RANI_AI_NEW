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
 * Persian streaming ASR using the bundled Nava Nano Q8 model and sherpa-onnx.
 * Model weights are bundled in the APK and copied locally by BundledModelInstaller.
 * This class has no network/download implementation.
 */
class HybridSpeechManager {
    private var recognizer: OnlineRecognizer? = null
    private var asrStream: OnlineStream? = null
    private var modelReady = false
    @Volatile private var lastError: String = ""

    fun getLastError(): String = lastError

    @Synchronized
    fun loadModel(context: Context): Boolean {
        close()
        lastError = ""
        if (!BundledModelInstaller.ensureAsrInstalled(context)) {
            lastError = BundledModelInstaller.getLastErrorMessage() ?: "Bundled ASR model installation failed"
            return false
        }
        if (!BundledModelInstaller.isAsrReady(context)) {
            lastError = "Bundled ASR model is not marked ready after installation"
            return false
        }
        return try {
            val dir = BundledModelInstaller.getAsrDirectory(context)
            val modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(
                    encoder = File(dir, "encoder.int8.onnx").absolutePath,
                    decoder = File(dir, "decoder.int8.onnx").absolutePath,
                    joiner = File(dir, "joiner.int8.onnx").absolutePath
                ),
                tokens = File(dir, "tokens.txt").absolutePath,
                numThreads = 2,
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
        } catch (error: Throwable) {
            lastError = "ASR initialization failed: ${error.javaClass.simpleName}: ${error.message ?: "no detail"}"
            close()
            false
        }
    }

    @Synchronized
    fun processAudio(audioData: ByteArray, length: Int): String {
        if (!modelReady || length <= 1 || length > audioData.size) return ""
        val activeRecognizer = recognizer ?: return ""
        val activeStream = asrStream ?: return ""
        lastError = ""
        return try {
            val sampleCount = length / 2
            val samples = FloatArray(sampleCount)
            for (i in 0 until sampleCount) {
                val lo = audioData[i * 2].toInt() and 0xff
                val hi = audioData[i * 2 + 1].toInt()
                val sample = ((hi shl 8) or lo).toShort()
                // Nava Nano reference input is raw 16-bit PCM normalized to [-1, 1].
                samples[i] = sample / 32768.0f
            }

            activeStream.acceptWaveform(samples, 16000)
            while (activeRecognizer.isReady(activeStream)) activeRecognizer.decode(activeStream)

            val text = activeRecognizer.getResult(activeStream).text.trim()
            if (activeRecognizer.isEndpoint(activeStream)) {
                activeRecognizer.reset(activeStream)
                return buildResult(text, true)
            }
            if (text.isEmpty()) "" else buildResult(text, false)
        } catch (error: Throwable) {
            lastError = "ASR audio processing failed: ${error.javaClass.simpleName}: ${error.message ?: "no detail"}"
            ""
        }
    }

    @Synchronized
    fun finishAudio(): String {
        if (!modelReady) return ""
        val activeRecognizer = recognizer ?: return ""
        val activeStream = asrStream ?: return ""
        lastError = ""
        return try {
            activeStream.inputFinished()
            while (activeRecognizer.isReady(activeStream)) activeRecognizer.decode(activeStream)
            val text = activeRecognizer.getResult(activeStream).text.trim()
            activeRecognizer.reset(activeStream)
            if (text.isEmpty()) "" else buildResult(text, true)
        } catch (error: Throwable) {
            lastError = "ASR finalization failed: ${error.javaClass.simpleName}: ${error.message ?: "no detail"}"
            ""
        }
    }

    private fun buildResult(text: String, final: Boolean): String {
        val result = JSONObject()
        if (text.isNotEmpty()) result.put(if (final) "text" else "partial", text)
        return result.toString()
    }

    fun isModelReady(): Boolean = modelReady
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
