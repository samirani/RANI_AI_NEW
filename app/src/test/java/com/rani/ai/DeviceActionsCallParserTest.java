package com.rani.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class DeviceActionsCallParserTest {
    @Test public void extractsPersianContactNameFromNaturalCallPhrases() {
        assertEquals("نفس", DeviceActions.extractCallName("با نفس تماس بگیر"));
        assertEquals("نفس", DeviceActions.extractCallName("به نفس زنگ بزن"));
        assertEquals("مریم احمدی", DeviceActions.extractCallName("با مریم احمدی تماس بگیر"));
    }

    @Test public void recognizesNaturalPersianCallCommands() {
        assertTrue(DeviceActions.isCallRequest("با نفس تماس بگیر"));
        assertTrue(DeviceActions.isCallRequest("به نفس زنگ بزن"));
    }
}
