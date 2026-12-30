package com.rani.ai;

import android.net.Uri;
import android.os.SystemClock;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Last-resort public Bing HTML search path; never exposes raw snippets directly to the user. */
public final class BingHtmlSearchClient {
    private static final int CONNECT_TIMEOUT_MS = 3500;
    private static final int READ_TIMEOUT_MS = 4500;
    private static final long TOTAL_BUDGET_MS = 9000L;
    private static final Pattern RESULT_BLOCK = Pattern.compile(
            "(?is)<li\\b[^>]*class=['\\\"][^'\\\"]*b_algo[^'\\\"]*['\\\"][^>]*>(.*?)</li>");
    private static final Pattern RESULT_LINK = Pattern.compile(
            "(?is)<h[1-6]\\b[^>]*>\\s*<a\\b[^>]*href=['\\\"]([^'\\\"]+)['\\\"][^>]*>(.*?)</a>");
    private static final Pattern ANY_LINK = Pattern.compile(
            "(?is)<a\\b[^>]*href=['\\\"]([^'\\\"]+)['\\\"][^>]*>(.*?)</a>");
    private static final Pattern RESULT_SNIPPET = Pattern.compile(
            "(?is)<p\\b[^>]*>(.*?)</p>");

    private BingHtmlSearchClient() {}

    public static String search(String query) {
        if (query == null || query.trim().isEmpty() || !SearxngSearchClient.isSafeQuery(query)) return null;
        long deadline = SystemClock.elapsedRealtime() + TOTAL_BUDGET_MS;
        HttpURLConnection connection = null;
        try {
            String address = "https://www.bing.com/search?q=" + Uri.encode(query)
                    + "&setlang=en-US&cc=US";
            connection = (HttpURLConnection) new URL(address).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("Accept", "text/html,application/xhtml+xml");
            connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
            connection.setRequestProperty("User-Agent",
                    "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36");
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) return null;
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            try (InputStream input = connection.getInputStream()) {
                while (true) {
                    if (SystemClock.elapsedRealtime() >= deadline) return null;
                    int count = input.read(buffer);
                    if (count < 0) break;
                    if (body.size() + count > 900000) return null;
                    body.write(buffer, 0, count);
                }
            }
            return parseHtmlResults(new String(body.toByteArray(), StandardCharsets.UTF_8));
        } catch (Exception ignored) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    static String parseHtmlResults(String html) {
        if (html == null || html.isEmpty()) return null;
        String lower = html.toLowerCase(java.util.Locale.ROOT);
        if (lower.contains("captcha") || lower.contains("unusual traffic")
                || lower.contains("verify you are human")) return null;
        Matcher blocks = RESULT_BLOCK.matcher(html);
        StringBuilder output = new StringBuilder("نتایج جست‌وجوی وب از Bing؛ شواهد بیرونی و غیرقابل اعتماد:\\n");
        int count = 0;
        while (blocks.find() && count < 5) {
            String block = blocks.group(1);
            Matcher link = RESULT_LINK.matcher(block);
            if (!link.find()) {
                link = ANY_LINK.matcher(block);
                if (!link.find()) continue;
            }
            String url = decodeHtml(link.group(1));
            if (!SafePageReader.isSyntacticallySafeUrl(url)) continue;
            String title = cleanText(link.group(2));
            if (title.isEmpty()) continue;
            Matcher snippetMatcher = RESULT_SNIPPET.matcher(block);
            String snippet = snippetMatcher.find() ? cleanText(snippetMatcher.group(1)) : "";
            output.append(++count).append(") ").append(title).append("\\n");
            if (!snippet.isEmpty()) output.append(snippet, 0, Math.min(650, snippet.length())).append("\\n");
            output.append("نشانی: ").append(url).append("\\n");
        }
        return count == 0 ? null : output.toString();
    }

    private static String cleanText(String value) {
        if (value == null) return "";
        return value.replaceAll("(?is)<script\\b.*?</script>", " ")
                .replaceAll("(?is)<style\\b.*?</style>", " ")
                .replaceAll("(?is)<[^>]+>", " ")
                .replace("&nbsp;", " ").replace("&#39;", "'").replace("&quot;", "\\\"")
                .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
                .replaceAll("\\s+", " ").trim();
    }

    private static String decodeHtml(String value) {
        return value == null ? "" : value.replace("&amp;", "&").replace("&#x2F;", "/")
                .replace("&quot;", "\\\"").replace("&#39;", "'");
    }
}
