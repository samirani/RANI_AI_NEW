package com.rani.ai;

import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Independent no-key encyclopedia fallback using the documented MediaWiki Action API.
 * This is a bounded knowledge-search adapter, not a promise of general web coverage.
 */
public final class WikimediaSearchClient {
    private static final String PERSIAN_API = "https://fa.wikipedia.org/w/api.php";
    private static final String ENGLISH_API = "https://en.wikipedia.org/w/api.php";
    private static final int CONNECT_TIMEOUT_MS = 2500;
    private static final int READ_TIMEOUT_MS = 3000;
    private static final long TOTAL_BUDGET_MS = 7500L;
    private static final int MAX_RESPONSE_BYTES = 450000;

    private WikimediaSearchClient() {}

    public static String search(String originalQuery, String translatedQuery) {
        if (!SearxngSearchClient.isSafeQuery(originalQuery)) return null;
        long deadline = android.os.SystemClock.elapsedRealtime() + TOTAL_BUDGET_MS;
        String result = searchEndpoint(PERSIAN_API, originalQuery, deadline, "fa");
        if (RaniSearchEngine.hasEvidence(result)) return result;

        String english = translatedQuery == null || translatedQuery.trim().isEmpty()
                ? SearchQueryTranslator.translateKnown(originalQuery) : translatedQuery;
        if (english == null || english.trim().isEmpty()
                || !SearxngSearchClient.isSafeQuery(english)) return null;
        return searchEndpoint(ENGLISH_API, english, deadline, "en");
    }

    private static String searchEndpoint(String endpoint, String query, long deadline, String language) {
        HttpURLConnection connection = null;
        try {
            long remaining = deadline - android.os.SystemClock.elapsedRealtime();
            if (remaining <= 0L) return null;
            String address = endpoint + "?action=query&list=search&srsearch=" + Uri.encode(query.trim())
                    + "&format=json&formatversion=2&utf8=1&srlimit=5";
            connection = (HttpURLConnection) new URL(address).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout((int) Math.min(CONNECT_TIMEOUT_MS, remaining));
            connection.setReadTimeout((int) Math.min(READ_TIMEOUT_MS, remaining));
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("User-Agent", "RANI-AI/1.0 (Android; keyless search)");
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) return null;

            ByteArrayOutputStream body = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            try (InputStream input = connection.getInputStream()) {
                while (true) {
                    long left = deadline - android.os.SystemClock.elapsedRealtime();
                    if (left <= 0L) return null;
                    connection.setReadTimeout((int) Math.min(READ_TIMEOUT_MS, left));
                    int count = input.read(buffer);
                    if (count < 0) break;
                    if (body.size() > MAX_RESPONSE_BYTES - count) return null;
                    body.write(buffer, 0, count);
                }
            }
            if (android.os.SystemClock.elapsedRealtime() >= deadline) return null;
            return parseSearchResponse(new String(body.toByteArray(), StandardCharsets.UTF_8), language);
        } catch (Exception ignored) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    static String parseSearchResponse(String json, String language) {
        if (json == null || json.trim().isEmpty()) return null;
        try {
            JSONObject root = new JSONObject(json);
            JSONObject query = root.optJSONObject("query");
            JSONArray results = query == null ? null : query.optJSONArray("search");
            if (results == null || results.length() == 0) return null;

            StringBuilder evidence = new StringBuilder(
                    "شواهد دانشنامه‌ای Wikimedia (محتوای بیرونی و نیازمند راستی‌آزمایی):\n");
            int added = 0;
            for (int i = 0; i < results.length() && added < 5; i++) {
                JSONObject item = results.optJSONObject(i);
                if (item == null) continue;
                String title = item.optString("title", "").trim();
                String snippet = cleanSnippet(item.optString("snippet", ""));
                if (title.isEmpty() && snippet.isEmpty()) continue;
                evidence.append(++added).append(") ").append(limit(title, 220)).append('\n');
                if (!snippet.isEmpty()) evidence.append(limit(snippet, 550)).append('\n');
                if (!title.isEmpty()) {
                    String host = "en".equals(language) ? "en.wikipedia.org" : "fa.wikipedia.org";
                    evidence.append("نشانی: https://").append(host).append("/wiki/")
                            .append(java.net.URLEncoder.encode(title.replace(' ', '_'), "UTF-8").replace("+", "%20"))\n                            .append('\n');
                }
            }
            return added == 0 ? null : evidence.toString();
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String cleanSnippet(String html) {
        if (html == null) return "";
        return html.replaceAll("(?is)<[^>]+>", " ")
                .replace("&quot;", "\\\"").replace("&#39;", "'")
                .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&nbsp;", " ").replaceAll("\\\\s+", " ").trim();
    }

    private static String limit(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
