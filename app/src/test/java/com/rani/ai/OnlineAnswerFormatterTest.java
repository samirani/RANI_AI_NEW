package com.rani.ai;

import org.junit.Test;
import static org.junit.Assert.*;

public class OnlineAnswerFormatterTest {
    @Test public void removesUrlsAndVisibleSourceLines() {
        String result = OnlineAnswerFormatter.concise(
                "پاسخ کوتاه.\\nمنبع: Example Site https://example.com/page\\nلینک: https://example.org");
        assertEquals("پاسخ کوتاه.", result);
        assertFalse(result.contains("http"));
        assertFalse(result.contains("منبع"));
        assertFalse(result.contains("example"));
    }

    @Test public void removesMarkdownLinksAndKeepsAnswerText() {
        String result = OnlineAnswerFormatter.concise("پایتخت فرانسه پاریس است. [اطلاعات بیشتر](https://example.com)");
        assertEquals("پایتخت فرانسه پاریس است.", result);
    }

    @Test public void limitsLongOnlineReplies() {
        String result = OnlineAnswerFormatter.concise("الف".repeat(600));
        assertTrue(result.length() <= 420);
    }

    @Test public void emptyInputProducesEmptyAnswer() {
        assertEquals("", OnlineAnswerFormatter.concise(null));
        assertEquals("", OnlineAnswerFormatter.concise("  "));
    }
}
