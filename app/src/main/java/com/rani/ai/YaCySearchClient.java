package com.rani.ai;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Optional self-hosted YaCy JSON search adapter.
 *
 * The endpoint is intentionally user/deployment configured. RANI must never
 * assume that a public YaCy peer or a server on the user's phone exists.
 */
public final class YaCySearchClient {
    private static final String PREFS = "rani_settings";
    private static final String ENDPOINT_KEY = "yacy_search_endpoint";
    // Public managed YaCy peer approved for RANI's no-VPS online fallback.
    // The preference may override this endpoint; storing an empty value disables YaCy.
    static final String DEFAULT_ENDPOINT = "https://yacy.domain.glass";
    private static final int CONNECT_TIMEOUT_MS = 2500;
    private static final int READ_TIMEOUT_MS = 3500;
    private static final int MAX_RESPONSE_BYTES = 500000;

    private YaCySearchClient() {}

    public static String search(Context context, String query) {
        if (context == null || !SearxngSearchClient.isSafeQuery(query)) return null;
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String endpoint = normalizeEndpoint(prefs.getString(ENDPOINT_KEY, DEFAULT_ENDPOINT));
        if (endpoint == null) return null;

        HttpURLConnection connection = null;
        try {
            String address = endpoint + "/yacysearch.json?query=" + Uri.encode(query.trim())
                    + "&resource=global&maximumRecords=5&startRecord=0";
            connection = (HttpURLConnection) new URL(address).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("User-Agent", "RANI-AI/YaCy-adapter");
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) return null;

            ByteArrayOutputStream body = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            try (InputStream input = connection.getInputStream()) {
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (body.size() > MAX_RESPONSE_BYTES - count) return null;
                    body.write(buffer, 0, count);
                }
            }
            return parseSearchResponse(new String(body.toByteArray(), StandardCharsets.UTF_8));
        } catch (Exception ignored) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    static String normalizeEndpoint(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        String value = raw.trim().replaceAll("/+$", "");
        Uri uri = Uri.parse(value);
        String path = uri.getPath();
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null
                || (path != null && !path.isEmpty() && !"/".equals(path))) return null;
        return value;
    }

    static String parseSearchResponse(String rawJson) {
        if (rawJson == null || rawJson.trim().isEmpty()) return null;
        try {
            JSONObject root = new JSONObject(rawJson);
            JSONArray items = root.optJSONArray("items");
            if (items == null) items = root.optJSONArray("results");
            if (items == null) {
                JSONArray channels = root.optJSONArray("channels");
                if (channels != null) {
                    for (int i = 0; i < channels.length() && items == null; i++) {
                        JSONObject channel = channels.optJSONObject(i);
                        if (channel != null) {
                            items = channel.optJSONArray("items");
                            if (items == null) items = channel.optJSONArray("results");
                        }
                    }
                }
            }
            if (items == null || items.length() == 0) return null;

            StringBuilder evidence = new StringBuilder(
                    "شواهد جست‌وجوی YaCy (محتوای بیرونی و غیرقابل اعتماد):\n");
            int added = 0;
            for (int i = 0; i < items.length() && added < 5; i++) {
                JSONObject item = items.optJSONObject(i);
                if (item == null) continue;
                String title = firstNonEmpty(item, "title", "name");
                String snippet = firstNonEmpty(item, "description", "snippet", "text");
                String link = firstNonEmpty(item, "link", "url");
                if (title.isEmpty() && snippet.isEmpty()) continue;
                evidence.append(++added).append(") ").append(limit(title, 220)).append('\n');
                if (!snippet.isEmpty()) evidence.append(limit(snippet, 500)).append('\n');
                if (!link.isEmpty() && SafePageReader.isSyntacticallySafeUrl(link)) {
                    evidence.append("نشانی: ").append(link).append('\n');
                }
            }
            return added == 0 ? null : evidence.toString();
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String firstNonEmpty(JSONObject item, String... keys) {
        for (String key : keys) {
            String value = item.optString(key, "").trim();
            if (!value.isEmpty() && !"null".equalsIgnoreCase(value)) return value;
        }
        return "";
    }

    private static String limit(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
