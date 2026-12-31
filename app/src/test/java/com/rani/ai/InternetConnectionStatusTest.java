package com.rani.ai;

import org.junit.Test;
import static org.junit.Assert.*;

public class InternetConnectionStatusTest {
    @Test public void requiresInternetCapabilityAndSystemValidation() {
        assertTrue(InternetConnectionStatus.hasValidatedInternet(true, true));
    }

    @Test public void rejectsConnectedNetworkWithoutInternetCapability() {
        assertFalse(InternetConnectionStatus.hasValidatedInternet(false, true));
    }

    @Test public void rejectsUnvalidatedOrCaptivePortalNetwork() {
        assertFalse(InternetConnectionStatus.hasValidatedInternet(true, false));
    }

    @Test public void rejectsNetworkWithNeitherCapabilityNorValidation() {
        assertFalse(InternetConnectionStatus.hasValidatedInternet(false, false));
    }
}
