package com.rani.ai;

/** Small, deterministic English search-query mappings for common Persian current-information requests. */
public final class SearchQueryTranslator {
    private SearchQueryTranslator() {}

    public static String translateKnown(String raw) {
        String q = IntentNormalizer.normalize(raw == null ? "" : raw);
        if (q.isEmpty()) return null;
        if (has(q, "آخرین اخبار", "اخبار امروز", "خبرهای امروز") && q.contains("ایران")) {
            return "latest news today Iran";
        }
        if (has(q, "قیمت دلار", "نرخ دلار") && q.contains("امروز")) {
            return "Iran dollar exchange rate today";
        }
        if (has(q, "قیمت طلا", "نرخ طلا") && q.contains("امروز")) {
            return "Iran gold price today";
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
