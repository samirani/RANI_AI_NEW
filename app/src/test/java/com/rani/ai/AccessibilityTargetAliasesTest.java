package com.rani.ai;

import org.junit.Test;
import static org.junit.Assert.*;

public class AccessibilityTargetAliasesTest {
    @Test public void wifiUsesCommonSystemPanelLabels() {
        assertArrayEquals(new String[] {"Wi-Fi", "WiFi", "Internet", "اینترنت", "وای فای", "وایفای"},
                RaniAccessibilityService.targetAliases("وای فای"));
    }

    @Test public void bluetoothUsesSystemPanelLabels() {
        assertArrayEquals(new String[] {"Bluetooth", "بلوتوث"},
                RaniAccessibilityService.targetAliases("کلید بلوتوث"));
    }

    @Test public void unrelatedTargetsRemainExact() {
        assertArrayEquals(new String[] {"چراغ قوه"},
                RaniAccessibilityService.targetAliases("چراغ قوه"));
    }

    @Test public void targetParserAcceptsSwitchAndButtonPhrases() {
        assertEquals("وای فای", RaniAccessibilityService.target("کلید وای فای رو روشن کن"));
        assertEquals("بلوتوث", RaniAccessibilityService.target("دکمه بلوتوث را لمس کن"));
        assertEquals("اینترنت", RaniAccessibilityService.target("روی اینترنت بزن"));
    }
}
