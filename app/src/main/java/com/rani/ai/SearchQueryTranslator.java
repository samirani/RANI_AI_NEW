package com.rani.ai;

/** Small, deterministic English search-query mappings for common Persian current-information requests. */
public final class SearchQueryTranslator {
    private SearchQueryTranslator() {}

    public static String translateKnown(String raw) {
        String q = IntentNormalizer.normalize(raw == null ? "" : raw);
        if (q.isEmpty()) return null;
        if (has(q, "خبرهای فناوری امروز", "اخبار فناوری امروز", "آخرین خبرهای فناوری",
                "خبر فناوری امروز", "خبرهای تکنولوژی امروز", "اخبار تکنولوژی امروز")) {
            return "latest technology news today";
        }
        if (has(q, "مهم‌ترین خبرهای امروز", "مهمترین خبرهای امروز", "مهم‌ترین خبر امروز",
                "خبر مهم امروز", "اخبار مهم امروز", "خبرهای تازه امروز", "آخرین خبرهای امروز")) {
            return q.contains("ایران") ? "major news today Iran" : "major world news today";
        }
        if (has(q, "آخرین اخبار", "اخبار امروز", "خبرهای امروز") && q.contains("ایران")) {
            return "latest news today Iran";
        }
        if (has(q, "آخرین اخبار", "اخبار امروز", "خبرهای امروز")) {
            return "latest world news today";
        }
        if (has(q, "بیت کوین", "بیتکوین", "bitcoin", "btc")) {
            return "Bitcoin BTC price USD today";
        }
        if (has(q, "قیمت دلار", "نرخ دلار") && q.contains("امروز")) {
            return "Iran dollar exchange rate today";
        }
        // Word order in natural Persian is variable: "قیمت جدید طلا" must
        // match even though "قیمت طلا" is not a contiguous phrase.
        if (has(q, "طلا", "طلای") && has(q, "قیمت", "نرخ")
                && has(q, "امروز", "الان", "جدید", "جدیدترین", "آخرین", "لحظه ای", "لحظه‌ای", "فعلی")) {
            return "Iran 18 karat gold price today";
        }
        if (has(q, "آب و هوای تهران", "هوای تهران") && q.contains("امروز")) {
            return "weather Tehran Iran today";
        }
        if (has(q, "آخرین وضعیت", "جدیدترین وضعیت") && q.contains("ایران")) {
            return "latest updates Iran today";
        }
        return null;
    }

    private static boolean has(String value, String... phrases) {
        for (String phrase : phrases) {
            if (value.contains(IntentNormalizer.normalize(phrase))) return true;
        }
        return false;
    }
}
