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
import java.security.MessageDigest

/**
 * Vosk-free on-device speech pipeline.
 * ASR is independent. Speaker embeddings are optional and must never gate ASR availability.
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
        if (!verifyAsrAssets(context)) {
            File(modelDir(context), ASR_MARKER).delete()
            return false
        }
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
            recognizer = OnlineRecognizer(config = asrConfig)
            asrStream = recognizer!!.createStream()
            modelReady = true

            // Optional speaker model: failure here must not tear down the ASR engine.
            tryLoadSpeakerModel(context)
            true
        } catch (_: Throwable) {
            close()
            false
        }
    }

    @Synchronized
    fun loadSpeakerModel(context: Context): Boolean {
        if (!modelReady) return false
        if (speakerExtractor != null && speakerStream != null) return true
        if (!isSpeakerModelDownloaded(context)) return false
        return try {
            val file = File(modelDir(context), SPEAKER_MODEL_FILE)
            if (sha256(file) != SPEAKER_MODEL_SHA256) {
                File(modelDir(context), SPEAKER_MARKER).delete()
                return false
            }
            val config = SpeakerEmbeddingExtractorConfig(
                model = file.absolutePath,
                numThreads = 2,
                debug = false,
                provider = "cpu"
            )
            val extractor = SpeakerEmbeddingExtractor(config = config)
            val stream = extractor.createStream()
            speakerExtractor = extractor
            speakerStream = stream
            true
        } catch (_: Throwable) {
            try { speakerStream?.release() } catch (_: Throwable) {}
            try { speakerExtractor?.release() } catch (_: Throwable) {}
            speakerStream = null
            speakerExtractor = null
            false
        }
    }

    private fun tryLoadSpeakerModel(context: Context) {
        try {
            if (isSpeakerModelDownloaded(context)) loadSpeakerModel(context)
        } catch (_: Throwable) {
            try { speakerStream?.release() } catch (_: Throwable) {}
            try { speakerExtractor?.release() } catch (_: Throwable) {}
            speakerStream = null
            speakerExtractor = null
        }
    }

    @Synchronized
    fun processAudio(audioData: ByteArray, length: Int): String {
        if (!modelReady || length <= 1 || length > audioData.size) return ""
        val activeRecognizer = recognizer ?: return ""
        val activeAsrStream = asrStream ?: return ""
        val activeSpeakerExtractor = speakerExtractor
        val activeSpeakerStream = speakerStream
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
            activeSpeakerStream?.acceptWaveform(samples, 16000)
            while (activeRecognizer.isReady(activeAsrStream)) activeRecognizer.decode(activeAsrStream)

            val text = activeRecognizer.getResult(activeAsrStream).text.trim()
            if (activeRecognizer.isEndpoint(activeAsrStream)) {
                val embedding = if (activeSpeakerExtractor != null && activeSpeakerStream != null) {
                    finishSpeakerSegment(activeSpeakerExtractor, activeSpeakerStream)
                } else null
                activeRecognizer.reset(activeAsrStream)
                val result = buildResult(text, true, embedding)
                return if (text.isEmpty() && embedding == null) "" else result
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
        val activeSpeakerExtractor = speakerExtractor
        val activeSpeakerStream = speakerStream
        return try {
            activeAsrStream.inputFinished()
            while (activeRecognizer.isReady(activeAsrStream)) activeRecognizer.decode(activeAsrStream)
            val text = activeRecognizer.getResult(activeAsrStream).text.trim()
            val embedding = if (activeSpeakerExtractor != null && activeSpeakerStream != null) {
                finishSpeakerSegment(activeSpeakerExtractor, activeSpeakerStream)
            } else null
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

    fun isSpeakerReady(): Boolean = speakerExtractor != null && speakerStream != null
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

    private fun verifyAsrAssets(context: Context): Boolean {
        return try {
            val dir = modelDir(context)
            ASR_ASSETS.all { asset ->
                val expected = asset.sha256
                expected == null || sha256(File(dir, asset.name)) == expected
            }
        } catch (_: Throwable) {
            false
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        val hex = "0123456789abcdef"
        val output = StringBuilder(64)
        for (byte in digest.digest()) {
            val value = byte.toInt() and 0xff
            output.append(hex[value ushr 4]).append(hex[value and 0x0f])
        }
        return output.toString()
    }

    companion object {
        private const val MODEL_REVISION = "e0041d6"
        private const val MODEL_REPO =
            "https://huggingface.co/Reza2kn/Shenava-Rizeh-v1.6-sherpa-onnx/resolve/$MODEL_REVISION/"
        private const val SPEAKER_MODEL_FILE =
            "3dspeaker_speech_campplus_sv_zh_en_16k-common_advanced.onnx"
        private const val SPEAKER_MODEL_URL =
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/speaker-recongition-models/$SPEAKER_MODEL_FILE"
        private const val SPEAKER_MODEL_SHA256 =
            "aa3cfc16963a10586a9393f5035d6d6b57e98d358b347f80c2a30bf4f00ceba2"
        private const val SPEAKER_MARKER = ".speaker-model-verified"
        private const val ASR_MARKER = ".shenava-model-verified"

        private data class Asset(
            val name: String,
            val url: String,
            val sha256: String?,
            val minBytes: Long
        )

        private val ASR_ASSETS = listOf(
            Asset(
                "streaming/encoder.int8.onnx",
                MODEL_REPO + "streaming/encoder.int8.onnx",
                "dce59a623719814c0ff4caedff072e05fe1f74819ee0f54a1e70046d58c04e02",
                60L * 1024 * 1024
            ),
            Asset(
                "decoder.int8.onnx",
                MODEL_REPO + "decoder.int8.onnx",
                "b3f387465eb5ee9ba4439154e18b7e9b791c80a27f4045b9d2f2fffa7ebca8a4",
                1L * 1024 * 1024
            ),
            Asset(
                "joiner.int8.onnx",
                MODEL_REPO + "joiner.int8.onnx",
                "b5d9666767861168751c69bce154f4f345f221bc8b34d80100ff0d10ade2ad8b",
                1L * 1024 * 1024
            ),
            Asset("tokens.txt", MODEL_REPO + "tokens.txt", null, 20L * 1024)
        )

        private fun modelDir(context: Context) = File(context.filesDir, "shenava_rizeh_v16")

        @JvmStatic
        fun isModelDownloaded(context: Context): Boolean {
            return try {
                val dir = modelDir(context)
                if (File(dir, ASR_MARKER).takeIf { it.isFile }?.readText()?.trim() != MODEL_REVISION) return false
                if (ASR_ASSETS.any { asset ->
                        val file = File(dir, asset.name)
                        !file.isFile || file.length() < asset.minBytes
                    }) return false
                File(dir, "tokens.txt").useLines { it.count() == 2080 }
            } catch (_: Exception) { false }
        }

        @JvmStatic
        fun isSpeakerModelDownloaded(context: Context): Boolean {
            return try {
                val dir = modelDir(context)
                val file = File(dir, SPEAKER_MODEL_FILE)
                file.isFile && file.length() > 10L * 1024 * 1024 &&
                    File(dir, SPEAKER_MARKER).takeIf { it.isFile }?.readText()?.trim() == SPEAKER_MODEL_SHA256
            } catch (_: Exception) { false }
        }

        @JvmStatic
        fun downloadModel(context: Context, listener: DownloadListener) {
            Thread({
                val dir = modelDir(context)
                try {
                    File(dir, "streaming").mkdirs()
                    File(dir, ASR_MARKER).delete()
                    for ((index, asset) in ASR_ASSETS.withIndex()) {
                        val destination = File(dir, asset.name)
                        destination.parentFile?.mkdirs()
                        val partial = File(dir, asset.name + ".part")
                        downloadAsset(asset.url, partial, asset.minBytes)
                        if (asset.sha256 != null && sha256File(partial) != asset.sha256) {
                            partial.delete()
                            throw IllegalStateException("اعتبارسنجی SHA-256 فایل ${asset.name} ناموفق بود.")
                        }
                        if (destination.exists()) destination.delete()
                        if (!partial.renameTo(destination)) {
                            partial.copyTo(destination, overwrite = true)
                            partial.delete()
                        }
                        listener.onProgress(((index + 1) * 100) / ASR_ASSETS.size)
                    }
                    val tokens = File(dir, "tokens.txt")
                    if (tokens.useLines { it.count() } != 2080) {
                        throw IllegalStateException("تعداد توکن‌های فایل tokens.txt با نسخه مدل سازگار نیست.")
                    }
                    File(dir, ASR_MARKER).writeText(MODEL_REVISION)
                    if (!isModelDownloaded(context)) throw IllegalStateException("فایل‌های مدل گفتار کامل نیستند.")
                    listener.onProgress(100)
                    listener.onComplete(true, "مدل گفتار شنوا ریزه ۱.۶ (حدود ۶۵ مگابایت) دانلود و از نظر SHA-256 بررسی شد. مدل تشخیص گوینده جداگانه و اختیاری است.")
                } catch (e: Exception) {
                    File(dir, ASR_MARKER).delete()
                    listener.onComplete(false, "دانلود موتور گفتار ناموفق بود: ${e.message ?: "خطای نامشخص"}")
                }
            }, "RaniRizehV16Download").start()
        }

        @JvmStatic
        fun downloadSpeakerModel(context: Context, listener: DownloadListener) {
            Thread({
                val dir = modelDir(context)
                val destination = File(dir, SPEAKER_MODEL_FILE)
                val partial = File(dir, SPEAKER_MODEL_FILE + ".part")
                try {
                    dir.mkdirs()
                    if (isSpeakerModelDownloaded(context)) {
                        listener.onProgress(100)
                        listener.onComplete(true, "مدل تشخیص گوینده از قبل آماده است.")
                        return@Thread
                    }
                    File(dir, SPEAKER_MARKER).delete()
                    downloadAsset(SPEAKER_MODEL_URL, partial, 10L * 1024 * 1024)
                    if (sha256File(partial) != SPEAKER_MODEL_SHA256) {
                        partial.delete()
                        throw IllegalStateException("اعتبارسنجی SHA-256 مدل تشخیص گوینده ناموفق بود.")
                    }
                    if (destination.exists()) destination.delete()
                    if (!partial.renameTo(destination)) {
                        partial.copyTo(destination, overwrite = true)
                        partial.delete()
                    }
                    File(dir, SPEAKER_MARKER).writeText(SPEAKER_MODEL_SHA256)
                    listener.onProgress(100)
                    listener.onComplete(true, "مدل تشخیص گوینده جداگانه دانلود و از نظر SHA-256 بررسی شد. برای بارگذاری، رانی را یک‌بار خاموش و روشن کن.")
                } catch (e: Exception) {
                    partial.delete()
                    File(dir, SPEAKER_MARKER).delete()
                    listener.onComplete(false, "دانلود مدل تشخیص گوینده ناموفق بود: ${e.message ?: "خطای نامشخص"}")
                }
            }, "RaniSpeakerModelDownload").start()
        }

        private fun downloadAsset(url: String, partial: File, minBytes: Long) {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 30000
                    readTimeout = 180000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "RANI-AI-Android")
                }
                connection.connect()
                if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                    throw IllegalStateException("سرور مدل پاسخ ${connection.responseCode} داد.")
                }
                val expectedLength = connection.contentLengthLong
                var downloaded = 0L
                BufferedInputStream(connection.inputStream).use { input ->
                    FileOutputStream(partial).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            downloaded += count
                        }
                        output.fd.sync()
                    }
                }
                if (downloaded < minBytes || (expectedLength > 0 && downloaded != expectedLength)) {
                    throw IllegalStateException("فایل دانلودشده ناقص است.")
                }
            } catch (e: Exception) {
                partial.delete()
                throw e
            } finally {
                connection?.disconnect()
            }
        }

        private fun sha256File(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().buffered().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            val hex = "0123456789abcdef"
            val output = StringBuilder(64)
            for (byte in digest.digest()) {
                val value = byte.toInt() and 0xff
                output.append(hex[value ushr 4]).append(hex[value and 0x0f])
            }
            return output.toString()
        }
    }
}
