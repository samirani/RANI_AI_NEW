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

    @Test public void memoryCommandsRequireExplicitPhrases() {
        assertEquals(MemoryCommandParser.Action.REMEMBER, MemoryCommandParser.parse("یادت باشه من قهوه دوست دارم").action);
        assertEquals("من قهوه دوست دارم", MemoryCommandParser.parse("یادت باشه من قهوه دوست دارم").value);
        assertEquals(MemoryCommandParser.Action.LIST, MemoryCommandParser.parse("چی یادت هست").action);
        assertEquals(MemoryCommandParser.Action.FORGET_ALL, MemoryCommandParser.parse("حافظه رانی رو پاک کن").action);
        assertEquals(MemoryCommandParser.Action.NONE, MemoryCommandParser.parse("سلام رانی").action);
    }

    @Test public void onlineSearchRejectsPersonalOrSensitiveQueries() {
        assertTrue(SearxngSearchClient.isSafeQuery("current weather in Shiraz"));
        assertFalse(SearxngSearchClient.isSafeQuery("شماره تلفن من 09123456789"));
        assertFalse(SearxngSearchClient.isSafeQuery("داروی بیماری من چیست"));
        assertFalse(SearxngSearchClient.isSafeQuery("my private email test@example.com"));
        assertFalse(SearxngSearchClient.isSafeQuery("weather near me"));
        assertFalse(SearxngSearchClient.isSafeQuery("my car model"));
    }

    @Test public void parsesExplicitRelativeReminderCommands() {
        long now = 1000000L;
        ReminderCommandParser.Parsed p = ReminderCommandParser.parse("یادآوری کن ۱۰ دقیقه دیگه آب بخور", now);
        assertEquals(ReminderCommandParser.Action.CREATE, p.action);
        assertEquals("آب بخور", p.text);
        assertEquals(now + 600000L, p.triggerAtMillis);
        assertEquals(ReminderCommandParser.Action.LIST, ReminderCommandParser.parse("یادآوری هام چیه", now).action);
        assertEquals(ReminderCommandParser.Action.LIST, ReminderCommandParser.parse("یادآوری هام چی است", now).action);
        assertEquals(ReminderCommandParser.Action.CLEAR, ReminderCommandParser.parse("یادآوری ها رو پاک کن", now).action);
        assertEquals(ReminderCommandParser.Action.NONE, ReminderCommandParser.parse("سلام رانی", now).action);
    }

    @Test public void sleepPhraseIsIndependentAndExact() {
        assertTrue(VoiceTurnRules.isSleepPhrase("شب خوش رانی"));
        assertTrue(VoiceTurnRules.isSleepPhrase("شب‌خوش رانی"));
        assertFalse(VoiceTurnRules.isSleepPhrase("بهش گفتم شب خوش رانی"));
        assertFalse(VoiceTurnRules.isSleepPhrase("شب خوش رانی، دوربین رو باز کن"));
    }
}
