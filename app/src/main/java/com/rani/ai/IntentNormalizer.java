package com.rani.ai;

import java.util.Locale;

/**
 * Persian offline command normalizer.
 * Expands common spoken variants before command matching and applies
 * conservative fuzzy correction to a small command vocabulary.
 */
public final class IntentNormalizer {
    private IntentNormalizer() {}

    public static String normalize(String input) {
        String s = PersianLanguage.normalize(input == null ? "" : input)
                .toLowerCase(Locale.ROOT)
                .replace('ي', 'ی').replace('ك', 'ک')
                .replaceAll("[،؛؟?!,.]", " ")
                .replaceAll("\\s+", " ").trim();

        // Remove polite/filler words that do not change the intent.
        s = s.replace("لطفا ", "").replace("لطفاً ", "")
                .replace("خواهشا ", "").replace("خواهش میکنم ", "")
                .replace("میشه ", "").replace("می شه ", "")
                .replace("امکانش هست ", "").replace("زحمت بکش ", "")
                .replace("اگه میشه ", "").replace("یه ", "")
                .replace("رو لطفا", "رو").replace("را لطفا", "را");

        // Flashlight: common Persian, colloquial and ASR variants.
        s = replaceAll(s, new String[]{"فلاش", "فلش گوشی", "فلش گوشیم", "چراغ پشت گوشی",
                "نور پشت گوشی", "نور موبایل", "چراغ موبایل", "چراغ گوشی",
                "چراغو", "چراغ قوه", "چراغقوه", "فلاش گوشی"}, "چراغ قوه");
        s = replaceAll(s, new String[]{"نور رو روشن کن", "نور را روشن کن", "نور بزن",
                "فلش رو روشن کن", "فلش را روشن کن", "چراغ قوه رو روشن کن",
                "چراغ قوه را روشن کن", "فلش رو بزن", "فلش را بزن",
                "چراغ رو بزن", "چراغ را بزن", "چراغ قوه رو بزن",
                "چراغ قوه را بزن", "روشنش کن", "روشنش کن دیگه",
                "بنداز روشن", "روشنش"}, "چراغ قوه روشن کن");
        s = replaceAll(s, new String[]{"نور رو خاموش کن", "نور را خاموش کن",
                "فلش رو خاموش کن", "فلش را خاموش کن", "چراغ رو خاموش کن",
                "چراغ قوه رو خاموش کن", "چراغ قوه را خاموش کن",
                "خاموشش کن", "بنداز خاموش"}, "چراغ قوه خاموش کن");

        // Volume and sound.
        s = replaceAll(s, new String[]{"ولوم", "بلندی صدا", "صدای گوشی", "صدای گوشیم",
                "صدای موبایل", "صداشو", "صداش"}, "صدا");
        s = replaceAll(s, new String[]{"صدا رو بیار پایین", "صدا را بیار پایین",
                "صدا رو کم کن", "صدا را کم کن", "کمترش کن", "آروم تر کن",
                "آرومتر کن", "صدای گوشی رو کم کن", "ولوم رو کم کن",
                "صدا رو پایین بیار"}, "صدا کم کن");
        s = replaceAll(s, new String[]{"صدا رو ببر بالا", "صدا را ببر بالا",
                "صدا رو زیاد کن", "صدا را زیاد کن", "بلندترش کن",
                "صدای گوشی رو زیاد کن", "ولوم رو زیاد کن", "صدا رو بالا ببر"}, "صدا زیاد کن");
        s = replaceAll(s, new String[]{"بی صدا کن", "سایلنت کن", "گوشی رو سایلنت کن"}, "صدا قطع کن");

        // Opening apps and settings.
        s = replaceAll(s, new String[]{"بیار بالا", "بیارش بالا", "برو تو", "برو داخل",
                "بزن باز", "بازش کن", "واش کن"}, "باز کن");
        s = replaceAll(s, new String[]{"وایفای", "وای فای", "وای‌فای"}, "وای فای");
        s = replaceAll(s, new String[]{"دندونه ها", "تنظیمات گوشی رو بیار"}, "تنظیمات گوشی");

        // Common command verb variants.
        s = replaceAll(s, new String[]{"روشنش", "روشنش کن", "روشن کنش", "بزن روشن"}, "روشن کن");
        s = replaceAll(s, new String[]{"خاموشش", "خاموشش کن", "خاموش کنش", "بزن خاموش"}, "خاموش کن");
        s = replaceAll(s, new String[]{"کمترش", "بیارش پایین"}, "کم کن");
        s = replaceAll(s, new String[]{"بیشترش", "زیادتر", "ببر بالا"}, "زیاد کن");

        String[] tokens = s.split("\\s+");
        StringBuilder out = new StringBuilder();
        for (String token : tokens) {
            String fixed = correctToken(token);
            if (fixed.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            out.append(fixed);
        }
        return out.toString().trim();
    }

    private static String replaceAll(String source, String[] variants, String replacement) {
        String result = source;
        for (String variant : variants) result = result.replace(variant, replacement);
        return result.replaceAll("\\s+", " ").trim();
    }

    private static String correctToken(String token) {
        if (token.length() < 4) return token;
        String[] vocabulary = {
                "چراغ", "قوه", "روشن", "خاموش", "کن", "باز", "زیاد", "کم",
                "صدا", "گوشی", "واتساپ", "تلگرام", "اینستاگرام", "دوربین",
                "تنظیمات", "بلوتوث", "وای", "فای", "موسیقی", "تایمر", "ساعت",
                "رانی", "سلام", "فلش", "چراغقوه", "باتری", "شارژ", "پیامک",
                "تماس", "موزیک", "اینترنت", "مرورگر", "ماشین", "حسابگر"
        };
        String best = token;
        int bestDistance = Integer.MAX_VALUE;
        for (String candidate : vocabulary) {
            if (Math.abs(candidate.length() - token.length()) > 1) continue;
            int distance = levenshtein(token, candidate);
            int limit = token.length() >= 8 ? 2 : 1;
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