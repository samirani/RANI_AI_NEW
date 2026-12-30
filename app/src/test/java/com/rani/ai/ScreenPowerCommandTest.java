package com.rani.ai;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class ScreenPowerCommandTest {
    @Test public void recognizesPersianScreenOffPhrases() {
        assertEquals("صفحه گوشی رو خاموش کن",
                SmartCommandEngine.normalize("صفحه گوشی رو خاموش کن"));
        assertEquals("صفحه گوشی رو خاموش کن",
                SmartCommandEngine.normalize("صفحه رو خاموش کن"));
        assertEquals("صفحه گوشی رو خاموش کن",
                SmartCommandEngine.normalize("نمایشگر گوشی رو خاموش کن"));
    }

    @Test public void recognizesPersianDeviceLockPhrasesSeparately() {
        assertEquals("گوشی رو قفل کن",
                SmartCommandEngine.normalize("گوشی رو قفل کن"));
        assertEquals("گوشی رو قفل کن",
                SmartCommandEngine.normalize("قفل صفحه گوشی"));
        assertEquals("گوشی رو قفل کن",
                SmartCommandEngine.normalize("دستگاه رو قفل کن"));
    }

    @Test public void recognizesEnglishScreenPowerPhrases() {
        assertEquals("صفحه گوشی رو خاموش کن",
                SmartCommandEngine.normalize("turn off screen"));
        assertEquals("گوشی رو قفل کن",
                SmartCommandEngine.normalize("lock phone"));
    }
}
