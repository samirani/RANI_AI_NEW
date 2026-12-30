package com.rani.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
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
    @Test
    fun exposesExactlyFourSupportedPersianSubjectBanks() {
        assertEquals(
            setOf("history_fa", "geography_fa", "technology_fa", "science_fa"),
            OfflineSourceManager.topicIdsForTest().toSet()
        )
        assertTrue(OfflineSourceManager.isSupportedTopic("history_fa"))
        assertFalse(OfflineSourceManager.isSupportedTopic("wikidata"))
    }
}
