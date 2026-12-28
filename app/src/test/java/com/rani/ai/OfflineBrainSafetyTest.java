package com.rani.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class OfflineBrainSafetyTest {
    @Test
    public void aiGeneratedDeviceCommandIsNotExecuted() {
        assertEquals("برای اجرای فرمان گوشی، خود فرمان رو مستقیم و روشن بگو تا رانی بررسیش کنه.",
                OfflineBrain.interpretAiDecision("command", "به علی زنگ بزن"));
    }

    @Test
    public void aiGeneratedReplyRemainsAReply() {
        assertEquals("سلام", OfflineBrain.interpretAiDecision("reply", "سلام"));
    }

    @Test
    public void unknownAiDecisionKindIsIgnored() {
        assertNull(OfflineBrain.interpretAiDecision("unknown", "زنگ بزن به علی"));
    }
}
