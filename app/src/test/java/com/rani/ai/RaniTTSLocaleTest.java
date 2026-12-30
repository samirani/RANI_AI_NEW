package com.rani.ai;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Locale;
import org.junit.Test;

public class RaniTTSLocaleTest {
    @Test
    public void recognizesPersianIso639Codes() {
        assertTrue(RaniTTS.isPersianLocale(new Locale("fa", "IR")));
        assertTrue(RaniTTS.isPersianLocale(new Locale("fa")));
        assertTrue(RaniTTS.isPersianLocale(new Locale("fas")));
        assertTrue(RaniTTS.isPersianLocale(new Locale("per")));
    }

    @Test
    public void deviceActionCallbackIsNotBlockedByUnavailableSpeech() {
        assertTrue(RaniTTS.shouldCompleteCallbackImmediately(false, true, true, "مخاطب رو پیدا کردم"));
        assertTrue(RaniTTS.shouldCompleteCallbackImmediately(true, false, true, "مخاطب رو پیدا کردم"));
        assertTrue(RaniTTS.shouldCompleteCallbackImmediately(true, true, false, "مخاطب رو پیدا کردم"));
        assertTrue(RaniTTS.shouldCompleteCallbackImmediately(true, true, true, "  "));
        assertFalse(RaniTTS.shouldCompleteCallbackImmediately(true, true, true, "مخاطب رو پیدا کردم"));
    }

    @Test
    public void rejectsNonPersianAndNullLocales() {
        assertFalse(RaniTTS.isPersianLocale(Locale.US));
        assertFalse(RaniTTS.isPersianLocale(Locale.GERMANY));
        assertFalse(RaniTTS.isPersianLocale(null));
    }
}
