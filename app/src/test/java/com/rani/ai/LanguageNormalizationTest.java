package com.rani.ai;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * Fast JVM regression tests for the pure-Java Persian text normalization layer.
 * These tests do not require Android services, a microphone, or downloaded models.
 */
public class LanguageNormalizationTest {

    @Test
    public void preservesIranianWordWhenRemovingWakePhrase() {
        assertEquals("موسیقی ایرانی", SmartCommandEngine.normalize("موسیقی ایرانی"));
    }

    @Test
    public void removesOnlyStandaloneWakePhrase() {
        assertEquals("چراغ قوه رو روشن کن",
                SmartCommandEngine.normalize("سلام رانی چراغ قوه رو روشن کن"));
    }

    @Test
    public void normalizesArabicLettersAndDiacritics() {
        assertEquals("کتاب ی", PersianLanguage.normalize("كِتاب ي"));
    }

    @Test
    public void preservesWordsContainingPersianObjectParticleLetters() {
        assertEquals("برای قرار چراغ", PersianLanguage.normalize("برای قرار چراغ"));
    }

    @Test
    public void preservesCanonicalInstagramName() {
        assertEquals("اینستاگرام باز کن", PersianLanguage.normalize("اینستاگرام باز کن"));
    }

    @Test
    public void normalizesPoliteFlashlightCommand() {
        assertEquals(
                "چراغ قوه روشن کن",
                IntentNormalizer.normalize("لطفاً چراغ قوه رو روشن کن")
        );
    }

    @Test
    public void mapsFlashlightSynonymToCanonicalCommand() {
        assertEquals(
                "چراغ قوه روشن کن",
                IntentNormalizer.normalize("فلش رو روشن کن")
        );
    }

    @Test
    public void mapsFlashlightOffPhraseToCanonicalCommand() {
        assertEquals(
                "چراغ قوه خاموش کن",
                IntentNormalizer.normalize("فلش رو خاموش کن")
        );
    }

    @Test
    public void normalizesColloquialWhatsappPhrase() {
        assertEquals(
                "واتساپ باز کن",
                IntentNormalizer.normalize("واتس اپو باز کن")
        );
    }
}
