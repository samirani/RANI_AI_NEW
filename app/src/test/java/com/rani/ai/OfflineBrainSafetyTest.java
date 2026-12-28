package com.rani.ai;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class OfflineBrainSafetyTest {
    @Test
    public void aiGeneratedDeviceCommandIsNotExecuted() {
        String result = OfflineBrain.handleAiDecision(
                "{\"kind\":\"command\",\"value\":\"به علی زنگ بزن\"}");
        assertEquals("برای اجرای فرمان گوشی، خود فرمان رو مستقیم و روشن بگو تا رانی بررسیش کنه.", result);
    }

    @Test
    public void aiGeneratedReplyRemainsAReply() {
        assertEquals("سلام", OfflineBrain.handleAiDecision(
                "{\"kind\":\"reply\",\"value\":\"سلام\"}"));
    }
}
