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
 * Optional Hooshi unified chat client. The API key is encrypted with an Android Keystore AES-GCM key.
 * Online answers are plain text only; phone commands remain handled by the local command engine.
 */
public final class OpenRouterClient {
    private static final String PREFS = "rani_settings";
    private static final String KEY_ALIAS = "RANI_HOOSHI_AES";
    private static final String API_URL = "https://api.hooshi.ai/v1/chat/completions";
    private static final String DEFAULT_MODEL = "gemini/gemini-3.6-flash";
    private static volatile String lastError = null;

    private OpenRouterClient() {}

    /** API keys are single-line tokens; remove all pasted whitespace before storage/use. */
    private static String normalizeApiKey(String value) {
        return value == null ? "" : value.replaceAll("\\s+", "");
    }

    public static boolean saveApiKey(Context context, String apiKey) {
        String normalizedKey = normalizeApiKey(apiKey);
        if (!normalizedKey.startsWith("hk-") || normalizedKey.length() < 12) return false;
        try {
            SecretKey key = getOrCreateKey();
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key);
            byte[] encrypted = cipher.doFinal(normalizedKey.getBytes(StandardCharsets.UTF_8));
            SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            prefs.edit()
                    .putString("online_key_iv", Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP))
                    .putString("online_key_cipher", Base64.encodeToString(encrypted, Base64.NO_WRAP))
                    .apply();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean hasApiKey(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return prefs.contains("online_key_iv") && prefs.contains("online_key_cipher");
    }

    public static void clearApiKey(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .remove("online_key_iv").remove("online_key_cipher").apply();
        try {
            KeyStore store = KeyStore.getInstance("AndroidKeyStore");
            store.load(null);
            if (store.containsAlias(KEY_ALIAS)) store.deleteEntry(KEY_ALIAS);
        } catch (Exception ignored) { }
    }

    public static String getModel(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString("online_model", DEFAULT_MODEL);
    }

    public static void setModel(Context context, String model) {
        String value = model == null ? "" : model.trim();
        if (value.isEmpty()) value = DEFAULT_MODEL;
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("online_model", value).apply();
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
        return request(context, userText, true);
    }

    public static String testConnection(Context context) {
        if (!hasApiKey(context)) {
            lastError = "کلید API ذخیره نشده است.";
            return null;
        }
        return request(context, "فقط بنویس: اتصال رانی موفق است.", false);
    }

    public static String getLastError() { return lastError; }

    private static String request(Context context, String userText, boolean allowHistory) {
        HttpURLConnection connection = null;
        lastError = null;
        try {
            String apiKey = normalizeApiKey(readApiKey(context));
            if (apiKey.isEmpty()) {
                lastError = "کلید API خالی است. کلید را دوباره وارد کن.";
                return null;
            }

            JSONObject body = new JSONObject();
            body.put("model", getModel(context));
            body.put("temperature", 0.6);
            body.put("max_tokens", 600);
            JSONArray messages = new JSONArray();
            String safeUserText = redactSecrets(userText == null ? "" : userText);
            messages.put(new JSONObject()
                    .put("role", "system")
                    .put("content", "You are RANI, a friendly and accurate bilingual Persian-English assistant. Detect the user message language and answer in that same language. Preserve context across the supplied recent messages. If you do not know, say so honestly. Do not execute phone commands or claim you changed the phone. For live information, clearly state that live web access is unavailable."));
            boolean historyEnabled = allowHistory && context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getBoolean("online_history_enabled", false);
            boolean currentMessageIncluded = false;
            if (historyEnabled) {
                JSONArray history = ChatMessageStore.load(context);
                int start = Math.max(0, history.length() - 12);
                for (int i = start; i < history.length(); i++) {
                    JSONObject item = history.optJSONObject(i);
                    if (item == null) continue;
                    String role = item.optString("role", "");
                    String content = redactSecrets(item.optString("text", "").trim());
                    if ((! "user".equals(role) && ! "assistant".equals(role)) || content.isEmpty()) continue;
                    if (content.length() > 1200) content = content.substring(0, 1200);
                    messages.put(new JSONObject().put("role", role).put("content", content));
                    if (i == history.length() - 1 && "user".equals(role)
                            && content.equals(safeUserText.trim())) currentMessageIncluded = true;
                }
            }
            if (!currentMessageIncluded) {
                messages.put(new JSONObject().put("role", "user").put("content", safeUserText));
            }
            body.put("messages", messages);

            connection = (HttpURLConnection) new URL(API_URL).openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(12000);
            connection.setReadTimeout(60000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Authorization", "Bearer " + apiKey);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("X-Client-Name", "RANI AI Android");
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
            if (status < 200 || status >= 300) {
                lastError = "خطای HTTP " + status + ": " + response;
                if (lastError.length() > 700) lastError = lastError.substring(0, 700);
                return null;
            }

            JSONObject json = new JSONObject(response);
            JSONArray choices = json.optJSONArray("choices");
            if (choices == null || choices.length() == 0) return null;
            JSONObject message = choices.getJSONObject(0).optJSONObject("message");
            if (message == null) return null;
            String answer = message.optString("content", "").trim();
            if (answer.isEmpty()) { lastError = "پاسخ سرور خالی بود یا قالب پاسخ قابل‌خواندن نبود."; return null; }
            lastError = null;
            return answer;
        } catch (Exception e) {
            lastError = e.getClass().getSimpleName() + ": " + String.valueOf(e.getMessage());
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static String redactSecrets(String value) {
        if (value == null || value.isEmpty()) return "";
        return value.replaceAll("(?i)hk-[A-Za-z0-9_-]{8,}", "[API_KEY_REDACTED]")
                .replaceAll("(?i)sk-[A-Za-z0-9_-]{8,}", "[SECRET_REDACTED]")
                .replaceAll("(?i)Bearer\\s+\\S+", "Bearer [REDACTED]");
    }

    private static String readApiKey(Context context) throws Exception {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String ivText = prefs.getString("online_key_iv", null);
        String cipherText = prefs.getString("online_key_cipher", null);
        if (ivText == null || cipherText == null) return null;
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(),
                new GCMParameterSpec(128, Base64.decode(ivText, Base64.NO_WRAP)));
        byte[] plain = cipher.doFinal(Base64.decode(cipherText, Base64.NO_WRAP));
        return normalizeApiKey(new String(plain, StandardCharsets.UTF_8));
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
