package com.rani.ai

import android.content.Context

/** Truthful capability catalog for the five planned offline knowledge providers. */
enum class OfflineSourceState {
    NOT_AVAILABLE,
    READY_TO_DOWNLOAD,
    DOWNLOADING,
    DOWNLOADED,
    INSTALLING,
    INSTALLED,
    ERROR
}

data class OfflineSourceCatalogEntry(
    val sourceId: String,
    val displayName: String,
    val description: String,
    val state: OfflineSourceState,
    val independentlyManaged: Boolean
)

/**
 * Keeps the UI honest: a source is downloadable only after its complete downloader and importer
 * are implemented. Planned providers must never be presented as working download buttons.
 */
object OfflineKnowledgeCatalog {
    private val entries = listOf(
        OfflineSourceCatalogEntry(
            "wikipedia_fa", "ویکی‌پدیای فارسی",
            "دانشنامهٔ عمومی فارسی", OfflineSourceState.NOT_AVAILABLE, true
        ),
        OfflineSourceCatalogEntry(
            "wikidata", "Wikidata",
            "داده‌های ساخت‌یافته و دانستنی‌ها", OfflineSourceState.NOT_AVAILABLE, true
        ),
        OfflineSourceCatalogEntry(
            "osm", "OpenStreetMap",
            "نقشه و اطلاعات مکان‌ها", OfflineSourceState.NOT_AVAILABLE, true
        ),
        OfflineSourceCatalogEntry(
            "geonames_cities500", "GeoNames",
            "اطلس شهرها و مکان‌های جهان", OfflineSourceState.READY_TO_DOWNLOAD, true
        ),
        OfflineSourceCatalogEntry(
            "android_docs", "مستندات Android/AOSP",
            "راهنمای رسمی و نسخه‌دار اندروید", OfflineSourceState.NOT_AVAILABLE, true
        )
    )

    @JvmStatic
    fun catalogEntriesForTest(): List<OfflineSourceCatalogEntry> = entries.toList()

    @JvmStatic
    fun all(context: Context): List<OfflineSourceCatalogEntry> = entries.map { entry ->
        if (entry.sourceId == "geonames_cities500" &&
            OfflineKnowledgeStore.hasGeoNames(context)
        ) entry.copy(state = OfflineSourceState.INSTALLED) else entry
    }

    @JvmStatic
    fun isDownloadImplemented(sourceId: String): Boolean =
        sourceId == "geonames_cities500"
}
