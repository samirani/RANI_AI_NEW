package com.rani.ai;

import org.junit.Test;
import static org.junit.Assert.*;

public class MemoryCommandParserTest {
    @Test public void recognizesExplicitBulkMemoryImportAndPreservesLines() {
        String text = "وارد کردن حافظه:\n- مورد اول\n- مورد دوم";
        MemoryCommandParser.Parsed parsed = MemoryCommandParser.parse(text);
        assertEquals(MemoryCommandParser.Action.IMPORT, parsed.action);
        assertTrue(parsed.value.contains("- مورد اول"));
        assertTrue(parsed.value.contains("- مورد دوم"));
    }

    @Test public void triggerPhraseWithTerminalConfirmationStoresFollowingFact() {
        MemoryCommandParser.Parsed parsed = MemoryCommandParser.parse("به یاد داشته باش اسم دوست من رضا است ممنون");
        assertEquals(MemoryCommandParser.Action.REMEMBER, parsed.action);
        assertEquals("اسم دوست من رضا است", parsed.value);
    }

    @Test public void normalMemoryCommandsKeepTheirExistingMeaning() {
        assertEquals(MemoryCommandParser.Action.LIST,
                MemoryCommandParser.parse("چی یادت هست").action);
        assertEquals(MemoryCommandParser.Action.REMEMBER,
                MemoryCommandParser.parse("یادت باشه من پاسخ کوتاه می‌خوام").action);
    }
}
