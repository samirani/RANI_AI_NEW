package com.rani.ai;

/** Pure rules for voice-turn completion and the independent sleep phrase. */
public final class VoiceTurnRules {
    private VoiceTurnRules() {}

    public static boolean endsWithOk(String text) {
        String normalized = PersianLanguage.normalize(text);
        return isTerminalConfirmation(normalized);
    }

    public static String stripTrailingOk(String text) {
        if (text == null) return "";
        String normalized = PersianLanguage.normalize(text);
        if (isTerminalConfirmation(normalized)) return "";
        return text.replaceFirst("(?iu)(?:^|[\\s\\u200c]+)(?:اوکی|اکی|ممنون)[\\s\\p{Punct}،؛؟!,.]*$", "")
                .replaceFirst("[\\s،؛؟!,.]+$", "").trim();
    }

    private static boolean isTerminalConfirmation(String normalized) {\n        return "اوکی".equals(normalized) || "اکی".equals(normalized) || "ممنون".equals(normalized)\n                || normalized.endsWith(" اوکی") || normalized.endsWith(" اکی")\n                || normalized.endsWith(" ممنون");\n    }\n\n    public static boolean isSleepPhrase(String text) {
        return "شب خوش رانی".equals(PersianLanguage.normalize(text));
    }

    /** Sleep/end-conversation is a command too: it requires the same trailing confirmation word («اوکی», «اکی» or «ممنون»). */
    public static boolean isSleepTurn(String text) {
        return endsWithOk(text) && isSleepPhrase(stripTrailingOk(text));
    }
}
