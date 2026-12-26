package com.rani.ai;

import java.util.Locale;

/**
 * Offline Persian intent cleanup for speech-recognition noise.
 * Uses conservative spelling correction and colloquial command aliases.
 */
public final class IntentNormalizer {
    private IntentNormalizer() {}

    public static String normalize(String input) {
        String s = PersianLanguage.normalize(input == null ? "" : input);
        s = s.replace("فلاش", "چراغ قوه")
                .replace("فلش", "چراغ قوه")
                .replace("نور پشت گوشی", "چراغ قوه")
                .replace("نور موبایل", "چراغ قوه")
                .replace("چراغ موبایل", "چراغ قوه")
                .replace("چراغ گوشی", "چراغ قوه")
                .replace("چراغ پشت", "چراغ قوه")
                .replace("چراغو", "چراغ قوه")\n                .replace("چراغقوه", "چراغ قوه")\n                .replace("چراغ قوه روشن کن", "چراغ قوه رو روشن کن")\n                .replace("چراغ قوه خاموش کن", "چراغ قوه رو خاموش کن")
                .replace("چراغ قوه رو بزن", "چراغ قوه رو روشن کن")
                .replace("نور رو روشن کن", "چراغ قوه رو روشن کن")
                .replace("نور رو خاموش کن", "چراغ قوه رو خاموش کن")
                .replace("روشنش", "روشن کن")
                .replace("خاموشش", "خاموش کن")
                .replace("بنداز روشن", "روشن کن")
                .replace("بنداز خاموش", "خاموش کن")
                .replace("بازش", "باز کن")
                .replace("بیار بالا", "باز کن")
                .replace("بیارش بالا", "باز کن")
                .replace("برو تو", "باز کن")
                .replace("برو داخل", "باز کن")
                .replace("بزن باز", "باز کن")
                .replace("ولوم", "صدا")
                .replace("صداشو", "صدا")
                .replace("صدای گوشی رو", "صدا رو")
                .replace("صدای گوشیو", "صدا")
                .replace("کمترش", "کم کن")
                .replace("بیشترش", "زیاد کن")
                .replace("زیادتر", "زیاد")
                .replace("کمتر", "کم");

        String[] tokens = s.split("\\s+");
        StringBuilder out = new StringBuilder();
        for (String token : tokens) {
            String fixed = correctToken(token);
            if (fixed.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            out.append(fixed);
        }
        return out.toString().trim().toLowerCase(Locale.ROOT);
    }

    private static String correctToken(String token) {
        if (token.length() < 4) return token;
        String[] vocabulary = {
                "چراغ", "قوه", "روشن", "خاموش", "کن", "باز", "زیاد", "کم",
                "صدا", "گوشی", "واتساپ", "تلگرام", "اینستاگرام", "دوربین",
                "تنظیمات", "بلوتوث", "وای", "فای", "موسیقی", "تایمر", "ساعت",
                "رانی", "سلام", "فلش", "چراغقوه"
        };
        String best = token;
        int bestDistance = Integer.MAX_VALUE;
        for (String candidate : vocabulary) {
            if (Math.abs(candidate.length() - token.length()) > 1) continue;
            int distance = levenshtein(token, candidate);
            int limit = token.length() >= 7 ? 2 : 1;
            if (distance <= limit && distance < bestDistance) {
                best = candidate;
                bestDistance = distance;
            }
        }
        return best;
    }

    private static int levenshtein(String a, String b) {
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
}
