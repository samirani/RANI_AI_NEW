package com.rani.ai;

/** Small, deterministic rules for restoring voice capture after a phone call. */
final class CallRecoveryPolicy {
    private static final int CALL_STATE_IDLE = 0;
    private CallRecoveryPolicy() { }

    static boolean isCallActive(int state) {
        return state != CALL_STATE_IDLE;
    }

    static boolean hasCallEnded(boolean previouslyActive, int newState) {
        return previouslyActive && newState == CALL_STATE_IDLE;
    }

    static long retryDelayMillis(int attempt) {
        return Math.min(Math.max(1, attempt) * 1000L, 5000L);
    }
}
