package com.rani.ai;

import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class KnowledgeQueryPlannerTest {
    @Test public void keepsOriginalAndAddsCanonicalBoilingWaterConcept() {
        List<String> variants = KnowledgeQueryPlanner.variants("آب کی میجوشه");
        assertEquals("آب کی میجوشه", variants.get(0));
        assertTrue(variants.contains("دمای جوش آب"));
    }

    @Test public void normalizesColloquialPersianWithoutLosingOriginal() {
        List<String> variants = KnowledgeQueryPlanner.variants("آسمون چیه");
        assertEquals("آسمون چیه", variants.get(0));
        assertTrue(variants.contains("آسمان چیست"));
    }

    @Test public void removesQuestionTailFromCapitalSearchVariant() {
        List<String> variants = KnowledgeQueryPlanner.variants("پایتخت فرانسه کجاست");
        assertTrue("Unexpected variants: " + variants, variants.contains("پایتخت فرانسه"));
    }

    @Test public void normalizesArabicYehAndKafInSearchVariants() {
        List<String> variants = KnowledgeQueryPlanner.variants("پايتخت فرانسه كجاس");
        assertTrue(variants.contains("پایتخت فرانسه"));
    }

    @Test public void rejectsEmptyOrOversizedQueries() {
        assertTrue(KnowledgeQueryPlanner.variants("   ").isEmpty());
        assertTrue(KnowledgeQueryPlanner.variants("الف".repeat(241)).isEmpty());
    }

    @Test public void boundsVariantCountAndDeduplicates() {
        List<String> variants = KnowledgeQueryPlanner.variants("آب کی میجوشه");
        assertTrue(variants.size() <= 3);
        assertEquals(variants.size(), new java.util.HashSet<>(variants).size());
    }
}
