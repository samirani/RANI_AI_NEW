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
                    || text.contains("سلام رانی جان")
                    || text.contains("رانی سلام")
                    || text.contains("سلا رانی");
            if (matched) {
                activated = true;
                return true;
            }
        } catch (Exception ignored) { }
        return false;
    }

    private String normalize(String text) {
        return text == null ? "" : text
                .replace("ي", "ی").replace("ك", "ک").replace("‌", " ")
                .replaceAll("[\\p{Punct}؟،؛!]+", " ")
                .replaceAll("\\s+", " ")
                .trim().toLowerCase(Locale.ROOT);
    }

    public boolean isActivated() { return activated; }
    public void reset() { activated = false; }
}
