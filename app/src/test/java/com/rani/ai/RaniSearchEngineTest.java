package com.rani.ai;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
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


    @Test
    public void onlineFallbackPassesSearchEvidenceToLocalAnswerGenerator() {
        final boolean[] searched = {false};
        final boolean[] answered = {false};
        String result = OnlineSearchFlow.resolve(
                "آب در چه دمایی می‌جوشد؟",
                query -> {
                    searched[0] = true;
                    assertTrue(query.contains("آب"));
                    return "شواهد جست‌وجو: نقطه جوش آب در فشار استاندارد ۱۰۰ درجه است.";
                },
                evidence -> evidence + "\\nمتن صفحهٔ امن",
                (query, evidence) -> {
                    answered[0] = true;
                    assertTrue(evidence.contains("نقطه جوش آب"));
                    assertTrue(evidence.contains("متن صفحهٔ امن"));
                    return "آب در فشار استاندارد در ۱۰۰ درجهٔ سانتی‌گراد می‌جوشد.";
                });
        assertTrue(searched[0]);
        assertTrue(answered[0]);
        assertTrue(result.contains("۱۰۰ درجه"));
    }

    @Test
    public void onlineFallbackDoesNotCallAnswererWithoutEvidence() {
        final boolean[] answered = {false};
        String result = OnlineSearchFlow.resolve(
                "پرسش آزمایشی",
                query -> null,
                evidence -> evidence,
                (query, evidence) -> {
                    answered[0] = true;
                    return "نباید اجرا شود";
                });
        assertFalse(answered[0]);
        assertEquals("نمی‌دونم.", result);
    }

    @Test
    public void onlineFallbackKeepsSearchEvidenceWhenPageEnrichmentFails() {
        String result = OnlineSearchFlow.resolve(
                "پرسش آزمایشی",
                query -> "شواهد معتبر",
                evidence -> { throw new IllegalStateException("page unavailable"); },
                (query, evidence) -> {
                    assertEquals("شواهد معتبر", evidence);
                    return "پاسخ بر پایه شواهد";
                });
        assertEquals("پاسخ بر پایه شواهد", result);
    }

    @Test
    public void onlineFallbackReturnsUnknownWhenLocalAnswererFails() {
        String result = OnlineSearchFlow.resolve(
                "پرسش آزمایشی",
                query -> "شواهد معتبر",
                evidence -> evidence,
                (query, evidence) -> { throw new IllegalStateException("model unavailable"); });
        assertEquals("نمی‌دونم.", result);
    }

    @Test
    public void onlineFallbackNeverReturnsRawEvidenceAsAnswer() {
        String result = OnlineSearchFlow.resolve(
                "پرسش آزمایشی",
                query -> "عنوان صفحه و نشانی: https://example.com",
                evidence -> evidence,
                (query, evidence) -> null);
        assertEquals("نمی‌دونم.", result);
    }

}
