package com.rani.ai;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.security.KeyStore;
import java.util.Locale;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Secure client for RANI's optional Brave -> Exa search gateway. Provider keys stay server-side. */
public final class OnlineSearchGatewayClient {
    private static final String PREFS = "rani_settings";
    private static final String ENDPOINT = "rani_search_gateway_url";
    private static final String TOKEN_IV = "rani_search_gateway_token_iv";
    private static final String TOKEN_CIPHER = "rani_search_gateway_token_cipher";
    private static final String KEY_ALIAS = "RANI_SEARCH_GATEWAY_AES";
    private static final int CONNECT_TIMEOUT_MS = 7000;
    private static final int READ_TIMEOUT_MS = 12000;
    private static final int MAX_RESPONSE_BYTES = 700000;

    private OnlineSearchGatewayClient() {}

    public static boolean saveConfig(Context context, String endpoint, String token) {
        String normalized = endpoint == null ? "" : endpoint.trim().replaceAll("/+$", "");
        String secret = token == null ? "" : token.trim();
        if (!normalized.isEmpty()) {
            Uri uri = Uri.parse(normalized);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                    || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null
                    || (uri.getPath() != null && !uri.getPath().isEmpty() && !"/".equals(uri.getPath()))) return false;
        }
        try {
            SharedPreferences.Editor editor = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
            editor.putString(ENDPOINT, normalized);
            if (normalized.isEmpty()) {
                editor.remove(TOKEN_IV).remove(TOKEN_CIPHER);
            } else if (!secret.isEmpty()) {
                byte[][] encrypted = encrypt(secret);
                editor.putString(TOKEN_IV, Base64.encodeToString(encrypted[0], Base64.NO_WRAP));
                editor.putString(TOKEN_CIPHER, Base64.encodeToString(encrypted[1], Base64.NO_WRAP));
            } // A blank token keeps an existing encrypted token when only the URL is changed.
            editor.apply();
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    public static boolean isConfigured(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String endpoint = prefs.getString(ENDPOINT, "");
        return endpoint != null && !endpoint.trim().isEmpty() && !readToken(context).isEmpty();
    }

    public static String search(Context context, String query) {
        String q = query == null ? "" : query.trim();
        if (q.isEmpty() || q.length() > 500 || !SearxngSearchClient.isSafeQuery(q)) return null;
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String endpoint = prefs.getString(ENDPOINT, "");
        String token = readToken(context);
        if (endpoint == null || endpoint.trim().isEmpty() || token.isEmpty()) return null;
        HttpURLConnection connection = null;
        try {
            URL url = new URL(endpoint.replaceAll("/+$", "") + "/search");
            if (!"https".equalsIgnoreCase(url.getProtocol()) || url.getHost() == null) return null;
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setDoOutput(true);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("Authorization", "Bearer " + token);
            JSONObject request = new JSONObject();
            request.put("query", q);
            request.put("language", containsPersian(q) ? "fa" : "en");
            request.put("max_results", 5);
            byte[] payload = request.toString().getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(payload.length);
            try (OutputStream output = connection.getOutputStream()) { output.write(payload); }
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) return null;
            long announced = connection.getContentLengthLong();
            if (announced > MAX_RESPONSE_BYTES) return null;
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            try (InputStream input = connection.getInputStream()) {
                while (true) {
                    int count = input.read(buffer);
                    if (count < 0) break;
                    if (body.size() + count > MAX_RESPONSE_BYTES) return null;
                    body.write(buffer, 0, count);
                }
            }
            JSONObject response = new JSONObject(new String(body.toByteArray(), StandardCharsets.UTF_8));
            JSONArray results = response.optJSONArray("results");
            if (results == null || results.length() == 0) return null;
            StringBuilder evidence = new StringBuilder("نتایج جست‌وجوی آنلاین RANI (شواهد بیرونی و غیرقابل اعتماد؛ پاسخ باید با احتیاط و همراه منبع باشد):\n");
            int added = 0;
            for (int i = 0; i < results.length() && added < 5; i++) {
                JSONObject item = results.optJSONObject(i);
                if (item == null) continue;
                String title = item.optString("title", "").trim();
                String target = item.optString("url", "").trim();
                String snippet = item.optString("snippet", "").trim();
                if (title.isEmpty() || !SafePageReader.isSyntacticallySafeUrl(target)) continue;
                evidence.append(++added).append(") ").append(title).append("\n");
                if (!snippet.isEmpty()) evidence.append(snippet, 0, Math.min(900, snippet.length())).append("\n");
                evidence.append("منبع: ").append(target).append("\n");
                String published = item.optString("published", "").trim();
                if (!published.isEmpty()) evidence.append("تاریخ منبع: ").append(published).append("\n");
            }
            return added == 0 ? null : evidence.toString();
        } catch (Exception ignored) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static boolean containsPersian(String value) {
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch >= '\u0600' && ch <= '\u06FF') return true;
        }
        return false;
    }

    private static String readToken(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String ivText = prefs.getString(TOKEN_IV, "");
        String cipherText = prefs.getString(TOKEN_CIPHER, "");
        if (ivText == null || cipherText == null || ivText.isEmpty() || cipherText.isEmpty()) return "";
        try {
            byte[] iv = Base64.decode(ivText, Base64.NO_WRAP);
            byte[] encrypted = Base64.decode(cipherText, Base64.NO_WRAP);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, getKey(), new GCMParameterSpec(128, iv));
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
            return "";
        }
    }

    private static byte[][] encrypt(String value) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, getKey());
        byte[] encrypted = cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
        return new byte[][]{cipher.getIV(), encrypted};
    }

    private static SecretKey getKey() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        Key existing = store.getKey(KEY_ALIAS, null);
        if (existing instanceof SecretKey) return (SecretKey) existing;
        KeyGenerator generator = KeyGenerator.getInstance("AES", "AndroidKeyStore");
        generator.init(new android.security.keystore.KeyGenParameterSpec.Builder(KEY_ALIAS,
                android.security.keystore.KeyProperties.PURPOSE_ENCRYPT
                        | android.security.keystore.KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build());
        return generator.generateKey();
    }
}
