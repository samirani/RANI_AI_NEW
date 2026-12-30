package com.rani.ai

import android.content.Context

enum class OfflineSourceState { NOT_AVAILABLE, READY_TO_DOWNLOAD, DOWNLOADING, DOWNLOADED, INSTALLING, INSTALLED, ERROR }

data class OfflineSourceCatalogEntry(
    val sourceId: String, val displayName: String, val description: String,
    val state: OfflineSourceState, val independentlyManaged: Boolean
)

object OfflineKnowledgeCatalog {
    private val entries = listOf(
        OfflineSourceCatalogEntry("history_fa", "بانک تاریخی فارسی", "تاریخ ایران و جهان، تمدن‌ها، رویدادها و شخصیت‌ها", OfflineSourceState.READY_TO_DOWNLOAD, true),
        OfflineSourceCatalogEntry("geography_fa", "بانک جغرافیایی فارسی", "کشورها، شهرها، قاره‌ها، آب‌ها، کوه‌ها و عوارض طبیعی", OfflineSourceState.READY_TO_DOWNLOAD, true),
        OfflineSourceCatalogEntry("technology_fa", "بانک فناوری فارسی", "رایانه، اینترنت، هوش مصنوعی، مهندسی و فناوری‌های نو", OfflineSourceState.READY_TO_DOWNLOAD, true),
        OfflineSourceCatalogEntry("science_fa", "بانک علمی فارسی", "فیزیک، شیمی، زیست‌شناسی، نجوم، زمین‌شناسی و ریاضی", OfflineSourceState.READY_TO_DOWNLOAD, true),
        OfflineSourceCatalogEntry("geonames_cities500", "GeoNames — اطلس شهرهای جهان", "نام شهرها، کشورها، جمعیت ثبت‌شده و مختصات", OfflineSourceState.READY_TO_DOWNLOAD, true)
    )

    @JvmStatic fun catalogEntriesForTest(): List<OfflineSourceCatalogEntry> = entries.toList()

    @JvmStatic fun all(context: Context): List<OfflineSourceCatalogEntry> = entries.map { entry ->
        if (OfflineKnowledgeStore.hasSource(context, entry.sourceId)) entry.copy(state = OfflineSourceState.INSTALLED) else entry
    }

    @JvmStatic fun isDownloadImplemented(sourceId: String): Boolean =
        sourceId == "history_fa" || sourceId == "geography_fa" ||
            sourceId == "technology_fa" || sourceId == "science_fa" ||
            sourceId == "geonames_cities500"
}
