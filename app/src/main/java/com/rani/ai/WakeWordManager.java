
package com.rani.ai;

import org.json.JSONObject;
import java.util.Locale;

public class WakeWordManager {

    private boolean activated = false;

    public boolean processResult(String json) {
        if (json == null || json.isEmpty()) {
            return false;
        }

        try {
            JSONObject object = new JSONObject(json);

            String text = object.optString(
                    "text",
                    object.optString("partial", "")
            );

            text = normalize(text);

            if (text.contains("سلام رانی")) {
                activated = true;
                return true;
            }

        } catch (Exception e) {
            return false;
        }

        return false;
    }

    private String normalize(String text) {
        return text
                .replace("ي", "ی")
                .replace("ك", "ک")
                .replace("‌", " ")
                .replaceAll("[^\\p{L}\\p{N}\\s]", "")
                .replaceAll("\\s+", " ")
                .trim()
                .toLowerCase(Locale.ROOT);
    }

    public boolean isActivated() {
        return activated;
    }

    public void reset() {
        activated = false;
    }
}
