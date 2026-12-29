package com.rani.ai;

/** Pure state mapping for the Android accessibility toggle button. */
final class AccessibilityButtonState {
    static final int OFF = 0;
    static final int STARTING = 1;
    static final int READY = 2;

    private AccessibilityButtonState() { }

    static int resolve(boolean serviceRunning, String serviceStatus) {
        if (!serviceRunning) return OFF;
        return "ready".equals(serviceStatus) ? READY : STARTING;
    }
}
