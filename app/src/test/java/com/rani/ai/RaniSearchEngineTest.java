package com.rani.ai;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class RaniSearchEngineTest {
    @Test
    public void emptySearchEvidenceIsRejected() {
        assertFalse(RaniSearchEngine.hasEvidence(null));
        assertFalse(RaniSearchEngine.hasEvidence(""));
        assertFalse(RaniSearchEngine.hasEvidence("   "));
    }

    @Test
    public void nonEmptySearchEvidenceIsAccepted() {
        assertTrue(RaniSearchEngine.hasEvidence("نتیجهٔ معتبر"));
    }
    @Test
    public void localIndexNormalizationUnifiesArabicPersianLetters() {
        assertTrue(InternetSearchIndex.normalize("كتاب يَك")
                .equals(InternetSearchIndex.normalize("کتاب یک")));
    }

    @Test
    public void localIndexNormalizationRemovesDiacriticsAndPunctuation() {
        assertTrue(InternetSearchIndex.normalize("آب، و هوا!")
                .equals(InternetSearchIndex.normalize("آب و هوا")));
    }

}
