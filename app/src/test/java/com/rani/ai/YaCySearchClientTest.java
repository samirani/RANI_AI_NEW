package com.rani.ai;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class YaCySearchClientTest {
    @Test
    public void defaultEndpointUsesApprovedPublicHttpsPeer() {
        assertEquals("https://yacy.domain.glass", YaCySearchClient.DEFAULT_ENDPOINT);
        assertTrue(YaCySearchClient.DEFAULT_ENDPOINT.startsWith("https://"));
    }
}
