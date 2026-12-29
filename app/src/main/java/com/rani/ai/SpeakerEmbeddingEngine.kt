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
            val config = SpeakerEmbeddingExtractorConfig(
                model = BundledModelInstaller.getSpeakerModelFile(context).absolutePath,
                numThreads = 1,
                debug = false,
                provider = "cpu"
            )
            val loaded = SpeakerEmbeddingExtractor(config = config)
            if (loaded.dim() < 32) {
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
        if (pcm16 == null) {
            lastError = "Audio sample is missing"
            return null
        }
        val validByteCount = pcm16.size - (pcm16.size and 1)
        if (validByteCount < MIN_SAMPLES * 2 || validByteCount > MAX_SAMPLES * 2) {
            lastError = "Audio sample duration is outside the supported range"
            return null
        }

        val sampleCount = validByteCount / 2
        val rawSamples = FloatArray(sampleCount)
        for (i in 0 until sampleCount) {
            val lo = pcm16[i * 2].toInt() and 0xff
            val hi = pcm16[i * 2 + 1].toInt()
            val sample = ((hi shl 8) or lo).toShort()
            rawSamples[i] = sample / 32768.0f
        }

        // Trim leading/trailing silence from the rolling wake window and command
        // buffer before computing RMS or embeddings.
        val frameSize = SAMPLE_RATE / 50 // 20 ms
        var firstActive = -1
        var lastActiveExclusive = -1
        var frameStart = 0
        while (frameStart < sampleCount) {
            val frameEnd = minOf(sampleCount, frameStart + frameSize)
            var frameEnergy = 0.0
            for (i in frameStart until frameEnd) {
                val value = rawSamples[i].toDouble()
                frameEnergy += value * value
            }
            val frameRms = sqrt(frameEnergy / (frameEnd - frameStart))
            if (frameRms >= 0.005) {
                if (firstActive < 0) firstActive = frameStart
                lastActiveExclusive = frameEnd
            }
            frameStart = frameEnd
        }
        if (firstActive < 0 || lastActiveExclusive <= firstActive) {
            lastError = "No clear speech energy was found in the audio sample"
            return null
        }

        val margin = SAMPLE_RATE / 10 // retain 100 ms around speech
        val trimStart = maxOf(0, firstActive - margin)
        val trimEnd = minOf(sampleCount, lastActiveExclusive + margin)
        val samples = rawSamples.copyOfRange(trimStart, trimEnd)
        if (samples.size < MIN_SAMPLES) {
            lastError = "Audio contains less than one second of usable speech"
            return null
        }

        var energy = 0.0
        var clipped = 0
        for (value in samples) {
            energy += value.toDouble() * value.toDouble()
            if (kotlin.math.abs(value) >= 0.996) clipped++
        }
        val rms = sqrt(energy / samples.size)
        if (rms < 0.006 || clipped.toDouble() / samples.size > 0.15) {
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
                if (embedding == null || embedding.size != active.dim()) {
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
