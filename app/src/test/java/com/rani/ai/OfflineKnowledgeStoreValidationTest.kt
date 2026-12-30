package com.rani.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test
    fun extractsPopulationOnlyFromValidGeoNamesContent() {
        assertEquals(123456L, OfflineKnowledgeStore.extractPopulation("تهران IR ایران جمعیت 123456"))
        assertNull(OfflineKnowledgeStore.extractPopulation("تهران جمعیت 0"))
        assertNull(OfflineKnowledgeStore.extractPopulation("تهران"))
        assertNull(OfflineKnowledgeStore.extractPopulation(null))
    }

    @Test
    fun extractsCountryNameFromIndexedGeoNamesContent() {
        assertEquals("ایران", OfflineKnowledgeStore.extractCountryName("Shiraz IR ایران جمعیت 1000000"))
        assertNull(OfflineKnowledgeStore.extractCountryName("Unknown city XX"))
        assertNull(OfflineKnowledgeStore.extractCountryName(null))
    }

    @Test
    fun matchesPersianAlternateCityNameAgainstIndexedContent() {
        assertTrue(OfflineKnowledgeStore.matchesCityTokens(
            "Tehran", "Tehran تهران IR ایران جمعیت 9000000", listOf("تهران")
        ))
        assertFalse(OfflineKnowledgeStore.matchesCityTokens(
            "Paris", "Paris FR فرانسه جمعیت 2000000", listOf("تهران")
        ))
    }
}
