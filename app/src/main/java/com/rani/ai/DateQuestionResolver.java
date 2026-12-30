package com.rani.ai;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Deterministic routing for common Persian date questions and invalid greeting fallbacks. */
public final class DateQuestionResolver {
    private DateQuestionResolver() {}

    public static boolean isDateQuestion(String raw) {
        if (raw == null) return false;
        String q = PersianLanguage.normalize(raw)
                .replace('ي', 'ی').replace('ك', 'ک')
                .replace('‌', ' ').replaceAll("[،؛؟?!,.]", " ")
                .replaceAll("\\s+", " ").trim();
        if (q.isEmpty()) return false;
        if (q.equals("چندمه") || q.equals("امروز چندمه") || q.equals("امروز چندمه امروز")) return true;
        return containsAny(q, "تاریخ امروز", "امروز چه تاریخی", "امروز تاریخ چنده", "امروز تاریخ چند است",
                "امروز چندم ماهه", "امروز چندم ماه است", "تاریخ چنده",
                "تاریخ الان چنده", "تاریخ الان چند است", "تاریخ چند است", "امروز چه روزیه", "امروز چه روزی است", "امروز چه روز و تاریخیه");
    }

    public static String today() {
        return new SimpleDateFormat("EEEE، d MMMM yyyy", new Locale("fa", "IR")).format(new Date());
    }

    public static boolean isGreetingQuestion(String raw) {
        if (raw == null) return false;
        String q = PersianLanguage.normalize(raw)
                .replace('ي', 'ی').replace('ك', 'ک')
                .replace('‌', ' ').replaceAll("[،؛؟?!,.]", " ")
                .replaceAll("\\s+", " ").trim();
        return q.equals("سلام") || q.equals("درود") || q.equals("سلام رانی")
                || q.equals("صبح بخیر") || q.equals("عصر بخیر") || q.equals("شب بخیر");
    }

    public static boolean isGenericGreeting(String answer) {
        if (answer == null) return false;
        String a = PersianLanguage.normalize(answer)
                .replace('ي', 'ی').replace('ك', 'ک')
                .replace('‌', ' ').replaceAll("\\s+", " ").trim();
        return a.contains("سلام کاکو") || a.contains("سلام به روی ماهت")
                || a.contains("به به سلام") || a.contains("رانی آماده ست")
                || a.contains("رانی آمادست") || a.contains("رانی آماده است")
                || (a.contains("به به رانی") && a.contains("بگو ببینم"))
                || (a.contains("رانی") && a.contains("چه خبر") && a.contains("بگو ببینم"));
    }

    private static boolean containsAny(String source, String... values) {
        for (String value : values) if (source.contains(value)) return true;
        return false;
    }
}
