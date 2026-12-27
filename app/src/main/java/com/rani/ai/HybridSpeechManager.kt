package com.rani.ai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Hybrid speech pipeline:
 * - Shenava-Rizeh v1.6 streaming INT8 for Persian transcription.
 * - Existing Vosk speaker model remains local and supplies x-vectors.
 * - Vosk transcription remains the fallback until Shenava is downloaded.
 */
class HybridSpeechManager {
    private var speakerEngine: VoskManager? = null
    private var recognizer: OnlineRecognizer? = null
    private var stream: OnlineStream? = null
    private var lastSpeakerJson: String = ""
    private var modelReady = false

    interface DownloadListener {
        fun onProgress(percent: Int)
        fun onComplete(success: Boolean, message: String)
    }

    @Synchronized
    fun loadModel(context: Context): Boolean {
        close()
        val vosk = VoskManager()
        if (!vosk.loadModel(context)) {
            vosk.close()
            return false
        }
        speakerEngine = vosk
        modelReady = false
        if (isModelDownloaded(context)) {
            try {
                val dir = modelDir(context)
                val modelConfig = OnlineModelConfig(
                    transducer = OnlineTransducerModelConfig(
                        encoder = File(dir, "streaming_encoder.int8.onnx").absolutePath,
                        decoder = File(dir, "decoder.int8.onnx").absolutePath,
                        joiner = File(dir, "joiner.int8.onnx").absolutePath
                    ),
                    tokens = File(dir, "tokens.txt").absolutePath,
                    numThreads = 3,
                    provider = "cpu",
                    modelType = "zipformer2"
                )
                val config = OnlineRecognizerConfig(
                    featConfig = FeatureConfig(sampleRate = 16000, featureDim = 80, dither = 0.0f),
                    modelConfig = modelConfig,
                    enableEndpoint = true,
                    decodingMethod = "modified_beam_search",
                    maxActivePaths = 4
                )
                recognizer = OnlineRecognizer(config = config)
                stream = recognizer!!.createStream()
                modelReady = true
            } catch (_: Throwable) {
                try { recognizer?.release() } catch (_: Throwable) {}
                recognizer = null
                stream = null
                modelReady = false
            }
        }
        return true
    }

    @Synchronized
    fun processAudio(audioData: ByteArray, length: Int): String {
        if (length <= 0 || length > audioData.size) return ""
        val voskResult = try { speakerEngine?.processAudio(audioData, length) ?: "" } catch (_: Throwable) { "" }
        if (containsSpeakerVector(voskResult)) lastSpeakerJson = voskResult
        val activeRecognizer = recognizer ?: return voskResult
        val activeStream = stream ?: return voskResult
        return try {
            val samples = ShortArray(length / 2)
            var i = 0
            var p = 0
            while (i < samples.size) {
                val lo = audioData[p].toInt() and 0xff
                val hi = audioData[p + 1].toInt()
                samples[i] = ((hi shl 8) or lo).toShort()
                i++
                p += 2
            }
            var energy = 0.0
            for (sample in samples) {
                val value = sample / 32768.0
                energy += value * value
            }
            val rms = if (samples.isNotEmpty()) kotlin.math.sqrt(energy / samples.size).toFloat() else 0.0f
            val gain = if (rms > 0.004f) (0.105f / rms).coerceIn(0.75f, 3.0f) else 1.0f
            val floats = FloatArray(samples.size) {
                (samples[it] / 32768.0f * gain).coerceIn(-0.98f, 0.98f)
            }
            activeStream.acceptWaveform(floats, 16000)
            while (activeRecognizer.isReady(activeStream)) activeRecognizer.decode(activeStream)
            val text = activeRecognizer.getResult(activeStream).text.trim()
            if (activeRecognizer.isEndpoint(activeStream)) {
                val finalText = text
                val speaker = try { speakerEngine?.finishAudio() ?: "" } catch (_: Throwable) { "" }
                if (containsSpeakerVector(speaker)) lastSpeakerJson = speaker
                activeRecognizer.reset(activeStream)
                if (finalText.isEmpty()) return ""
                return buildResult(finalText, true)
            }
            if (text.isEmpty()) "" else buildResult(text, false)
        } catch (_: Throwable) {
            voskResult
        }
    }

    @Synchronized
    fun finishAudio(): String {
        val activeRecognizer = recognizer
        val activeStream = stream
        if (activeRecognizer == null || activeStream == null) {
            return try { speakerEngine?.finishAudio() ?: "" } catch (_: Throwable) { "" }
        }
        return try {
            activeStream.inputFinished()
            while (activeRecognizer.isReady(activeStream)) activeRecognizer.decode(activeStream)
            val text = activeRecognizer.getResult(activeStream).text.trim()
            val speaker = try { speakerEngine?.finishAudio() ?: "" } catch (_: Throwable) { "" }
            if (containsSpeakerVector(speaker)) lastSpeakerJson = speaker
            activeRecognizer.reset(activeStream)
            if (text.isEmpty()) "" else buildResult(text, true)
        } catch (_: Throwable) {
            try { speakerEngine?.finishAudio() ?: "" } catch (_: Throwable) { "" }
        }
    }

    private fun buildResult(text: String, final: Boolean): String {
        val result = JSONObject()
        result.put(if (final) "text" else "partial", text)
        val vector = extractSpeakerArray(lastSpeakerJson)
        if (vector != null) result.put("spk", vector)
        return result.toString()
    }

    private fun containsSpeakerVector(json: String?): Boolean = extractSpeakerArray(json) != null

    private fun extractSpeakerArray(json: String?): JSONArray? {
        if (json.isNullOrBlank()) return null
        return try {
            JSONObject(json).optJSONArray("spk")?.takeIf { it.length() >= 32 }
        } catch (_: Exception) { null }
    }

    fun isSpeakerReady(): Boolean = speakerEngine?.isSpeakerReady() == true
    fun isShenavaReady(): Boolean = modelReady

    @Synchronized
    fun resetRecognizer() {
        try { stream?.let { recognizer?.reset(it) } } catch (_: Throwable) {}
        try { speakerEngine?.resetRecognizer() } catch (_: Throwable) {}
        lastSpeakerJson = ""
    }

    @Synchronized
    fun close() {
        try { stream?.release() } catch (_: Throwable) {}
        try { recognizer?.release() } catch (_: Throwable) {}
        stream = null
        recognizer = null
        try { speakerEngine?.close() } catch (_: Throwable) {}
        speakerEngine = null
        lastSpeakerJson = ""
        modelReady = false
    }

    companion object {
        private const val MODEL_REPO = "https://huggingface.co/Reza2kn/Shenava-Rizeh-v1.6-sherpa-onnx/resolve/main/"
        private fun modelDir(context: Context) = File(context.filesDir, "shenava_rizeh_v1_6")

        @JvmStatic
        fun isModelDownloaded(context: Context): Boolean {
            val dir = modelDir(context)
            return File(dir, "streaming_encoder.int8.onnx").length() > 40L * 1024 * 1024 &&
                File(dir, "decoder.int8.onnx").length() > 300L * 1024 &&
                File(dir, "joiner.int8.onnx").length() > 300L * 1024 &&
                File(dir, "tokens.txt").length() > 1000
        }

        @JvmStatic
        fun downloadModel(context: Context, listener: DownloadListener) {
            Thread({
                val dir = modelDir(context)
                if (!dir.exists()) dir.mkdirs()
                val files = linkedMapOf(
                    "streaming_encoder.int8.onnx" to "streaming/encoder.int8.onnx",
                    "decoder.int8.onnx" to "decoder.int8.onnx",
                    "joiner.int8.onnx" to "joiner.int8.onnx",
                    "tokens.txt" to "tokens.txt"
                )
                try {
                    var totalDone = 0L
                    val expected = longArrayOf(0L)
                    for ((name, remote) in files) {
                        val destination = File(dir, name)
                        if (destination.exists() && destination.length() > 1000) {
                            totalDone += destination.length()
                            continue
                        }
                        val partial = File(dir, "$name.part")
                        val connection = (URL(MODEL_REPO + remote).openConnection() as HttpURLConnection).apply {
                            connectTimeout = 30000
                            readTimeout = 120000
                            instanceFollowRedirects = true
                            setRequestProperty("User-Agent", "RANI-AI-Android")
                        }
                        try {
                            connection.connect()
                            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                                throw IllegalStateException("سرور مدل پاسخ ${connection.responseCode} داد.")
                            }
                            val fileLength = connection.contentLengthLong
                            if (expected[0] == 0L) expected[0] = 74L * 1024 * 1024
                            BufferedInputStream(connection.inputStream).use { input ->
                                FileOutputStream(partial).use { output ->
                                    val buffer = ByteArray(64 * 1024)
                                    var count: Int
                                    var current = 0L
                                    while (input.read(buffer).also { count = it } != -1) {
                                        output.write(buffer, 0, count)
                                        current += count
                                        val percent = (((totalDone + current) * 100L) / expected[0]).toInt().coerceIn(0, 99)
                                        listener.onProgress(percent)
                                    }
                                    output.fd.sync()
                                    if (fileLength > 0 && current != fileLength) throw IllegalStateException("دانلود فایل $name ناقص است.")
                                }
                            }
                            if (destination.exists()) destination.delete()
                            if (!partial.renameTo(destination)) throw IllegalStateException("ذخیره فایل $name انجام نشد.")
                            totalDone += destination.length()
                        } finally { connection.disconnect() }
                    }
                    if (!isModelDownloaded(context)) throw IllegalStateException("فایل‌های مدل کامل یا معتبر نیستند.")
                    listener.onProgress(100)
                    listener.onComplete(true, "مدل شنوا ریزه v1.6 دانلود شد. برای فعال شدن آن، رانی را یک‌بار خاموش و روشن کن.")
                } catch (e: Exception) {
                    listener.onComplete(false, "دانلود مدل گفتار ناموفق بود: ${e.message ?: "خطای نامشخص"}")
                }
            }, "RaniShenavaDownload").start()
        }
    }
}
