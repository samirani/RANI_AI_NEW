package com.rani.ai;

import java.util.regex.Pattern;

/** Keeps online-derived replies concise and hides source/link/page details from conversation output. */
public final class OnlineAnswerFormatter {
    private static final Pattern MARKDOWN_LINK = Pattern.compile("(?is)\\[[^\\]]{1,200}\\]\\((?:https?://|www\\.)[^)]*\\)");
    private static final Pattern URL = Pattern.compile("(?i)\\b(?:https?://|www\\.)[^\\s<>]+");
    private static final Pattern DOMAIN = Pattern.compile("(?i)\\b[a-z0-9-]+(?:\\.[a-z0-9-]+)+(?:/[^\\s]*)?");
    private static final Pattern SOURCE_LINE = Pattern.compile(
            "(?im)^\\s*(?:منبع(?:ها)?|منابع|رفرنس|لینک|پیوند|صفحه|وب\\s?سایت|source|sources|references?|links?|website|webpage)\\s*[:：].*$"
    );
    private static final Pattern SPACE = Pattern.compile("[\\t\\x0B\\f\\r ]+");

    private OnlineAnswerFormatter() {}

    public static String concise(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "";
        String value = MARKDOWN_LINK.matcher(raw).replaceAll("");
        value = SOURCE_LINE.matcher(value).replaceAll("");
        value = URL.matcher(value).replaceAll("");
        value = DOMAIN.matcher(value).replaceAll("");
        value = value.replaceAll("(?im)^\\s*(?:نتایج جست.?وجوی آنلاین|online search results)\\s*:?\\s*", "");
        value = value.replaceAll("(?m)^\\s*[-*•]+\\s*", "");
        value = SPACE.matcher(value).replaceAll(" ").replaceAll("\\n{2,}", "\\n").trim();
        value = value.replaceAll("\\s+([،؛,.!?؟])", "$1").trim();
        if (value.length() > 420) {
            int boundary = -1;
            for (String end : new String[]{"؟", "۔", ".", "!"}) {
                int candidate = value.lastIndexOf(end, 420);
                if (candidate > boundary) boundary = candidate;
            }
            value = boundary >= 120 ? value.substring(0, boundary + 1) : value.substring(0, 417).trim() + "…";
        }
        return value;
    }
}
