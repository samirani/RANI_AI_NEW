package com.rani.ai;

import org.junit.Test;
import static org.junit.Assert.*;

public class IdleSleepPolicyTest {
    @Test public void expiresAtThreeMinuteBoundary() {
        long last = 10_000L;
        assertFalse(IdleSleepPolicy.hasExpired(last, last));
        assertFalse(IdleSleepPolicy.hasExpired(last, last + IdleSleepPolicy.IDLE_TIMEOUT_MS - 1L));
        assertTrue(IdleSleepPolicy.hasExpired(last, last + IdleSleepPolicy.IDLE_TIMEOUT_MS));
        assertTrue(IdleSleepPolicy.hasExpired(last, last + IdleSleepPolicy.IDLE_TIMEOUT_MS + 1L));
    }

    @Test public void invalidOrReversedClockDoesNotExpire() {
        assertFalse(IdleSleepPolicy.hasExpired(0L, IdleSleepPolicy.IDLE_TIMEOUT_MS * 10L));
        assertFalse(IdleSleepPolicy.hasExpired(-1L, IdleSleepPolicy.IDLE_TIMEOUT_MS * 10L));
        assertFalse(IdleSleepPolicy.hasExpired(20_000L, 19_999L));
    }
}
