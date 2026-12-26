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
            text = IntentNormalizer.normalize(text);
            if (matchesWakePhrase(text)) {
                activated = true;
                return true;
            }
        } catch (Exception ignored) { }
        return false;
    }

    private boolean matchesWakePhrase(String text) {
        if (text == null || text.isEmpty()) return false;
        String[] words = text.trim().split("\\s+");
        for (int i = 0; i < words.length; i++) {
            if (!"سلام".equals(words[i]) && !"سلا".equals(words[i])) continue;
            for (int j = i + 1; j < words.length && j <= i + 3; j++) {
                if (distance(words[j], "رانی") <= 1) return true;
            }
        }
        return text.equals("رانی");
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
