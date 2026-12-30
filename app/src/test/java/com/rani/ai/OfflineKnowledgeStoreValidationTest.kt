package com.rani.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineKnowledgeStoreValidationTest {
    @Test
    fun acceptsStableLowercaseSourceIds() {
        assertTrue(OfflineKnowledgeStore.isValidSourceId("wikipedia_fa"))
        assertTrue(OfflineKnowledgeStore.isValidSourceId("geonames_cities500"))
        assertTrue(OfflineKnowledgeStore.isValidSourceId("osm_iran"))
    }

    @Test
    fun rejectsUnsafeOrUnstableSourceIds() {
        assertFalse(OfflineKnowledgeStore.isValidSourceId(null))
        assertFalse(OfflineKnowledgeStore.isValidSourceId(""))
        assertFalse(OfflineKnowledgeStore.isValidSourceId("Wikipedia"))
        assertFalse(OfflineKnowledgeStore.isValidSourceId("wikidata-items"))
        assertFalse(OfflineKnowledgeStore.isValidSourceId("../knowledge"))
        assertFalse(OfflineKnowledgeStore.isValidSourceId("a".repeat(65)))
    }
}
