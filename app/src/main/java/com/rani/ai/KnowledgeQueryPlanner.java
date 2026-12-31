package com.rani.ai;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/**
 * Expands Persian speech and conversational questions into meaning-oriented offline search queries.
 * This is a deterministic, bounded retrieval aid; it never creates factual answers.
 */
public final class KnowledgeQueryPlanner {
    private static final int MAX_VARIANTS = 10;

    private KnowledgeQueryPlanner() {}

    public static List<String> variants(String raw) {
        return variants(raw, "");
    }

    /**
     * Uses recent user context only when the current utterance contains a deictic reference.
     * The caller must pass user-authored history, not assistant responses.
     */
    public static List<String> variants(String raw, String recentUserContext) {
        LinkedHashSet<String> variants = new LinkedHashSet<>();
        if (raw == null) return new ArrayList<>();
        String original = normalize(raw);
        if (original.isEmpty() || original.length() > 240) return new ArrayList<>();
        add(variants, original);

        String canonical = canonicalize(original);
        add(variants, canonical);

        String context = normalize(recentUserContext);
        boolean refersBack = containsReference(canonical);
        String contextual = canonical;
        if (refersBack && !context.isEmpty()) {
            contextual = canonicalize(context + " " + canonical);
            add(variants, contextual);
        }

        String corrected = correctLikelySpeechErrors(contextual);
        add(variants, corrected);

        addWaterBoilingConcepts(variants, contextual);
        addWeatherConcepts(variants, contextual);
        addGenericConcepts(variants, contextual);

        List<String> result = new ArrayList<>();
        for (String value : variants) {
            if (value.length() >= 2 && result.size() < MAX_VARIANTS) result.add(value);
        }
        return result;
    }

    private static void addWaterBoilingConcepts(LinkedHashSet<String> variants, String query) {
        boolean hasWater = containsAny(query, "آب", "اب", "مایع", "کتری", "قابلمه");
        boolean hasHeatOrBoiling = containsAny(query,
                "جوش", "جوشیدن", "میجوش", "به جوش", "قل قل", "قلقل", "غلیان",
                "حرارت", "گرم", "داغ", "بخار", "تبخیر", "دمای", "درجه");
        if (!hasWater || !hasHeatOrBoiling) return;

        // Separate concise phrases work better with FTS than one long all-token query.
        add(variants, "نقطه جوش آب");
        add(variants, "دمای جوش آب");
        add(variants, "آب در چه دمایی می جوشد");
        add(variants, "جوشیدن آب درجه سانتی گراد");
        if (containsAny(query, "بخار", "تبخیر")) add(variants, "تبخیر آب بخار آب");
    }

    private static void addWeatherConcepts(LinkedHashSet<String> variants, String query) {
        if (containsAny(query, "بارون", "باران", "میباره", "بارش")) {
            add(variants, "بارش باران تشکیل باران");
        }
        if (containsAny(query, "آسمون", "آسمان", "فضا")) {
            add(variants, "جو زمین آسمان");
        }
    }

    private static void addGenericConcepts(LinkedHashSet<String> variants, String query) {
        if (containsAny(query, "یخ میبنده", "یخ می بنده", "یخ می زند", "منجمد", "یخ زدن")) {
            add(variants, "نقطه انجماد آب یخ زدن");
        }
        if (containsAny(query, "سبک تر", "سنگین تر", "چگالی", "فشردگی")) {
            add(variants, "چگالی جرم حجم");
        }
        if (query.startsWith("پایتخت ")) {
            add(variants, query.replaceAll("\\s+(?:کجاست|کجاس|چیست|چیه)$", "").trim());
        }
    }

    private static String canonicalize(String value) {
        return value
                .replace("می جوشه", "میجوشه")
                .replace("می جوشد", "میجوشد")
                .replace("جوش میاد", "به جوش میاد")
                .replace("قلقل", "قل قل")
                .replace("آب جوش", "آب جوش")
                .replace("آسمون", "آسمان")
                .replace("کدوم", "کدام")
                .replace("چیه", "چیست")
                .replace("چی است", "چیست")
                .replace("چه جوری", "چگونه")
                .replace("چطوری", "چگونه")
                .replace("چنده", "چند است")
                .replaceAll("\\s+", " ").trim();
    }

    /**
     * Corrects only a small, context-gated set of high-confidence ASR confusions.
     * The untouched original query remains the first variant.
     */
    private static String correctLikelySpeechErrors(String query) {
        String result = query;
        boolean thermalContext = containsAny(query, "آب", "اب", "مایع", "دما", "حرارت", "کتری", "قابلمه");
        if (thermalContext) {
            result = result.replace("نقطه گوش", "نقطه جوش")
                    .replace("گوش آب", "جوش آب")
                    .replace("اب ", "آب ");
            String[] tokens = result.split("\\s+");
            String[] concepts = {"جوش", "دما", "آب", "بخار", "حرارت", "نقطه", "قلقل", "تبخیر"};
            for (int i = 0; i < tokens.length; i++) {
                if (tokens[i].length() < 3) continue;
                String nearest = tokens[i];
                int bestDistance = 2;
                for (String concept : concepts) {
                    if (Math.abs(tokens[i].length() - concept.length()) > 1) continue;
                    int distance = editDistance(tokens[i], concept);
                    if (distance < bestDistance) {
                        nearest = concept;
                        bestDistance = distance;
                    }
                }
                if (bestDistance <= 1) tokens[i] = nearest;
            }
            StringBuilder corrected = new StringBuilder();
            for (String token : tokens) {
                if (corrected.length() > 0) corrected.append(' ');
                corrected.append(token);
            }
            result = corrected.toString();
        }
        result = result.replace("می جوشه", "میجوشه")
                .replace("به جوش میاد", "به جوش می آید")
                .replace("قلقل", "قل قل");
        return result.replaceAll("\\s+", " ").trim();
    }

    private static int editDistance(String left, String right) {
        int[] previous = new int[right.length() + 1];
        int[] current = new int[right.length() + 1];
        for (int j = 0; j <= right.length(); j++) previous[j] = j;
        for (int i = 1; i <= left.length(); i++) {
            current[0] = i;
            for (int j = 1; j <= right.length(); j++) {
                int cost = left.charAt(i - 1) == right.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1),
                        previous[j - 1] + cost);
            }
            int[] swap = previous; previous = current; current = swap;
        }
        return previous[right.length()];
    }

    private static boolean containsReference(String query) {
        if (query == null || query.isEmpty()) return false;
        if (query.contains("همون دما") || query.contains("دمای اون") || query.contains("همون موضوع")) {
            return true;
        }
        String[] tokens = query.split("\\s+");
        for (String token : tokens) {
            if (token.equals("اون") || token.equals("آن") || token.equals("همون")
                    || token.equals("همان") || token.equals("این") || token.equals("قبلی")
                    || token.equals("دوباره") || token.equals("همینو") || token.equals("اونو")
                    || token.equals("دماش")) return true;
        }
        return false;
    }

    private static void add(LinkedHashSet<String> variants, String value) {
        if (value != null) {
            String safe = normalize(value);
            if (safe.length() >= 2 && safe.length() <= 300) variants.add(safe);
        }
    }

    private static boolean containsAny(String value, String... needles) {
        if (value == null) return false;
        for (String needle : needles) if (value.contains(needle)) return true;
        return false;
    }

    private static String normalize(String raw) {
        return (raw == null ? "" : raw)
                .toLowerCase(Locale.ROOT)
                .replace('ي', 'ی').replace('ى', 'ی').replace('ك', 'ک')
                .replace('‌', ' ')
                .replaceAll("[ًٌٍَُِّْـ]", "")
                .replaceAll("[،؛؟?!,.]", " ")
                .replaceAll("\\s+", " ").trim();
    }
}
