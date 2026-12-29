package com.rani.ai;

/** Monotonic idle timeout policy for entering RANI's battery-saving deep sleep. */
public final class IdleSleepPolicy {
    public static final long IDLE_TIMEOUT_MS = 3L * 60L * 1000L;

    private IdleSleepPolicy() { }

    public static boolean hasExpired(long lastInteractionElapsedMs, long nowElapsedMs) {
        if (lastInteractionElapsedMs <= 0L || nowElapsedMs < lastInteractionElapsedMs) return false;
        return nowElapsedMs - lastInteractionElapsedMs >= IDLE_TIMEOUT_MS;
    }
}
