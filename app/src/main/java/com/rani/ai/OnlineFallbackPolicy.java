package com.rani.ai;

/** Pure decision policy for the optional, privacy-filtered online fallback. */
public final class OnlineFallbackPolicy {
    private OnlineFallbackPolicy() {}

    public static boolean shouldSearch(boolean onlineEnabled, boolean safeQuery, boolean localResolved) {
        return onlineEnabled && safeQuery && !localResolved;
    }

    public static String unavailableMessage() {
        return "الان نتونستم از جست‌وجوی آنلاین پاسخ بگیرم؛ اتصال یا دسترسی موتور جست‌وجو در دسترس نیست.";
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
