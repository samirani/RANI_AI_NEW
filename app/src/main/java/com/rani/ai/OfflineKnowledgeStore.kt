package com.rani.ai

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.database.sqlite.SQLiteStatement
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.InputStreamReader
import java.util.Locale
import java.util.zip.ZipInputStream

data class OfflineKnowledgeRecord(val title: String, val content: String)

data class OfflineSourceInfo(
    val sourceId: String,
    val displayName: String,
    val version: String,
    val license: String,
    val attribution: String,
    val installedAt: Long,
    val recordCount: Long
)

/**
 * Small on-device FTS index for downloaded open datasets.
 * Dataset files are imported transactionally; incomplete imports never become searchable.
 */
object OfflineKnowledgeStore {
    private const val DB_NAME = "rani_offline_knowledge.db"
    private const val DB_VERSION = 1
    private const val FTS_TABLE = "knowledge_fts"
    private const val SOURCE_TABLE = "knowledge_sources"
    private const val GEONAMES_ID = "geonames_cities500"
    private const val GEONAMES_NAME = "GeoNames — شهرهای جهان"
    private const val GEONAMES_LICENSE = "CC BY 4.0"
    private const val GEONAMES_ATTRIBUTION = "GeoNames (https://www.geonames.org)"
    private const val MAX_ARCHIVE_BYTES = 512L * 1024L * 1024L
    private const val MAX_RECORDS = 1_000_000

    private class Helper(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE VIRTUAL TABLE $FTS_TABLE USING fts4(" +
                    "title, content, source_id, source_version, attribution, tokenize=unicode61)"
            )
            db.execSQL(
                "CREATE TABLE $SOURCE_TABLE (" +
                    "source_id TEXT PRIMARY KEY, display_name TEXT NOT NULL, version TEXT NOT NULL, " +
                    "license TEXT NOT NULL, attribution TEXT NOT NULL, installed_at INTEGER NOT NULL, " +
                    "record_count INTEGER NOT NULL)"
            )
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            // Keep upgrades explicit; do not silently discard a user's downloaded knowledge.
            if (oldVersion != newVersion) {
                throw IllegalStateException("Unsupported offline knowledge database upgrade")
            }
        }
    }

    @Volatile private var sharedHelper: Helper? = null

    private fun helper(context: Context): Helper {
        sharedHelper?.let { return it }
        return synchronized(this) {
            sharedHelper ?: Helper(context.applicationContext).also { sharedHelper = it }
        }
    }

    private fun queryTokens(rawQuery: String?): List<String> {
        if (rawQuery.isNullOrBlank()) return emptyList()
        val normalized = PersianLanguage.normalize(rawQuery)
        val stopWords = setOf(
            "چی", "چیه", "چیست", "کجاست", "کجا", "چند", "درباره", "برای", "از",
            "به", "را", "که", "و", "در", "این", "اون", "است", "هست", "کجاستت", "چقدره", "چقدر",
            "چگونه", "چطوری", "چطور", "کدام", "کدوم", "کشور", "شهر", "شهرهای", "اسم", "نام",
            "قرار", "دارد", "میباشد", "باشد", "هستند", "میشود",
            "and", "or", "not", "near", "the", "what", "where", "when", "how",
            "is", "are", "of", "to", "in", "on"
        )
        return Regex("[\\p{L}\\p{N}]{2,}")
            .findAll(normalized)
            .map { it.value.lowercase(Locale.ROOT) }
            .filter { it !in stopWords }
            .distinct()
            .take(6)
            .toList()
    }

    /** Build a conservative FTS4 prefix query. */
    @JvmStatic
    fun buildMatchQuery(rawQuery: String?): String? {
        val tokens = queryTokens(rawQuery)
        return if (tokens.isEmpty()) null else tokens.joinToString(" AND ") { "$it*" }
    }

    /** Relaxed fallback used only when the strict AND query returns no records. */
    @JvmStatic
    fun buildFallbackMatchQuery(rawQuery: String?): String? {
        val tokens = queryTokens(rawQuery)
        return if (tokens.isEmpty()) null else tokens.joinToString(" OR ") { "$it*" }
    }

    @JvmStatic
    fun hasGeoNames(context: Context): Boolean {
        val db = helper(context).readableDatabase
        db.rawQuery("SELECT 1 FROM $SOURCE_TABLE WHERE source_id = ? LIMIT 1", arrayOf(GEONAMES_ID)).use {
            return it.moveToFirst()
        }
    }

    @JvmStatic
    fun geoNamesRecordCount(context: Context): Long {
        val db = helper(context).readableDatabase
        db.rawQuery(
            "SELECT record_count FROM $SOURCE_TABLE WHERE source_id = ?",
            arrayOf(GEONAMES_ID)
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getLong(0) else 0L
        }
    }

    /**
     * Imports the official GeoNames cities500 ZIP file. A single DB transaction protects the
     * previous index if the archive is corrupt, truncated, or parsing fails.
     */
    @JvmStatic
    fun importGeoNamesCities(context: Context, archive: File): Int {
        require(archive.isFile && archive.length() > 0L && archive.length() <= MAX_ARCHIVE_BYTES) {
            "فایل دانلودشده وجود ندارد یا اندازهٔ آن خارج از محدودهٔ مجاز است."
        }
        val db = helper(context).writableDatabase
        var imported = 0
        var insertStatement: SQLiteStatement? = null
        val receivedDate = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US)
            .format(java.util.Date(archive.lastModified()))
        val version = "received-$receivedDate"
        db.beginTransaction()
        try {
            db.delete(FTS_TABLE, "source_id = ?", arrayOf(GEONAMES_ID))
            val statement = db.compileStatement(
                "INSERT INTO $FTS_TABLE(title, content, source_id, source_version, attribution) " +
                    "VALUES(?, ?, ?, ?, ?)"
            )
            insertStatement = statement
            var foundTextEntry = false
            ZipInputStream(BufferedInputStream(FileInputStream(archive))).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && entry.name.endsWith(".txt", ignoreCase = true)) {
                        foundTextEntry = true
                        val reader = BufferedReader(InputStreamReader(zip, Charsets.UTF_8), 64 * 1024)
                        while (true) {
                            val line = reader.readLine() ?: break
                            val fields = line.split('\t')
                            if (fields.size < 19) continue
                            val name = fields[1].trim()
                            if (name.isEmpty()) continue
                            val asciiName = fields[2].trim()
                            val alternateNames = fields[3].take(1800)
                            val countryCode = fields[8].trim().uppercase(Locale.ROOT)
                            val admin1 = fields[10].trim()
                            val featureClass = fields[6].trim()
                            val featureCode = fields[7].trim()
                            val population = fields[14].toLongOrNull() ?: 0L
                            val latitude = fields[4].trim()
                            val longitude = fields[5].trim()
                            val countryName = countryNameFa(countryCode)
                            val populationText = if (population > 0L) "جمعیت $population" else ""
                            val content = listOf(
                                name, asciiName, alternateNames, countryCode, countryName, admin1,
                                featureClass, featureCode, populationText, "مختصات $latitude $longitude"
                            ).filter { it.isNotBlank() }.joinToString(" ").take(3000)

                            statement.clearBindings()
                            statement.bindString(1, name)
                            statement.bindString(2, content)
                            statement.bindString(3, GEONAMES_ID)
                            statement.bindString(4, version)
                            statement.bindString(5, GEONAMES_ATTRIBUTION)
                            statement.executeInsert()
                            imported++
                            if (imported > MAX_RECORDS) {
                                throw IllegalStateException("تعداد رکوردهای فایل از سقف ایمن بیشتر است.")
                            }
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
            if (!foundTextEntry || imported == 0) {
                throw IllegalArgumentException("ساختار فایل GeoNames معتبر نیست یا رکورد قابل استفاده ندارد.")
            }
            val metadata = ContentValues().apply {
                put("source_id", GEONAMES_ID)
                put("display_name", GEONAMES_NAME)
                put("version", version)
                put("license", GEONAMES_LICENSE)
                put("attribution", GEONAMES_ATTRIBUTION)
                put("installed_at", System.currentTimeMillis())
                put("record_count", imported)
            }
            db.insertWithOnConflict(SOURCE_TABLE, null, metadata, SQLiteDatabase.CONFLICT_REPLACE)
            db.setTransactionSuccessful()
        } finally {
            try { insertStatement?.close() } catch (_: Exception) { }
            db.endTransaction()
        }
        return imported
    }

    /** Validates stable source identifiers used by independent offline packages. */
    @JvmStatic
    fun isValidSourceId(sourceId: String?): Boolean =
        sourceId != null && Regex("[a-z0-9_]{2,64}").matches(sourceId)

    /** Returns installed package metadata without exposing database internals to the UI. */
    @JvmStatic
    fun installedSources(context: Context): List<OfflineSourceInfo> {
        val result = ArrayList<OfflineSourceInfo>()
        val db = helper(context).readableDatabase
        db.rawQuery(
            "SELECT source_id, display_name, version, license, attribution, installed_at, record_count " +
                "FROM $SOURCE_TABLE ORDER BY display_name COLLATE NOCASE",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(
                    OfflineSourceInfo(
                        sourceId = cursor.getString(0),
                        displayName = cursor.getString(1),
                        version = cursor.getString(2),
                        license = cursor.getString(3),
                        attribution = cursor.getString(4),
                        installedAt = cursor.getLong(5),
                        recordCount = cursor.getLong(6)
                    )
                )
            }
        }
        return result
    }

    @JvmStatic
    fun hasSource(context: Context, sourceId: String): Boolean {
        require(isValidSourceId(sourceId)) { "شناسهٔ منبع دانش معتبر نیست." }
        val db = helper(context).readableDatabase
        db.rawQuery("SELECT 1 FROM $SOURCE_TABLE WHERE source_id = ? LIMIT 1", arrayOf(sourceId)).use {
            return it.moveToFirst()
        }
    }

    /**
     * Atomically replaces one source's normalized records while preserving every other source.
     * Callers must validate and parse their source-specific package before passing records here.
     * If iteration, validation, or insertion fails, SQLite rolls back the previous source index.
     */
    @JvmStatic
    fun importRecords(
        context: Context,
        sourceId: String,
        displayName: String,
        version: String,
        license: String,
        attribution: String,
        records: Sequence<OfflineKnowledgeRecord>
    ): Int {
        require(isValidSourceId(sourceId)) { "شناسهٔ منبع دانش معتبر نیست." }
        require(displayName.isNotBlank() && version.isNotBlank() && license.isNotBlank() && attribution.isNotBlank()) {
            "نام، نسخه، مجوز و انتساب منبع باید مشخص باشند."
        }
        val db = helper(context).writableDatabase
        var imported = 0
        var statementToClose: SQLiteStatement? = null
        db.beginTransaction()
        try {
            db.delete(FTS_TABLE, "source_id = ?", arrayOf(sourceId))
            val insertStatement = db.compileStatement(
                "INSERT INTO $FTS_TABLE(title, content, source_id, source_version, attribution) " +
                    "VALUES(?, ?, ?, ?, ?)"
            )
            statementToClose = insertStatement
            for (record in records) {
                val title = record.title.trim()
                val content = record.content.trim()
                if (title.isEmpty() || content.isEmpty()) continue
                insertStatement.clearBindings()
                insertStatement.bindString(1, title.take(500))
                insertStatement.bindString(2, content.take(4000))
                insertStatement.bindString(3, sourceId)
                insertStatement.bindString(4, version.take(120))
                insertStatement.bindString(5, attribution.take(500))
                insertStatement.executeInsert()
                imported++
                if (imported > MAX_RECORDS) {
                    throw IllegalStateException("تعداد رکوردهای بسته از سقف ایمن بیشتر است.")
                }
            }
            require(imported > 0) { "بستهٔ دانش هیچ رکورد قابل استفاده‌ای ندارد." }
            val metadata = ContentValues().apply {
                put("source_id", sourceId)
                put("display_name", displayName.take(160))
                put("version", version.take(120))
                put("license", license.take(160))
                put("attribution", attribution.take(500))
                put("installed_at", System.currentTimeMillis())
                put("record_count", imported)
            }
            db.insertWithOnConflict(SOURCE_TABLE, null, metadata, SQLiteDatabase.CONFLICT_REPLACE)
            db.setTransactionSuccessful()
        } finally {
            try { statementToClose?.close() } catch (_: Exception) { }
            db.endTransaction()
        }
        return imported
    }

    private data class SearchHit(
        val title: String,
        val content: String,
        val sourceName: String,
        val version: String,
        val license: String,
        val attribution: String,
        val score: Int
    )

    private fun queryHits(context: Context, matchQuery: String, rawQuery: String?): List<SearchHit> {
        val tokens = queryTokens(rawQuery)
        val db = helper(context).readableDatabase
        val hits = ArrayList<SearchHit>()
        db.rawQuery(
            "SELECT $FTS_TABLE.title, $FTS_TABLE.content, $FTS_TABLE.source_version, " +
                "$FTS_TABLE.attribution, $SOURCE_TABLE.display_name, $SOURCE_TABLE.license " +
                "FROM $FTS_TABLE LEFT JOIN $SOURCE_TABLE " +
                "ON $FTS_TABLE.source_id = $SOURCE_TABLE.source_id " +
                "WHERE $FTS_TABLE MATCH ? LIMIT 40",
            arrayOf(matchQuery)
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val title = cursor.getString(0) ?: continue
                val content = cursor.getString(1) ?: ""
                val normalizedTitle = PersianLanguage.normalize(title).lowercase(Locale.ROOT)
                val normalizedContent = PersianLanguage.normalize(content).lowercase(Locale.ROOT)
                val titleMatches = tokens.count { normalizedTitle.contains(it) }
                val contentMatches = tokens.count { normalizedContent.contains(it) }
                val normalizedQuery = PersianLanguage.normalize(rawQuery ?: "")
                    .lowercase(Locale.ROOT).trim()
                val exactTitlePhrase = normalizedQuery.isNotEmpty() &&
                    normalizedTitle.contains(normalizedQuery)
                // Prefer records whose title describes the requested concept, then
                // reward independent supporting terms in the body. This is still
                // lexical ranking, not a claim of semantic certainty.
                val score = titleMatches * 6 + contentMatches +
                    (if (titleMatches >= 2) 5 else 0) +
                    (if (exactTitlePhrase) 15 else 0)
                hits.add(
                    SearchHit(
                        title = title,
                        content = content,
                        sourceName = cursor.getString(4) ?: "منبع دانش",
                        version = cursor.getString(2) ?: "نامشخص",
                        license = cursor.getString(5) ?: "نامشخص",
                        attribution = cursor.getString(3) ?: "نامشخص",
                        score = score
                    )
                )
            }
        }
        return hits
    }

    /** Deterministic answers for common GeoNames fields; returns null when the dataset cannot support the claim. */
    @JvmStatic
    fun answer(context: Context, rawQuery: String?): String? {
        if (rawQuery.isNullOrBlank()) return null
        val normalized = PersianLanguage.normalize(rawQuery)
        val asksPopulation = normalized.contains("جمعیت") || normalized.contains("چند نفر")
        val asksCountry = normalized.contains("کدام کشور") || normalized.contains("چه کشوری")
                || normalized.contains("در کدام کشور")
        if (!asksPopulation && !asksCountry) return null

        val tokens = queryTokens(rawQuery)
        val cityTokens = tokens.filterNot { it in setOf("جمعیت", "کشور", "نفر") }
        if (cityTokens.isEmpty()) return null
        val strict = buildMatchQuery(rawQuery) ?: return null
        var hits = queryHits(context, strict, rawQuery)
        if (hits.isEmpty()) {
            val relaxed = buildFallbackMatchQuery(rawQuery) ?: return null
            hits = queryHits(context, relaxed, rawQuery)
        }
        val candidates = hits.filter { hit ->
            matchesCityTokens(hit.title, hit.content, cityTokens)
        }.sortedByDescending { it.score }
        val best = candidates.firstOrNull() ?: return null
        val cityName = cityTokens.joinToString(" ")

        if (asksPopulation) {
            val population = extractPopulation(best.content) ?: return null
            return "جمعیت ثبت‌شده برای $cityName در پایگاه GeoNames حدود " +
                    String.format(Locale.US, "%,d", population) +
                    " نفر است؛ آمار ممکن است با جمعیت فعلی تفاوت داشته باشد."
        }
        val country = extractCountryName(best.content) ?: return null
        return "شهر $cityName در کشور $country قرار دارد."
    }

    internal fun matchesCityTokens(title: String?, content: String?, tokens: List<String>): Boolean {
        val normalizedTitle = PersianLanguage.normalize(title ?: "").lowercase(Locale.ROOT)
        val normalizedContent = PersianLanguage.normalize(content ?: "").lowercase(Locale.ROOT)
        return tokens.any { rawToken ->
            val token = rawToken.lowercase(Locale.ROOT)
            token.isNotEmpty() && (normalizedTitle.contains(token) || normalizedContent.contains(token))
        }
    }

    internal fun extractPopulation(content: String?): Long? {
        if (content.isNullOrBlank()) return null
        val match = Regex("""جمعیت\s+([0-9]{1,15})""").find(content) ?: return null
        return match.groupValues.getOrNull(1)?.toLongOrNull()?.takeIf { it > 0L }
    }

    internal fun extractCountryName(content: String?): String? {
        if (content.isNullOrBlank()) return null
        val names = listOf(
            "ایران", "ایالات متحده آمریکا", "بریتانیا", "فرانسه", "آلمان", "ترکیه",
            "عراق", "افغانستان", "پاکستان", "هلند", "کانادا", "استرالیا", "ژاپن",
            "چین", "هند", "امارات", "عربستان", "ایتالیا", "اسپانیا", "روسیه"
        )
        return names.firstOrNull { content.contains(it) }
    }

    /** Returns ranked, source-attributed evidence, or null when no local match exists. */
    @JvmStatic
    fun search(context: Context, rawQuery: String?): String? {
        val strictQuery = buildMatchQuery(rawQuery) ?: return null
        var hits = queryHits(context, strictQuery, rawQuery)
        if (hits.isEmpty()) {
            val fallbackQuery = buildFallbackMatchQuery(rawQuery) ?: return null
            hits = queryHits(context, fallbackQuery, rawQuery)
        }
        // OR fallback can return a record that shares only a generic word with the
        // question. Keep only candidates with a meaningful title/content match.
        val selected = hits
            .filter { it.score >= 2 }
            .sortedByDescending { it.score }
            .distinctBy { it.sourceName + "|" + it.title }
            .take(5)
        if (selected.isEmpty()) return null

        val output = StringBuilder("شواهد بازیابی‌شده از منابع دانش آفلاین:\n")
        selected.forEach { hit ->
            output.append("- ").append(hit.title).append(": ")
                .append(hit.content.take(750)).append("\n")
            output.append("  منبع: ").append(hit.sourceName)
                .append("؛ مجوز: ").append(hit.license)
                .append("؛ نسخه: ").append(hit.version)
                .append("؛ انتساب: ").append(hit.attribution).append("\n")
        }
        return output.toString().take(5200)
    }

    private fun countryNameFa(code: String): String = when (code) {
        "IR" -> "ایران"
        "US" -> "ایالات متحده آمریکا"
        "GB" -> "بریتانیا"
        "FR" -> "فرانسه"
        "DE" -> "آلمان"
        "TR" -> "ترکیه"
        "IQ" -> "عراق"
        "AF" -> "افغانستان"
        "PK" -> "پاکستان"
        "NL" -> "هلند"
        "CA" -> "کانادا"
        "AU" -> "استرالیا"
        "JP" -> "ژاپن"
        "CN" -> "چین"
        "IN" -> "هند"
        "AE" -> "امارات"
        "SA" -> "عربستان"
        "IT" -> "ایتالیا"
        "ES" -> "اسپانیا"
        "RU" -> "روسیه"
        else -> code
    }
}
