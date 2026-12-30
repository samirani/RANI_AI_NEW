package com.rani.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineKnowledgeCatalogTest {
    @Test
    fun exposesExactlyFiveIndependentKnowledgeSources() {
        val ids = OfflineKnowledgeCatalog.catalogEntriesForTest()
        assertEquals(5, ids.size)
        assertEquals(5, ids.map { it.sourceId }.distinct().size)
        assertTrue(ids.all { it.independentlyManaged })
    }

    @Test
    fun onlyEnablesSourcesWithAnImplementedDownloaderAndImporter() {
        assertTrue(OfflineKnowledgeCatalog.isDownloadImplemented("geonames_cities500"))
        assertFalse(OfflineKnowledgeCatalog.isDownloadImplemented("wikipedia_fa"))
        assertFalse(OfflineKnowledgeCatalog.isDownloadImplemented("wikidata"))
        assertFalse(OfflineKnowledgeCatalog.isDownloadImplemented("osm"))
        assertFalse(OfflineKnowledgeCatalog.isDownloadImplemented("android_docs"))
    }
}
