package com.rani.ai;

/** Pure rules for voice-turn completion and the independent sleep phrase. */
public final class VoiceTurnRules {
    private VoiceTurnRules() {}

    /**
     * A turn ends only when «ممنون» is the final token.
     * Punctuation after the token is allowed.
     */
    public static boolean endsWithOk(String text) {
        String normalized = PersianLanguage.normalize(text);
        return "ممنون".equals(normalized) || normalized.endsWith(" ممنون");
    }

    /** Removes only a terminal confirmation token; occurrences inside a sentence remain. */
    public static String stripTrailingOk(String text) {
        if (text == null) return "";
        String normalized = PersianLanguage.normalize(text);
        if ("ممنون".equals(normalized)) return "";
        return text.replaceFirst("(?iu)(?:^|[\\s\\u200c]+)ممنون[\\s\\p{Punct}،؛؟!,.]*$", "")
                .replaceFirst("[\\s،؛؟!,.]+$", "").trim();
    }

    public static boolean isSleepPhrase(String text) {
        return "شب خوش رانی".equals(PersianLanguage.normalize(text));
    }

    /** Sleep/end-conversation is a command too: it requires the same trailing confirmation. */
    public static boolean isSleepTurn(String text) {
        return endsWithOk(text) && isSleepPhrase(stripTrailingOk(text));
    }
}
