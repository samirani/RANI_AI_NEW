package com.rani.ai;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Optional OpenRouter chat client. The API key is encrypted with an Android Keystore AES-GCM key.
 * Online answers are plain text only; phone commands remain handled by the local command engine.
 */
public final class OpenRouterClient {
    private static final String PREFS = "rani_settings";
    private static final String KEY_ALIAS = "RANI_OPENROUTER_AES";
    private static final String API_URL = "https://openrouter.ai/api/v1/chat/completions";
    private static final String DEFAULT_MODEL = "openrouter/free";

    private OpenRouterClient() {}

    public static boolean saveApiKey(Context context, String apiKey) {
        if (apiKey == null || apiKey.trim().isEmpty()) return false;
        try {
            SecretKey key = getOrCreateKey();
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key);
            byte[] encrypted = cipher.doFinal(apiKey.trim().getBytes(StandardCharsets.UTF_8));
            SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            prefs.edit()
                    .putString("openrouter_key_iv", Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP))
                    .putString("openrouter_key_cipher", Base64.encodeToString(encrypted, Base64.NO_WRAP))
                    .apply();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean hasApiKey(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return prefs.contains("openrouter_key_iv") && prefs.contains("openrouter_key_cipher");
    }

    public static void clearApiKey(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .remove("openrouter_key_iv").remove("openrouter_key_cipher").apply();
        try {
            KeyStore store = KeyStore.getInstance("AndroidKeyStore");
            store.load(null);
            if (store.containsAlias(KEY_ALIAS)) store.deleteEntry(KEY_ALIAS);
        } catch (Exception ignored) { }
    }

    public static String getModel(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString("openrouter_model", DEFAULT_MODEL);
    }

    public static void setModel(Context context, String model) {
        String value = model == null ? "" : model.trim();
        if (value.isEmpty()) value = DEFAULT_MODEL;
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("openrouter_model", value).apply();
    }

    public static boolean isEnabled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean("online_brain_enabled", false);
    }

    public static void setEnabled(Context context, boolean enabled) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean("online_brain_enabled", enabled).apply();
    }

    public static String respond(Context context, String userText) {
        if (userText == null || userText.trim().isEmpty() || !isEnabled(context) || !hasApiKey(context)) return null;
        HttpURLConnection connection = null;
        try {
            String apiKey = readApiKey(context);
            if (apiKey == null || apiKey.isEmpty()) return null;

            JSONObject body = new JSONObject();
            body.put("model", getModel(context));
            body.put("temperature", 0.6);
            body.put("max_tokens", 600);
            JSONArray messages = new JSONArray();
            messages.put(new JSONObject()
                    .put("role", "system")
                    .put("content", "تو رانی هستی، دستیار فارسی صمیمی و دقیق. فقط به فارسی روشن و طبیعی پاسخ بده. اگر پاسخ را نمی‌دانی صادقانه بگو. فرمان‌های گوشی را اجرا نکن و ادعا نکن کاری روی گوشی انجام داده‌ای. برای کارهای نیازمند اطلاعات زنده، محدودیت نداشتن ابزار وب را شفاف بگو."));
            messages.put(new JSONObject().put("role", "user").put("content", userText));
            body.put("messages", messages);

            connection = (HttpURLConnection) new URL(API_URL).openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(12000);
            connection.setReadTimeout(25000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Authorization", "Bearer " + apiKey);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("HTTP-Referer", "https://github.com/samirani/RANI_AI_NEW");
            connection.setRequestProperty("X-Title", "RANI AI");
            byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(payload.length);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(payload);
                output.flush();
            }

            int status = connection.getResponseCode();
            InputStream stream = status >= 200 && status < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            String response = readAll(stream);
            if (status < 200 || status >= 300) return null;

            JSONObject json = new JSONObject(response);
            JSONArray choices = json.optJSONArray("choices");
            if (choices == null || choices.length() == 0) return null;
            JSONObject message = choices.getJSONObject(0).optJSONObject("message");
            if (message == null) return null;
            String answer = message.optString("content", "").trim();
            return answer.isEmpty() ? null : answer;
        } catch (Exception e) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static String readApiKey(Context context) throws Exception {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String ivText = prefs.getString("openrouter_key_iv", null);
        String cipherText = prefs.getString("openrouter_key_cipher", null);
        if (ivText == null || cipherText == null) return null;
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(),
                new GCMParameterSpec(128, Base64.decode(ivText, Base64.NO_WRAP)));
        byte[] plain = cipher.doFinal(Base64.decode(cipherText, Base64.NO_WRAP));
        return new String(plain, StandardCharsets.UTF_8);
    }

    private static SecretKey getOrCreateKey() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (store.containsAlias(KEY_ALIAS)) {
            return ((SecretKey) store.getKey(KEY_ALIAS, null));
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

    private static String readAll(InputStream input) throws Exception {
        if (input == null) return "";
        StringBuilder builder = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) builder.append(line);
        }
        return builder.toString();
    }
}
