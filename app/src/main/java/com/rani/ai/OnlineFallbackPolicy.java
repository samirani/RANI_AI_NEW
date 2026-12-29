package com.rani.ai;

/** Pure decision policy for the optional, privacy-filtered online fallback. */
public final class OnlineFallbackPolicy {
    private OnlineFallbackPolicy() {}

    public static boolean shouldSearch(boolean onlineEnabled, boolean safeQuery, boolean localResolved) {
        return onlineEnabled && safeQuery && !localResolved;
    }

    public static String unavailableMessage() {
        return "نمی‌تونم";
    }
}
