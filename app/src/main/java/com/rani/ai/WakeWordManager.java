package com.rani.ai;

import org.json.JSONObject;

public class WakeWordManager {
    private boolean activated = false;

    public boolean processResult(String json) {
        if (json == null || json.isEmpty()) return false;
        try {
            JSONObject object = new JSONObject(json);
            String text = object.optString("text", "");
            if (text.isEmpty()) text = object.optString("partial", "");
            text = PersianLanguage.normalize(text);
            if (matchesWakePhrase(text)) {
                activated = true;
                return true;
            }
        } catch (Exception ignored) { }
        return false;
    }

    /**
     * Returns the original, un-normalized transcript after the detected wake phrase.
     * Token-level normalization is used only to locate the phrase; the user's
     * following words are preserved exactly as recognized.
     */
    public String extractAfterWakePhrase(String transcript) {
        if (transcript == null || transcript.trim().isEmpty()) return "";
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("\\S+").matcher(transcript);
        String previousToken = "";
        while (matcher.find()) {
            String token = PersianLanguage.normalize(matcher.group());
            if (("سلام".equals(previousToken) || "سلا".equals(previousToken))
                    && distance(token, "رانی") <= 1) {
                return transcript.substring(matcher.end())
                        .replaceFirst("^[\\s\\u200c،؛:!?.,-]+", "").trim();
            }
            previousToken = token;
        }
        return "";
    }

    private boolean matchesWakePhrase(String text) {
        if (text == null || text.isEmpty()) return false;
        String[] words = text.trim().split("\\s+");
        for (int i = 0; i + 1 < words.length; i++) {
            if (!"سلام".equals(words[i]) && !"سلا".equals(words[i])) continue;
            if (distance(words[i + 1], "رانی") <= 1) return true;
        }
        return false;
    }

    private int distance(String a, String b) {
        int[] previous = new int[b.length() + 1];
        int[] current = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) previous[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            current[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1),
                        previous[j - 1] + cost);
            }
            int[] swap = previous; previous = current; current = swap;
        }
        return previous[b.length()];
    }

    public boolean isActivated() { return activated; }
    public void reset() { activated = false; }
}
