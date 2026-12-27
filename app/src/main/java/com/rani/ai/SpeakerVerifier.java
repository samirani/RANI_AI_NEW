package com.rani.ai;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Local Sherpa-ONNX speaker-embedding enrollment and comparison.
 * This is a similarity gate, not liveness detection; recorded/replayed voices
 * may still pass and thresholds need device/user calibration.
 */
public final class SpeakerVerifier {
    private static final String PREFS = "rani_speaker_profile";
    private static final String KEY_VECTOR = "owner_xvector";
    private static final String KEY_ENROLL_COUNT = "enroll_count";
    private static final int REQUIRED_SAMPLES = 3;
    // Initial CAM++ threshold; calibrate with clean and noisy samples on the target phone.
    private static final double MIN_COSINE = 0.50;
    private SpeakerVerifier() {}

    public static float[] extractVector(String resultJson) {
        try {
            JSONObject obj = new JSONObject(resultJson);
            JSONArray array = obj.optJSONArray("spk");
            if (array == null || array.length() < 32) return null;
            float[] vector = new float[array.length()];
            double normSquared = 0;
            for (int i = 0; i < array.length(); i++) {
                double value = array.getDouble(i);
                if (Double.isNaN(value) || Double.isInfinite(value)) return null;
                vector[i] = (float) value;
                normSquared += value * value;
            }
            if (normSquared < 1e-12) return null;
            return normalize(vector);
        } catch (Exception e) { return null; }
    }

    public static synchronized int addEnrollmentSample(Context context, float[] vector) {
        if (vector == null || vector.length < 32) return -1;
        for (float value : vector) if (Float.isNaN(value) || Float.isInfinite(value)) return -1;
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String encoded = p.getString("pending_sum", "");
        int count = p.getInt(KEY_ENROLL_COUNT, 0);
        float[] sum = parse(encoded);
        if (sum == null || sum.length != vector.length) { sum = new float[vector.length]; count = 0; }
        for (int i = 0; i < vector.length; i++) sum[i] += vector[i];
        count++;
        if (count >= REQUIRED_SAMPLES) {
            for (int i = 0; i < sum.length; i++) sum[i] /= count;
            float[] profile = normalize(sum);
            p.edit().putString(KEY_VECTOR, encode(profile)).remove("pending_sum")
                    .putInt(KEY_ENROLL_COUNT, 0).putBoolean("enrolled", true).apply();
            return REQUIRED_SAMPLES;
        }
        p.edit().putString("pending_sum", encode(sum)).putInt(KEY_ENROLL_COUNT, count).apply();
        return count;
    }

    public static synchronized void beginEnrollment(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .remove("pending_sum").putInt(KEY_ENROLL_COUNT, 0)
                .putBoolean("enroll_requested", false).apply();
    }

    public static synchronized void cancelEnrollment(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .remove("pending_sum").putInt(KEY_ENROLL_COUNT, 0)
                .putBoolean("enroll_requested", false).apply();
    }

    public static boolean consumeEnrollmentRequest(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean requested = p.getBoolean("enroll_requested", false);
        if (requested) p.edit().putBoolean("enroll_requested", false).apply();
        return requested;
    }

    public static int enrollmentCount(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_ENROLL_COUNT, 0);
    }

    public static boolean isEnrolled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("enrolled", false)
                && context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).contains(KEY_VECTOR);
    }

    public static boolean verify(Context context, float[] candidate) {
        if (candidate == null) return false;
        String saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_VECTOR, "");
        float[] profile = parse(saved);
        if (profile == null || profile.length != candidate.length) return false;
        double score = cosine(profile, normalize(candidate));
        return score >= MIN_COSINE;
    }

    public static void clear(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply();
    }

    private static float[] normalize(float[] v) {
        double norm = 0;
        for (float x : v) norm += x * x;
        norm = Math.sqrt(norm);
        if (norm < 1e-9) return v;
        float[] out = v.clone();
        for (int i = 0; i < out.length; i++) out[i] /= (float) norm;
        return out;
    }
    private static double cosine(float[] a, float[] b) {
        double dot = 0;
        for (int i = 0; i < a.length; i++) dot += a[i] * b[i];
        return dot;
    }
    private static String encode(float[] v) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < v.length; i++) { if (i > 0) b.append(','); b.append(v[i]); }
        return b.toString();
    }
    private static float[] parse(String s) {
        if (s == null || s.isEmpty()) return null;
        try {
            String[] parts = s.split(",");
            float[] v = new float[parts.length];
            for (int i = 0; i < parts.length; i++) v[i] = Float.parseFloat(parts[i]);
            return v;
        } catch (Exception e) { return null; }
    }
}
