package com.rani.ai;

import org.json.JSONObject;
import java.util.Locale;

public class WakeWordManager {
    private boolean activated = false;

    public boolean processResult(String json) {
        if (json == null || json.isEmpty()) return false;
        try {
            JSONObject object = new JSONObject(json);
            String text = object.optString("text", "");
            if (text.isEmpty()) text = object.optString("partial", "");
            text = normalize(text);

            boolean matched = text.contains("سلام رانی")
                    || text.contains("سلام رانى")
                    || text.contains("سلا رانی")
                    || text.contains("سلام رانى")
                    || text.contains("رانی سلام")
                    || text.contains("رانی سلا")
                    || text.contains("سلام رانی جان");

            if (!matched) {
                String[] words = text.split(" ");
                int salam = -1;
                int rani = -1;
                for (int i = 0; i < words.length; i++) {
                    if (words[i].equals("سلام") || words[i].equals("سلا")) salam = i;
                    if (words[i].equals("رانی") || words[i].equals("رانى")) rani = i;
                }
                matched = salam >= 0 && rani >= 0 && Math.abs(salam - rani) <= 2;
            }

            if (matched) {
                activated = true;
                return true;
            }
        } catch (Exception ignored) { }
        return false;
    }

    private String normalize(String text) {
        if (text == null) return "";
        return text.toLowerCase(Locale.ROOT)
                .replace("ي", "ی")
                .replace("ى", "ی")
                .replace("ك", "ک")
                .replace("‌", " ")
                .replaceAll("[ًٌٍَُِّْٰ]", "")
                .replaceAll("[\\p{Punct}؟،؛!]+", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    public boolean isActivated() { return activated; }
    public void reset() { activated = false; }
}