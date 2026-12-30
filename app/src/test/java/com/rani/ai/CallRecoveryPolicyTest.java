package com.rani.ai;

import org.junit.Test;
import static org.junit.Assert.*;

public class CallRecoveryPolicyTest {
    @Test public void idleWithoutPreviousCallDoesNotTriggerRecovery() {
        assertFalse(CallRecoveryPolicy.hasCallEnded(false, 0));
    }

    @Test public void activeCallStatesAreRecognized() {
        assertTrue(CallRecoveryPolicy.isCallActive(1));
        assertTrue(CallRecoveryPolicy.isCallActive(2));
        assertFalse(CallRecoveryPolicy.isCallActive(0));
    }

    @Test public void transitionFromActiveToIdleTriggersRecovery() {
        assertTrue(CallRecoveryPolicy.hasCallEnded(true, 0));
        assertFalse(CallRecoveryPolicy.hasCallEnded(false, 0));
        assertFalse(CallRecoveryPolicy.hasCallEnded(true, 2));
    }

    @Test public void microphoneRecoveryRetriesUseBoundedBackoff() {
        assertEquals(1000L, CallRecoveryPolicy.retryDelayMillis(0));
        assertEquals(1000L, CallRecoveryPolicy.retryDelayMillis(1));
        assertEquals(3000L, CallRecoveryPolicy.retryDelayMillis(3));
        assertEquals(5000L, CallRecoveryPolicy.retryDelayMillis(10));
    }
}
