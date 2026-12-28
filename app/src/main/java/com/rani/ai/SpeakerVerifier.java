package com.rani.ai;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Experimental local speaker-embedding enrollment and comparison.
 * Only normalized embeddings are stored, encrypted with Android Keystore AES-GCM.
 * Similarity is not identity proof, liveness detection, authentication or authorization.
 */
public final class SpeakerVerifier {
    private static final String PREFS = "rani_speaker_profile";
    private static final String KEY_VECTOR = "owner_xvector";
    private static final String KEY_ALIAS = "rani_speaker_profile_aes";
    private static final String ENCRYPTED_PREFIX = "enc:";
    private static final int REQUIRED_SAMPLES = 3;
    private static final double EXPERIMENTAL_MIN_COSINE = 0.50;

    private static float[] pendingSum;
    private static int pendingCount;
    private static volatile String lastError;

    private SpeakerVerifier() {}

    public static String getLastError() { return lastError; }

    public static float[] extractVector(String resultJson) {
        try {
            JSONObject obj = new JSONObject(resultJson);
            JSONArray array = obj.optJSONArray("spk");
            if (array == null || array.length() != 192) return null;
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

    /** Returns 1..2 while collecting, 3 when saved, -1 for poor sample, -2 for secure-storage failure. */
    public static synchronized int addEnrollmentSample(Context context, float[] vector) {
        lastError = null;
        if (vector == null || vector.length < 32) return -1;
        for (float value : vector) if (Float.isNaN(value) || Float.isInfinite(value)) return -1;

        if (pendingSum == null || pendingSum.length != vector.length) {
            pendingSum = new float[vector.length];
            pendingCount = 0;
        }
        for (int i = 0; i < vector.length; i++) pendingSum[i] += vector[i];
        pendingCount++;

        if (pendingCount < REQUIRED_SAMPLES) return pendingCount;

        float[] average = pendingSum.clone();
        for (int i = 0; i < average.length; i++) average[i] /= pendingCount;
        float[] profile = normalize(average);
        double norm = 0;
        for (float value : profile) norm += value * value;
        if (norm < 1e-12) {
            pendingSum = null;
            pendingCount = 0;
            return -1;
        }

        try {
            String encrypted = encrypt(encode(profile));
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString(KEY_VECTOR, ENCRYPTED_PREFIX + encrypted)
                    .putBoolean("enrolled", true)
                    .apply();
            pendingSum = null;
            pendingCount = 0;
            lastError = null;
            return REQUIRED_SAMPLES;
        } catch (Exception e) {
            pendingSum = null;
            pendingCount = 0;
            lastError = "ذخیره امن امضای صوتی در Android Keystore ناموفق بود.";
            return -2;
        }
    }

    public static synchronized void beginEnrollment(Context context) {
        pendingSum = null;
        pendingCount = 0;
        lastError = null;
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean("enroll_requested", false).apply();
    }

    public static synchronized void cancelEnrollment(Context context) {
        pendingSum = null;
        pendingCount = 0;
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean("enroll_requested", false).apply();
    }

    public static boolean consumeEnrollmentRequest(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean requested = p.getBoolean("enroll_requested", false);
        if (requested) p.edit().putBoolean("enroll_requested", false).apply();
        return requested;
    }

    public static synchronized int enrollmentCount(Context context) {
        return pendingCount;
    }

    public static boolean isEnrolled(Context context) {
        lastError = null;
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!prefs.getBoolean("enrolled", false)) return false;
        return loadProfile(context) != null;
    }

    public static double similarity(Context context, float[] candidate) {
        if (candidate == null) return -1.0;
        float[] profile = loadProfile(context);
        if (profile == null || profile.length != candidate.length) return -1.0;
        return cosine(profile, normalize(candidate));
    }

    public static boolean verify(Context context, float[] candidate) {
        double score = similarity(context, candidate);
        return score >= EXPERIMENTAL_MIN_COSINE;
    }

    public static synchronized void clear(Context context) {
        pendingSum = null;
        pendingCount = 0;
        lastError = null;
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply();
        try {
            KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
            keyStore.load(null);
            if (keyStore.containsAlias(KEY_ALIAS)) keyStore.deleteEntry(KEY_ALIAS);
        } catch (Exception ignored) { }
    }

    private static float[] loadProfile(Context context) {
        lastError = null;
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String stored = prefs.getString(KEY_VECTOR, "");
        if (stored == null || stored.isEmpty()) return null;
        try {
            String plain;
            if (stored.startsWith(ENCRYPTED_PREFIX)) {
                plain = decrypt(stored.substring(ENCRYPTED_PREFIX.length()));
            } else {
                // One-time migration of older unencrypted local profiles.
                float[] legacy = parse(stored);
                if (legacy == null) {
                    prefs.edit().remove(KEY_VECTOR).putBoolean("enrolled", false).apply();
                    return null;
                }
                plain = encode(legacy);
                String encrypted = encrypt(plain);
                prefs.edit().putString(KEY_VECTOR, ENCRYPTED_PREFIX + encrypted).apply();
                return legacy;
            }
            return parse(plain);
        } catch (Exception e) {
            lastError = "امضای صوتی ذخیره‌شده قابل رمزگشایی نیست؛ ممکن است کلید امن گوشی تغییر کرده باشد.";
            if (!stored.startsWith(ENCRYPTED_PREFIX)) {
                prefs.edit().remove(KEY_VECTOR).putBoolean("enrolled", false).apply();
            }
            return null;
        }
    }

    private static SecretKey getOrCreateKey() throws Exception {
        KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
        keyStore.load(null);
        if (keyStore.containsAlias(KEY_ALIAS)) {
            return (SecretKey) keyStore.getKey(KEY_ALIAS, null);
        }
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build());
        return generator.generateKey();
    }

    private static String encrypt(String plainText) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey());
        byte[] iv = cipher.getIV();
        byte[] encrypted = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));
        byte[] combined = new byte[iv.length + encrypted.length];
        System.arraycopy(iv, 0, combined, 0, iv.length);
        System.arraycopy(encrypted, 0, combined, iv.length, encrypted.length);
        return Base64.encodeToString(combined, Base64.NO_WRAP);
    }

    private static String decrypt(String encoded) throws Exception {
        byte[] combined = Base64.decode(encoded, Base64.NO_WRAP);
        if (combined.length <= 12) throw new IllegalArgumentException("Invalid encrypted profile");
        byte[] iv = Arrays.copyOfRange(combined, 0, 12);
        byte[] encrypted = Arrays.copyOfRange(combined, 12, combined.length);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), new GCMParameterSpec(128, iv));
        return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
    }

    private static float[] normalize(float[] vector) {
        double norm = 0;
        for (float value : vector) norm += value * value;
        norm = Math.sqrt(norm);
        if (norm < 1e-9) return vector.clone();
        float[] output = vector.clone();
        for (int i = 0; i < output.length; i++) output[i] /= (float) norm;
        return output;
    }

    private static double cosine(float[] a, float[] b) {
        double dot = 0;
        for (int i = 0; i < a.length; i++) dot += a[i] * b[i];
        return dot;
    }

    private static String encode(float[] vector) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < vector.length; i++) {
            if (i > 0) out.append(',');
            out.append(vector[i]);
        }
        return out.toString();
    }

    private static float[] parse(String value) {
        if (value == null || value.isEmpty()) return null;
        try {
            String[] parts = value.split(",");
            float[] vector = new float[parts.length];
            for (int i = 0; i < parts.length; i++) {
                vector[i] = Float.parseFloat(parts[i]);
                if (Float.isNaN(vector[i]) || Float.isInfinite(vector[i])) return null;
            }
            return vector;
        } catch (Exception e) { return null; }
    }
}
