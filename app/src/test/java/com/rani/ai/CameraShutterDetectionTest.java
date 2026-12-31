package com.rani.ai;

import org.junit.Test;
import static org.junit.Assert.*;

public class CameraShutterDetectionTest {
    @Test public void recognizesCameraShutterResourceIds() {
        assertTrue(RaniAccessibilityService.isShutterResourceId("com.android.camera:id/shutter_button"));
        assertTrue(RaniAccessibilityService.isShutterResourceId("com.android.camera:id/capture"));
        assertTrue(RaniAccessibilityService.isShutterResourceId("camera:id/take_photo"));
        assertTrue(RaniAccessibilityService.isShutterResourceId("camera:id/takePicture"));
    }

    @Test public void rejectsUnrelatedOrMissingResourceIds() {
        assertFalse(RaniAccessibilityService.isShutterResourceId(null));
        assertFalse(RaniAccessibilityService.isShutterResourceId(""));
        assertFalse(RaniAccessibilityService.isShutterResourceId("com.android.camera:id/gallery"));
        assertFalse(RaniAccessibilityService.isShutterResourceId("com.android.camera:id/switch_camera"));
    }
}
