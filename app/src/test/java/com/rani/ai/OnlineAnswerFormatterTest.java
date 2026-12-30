package com.rani.ai;

import org.junit.Test;
import static org.junit.Assert.*;

public class OnlineAnswerFormatterTest {
    @Test public void removesUrlsAndVisibleSourceLines() {
        String result = OnlineAnswerFormatter.concise(
                "پاسخ کوتاه.\nمنبع: Example Site https://example.com/page\\nلینک: https://example.org");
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

    @Test public void removesCitationMarkersAndSourceIntroductions() {
        String result = OnlineAnswerFormatter.concise(
                "تهران پایتخت ایران است [1].\\nطبق ویکی‌پدیا این کشور در آسیاست.\\nمنابع: Example");
        assertFalse(result.contains("[1]"));
        assertFalse(result.contains("ویکی‌پدیا"));
        assertFalse(result.contains("منابع"));
        assertTrue(result.contains("تهران پایتخت ایران است"));
    }

    @Test public void removesMarkdownSourceNamesAndKeepsShortAnswer() {
        String result = OnlineAnswerFormatter.concise(
                "پاسخ: آب در فشار معمول در ۱۰۰ درجه می‌جوشد.\\nمنبع: Example Site\\nhttps://example.com");
        assertFalse(result.contains("Example"));
        assertFalse(result.contains("https://"));
        assertFalse(result.contains("منبع"));
        assertTrue(result.startsWith("پاسخ: آب"));
    }

    @Test public void emptyInputProducesEmptyAnswer() {
        assertEquals("", OnlineAnswerFormatter.concise(null));
        assertEquals("", OnlineAnswerFormatter.concise("  "));
    }
}
