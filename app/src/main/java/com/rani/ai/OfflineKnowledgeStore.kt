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

    /** Build a safe FTS4 prefix query from normalized Persian/English text. */
    @JvmStatic
    fun buildMatchQuery(rawQuery: String?): String? {
        if (rawQuery.isNullOrBlank()) return null
        val normalized = PersianLanguage.normalize(rawQuery)
        val stopWords = setOf(
            "چی", "چیه", "چیست", "کجاست", "کجا", "چند", "درباره", "برای", "از",
            "به", "را", "که", "و", "در", "این", "اون", "است", "هست", "کجاست", "کجاستت", "چقدره", "چقدر",
            "چگونه", "چطوری", "چطور", "کدام", "کدوم", "کشور", "شهر", "شهرهای", "اسم", "نام",
            "and", "or", "not", "near", "the", "what",
            "where", "when", "how", "is", "are", "of", "to", "in", "on"
        )
        val tokens = Regex("[\\p{L}\\p{N}]{2,}")
            .findAll(normalized)
            .map { it.value.lowercase(Locale.ROOT) }
            .filter { it !in stopWords }
            .distinct()
            .take(6)
            .toList()
        if (tokens.isEmpty()) return null
        return tokens.joinToString(" AND ") { "$it*" }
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
            insertStatement = db.compileStatement(
                "INSERT INTO $FTS_TABLE(title, content, source_id, source_version, attribution) " +
                    "VALUES(?, ?, ?, ?, ?)"
            )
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

                            insertStatement!!.clearBindings()
                            insertStatement!!.bindString(1, name)
                            insertStatement!!.bindString(2, content)
                            insertStatement!!.bindString(3, GEONAMES_ID)
                            insertStatement!!.bindString(4, version)
                            insertStatement!!.bindString(5, GEONAMES_ATTRIBUTION)
                            insertStatement!!.executeInsert()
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

    /** Returns evidence with dataset attribution/version, or null when no relevant local match exists. */
    @JvmStatic
    fun search(context: Context, rawQuery: String?): String? {
        val matchQuery = buildMatchQuery(rawQuery) ?: return null
        val db = helper(context).readableDatabase
        val output = StringBuilder()
        var count = 0
        db.rawQuery(
            "SELECT title, content, source_version, attribution " +
                "FROM $FTS_TABLE WHERE $FTS_TABLE MATCH ? LIMIT 5",
            arrayOf(matchQuery)
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val title = cursor.getString(0) ?: continue
                val content = cursor.getString(1) ?: ""
                val version = cursor.getString(2) ?: "نامشخص"
                val attribution = cursor.getString(3) ?: GEONAMES_ATTRIBUTION
                if (count == 0) {
                    output.append("شواهد بازیابی‌شده از پایگاه دانش آفلاین. ")
                    output.append("منبع: ").append(attribution)
                        .append("؛ مجوز: ").append(GEONAMES_LICENSE)
                        .append("؛ تاریخ دریافت فایل: ").append(version.removePrefix("received-")).append(".\n")
                }
                output.append("- ").append(title).append(": ")
                    .append(content.take(900)).append("\n")
                count++
            }
        }
        return if (count == 0) null else output.toString().take(5200)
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
