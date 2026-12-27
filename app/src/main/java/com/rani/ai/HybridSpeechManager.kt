package com.rani.ai

import android.content.Context
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractor
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractorConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Fully Vosk-free, on-device speech pipeline.
 *
 * ASR: Shenava Rizeh v1.6 streaming Zipformer2 (Persian + English), Sherpa-ONNX.
 * Speaker identity: 3D-Speaker ERes2Net embeddings through Sherpa-ONNX.
 * Audio and speaker vectors are processed and stored locally on this device.
 */
class HybridSpeechManager {
    private var recognizer: OnlineRecognizer? = null
    private var asrStream: OnlineStream? = null
    private var speakerExtractor: SpeakerEmbeddingExtractor? = null
    private var speakerStream: OnlineStream? = null
    private var modelReady = false

    interface DownloadListener {
        fun onProgress(percent: Int)
        fun onComplete(success: Boolean, message: String)
    }

    @Synchronized
    fun loadModel(context: Context): Boolean {
        close()
        if (!isModelDownloaded(context)) return false
        return try {
            val dir = modelDir(context)
            val modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(
                    encoder = File(dir, "streaming/encoder.int8.onnx").absolutePath,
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
            val extractorConfig = SpeakerEmbeddingExtractorConfig(
                model = File(dir, SPEAKER_MODEL_FILE).absolutePath,
                numThreads = 2,
                debug = false,
                provider = "cpu"
            )
            recognizer = OnlineRecognizer(config = asrConfig)
            speakerExtractor = SpeakerEmbeddingExtractor(config = extractorConfig)
            asrStream = recognizer!!.createStream()
            speakerStream = speakerExtractor!!.createStream()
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
        val activeAsrStream = asrStream ?: return ""
        val activeSpeakerExtractor = speakerExtractor ?: return ""
        val activeSpeakerStream = speakerStream ?: return ""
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

            activeAsrStream.acceptWaveform(samples, 16000)
            activeSpeakerStream.acceptWaveform(samples, 16000)
            while (activeRecognizer.isReady(activeAsrStream)) activeRecognizer.decode(activeAsrStream)

            val text = activeRecognizer.getResult(activeAsrStream).text.trim()
            if (activeRecognizer.isEndpoint(activeAsrStream)) {
                val finalText = text
                val embedding = finishSpeakerSegment(activeSpeakerExtractor, activeSpeakerStream)
                activeRecognizer.reset(activeAsrStream)
                val result = buildResult(finalText, true, embedding)
                return if (finalText.isEmpty() && embedding == null) "" else result
            }
            if (text.isEmpty()) "" else buildResult(text, false, null)
        } catch (_: Throwable) {
            ""
        }
    }

    @Synchronized
    fun finishAudio(): String {
        if (!modelReady) return ""
        val activeRecognizer = recognizer ?: return ""
        val activeAsrStream = asrStream ?: return ""
        val activeSpeakerExtractor = speakerExtractor ?: return ""
        val activeSpeakerStream = speakerStream ?: return ""
        return try {
            activeAsrStream.inputFinished()
            while (activeRecognizer.isReady(activeAsrStream)) activeRecognizer.decode(activeAsrStream)
            val text = activeRecognizer.getResult(activeAsrStream).text.trim()
            val embedding = finishSpeakerSegment(activeSpeakerExtractor, activeSpeakerStream)
            activeRecognizer.reset(activeAsrStream)
            if (text.isEmpty() && embedding == null) "" else buildResult(text, true, embedding)
        } catch (_: Throwable) {
            ""
        }
    }

    private fun finishSpeakerSegment(
        extractor: SpeakerEmbeddingExtractor,
        currentStream: OnlineStream
    ): FloatArray? {
        return try {
            currentStream.inputFinished()
            if (extractor.isReady(currentStream)) extractor.compute(currentStream) else null
        } catch (_: Throwable) {
            null
        } finally {
            try { currentStream.release() } catch (_: Throwable) {}
            speakerStream = try { extractor.createStream() } catch (_: Throwable) { null }
        }
    }

    private fun buildResult(text: String, final: Boolean, embedding: FloatArray?): String {
        val result = JSONObject()
        if (text.isNotEmpty()) result.put(if (final) "text" else "partial", text)
        if (embedding != null && embedding.isNotEmpty()) {
            val vector = JSONArray()
            for (value in embedding) vector.put(value.toDouble())
            result.put("spk", vector)
        }
        return result.toString()
    }

    fun isSpeakerReady(): Boolean = speakerExtractor != null
    fun isShenavaReady(): Boolean = modelReady

    @Synchronized
    fun resetRecognizer() {
        try { asrStream?.let { recognizer?.reset(it) } } catch (_: Throwable) {}
        try { speakerStream?.release() } catch (_: Throwable) {}
        speakerStream = try { speakerExtractor?.createStream() } catch (_: Throwable) { null }
    }

    @Synchronized
    fun close() {
        try { asrStream?.release() } catch (_: Throwable) {}
        try { speakerStream?.release() } catch (_: Throwable) {}
        try { recognizer?.release() } catch (_: Throwable) {}
        try { speakerExtractor?.release() } catch (_: Throwable) {}
        asrStream = null
        speakerStream = null
        recognizer = null
        speakerExtractor = null
        modelReady = false
    }

    companion object {
        private const val MODEL_REPO =
            "https://huggingface.co/Reza2kn/Shenava-Rizeh-v1.6-sherpa-onnx/resolve/main/"
        private const val SPEAKER_MODEL_FILE =
            "3dspeaker_speech_eres2net_base_sv_zh-cn_3dspeaker_16k.onnx"
        private const val SPEAKER_MODEL_URL =
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/speaker-recongition-models/$SPEAKER_MODEL_FILE"

        private fun modelDir(context: Context) = File(context.filesDir, "shenava_rizeh_v16")

        @JvmStatic
        fun isModelDownloaded(context: Context): Boolean {
            val dir = modelDir(context)
            return File(dir, "streaming/encoder.int8.onnx").length() > 50L * 1024 * 1024 &&
                File(dir, "decoder.int8.onnx").length() > 300L * 1024 &&
                File(dir, "joiner.int8.onnx").length() > 300L * 1024 &&
                File(dir, "tokens.txt").length() > 1000 &&
                File(dir, SPEAKER_MODEL_FILE).length() > 10L * 1024 * 1024
        }

        @JvmStatic
        fun downloadModel(context: Context, listener: DownloadListener) {
            Thread({
                val dir = modelDir(context)
                try {
                    File(dir, "streaming").mkdirs()
                    val files = listOf(
                        "streaming/encoder.int8.onnx" to (MODEL_REPO + "streaming/encoder.int8.onnx"),
                        "decoder.int8.onnx" to (MODEL_REPO + "decoder.int8.onnx"),
                        "joiner.int8.onnx" to (MODEL_REPO + "joiner.int8.onnx"),
                        "tokens.txt" to (MODEL_REPO + "tokens.txt"),
                        SPEAKER_MODEL_FILE to SPEAKER_MODEL_URL
                    )
                    var completedBytes = files.sumOf { (name, _) -> File(dir, name).takeIf { it.isFile }?.length() ?: 0L }
                    val estimatedTotal = 100L * 1024 * 1024
                    for ((name, remoteUrl) in files) {
                        val destination = File(dir, name)
                        if (destination.isFile && destination.length() > 1000L) continue
                        destination.parentFile?.mkdirs()
                        val partial = File(dir, "$name.part")
                        val connection = (URL(remoteUrl).openConnection() as HttpURLConnection).apply {
                            connectTimeout = 30000
                            readTimeout = 180000
                            instanceFollowRedirects = true
                            setRequestProperty("User-Agent", "RANI-AI-Android")
                        }
                        try {
                            connection.connect()
                            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                                throw IllegalStateException("سرور مدل پاسخ ${connection.responseCode} داد.")
                            }
                            val expectedLength = connection.contentLengthLong
                            var current = 0L
                            BufferedInputStream(connection.inputStream).use { input ->
                                FileOutputStream(partial).use { output ->
                                    val buffer = ByteArray(64 * 1024)
                                    while (true) {
                                        val count = input.read(buffer)
                                        if (count < 0) break
                                        output.write(buffer, 0, count)
                                        current += count
                                        val percent = (((completedBytes + current) * 100L) / estimatedTotal)
                                            .toInt().coerceIn(0, 99)
                                        listener.onProgress(percent)
                                    }
                                    output.fd.sync()
                                }
                            }
                            if (expectedLength > 0 && current != expectedLength) {
                                throw IllegalStateException("دانلود فایل $name ناقص است.")
                            }
                            if (destination.exists()) destination.delete()
                            if (!partial.renameTo(destination)) {
                                throw IllegalStateException("ذخیره فایل $name انجام نشد.")
                            }
                            completedBytes += destination.length()
                        } finally {
                            connection.disconnect()
                        }
                    }
                    if (!isModelDownloaded(context)) {
                        throw IllegalStateException("فایل‌های مدل کامل یا معتبر نیستند.")
                    }
                    listener.onProgress(100)
                    listener.onComplete(
                        true,
                        "مدل شنوا ریزه ۱.۶ و مدل تشخیص گوینده دانلود شدند. فایل‌ها فقط روی گوشی ذخیره شده‌اند؛ برای فعال‌سازی رانی را خاموش و روشن کن."
                    )
                } catch (e: Exception) {
                    listener.onComplete(false, "دانلود موتور گفتار ناموفق بود: ${e.message ?: "خطای نامشخص"}")
                }
            }, "RaniRizehV16Download").start()
        }
    }
}
