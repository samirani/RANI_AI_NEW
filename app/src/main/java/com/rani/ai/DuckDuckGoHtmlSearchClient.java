package com.rani.ai;


import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Best-effort no-key DuckDuckGo HTML fallback used only after SearXNG returns no usable results. */
public final class DuckDuckGoHtmlSearchClient {
    private static final int CONNECT_TIMEOUT_MS = 2500;
    private static final int READ_TIMEOUT_MS = 3500;
    private static final long MAX_RESPONSE_BYTES = 650000L;
    private static final Pattern ANCHOR = Pattern.compile("(?is)<a\\b([^>]*)>(.*?)</a>");
    private static final Pattern ATTRIBUTE_CLASS = Pattern.compile("(?is)\\bclass\\s*=\\s*['\"]([^'\"]*)['\"]");
    private static final Pattern ATTRIBUTE_HREF = Pattern.compile("(?is)\\bhref\\s*=\\s*['\"]([^'\"]+)['\"]");
    private static final Pattern SNIPPET = Pattern.compile(
            "(?is)<[^>]*class=['\"][^'\"]*result__snippet[^'\"]*['\"][^>]*>(.*?)</[^>]+>");

    private DuckDuckGoHtmlSearchClient() {}

    public static String search(String query) {
        String q = query == null ? "" : query.trim();
        if (!SearxngSearchClient.isSafeQuery(q)) return null;
        HttpURLConnection connection = null;
        try {
            String address = "https://html.duckduckgo.com/html/?q="
                    + URLEncoder.encode(q, "UTF-8") + "&kl=wt-wt";
            connection = (HttpURLConnection) new URL(address).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("User-Agent",
                    "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36");
            connection.setRequestProperty("Accept", "text/html,application/xhtml+xml");
            connection.setRequestProperty("Accept-Language", "fa-IR,fa;q=0.9,en;q=0.8");
            connection.setRequestProperty("Referer", "https://html.duckduckgo.com/");
            connection.setRequestProperty("Accept-Encoding", "identity");
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) return null;
            long announced = connection.getContentLengthLong();
            if (announced > MAX_RESPONSE_BYTES) return null;
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            try (InputStream input = connection.getInputStream()) {
                while (true) {
                    int count = input.read(buffer);
                    if (count < 0) break;
                    if (output.size() + (long) count > MAX_RESPONSE_BYTES) return null;
                    output.write(buffer, 0, count);
                }
            }
            String html = new String(output.toByteArray(), StandardCharsets.UTF_8);
            String lower = html.toLowerCase(java.util.Locale.ROOT);
            if (lower.contains("anomaly-modal") || lower.contains("challenge-form")
                    || lower.contains("captcha")) return null;
            return parseResults(html);
        } catch (Exception ignored) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    static String parseResults(String html) {
        if (html == null || html.isEmpty()) return null;
        List<String> links = new ArrayList<>();
        List<String> snippets = new ArrayList<>();
        Matcher anchors = ANCHOR.matcher(html);
        while (anchors.find() && links.size() < 6) {
            String attributes = anchors.group(1);
            Matcher classMatcher = ATTRIBUTE_CLASS.matcher(attributes);
            if (!classMatcher.find() || !classMatcher.group(1).contains("result__a")) continue;
            Matcher hrefMatcher = ATTRIBUTE_HREF.matcher(attributes);
            if (!hrefMatcher.find()) continue;
            String href = decodeHtml(hrefMatcher.group(1));
            String target = unwrapRedirect(href);
            if (target == null || !SafePageReader.isSyntacticallySafeUrl(target)) continue;
            String title = cleanText(anchors.group(2));
            if (title.isEmpty()) continue;
            links.add(title + "\nنشانی: " + target);
        }
        Matcher snippetMatcher = SNIPPET.matcher(html);
        while (snippetMatcher.find() && snippets.size() < 6) {
            snippets.add(cleanText(snippetMatcher.group(1)));
        }
        if (links.isEmpty()) return null;
        StringBuilder result = new StringBuilder("نتایج جست‌وجوی DuckDuckGo HTML (منابع بیرونی و غیرقابل اعتماد):\n");
        for (int i = 0; i < links.size(); i++) {
            result.append(i + 1).append(") ").append(links.get(i)).append("\n");
            if (i < snippets.size() && !snippets.get(i).isEmpty()) {
                result.append(snippets.get(i).substring(0, Math.min(550, snippets.get(i).length()))).append("\n");
            }
        }
        return result.toString();
    }

    private static String unwrapRedirect(String href) {
        try {
            URI parsed;
            if (href.startsWith("//")) {
                parsed = new URI("https:" + href);
            } else if (href.startsWith("/")) {
                parsed = new URI("https://duckduckgo.com" + href);
            } else {
                parsed = new URI(href);
            }
            if ("duckduckgo.com".equalsIgnoreCase(parsed.getHost())
                    && parsed.getPath() != null && parsed.getPath().startsWith("/l/")) {
                String target = queryParameter(parsed.getRawQuery(), "uddg");
                if (target != null) return target;
            }
            return parsed.toString();
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String queryParameter(String query, String name) {
        if (query == null) return null;
        for (String pair : query.split("&")) {
            int equals = pair.indexOf('=');
            if (equals <= 0) continue;
            try {
                String key = java.net.URLDecoder.decode(pair.substring(0, equals), "UTF-8");
                if (name.equals(key)) {
                    return java.net.URLDecoder.decode(pair.substring(equals + 1), "UTF-8");
                }
            } catch (Exception ignored) { return null; }
        }
        return null;
    }

    private static String cleanText(String html) {
        if (html == null) return "";
        String value = html.replaceAll("(?is)<script\\b.*?</script>", " ")
                .replaceAll("(?is)<style\\b.*?</style>", " ")
                .replaceAll("(?is)<[^>]+>", " ");
        value = decodeHtml(value).replaceAll("\\s+", " ").trim();
        return value;
    }

    private static String decodeHtml(String value) {
        if (value == null) return "";
        return value.replace("&amp;", "&").replace("&quot;", "\"")
                .replace("&#39;", "'").replace("&apos;", "'")
                .replace("&lt;", "<").replace("&gt;", ">")
                .replace("&nbsp;", " ");
    }
}
