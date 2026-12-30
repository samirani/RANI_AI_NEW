package com.rani.ai;

/** Pure decision policy for the optional, privacy-filtered online fallback. */
public final class OnlineFallbackPolicy {
    private OnlineFallbackPolicy() {}

    public static boolean shouldSearch(boolean onlineEnabled, boolean safeQuery, boolean localResolved) {
        return onlineEnabled && safeQuery && !localResolved;
    }

    /** Source names, links, or pages are shown only after an explicit request. */
    public static boolean requestsSources(String userText) {
        String value = PersianLanguage.normalize(userText);
        return value.contains("لینک") || value.contains("منبع")
                || value.contains("رفرنس") || value.contains("ارجاع")
                || value.contains("آدرس سایت") || value.contains("صفحه اینترنتی")
                || value.contains("صفحه وب") || value.contains("وب سایت")
                || value.contains("سایت معرفی");
    }

    /**
     * Enforces the user-facing online-answer contract after model generation.
     * Ordinary answers must not expose URLs, linked page titles, or source/download lists.
     */
    public static String sanitizeOnlineAnswer(String answer) {
        if (answer == null) return "";
        String value = answer.trim();
        if (value.isEmpty()) return "";

        // Drop complete Markdown links rather than leaving page titles as recommendations.
        value = value.replaceAll("(?is)\\[[^\\]]*\\]\\(\\s*(?:https?://|www\\.)[^)]*\\)", " ");
        // Drop HTML anchors and any remaining bare web addresses.
        value = value.replaceAll("(?is)<a\\b[^>]*>.*?</a>", " ");
        value = value.replaceAll("(?i)\\b(?:https?://|www\\.)[^\\s<>]+", " ");

        // Remove a trailing bibliography/source/download section, including page titles
        // that may not contain a visible URL.
        value = value.replaceAll("(?is)(?:^|\\n)\\s*(?:منابع?(?:\\s+پیشنهادی)?|لینک(?:‌های|های|‌ها|ها)?(?:\\s+دانلود)?|صفحات?(?:\\s+پیشنهادی)?|سایت(?:‌ها|ها)?|برای\\s+(?:مطالعه\\s+بیشتر|دانلود))\\s*[:：]?[^\\n]*(?:\\n[\\s\\S]*)?$", " ");

        // Remove standalone source/address/download lines and citation-only lines.
        value = value.replaceAll("(?im)^\\s*(?:نشانی|آدرس(?:\\s+سایت)?|لینک(?:\\s+دانلود)?|دانلود\\s+از|رفرنس|ارجاع)\\s*[:：].*$", " ");
        value = value.replaceAll("(?im)^\\s*\\[\\d{1,3}\\]\\s*$", " ");
        value = value.replaceAll("[ \\t]+", " ").replaceAll("(?m)^[ \\t]+|[ \\t]+$", "")
                .replaceAll("\\n{3,}", "\\n\\n").trim();
        return value;
    }

    public static String unavailableMessage() {
        return "نمی‌دونم";
    }

    /** Known local action failure responses must not be reported as successful execution. */
    public static boolean isExecutionFailure(String result) {
        if (result == null || result.trim().isEmpty()) return true;
        String value = PersianLanguage.normalize(result);
        return value.contains("این عملیات روی صفحه انجام نشد")
                || value.contains("این برنامه روی گوشی پیدا نشد")
                || value.contains("ماشین حساب روی گوشی پیدا نشد")
                || value.contains("نتونستم این فرمان رو اجرا کنم")
                || value.contains("این قابلیت روی گوشی در دسترس نبود")
                || value.contains("برای این کار باید مجوز مربوطه رو از تنظیمات گوشی تایید کنی")
                || value.contains("برای کنترل چراغ قوه اجازه دوربین لازم است")
                || value.contains("اجازه دوربین برای چراغ قوه فعال نیست")
                || value.contains("چراغ قوه در دسترس نیست")
                || value.contains("نتونستم چراغ قوه رو کنترل کنم");
    }
}
