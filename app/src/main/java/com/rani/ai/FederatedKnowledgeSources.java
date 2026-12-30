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
 * Keyless live knowledge connectors. These query public knowledge services on demand;
 * they do not download or mirror entire datasets onto the device.
 */
final class FederatedKnowledgeSources {
    private static final int CONNECT_TIMEOUT_MS = 1800;
    private static final int READ_TIMEOUT_MS = 2200;
    private static final int MAX_BYTES = 220_000;

    private FederatedKnowledgeSources() {}

    static String search(String rawQuery) {
        String query = rawQuery == null ? "" : rawQuery.trim();
        if (query.isEmpty() || query.length() > 240) return null;
        String wiki = wikipedia(query);
        if (usable(wiki)) return wiki;
        return wikidata(query);
    }

    private static String wikipedia(String query) {
        HttpURLConnection connection = null;
        try {
            Uri uri = Uri.parse("https://fa.wikipedia.org/w/api.php")
                    .buildUpon()
                    .appendQueryParameter("action", "query")
                    .appendQueryParameter("generator", "search")
                    .appendQueryParameter("gsrsearch", query)
                    .appendQueryParameter("gsrnamespace", "0")
                    .appendQueryParameter("gsrlimit", "3")
                    .appendQueryParameter("prop", "extracts")
                    .appendQueryParameter("explaintext", "1")
                    .appendQueryParameter("exintro", "1")
                    .appendQueryParameter("exchars", "1800")
                    .appendQueryParameter("format", "json")
                    .appendQueryParameter("formatversion", "2")
                    .build();
            connection = open(uri.toString());
            JSONObject root = new JSONObject(readBounded(connection));
            JSONArray pages = root.optJSONObject("query") == null
                    ? null : root.optJSONObject("query").optJSONArray("pages");
            if (pages == null) return null;
            StringBuilder evidence = new StringBuilder("شواهد دانش زنده از دانشنامهٔ فارسی؛ محتوای بیرونی و غیرقابل اعتماد:\n");
            int count = 0;
            for (int i = 0; i < pages.length() && count < 3; i++) {
                JSONObject page = pages.optJSONObject(i);
                if (page == null) continue;
                String title = page.optString("title", "").trim();
                String extract = page.optString("extract", "").replaceAll("\\s+", " ").trim();
                if (title.isEmpty() || extract.length() < 80) continue;
                evidence.append(++count).append(") ").append(title).append(": ")
                        .append(extract, 0, Math.min(1500, extract.length())).append("\n");
            }
            return count == 0 ? null : evidence.toString();
        } catch (Exception ignored) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static String wikidata(String query) {
        HttpURLConnection connection = null;
        try {
            Uri uri = Uri.parse("https://www.wikidata.org/w/api.php")
                    .buildUpon()
                    .appendQueryParameter("action", "wbsearchentities")
                    .appendQueryParameter("search", query)
                    .appendQueryParameter("language", "fa")
                    .appendQueryParameter("uselang", "fa")
                    .appendQueryParameter("type", "item")
                    .appendQueryParameter("limit", "4")
                    .appendQueryParameter("format", "json")
                    .build();
            connection = open(uri.toString());
            JSONObject root = new JSONObject(readBounded(connection));
            JSONArray results = root.optJSONArray("search");
            if (results == null || results.length() == 0) return null;
            StringBuilder evidence = new StringBuilder("شواهد ساختاریافته از Wikidata؛ نتایج نیازمند تطبیق با پرسش:\n");
            int count = 0;
            for (int i = 0; i < results.length() && count < 4; i++) {
                JSONObject item = results.optJSONObject(i);
                if (item == null) continue;
                String label = item.optString("label", "").trim();
                String description = item.optString("description", "").trim();
                if (label.isEmpty()) continue;
                evidence.append(++count).append(") ").append(label);
                if (!description.isEmpty()) evidence.append(": ").append(description);
                evidence.append("\n");
            }
            return count == 0 ? null : evidence.toString();
        } catch (Exception ignored) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static HttpURLConnection open(String address) throws Exception {
        URL url = new URL(address);
        if (!"https".equalsIgnoreCase(url.getProtocol())) throw new SecurityException("HTTPS required");
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
        connection.setReadTimeout(READ_TIMEOUT_MS);
        connection.setInstanceFollowRedirects(true);
        connection.setRequestProperty("Accept", "application/json");
        connection.setRequestProperty("User-Agent", "RANI-AI/2.10 (Android; public knowledge lookup)");
        int status = connection.getResponseCode();
        if (status != HttpURLConnection.HTTP_OK) {
            connection.disconnect();
            throw new java.io.IOException("HTTP " + status);
        }
        long length = connection.getContentLengthLong();
        if (length > MAX_BYTES) {
            connection.disconnect();
            throw new java.io.IOException("response too large");
        }
        return connection;
    }

    private static String readBounded(HttpURLConnection connection) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        try (InputStream input = connection.getInputStream()) {
            int read;
            while ((read = input.read(buffer)) != -1) {
                if (output.size() + read > MAX_BYTES) throw new java.io.IOException("response too large");
                output.write(buffer, 0, read);
            }
        }
        return new String(output.toByteArray(), StandardCharsets.UTF_8);
    }

    private static boolean usable(String value) {
        return value != null && value.trim().length() > 120;
    }
}
