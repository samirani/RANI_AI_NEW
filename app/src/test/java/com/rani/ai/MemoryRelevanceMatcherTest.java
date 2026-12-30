package com.rani.ai;

import org.junit.Test;
import static org.junit.Assert.*;

public class MemoryRelevanceMatcherTest {
    // Regression coverage for Persian conversational memory recall after synonym normalization.
    @Test public void matchesSavedFactThroughNaturalRecallWording() {
        assertTrue(MemoryRelevanceMatcher.score("اسم دوستم چیه؟",
                "اسم دوست من رضا است") >= 0.55);
    }

    @Test public void matchesColloquialFriendSynonym() {
        assertTrue(MemoryRelevanceMatcher.score("رفیقم کی بود؟",
                "اسم دوست من رضا است") >= 0.55);
    }

    @Test public void rejectsUnrelatedQuestion() {
        assertEquals(0.0, MemoryRelevanceMatcher.score("آب کی میجوشه",
                "اسم دوست من رضا است"), 0.0001);
    }

    @Test public void genericQuestionDoesNotMatchArbitraryMemory() {
        assertEquals(0.0, MemoryRelevanceMatcher.score("چی یادت هست",
                "اسم دوست من رضا است"), 0.0001);
    }

    @Test public void recognizesSpecificSavedEntity() {
        assertTrue(MemoryRelevanceMatcher.score("رضا چه کسی بود؟",
                "اسم دوست من رضا است") >= 0.55);
    }
}
