package com.rani.ai;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class AiClient {
    public interface Callback { void onResult(String answer); }
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private AiClient() {}

    public static boolean isConfigured(Context context) {
        SharedPreferences p = context.getSharedPreferences("rani_settings", Context.MODE_PRIVATE);
        return !p.getString("api_key", "").trim().isEmpty();
    }

    public static void ask(Context context, String question, Callback callback) {
        Context app = context.getApplicationContext();
        EXECUTOR.execute(() -> {
            String answer;
            try {
                SharedPreferences p = app.getSharedPreferences("rani_settings", Context.MODE_PRIVATE);
                String key = p.getString("api_key", "").trim();
                String endpoint = p.getString("api_endpoint", "https://api.openai.com/v1/chat/completions").trim();
                String model = p.getString("api_model", "gpt-4o-mini").trim();
                if (key.isEmpty()) {
                    answer = "برای پاسخ‌گویی هوشمند، کلید سرویس هوش مصنوعی را در تنظیمات رانی وارد کن. فعلاً فرمان‌های داخلی گوشی فعال هستند.";
                } else {
                    if (endpoint.isEmpty()) endpoint = "https://api.openai.com/v1/chat/completions";
                    if (!endpoint.endsWith("/chat/completions")) endpoint = endpoint.replaceAll("/+$", "") + "/chat/completions";
                    if (model.isEmpty()) model = "gpt-4o-mini";
                    JSONObject body = new JSONObject();
                    body.put("model", model);
                    body.put("temperature", 0.6);
                    JSONArray messages = new JSONArray();
                    JSONObject system = new JSONObject();
                    system.put("role", "system");
                    system.put("content", "تو رانی، یک دستیار فارسی‌زبان صمیمی و دقیق هستی. همیشه فارسی پاسخ بده، پاسخ‌ها را روشن و کاربردی نگه دار و اگر از انجام کاری در گوشی مطمئن نیستی ادعا نکن.");
                    messages.put(system);
                    JSONObject user = new JSONObject();
                    user.put("role", "user");
                    user.put("content", question);
                    messages.put(user);
                    body.put("messages", messages);

                    HttpURLConnection connection = (HttpURLConnection) new URL(endpoint).openConnection();
                    try {
                        connection.setRequestMethod("POST");
                        connection.setConnectTimeout(20000);
                        connection.setReadTimeout(30000);
                        connection.setDoOutput(true);
                        connection.setRequestProperty("Authorization", "Bearer " + key);
                        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                        byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
                        connection.setFixedLengthStreamingMode(payload.length);
                        try (OutputStream out = connection.getOutputStream()) { out.write(payload); }
                        int code = connection.getResponseCode();
                        InputStream stream = code >= 200 && code < 300 ? connection.getInputStream() : connection.getErrorStream();
                        StringBuilder response = new StringBuilder();
                        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                            String line;
                            while ((line = reader.readLine()) != null) response.append(line);
                        }
                        JSONObject json = new JSONObject(response.toString());
                        if (code >= 200 && code < 300) {
                            answer = json.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content").trim();
                        } else {
                            String detail = json.optJSONObject("error") != null ? json.getJSONObject("error").optString("message", "خطای سرویس") : "خطای سرویس";
                            answer = "ارتباط با هوش مصنوعی ناموفق بود: " + detail;
                        }
                    } finally {
                        connection.disconnect();
                    }
                }
            } catch (Exception e) {
                answer = "الان نتونستم به سرویس هوش مصنوعی وصل بشم. اینترنت و تنظیمات اتصال را بررسی کن.";
            }
            final String result = answer;
            if (callback != null) callback.onResult(result);
        });
    }
}
