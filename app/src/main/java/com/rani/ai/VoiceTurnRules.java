package com.rani.ai;

/** Pure rules for voice-turn completion and the independent sleep phrase. */
public final class VoiceTurnRules {
    private VoiceTurnRules() {}

    /** Only the exact trailing token «ممنون» closes a voice turn. */
    public static boolean endsWithOk(String text) {
        String normalized = PersianLanguage.normalize(text);
        return "ممنون".equals(normalized) || normalized.endsWith(" ممنون");
    }

    /** Removes only the approved exact trailing «ممنون» token. */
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

    /** Sleep/end-conversation requires the sole approved trailing token «ممنون». */
    public static boolean isSleepTurn(String text) {
        return endsWithOk(text) && isSleepPhrase(stripTrailingOk(text));
    }
}
