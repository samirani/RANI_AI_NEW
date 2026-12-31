package com.rani.ai;

import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class KnowledgeQueryPlannerTest {
    @Test public void keepsOriginalAndAddsCanonicalBoilingWaterConcept() {
        List<String> variants = KnowledgeQueryPlanner.variants("آب کی میجوشه");
        assertEquals("آب کی میجوشه", variants.get(0));
        assertTrue(variants.contains("دمای جوش آب"));
        assertTrue(variants.contains("نقطه جوش آب"));
    }

    @Test public void understandsIndirectHeatingDescription() {
        List<String> variants = KnowledgeQueryPlanner.variants("اگه آب رو زیاد حرارت بدیم چی میشه");
        assertTrue(variants.contains("دمای جوش آب"));
        assertTrue(variants.contains("نقطه جوش آب"));
    }

    @Test public void expandsEverydayBoilingSynonyms() {
        List<String> variants = KnowledgeQueryPlanner.variants("آب کی قل قل میکنه");
        assertTrue(variants.contains("نقطه جوش آب"));
        assertTrue(variants.contains("دمای جوش آب"));
    }

    @Test public void correctsHighConfidenceSpeechConfusionWithoutDroppingOriginal() {
        List<String> variants = KnowledgeQueryPlanner.variants("نقطه گوش آب چند درجه است");
        assertEquals("نقطه گوش آب چند درجه است", variants.get(0));
        assertTrue(variants.contains("نقطه جوش آب چند درجه است"));
    }

    @Test public void fuzzyCorrectsSingleCharacterThermalAsrError() {
        List<String> variants = KnowledgeQueryPlanner.variants("نقطه قوش آب چند درجه است");
        assertTrue(variants.stream().anyMatch(v -> v.contains("نقطه جوش آب")));
    }

    @Test public void resolvesDeicticFollowUpUsingRecentUserContext() {
        List<String> variants = KnowledgeQueryPlanner.variants(
                "اون دما چنده", "آب کی میجوشه");
        assertTrue(variants.contains("نقطه جوش آب"));
        assertTrue(variants.contains("دمای جوش آب"));
    }

    @Test public void doesNotTreatInternetWordAsDeicticReference() {
        List<String> variants = KnowledgeQueryPlanner.variants("اینترنت وصله؟", "آب کی میجوشه");
        assertFalse(variants.contains("نقطه جوش آب"));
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
        assertTrue(variants.size() <= 10);
        assertEquals(variants.size(), new java.util.HashSet<>(variants).size());
    }

    @Test public void expandsEverydayDescriptionOfFreezingWater() {
        List<String> variants = KnowledgeQueryPlanner.variants("اگه آب خیلی سرد بشه یخ می‌بنده");
        assertTrue(variants.contains("نقطه انجماد آب یخ زدن"));
    }

    @Test public void expandsDensityQuestionsWithoutInventingWaterBoilingTopic() {
        List<String> variants = KnowledgeQueryPlanner.variants("چرا روغن از آب سبک‌تره؟");
        assertTrue(variants.contains("چگالی جرم حجم"));
        assertFalse(variants.contains("نقطه جوش آب"));
    }

    @Test public void expandsColloquialRainQuestion() {
        List<String> variants = KnowledgeQueryPlanner.variants("بارون از کجا میاد");
        assertTrue(variants.contains("بارش باران تشکیل باران"));
    }

    @Test public void doesNotUseUnrelatedContextForStandaloneQuestion() {
        List<String> variants = KnowledgeQueryPlanner.variants("پایتخت فرانسه کجاست", "آب کی میجوشه");
        assertFalse(variants.contains("نقطه جوش آب"));
    }

    @Test public void keepsOriginalQueryWhenAddingConceptVariants() {
        String query = "وقتی آب توی کتری قل‌قل می‌کنه یعنی چی";
        List<String> variants = KnowledgeQueryPlanner.variants(query);
        // The planner preserves the complete normalized utterance as the first variant.
        assertEquals("وقتی آب توی کتری قل قل می کنه یعنی چی", variants.get(0));
        assertTrue(variants.contains("دمای جوش آب"));
    }

}
