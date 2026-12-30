package com.rani.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineSourceManagerStorageTest {
    @Test
    fun acceptsOnlySupportedAppPrivateStorageLocations() {
        assertTrue(OfflineSourceManager.isValidStorageChoice("Download"))
        assertTrue(OfflineSourceManager.isValidStorageChoice("Documents"))
    }

    @Test
    fun rejectsUnknownOrNullStorageLocations() {
        assertFalse(OfflineSourceManager.isValidStorageChoice(null))
        assertFalse(OfflineSourceManager.isValidStorageChoice(""))
        assertFalse(OfflineSourceManager.isValidStorageChoice("../shared"))
        assertFalse(OfflineSourceManager.isValidStorageChoice("Music"))
    }
}
