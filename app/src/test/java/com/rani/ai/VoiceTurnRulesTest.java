package com.rani.ai;

import org.junit.Test;
import static org.junit.Assert.*;

public class VoiceTurnRulesTest {
    @Test public void acceptsOkOnlyAtEnd() {
        assertTrue(VoiceTurnRules.endsWithOk("دوربین رو باز کن، اوکی"));
        assertTrue(VoiceTurnRules.endsWithOk("اوکی"));
        assertFalse(VoiceTurnRules.endsWithOk("اوکی دوربین رو باز کن"));
        assertFalse(VoiceTurnRules.endsWithOk("دوربین رو باز کن اوکی بعد چراغ رو روشن کن"));
    }

    @Test public void stripsOnlyTrailingOk() {
        assertEquals("دوربین رو باز کن", VoiceTurnRules.stripTrailingOk("دوربین رو باز کن، اوکی"));
        assertEquals("", VoiceTurnRules.stripTrailingOk("اوکی"));
        assertEquals("اوکی دوربین رو باز کن", VoiceTurnRules.stripTrailingOk("اوکی دوربین رو باز کن"));
    }

    @Test public void normalizationPreservesRaniAndNormalizesStandaloneRa() {
        assertEquals("رانی", PersianLanguage.normalize("رانی"));
        assertEquals("سلام رانی", PersianLanguage.normalize("سلام رانی"));
        assertEquals("کتاب رو بده", PersianLanguage.normalize("کتاب را بده"));
    }

    @Test public void sleepPhraseIsIndependentAndExact() {
        assertTrue(VoiceTurnRules.isSleepPhrase("شب خوش رانی"));
        assertTrue(VoiceTurnRules.isSleepPhrase("شب‌خوش رانی"));
        assertFalse(VoiceTurnRules.isSleepPhrase("بهش گفتم شب خوش رانی"));
        assertFalse(VoiceTurnRules.isSleepPhrase("شب خوش رانی، دوربین رو باز کن"));
    }
}
