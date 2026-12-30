package com.rani.ai;

import java.util.regex.Pattern;

/** Keeps online-derived replies short and strips links, citations, and source/page introductions. */
public final class OnlineAnswerFormatter {
    private static final Pattern MARKDOWN_LINK = Pattern.compile("(?is)\\\\[[^\\\\]]{1,200}\\\\]\\\\((?:https?://|www\\\\.)[^)]*\\\\)");
    private static final Pattern URL = Pattern.compile("(?i)\\\\b(?:https?://|www\\\\.)[^\\\\s<>]+");
    private static final Pattern DOMAIN = Pattern.compile("(?i)\\\\b[a-z0-9-]+(?:\\\\.[a-z0-9-]+)+(?:/[^\\\\s]*)?");
    private static final Pattern SOURCE_LINE = Pattern.compile(
            "(?im)^\\\\s*(?:منبع(?:ها)?|منابع|رفرنس|لینک|پیوند|صفحه|وب\\\\s?سایت|سایت‌های? مورد استفاده|برای مطالعه بیشتر|اطلاعات بیشتر|منابع استفاده شده|source|sources|references?|links?|website|webpage|further reading)\\\\s*[:：：-]?.*$"
    );
    private static final Pattern SOURCE_INTRO = Pattern.compile(
            "(?i)(?:طبق|بر اساس|مطابق با|به گزارش)\\\\s+(?:(?:وب\\\\s?سایت|سایت|صفحه|منبع|گزارش)\\\\s+)?(?:ویکی‌?پدیا|ویکیدیتا|گوگل|سازمان ملل|سازمان بهداشت جهانی|خبرگزاری[^،.؛!?]{0,40}|[^،.؛!?]{1,45}\\\\.(?:com|org|net|gov|edu))"
    );
    private static final Pattern CITATION = Pattern.compile("\\\\[\\\\s*\\\\d{1,3}\\\\s*\\\\]|[¹²³⁴⁵⁶⁷⁸⁹]");
    private static final Pattern HTML = Pattern.compile("(?is)<[^>]{1,500}>");
    private static final Pattern SPACE = Pattern.compile("[\\\\t\\\\x0B\\\\f\\\\r ]+");

    private OnlineAnswerFormatter() {}

    public static String concise(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "";
        String value = MARKDOWN_LINK.matcher(raw).replaceAll("");
        value = HTML.matcher(value).replaceAll(" ");
        value = SOURCE_LINE.matcher(value).replaceAll("");
        value = SOURCE_INTRO.matcher(value).replaceAll("");
        value = CITATION.matcher(value).replaceAll("");
        value = URL.matcher(value).replaceAll("");
        value = DOMAIN.matcher(value).replaceAll("");
        value = value.replaceAll("(?im)^\\\\s*(?:نتایج جست.?وجوی آنلاین|online search results)\\\\s*:?\\\\s*", "");
        value = value.replaceAll("(?m)^\\\\s*[-*•]+\\\\s*", "");
        value = SPACE.matcher(value).replaceAll(" ").replace('\\n', ' ').trim();
        value = value.replaceAll("\\\\s+([،؛,.!?؟])", "$1").replaceAll(" {2,}", " ").trim();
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
