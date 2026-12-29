package com.rani.ai

import android.content.Context
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractor
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractorConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import kotlin.math.sqrt

/**
 * Local-only 16 kHz PCM16 speaker embedding extraction using the project's
 * already-pinned Sherpa-ONNX runtime. It never downloads model files.
 */
class SpeakerEmbeddingEngine : AutoCloseable {
    companion object {
        private const val SAMPLE_RATE = 16000
        private const val MIN_SAMPLES = SAMPLE_RATE * 1
        private const val MAX_SAMPLES = SAMPLE_RATE * 12
    }

    @Volatile private var extractor: SpeakerEmbeddingExtractor? = null
    @Volatile private var lastError: String = ""

    fun getLastError(): String = lastError

    @Synchronized
    fun load(context: Context): Boolean {
        close()
        lastError = ""
        if (!BundledModelInstaller.ensureSpeakerModelInstalled(context)) {
            lastError = BundledModelInstaller.getLastErrorMessage()
            return false
        }
        if (!BundledModelInstaller.isSpeakerModelReady(context)) {
            lastError = "فایل مدل تشخیص گوینده پس از نصب اعتبارسنجی نشد."
            return false
        }
        return try {
            val config = SpeakerEmbeddingExtractorConfig.builder()
                .setModel(BundledModelInstaller.getSpeakerModelFile(context).absolutePath)
                .setNumThreads(1)
                .setDebug(false)
                .setProvider("cpu")
                .build()
            val loaded = SpeakerEmbeddingExtractor(config)
            if (loaded.getDim() < 32) {
                loaded.release()
                throw IllegalStateException("Speaker model returned an invalid embedding dimension")
            }
            extractor = loaded
            true
        } catch (error: Throwable) {
            lastError = "Speaker embedding initialization failed: ${error.javaClass.simpleName}: ${error.message ?: "no detail"}"
            close()
            false
        }
    }

    @Synchronized
    fun computeEmbedding(pcm16: ByteArray?): FloatArray? {
        val active = extractor ?: run {
            lastError = "Speaker embedding model is not loaded"
            return null
        }
        if (pcm16 == null || pcm16.size < MIN_SAMPLES * 2 || pcm16.size % 2 != 0 ||
            pcm16.size > MAX_SAMPLES * 2) {
            lastError = "Audio sample duration is outside the supported range"
            return null
        }

        val sampleCount = pcm16.size / 2
        val samples = FloatArray(sampleCount)
        var energy = 0.0
        var clipped = 0
        for (i in 0 until sampleCount) {
            val lo = pcm16[i * 2].toInt() and 0xff
            val hi = pcm16[i * 2 + 1].toInt()
            val sample = ((hi shl 8) or lo).toShort()
            val value = sample / 32768.0f
            samples[i] = value
            energy += value.toDouble() * value.toDouble()
            if (kotlin.math.abs(sample.toInt()) >= 32700) clipped++
        }
        val rms = sqrt(energy / sampleCount)
        if (rms < 0.006 || clipped.toDouble() / sampleCount > 0.15) {
            lastError = "Audio quality check failed (too quiet or clipped)"
            return null
        }

        var stream: OnlineStream? = null
        return try {
            stream = active.createStream()
            stream.acceptWaveform(samples, SAMPLE_RATE)
            stream.inputFinished()
            if (!active.isReady(stream)) {
                lastError = "Speaker model needs a longer speech sample"
                null
            } else {
                val embedding = SpeakerVerifier.normalizeVector(active.compute(stream))
                if (embedding == null || embedding.size != active.getDim()) {
                    lastError = "Speaker model returned an invalid embedding"
                    null
                } else {
                    lastError = ""
                    embedding
                }
            }
        } catch (error: Throwable) {
            lastError = "Speaker embedding failed: ${error.javaClass.simpleName}: ${error.message ?: "no detail"}"
            null
        } finally {
            try { stream?.release() } catch (_: Throwable) {}
        }
    }

    @Synchronized
    override fun close() {
        try { extractor?.release() } catch (_: Throwable) {}
        extractor = null
    }
}
