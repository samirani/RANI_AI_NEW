package com.rani.ai

import org.junit.Assert.*
import org.junit.Test

class SpeakerVerifierTest {
    @Test fun normalizesFiniteVector() {
        val normalized = SpeakerVerifier.normalizeVector(floatArrayOf(3f, 4f) + FloatArray(30))
        assertNotNull(normalized)
        assertEquals(1f, kotlin.math.sqrt(normalized!!.sumOf { it * it.toDouble() }).toFloat(), 0.0001f)
    }

    @Test fun rejectsNullShortZeroAndNonFiniteVectors() {
        assertNull(SpeakerVerifier.normalizeVector(null))
        assertNull(SpeakerVerifier.normalizeVector(FloatArray(31) { 1f }))
        assertNull(SpeakerVerifier.normalizeVector(FloatArray(32)))
        val invalid = FloatArray(32) { 1f }
        invalid[4] = Float.NaN
        assertNull(SpeakerVerifier.normalizeVector(invalid))
    }

    @Test fun cosineSimilarityIsScaleInvariant() {
        val a = FloatArray(32) { if (it == 0) 1f else 0f }
        val b = FloatArray(32) { if (it == 0) 9f else 0f }
        assertEquals(1f, SpeakerVerifier.cosineSimilarity(a, b)!!, 0.0001f)
    }

    @Test fun cosineSimilarityRejectsDifferentDimensions() {
        assertNull(SpeakerVerifier.cosineSimilarity(FloatArray(32) { 1f }, FloatArray(33) { 1f }))
    }

    @Test fun orthogonalVectorsHaveZeroSimilarity() {
        val a = FloatArray(32) { if (it == 0) 1f else 0f }
        val b = FloatArray(32) { if (it == 1) 1f else 0f }
        assertEquals(0f, SpeakerVerifier.cosineSimilarity(a, b)!!, 0.0001f)
    }
}
