package com.rani.ai;

/** Pure rules for voice-turn completion and the independent sleep phrase. */
public final class VoiceTurnRules {
    private VoiceTurnRules() {}

    /** The three approved exact trailing confirmation tokens close a voice turn. */
    public static boolean endsWithOk(String text) {
        if (text == null) return false;
        String normalized = PersianLanguage.normalize(text);
        return normalized.matches("(?s).*(?:^|\\s)(?:ممنون|اوکی|اکی)[\\s\\p{Punct}،؛؟!,.]*$");
    }

    /** Removes only an approved exact trailing confirmation token. */
    public static String stripTrailingOk(String text) {
        if (text == null) return "";
        String normalized = PersianLanguage.normalize(text);
        if (normalized.matches("^(?:ممنون|اوکی|اکی)[\\s\\p{Punct}،؛؟!,.]*$")) return "";
        return text.replaceFirst("(?iu)(?:^|[\\s\\u200c]+)(?:ممنون|اوکی|اکی)[\\s\\p{Punct}،؛؟!,.]*$", "")
                .replaceFirst("[\\s،؛؟!,.]+$", "").trim();
    }

    public static boolean isSleepPhrase(String text) {
        String normalized = PersianLanguage.normalize(text);
        return "شب خوش".equals(normalized) || "شب خوش رانی".equals(normalized);
    }

    /** The exact sleep phrase ends the conversation on its own; a confirmation token is optional. */
    public static boolean isSleepTurn(String text) {
        return isSleepPhrase(stripTrailingOk(text));
    }
}
