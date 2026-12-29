package com.rani.ai

import android.content.Context
import org.json.JSONArray
import kotlin.math.sqrt

/**
 * Stores three owner voice embeddings locally and compares later embeddings.
 * This is a similarity gate only; it is not liveness detection or replay protection.
 */
object SpeakerVerifier {
    private const val PREFS = "rani_owner_voice_profile"
    private const val KEY_PENDING = "pending_vectors"
    private const val KEY_ENROLLED = "enrolled_vectors"
    private const val KEY_ENROLLED_FLAG = "enrolled"
    const val REQUIRED_SAMPLES = 3

    // Initial conservative candidates only. These values require POCO F3 calibration.
    const val MIN_CENTROID_COSINE = 0.72f
    const val MIN_SAMPLE_COSINE = 0.66f

    @JvmStatic
    fun normalizeVector(vector: FloatArray?): FloatArray? {
        if (vector == null || vector.size < 32 || vector.size > 2048) return null
        var normSquared = 0.0
        for (value in vector) {
            if (!value.isFinite()) return null
            normSquared += value.toDouble() * value.toDouble()
        }
        if (!normSquared.isFinite() || normSquared < 1e-12) return null
        val norm = sqrt(normSquared).toFloat()
        return FloatArray(vector.size) { vector[it] / norm }
    }

    @JvmStatic
    fun cosineSimilarity(first: FloatArray?, second: FloatArray?): Float? {
        val a = normalizeVector(first) ?: return null
        val b = normalizeVector(second) ?: return null
        if (a.size != b.size) return null
        var dot = 0.0
        for (i in a.indices) dot += a[i].toDouble() * b[i].toDouble()
        if (!dot.isFinite()) return null
        return dot.coerceIn(-1.0, 1.0).toFloat()
    }

    @JvmStatic
    @Synchronized
    fun beginEnrollment(context: Context): Boolean {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove(KEY_PENDING)
            .putBoolean("enrolling", true)
            .commit()
    }

    /** Returns 1..3 on success, or -1 when the sample is invalid/incompatible. */
    @JvmStatic
    @Synchronized
    fun addEnrollmentSample(context: Context, vector: FloatArray?): Int {
        val normalized = normalizeVector(vector) ?: return -1
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean("enrolling", false)) return -1

        val pending = try {
            JSONArray(prefs.getString(KEY_PENDING, "[]") ?: "[]")
        } catch (_: Exception) {
            JSONArray()
        }
        if (pending.length() > 0) {
            val first = parseVector(pending.optJSONArray(0))
            if (first == null || first.size != normalized.size) {
                return -1
            }
        }
        if (pending.length() >= REQUIRED_SAMPLES) return -1
        pending.put(JSONArray(normalized.map { it.toDouble() }))
        val count = pending.length()

        if (count < REQUIRED_SAMPLES) {
            val saved = prefs.edit().putString(KEY_PENDING, pending.toString()).commit()
            return if (saved) count else -1
        }

        val samples = (0 until pending.length()).map { parseVector(pending.optJSONArray(it)) ?: return -1 }
        val centroid = FloatArray(normalized.size)
        for (sample in samples) for (i in centroid.indices) centroid[i] += sample[i] / REQUIRED_SAMPLES
        val normalizedCentroid = normalizeVector(centroid) ?: return -1
        val profiles = JSONArray()
        for (sample in samples) profiles.put(JSONArray(sample.map { it.toDouble() }))

        val committed = prefs.edit()
            .putString(KEY_ENROLLED, profiles.toString())
            .putString("centroid", JSONArray(normalizedCentroid.map { it.toDouble() }).toString())
            .putBoolean(KEY_ENROLLED_FLAG, true)
            .putBoolean("enrolling", false)
            .remove(KEY_PENDING)
            .commit()
        return if (committed) REQUIRED_SAMPLES else -1
    }

    @JvmStatic
    @Synchronized
    fun cancelEnrollment(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove(KEY_PENDING).putBoolean("enrolling", false).commit()
    }

    @JvmStatic
    fun enrollmentCount(context: Context): Int {
        return try {
            JSONArray(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_PENDING, "[]") ?: "[]").length()
        } catch (_: Exception) { 0 }
    }

    @JvmStatic
    fun isEnrolled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_ENROLLED_FLAG, false)) return false
        return try {
            val samples = JSONArray(prefs.getString(KEY_ENROLLED, "[]") ?: "[]")
            samples.length() == REQUIRED_SAMPLES && parseVector(prefs.getString("centroid", null)) != null
        } catch (_: Exception) { false }
    }

    @JvmStatic
    fun verify(context: Context, candidate: FloatArray?): Boolean {
        val normalizedCandidate = normalizeVector(candidate) ?: return false
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_ENROLLED_FLAG, false)) return false
        return try {
            val centroid = parseVector(prefs.getString("centroid", null)) ?: return false
            if (centroid.size != normalizedCandidate.size) return false
            val centroidScore = cosineSimilarity(centroid, normalizedCandidate) ?: return false
            if (centroidScore < MIN_CENTROID_COSINE) return false

            val samples = JSONArray(prefs.getString(KEY_ENROLLED, "[]") ?: "[]")
            if (samples.length() != REQUIRED_SAMPLES) return false
            var matches = 0
            for (i in 0 until samples.length()) {
                val sample = parseVector(samples.optJSONArray(i)) ?: return false
                val score = cosineSimilarity(sample, normalizedCandidate) ?: return false
                if (score >= MIN_SAMPLE_COSINE) matches++
            }
            matches >= 2
        } catch (_: Exception) { false }
    }

    @JvmStatic
    @Synchronized
    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun parseVector(array: JSONArray?): FloatArray? {
        if (array == null || array.length() < 32 || array.length() > 2048) return null
        return try {
            FloatArray(array.length()) { array.getDouble(it).toFloat() }.let { normalizeVector(it) }
        } catch (_: Exception) { null }
    }

    private fun parseVector(json: String?): FloatArray? {
        if (json.isNullOrBlank()) return null
        return try {
            parseVector(JSONArray(json))
        } catch (_: Exception) { null }
    }
}
