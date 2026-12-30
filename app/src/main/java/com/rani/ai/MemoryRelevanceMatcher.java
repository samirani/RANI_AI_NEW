package com.rani.ai;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Conservative lexical relevance scorer for explicitly saved personal facts. */
public final class MemoryRelevanceMatcher {
    private static final Set<String> STOP = new HashSet<>(Arrays.asList(
            "چی","چیه","چه","کی","کجا","کجاست","چطور","چگونه","آیا","کسی","من","تو","منو",
            "یادت","یادته","یادتون","بگو","بهم","به","از","در","رو","را","برای","درباره",
            "مورد","بود","بوده","است","هست","هستم","هستی","هستن","شده","کرده","کردم",
            "می","کن","کنم","کردی","گفته","گفتم","گفتی","داشتم","داشتی","دارم","داریم",
            "اون","این","همون","همینو","اونم","لطفا","لطفاً","ممنون","اوکی","اکی"
    ));

    private MemoryRelevanceMatcher() {}

    public static double score(String question, String fact) {
        String normalizedQuestion = normalize(question);
        String normalizedFact = normalize(fact);
        if (asksOwnName(normalizedQuestion)) return isOwnNameFact(normalizedFact) ? 0.96 : 0.0;
        if (asksChildrenNames(normalizedQuestion) && hasDaughterFact(normalizedFact)) return 0.92;
        if (asksDaughterCount(normalizedQuestion) && hasDaughterFact(normalizedFact)) return 0.90;
        Set<String> q = tokens(question);
        Set<String> f = tokens(fact);
        if (q.isEmpty() || f.isEmpty()) return 0.0;
        int overlap = 0;
        for (String token : q) if (f.contains(token)) overlap++;
        if (overlap == 0) return 0.0;
        double coverage = (double) overlap / q.size();
        double precision = (double) overlap / f.size();
        double score = coverage * 0.78 + precision * 0.22;
        String nq = normalize(question);
        String nf = normalize(fact);
        if (!nq.isEmpty() && (nf.contains(nq) || nq.contains(nf))) score = Math.max(score, 0.98);
        return Math.min(1.0, score);
    }

    private static boolean asksOwnName(String q) {
        return q.contains("اسم من") || q.contains("نام من") || q.equals("اسمم چیه")
                || q.equals("اسمم چیست") || q.equals("نامم چیه");
    }

    private static boolean isOwnNameFact(String fact) {
        return fact.contains("اسم من") || fact.contains("نام من")
                || (fact.startsWith("من ") && (fact.contains(" هستم") || fact.contains(" ام ")));
    }

    private static boolean asksChildrenNames(String q) {
        boolean child = q.contains("دختر") || q.contains("فرزند") || q.contains("بچه");
        boolean name = q.contains("اسم") || q.contains("نام");
        return child && name;
    }

    private static boolean asksDaughterCount(String q) {
        return q.contains("چند") && (q.contains("دختر") || q.contains("فرزند") || q.contains("بچه"));
    }

    private static boolean hasDaughterFact(String fact) {
        return fact.contains("دختر") || fact.contains("فرزند") || fact.contains("بچه");
    }

    private static Set<String> tokens(String value) {
        Set<String> result = new HashSet<>();
        for (String raw : normalize(value).split("\\s+")) {
            if (raw.length() < 2 || STOP.contains(raw)) continue;
            String token = canonical(raw);
            if (token.length() >= 2 && !STOP.contains(token)) result.add(token);
        }
        return result;
    }

    private static String canonical(String token) {
        String t = token;
        if (t.endsWith("ها") && t.length() > 4) t = t.substring(0, t.length() - 2);
        if (t.endsWith("م") && t.length() > 4) t = t.substring(0, t.length() - 1);
        if (t.endsWith("ش") && t.length() > 4) t = t.substring(0, t.length() - 1);
        if (t.equals("رفیق") || t.equals("رفیقم") || t.equals("دوستم")) return "دوست";
        if (t.equals("اسمش") || t.equals("نامش")) return "اسم";
        if (t.equals("ماشینم")) return "ماشین";
        if (t.equals("گوشیم")) return "گوشی";
        return t;
    }

    private static String normalize(String value) {
        return PersianLanguage.normalize(value == null ? "" : value)
                .toLowerCase(Locale.ROOT).replace('ي','ی').replace('ك','ک')
                .replace('‌',' ').replaceAll("[،؛؟?!,.]", " ")
                .replaceAll("\\s+", " ").trim();
    }
}
