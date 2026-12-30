package com.rani.ai;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/**
 * Builds a tiny set of meaning-preserving Persian query variants for retrieval.
 * The original user sentence is always retained for the language model and final answer.
 */
public final class KnowledgeQueryPlanner {
    private KnowledgeQueryPlanner() {}

    public static List<String> variants(String raw) {
        LinkedHashSet<String> variants = new LinkedHashSet<>();
        if (raw == null) return new ArrayList<>();
        String original = normalize(raw);
        if (original.isEmpty() || original.length() > 240) return new ArrayList<>();
        variants.add(original);

        String canonical = original
                .replace("می جوشه", "میجوشه")
                .replace("جوش میاد", "به جوش میاد")
                .replace("آسمون", "آسمان")
                .replace("کدوم", "کدام")
                .replace("چیه", "چیست")
                .replace("چی است", "چیست")
                .replace("کجاس", "کجاست")
                .replace("چه جوری", "چگونه")
                .replace("چطوری", "چگونه")
                .replaceAll("\\s+", " ").trim();

        // Normalize common spoken formulations into the concept normally indexed in
        // educational articles, without injecting a factual answer into the query.
        if (canonical.contains("آب") &&
                (canonical.contains("میجوشه") || canonical.contains("به جوش میاد")
                        || canonical.contains("می جوشد") || canonical.contains("به جوش می رسد")
                        || canonical.contains("چند درجه") && canonical.contains("جوش"))) {
            variants.add("دمای جوش آب");
        }

        String capital = canonical.replaceAll("^(?:پایتخت)\\s+", "پایتخت ")
                .replaceAll("\\s+(?:کجاست|کجاس|چیست|چیه)$", "").trim();
        if (capital.startsWith("پایتخت ") && capital.length() > "پایتخت ".length()
                && !capital.equals("پایتخت")) {
            variants.add(capital);
        }

        if (!canonical.equals(original) && canonical.length() >= 3) variants.add(canonical);
        List<String> result = new ArrayList<>();
        for (String value : variants) {
            if (value.length() >= 2 && result.size() < 3) result.add(value);
        }
        return result;
    }

    private static String normalize(String raw) {
        // Preserve the user's original wording in the first variant. Do not call
        // PersianLanguage.normalize here: it intentionally rewrites some colloquial
        // forms (for example "چیه" -> "چی است") and can distort search-tail matching.
        return (raw == null ? "" : raw)
                .toLowerCase(Locale.ROOT)
                .replace('ي', 'ی').replace('ى', 'ی').replace('ك', 'ک')
                .replace('‌', ' ')
                .replaceAll("[ًٌٍَُِّْـ]", "")
                .replaceAll("[،؛؟?!,.]", " ")
                .replaceAll("\\s+", " ").trim();
    }
}
