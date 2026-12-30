package com.rani.ai;

/** Pure rules for voice-turn completion and the independent sleep phrase. */
public final class VoiceTurnRules {
    private VoiceTurnRules() {}

    public static boolean endsWithOk(String text) {
        String normalized = PersianLanguage.normalize(text);
        return "ممنون".equals(normalized) || "اوکی".equals(normalized) || "اکی".equals(normalized)
                || normalized.endsWith(" ممنون") || normalized.endsWith(" اوکی") || normalized.endsWith(" اکی");
    }

    public static String stripTrailingOk(String text) {
        if (text == null) return "";
        String normalized = PersianLanguage.normalize(text);
        if ("ممنون".equals(normalized)) return "";
        return text.replaceFirst("(?iu)(?:^|[\\s\\u200c]+)(?:ممنون|اوکی|اکی)[\\s\\p{Punct}،؛؟!,.]*$", "")
                .replaceFirst("[\\s،؛؟!,.]+$", "").trim();
    }

    public static boolean isSleepPhrase(String text) {
        return "شب خوش رانی".equals(PersianLanguage.normalize(text));
    }

    /** Sleep/end-conversation is a command too: it requires the sole approved trailing confirmation token («ممنون»، «اوکی» یا «اکی»). */
    public static boolean isSleepTurn(String text) {
        return endsWithOk(text) && isSleepPhrase(stripTrailingOk(text));
    }
}
