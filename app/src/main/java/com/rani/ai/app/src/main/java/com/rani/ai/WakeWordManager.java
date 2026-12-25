
package com.rani.ai;

import org.json.JSONObject;

import java.util.Locale;

public class WakeWordManager {

    private static final String WAKE_WORD = "سلام رانی";

    public boolean isWakeWordDetected(String result) {
        try {
            JSONObject json = new JSONObject(result);
            String text = json.optString("text", "");

            text = normalize(text);

            return text.contains(normalize(WAKE_WORD));

        } catch (Exception e) {
            return false;
        }
    }

    private String normalize(String text) {
        if (text == null) {
            return "";
        }

        return text
                .replace("ي", "ی")
                .replace("ك", "ک")
                .replaceAll("\\s+", " ")
                .trim()
                .toLowerCase(Locale.ROOT);
    }
}
