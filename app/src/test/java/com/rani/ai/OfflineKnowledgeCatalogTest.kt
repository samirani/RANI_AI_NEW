package com.rani.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineKnowledgeCatalogTest {
    @Test
    fun exposesFourIndependentSubjectBanksAndGeoNames() {
        val entries = OfflineKnowledgeCatalog.catalogEntriesForTest()
        assertEquals(5, entries.size)
        assertEquals(5, entries.map { it.sourceId }.distinct().size)
        assertTrue(entries.all { it.independentlyManaged })
        assertTrue(entries.map { it.sourceId }.containsAll(
            listOf("history_fa", "geography_fa", "technology_fa", "science_fa", "geonames_cities500")
        ))
    }

    @Test
    fun everyVisibleBankHasARealDownloadAndImporterPath() {
        assertTrue(OfflineKnowledgeCatalog.catalogEntriesForTest()
            .all { OfflineKnowledgeCatalog.isDownloadImplemented(it.sourceId) })
    }
}
