package com.rani.ai

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import java.io.File

/** User-initiated downloads and installation for offline open-data packages. */
object OfflineSourceManager {
    private const val PREFS = "rani_offline_sources"
    private const val DOWNLOAD_ID_KEY = "geonames_cities500_download_id"
    private const val DOWNLOAD_DIR_TYPE_KEY = "geonames_cities500_download_dir_type"
    private const val STORAGE_CHOICE_KEY = "offline_knowledge_storage_choice"
    private const val STORAGE_DOWNLOADS = "Download"
    private const val STORAGE_DOCUMENTS = "Documents"
    private const val LAST_WIKI_REQUEST_AT = "last_fa_wikipedia_request_at"
    private const val MIN_WIKI_REQUEST_GAP_MS = 2500L
    private const val MAX_WIKI_RETRIES = 3
    private const val FILE_NAME = "rani-geonames-cities500.zip"
    private const val SOURCE_URL = "https://download.geonames.org/export/dump/cities500.zip"

    @JvmStatic
    fun isValidStorageChoice(choice: String?): Boolean =
        choice == STORAGE_DOWNLOADS || choice == STORAGE_DOCUMENTS

    /** Selects an app-private external storage area for offline packages. */
    @JvmStatic
    fun setStorageChoice(context: Context, choice: String) {
        require(isValidStorageChoice(choice)) {
            "محل ذخیره‌سازی انتخاب‌شده پشتیبانی نمی‌شود."
        }
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(STORAGE_CHOICE_KEY, choice).apply()
    }

    @JvmStatic
    fun getStorageChoice(context: Context): String =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(STORAGE_CHOICE_KEY, STORAGE_DOWNLOADS)
            ?: STORAGE_DOWNLOADS

    @JvmStatic
    fun getStorageStatus(context: Context): String {
        val app = context.applicationContext
        val choice = getStorageChoice(app)
        val directory = app.getExternalFilesDir(choice)
            ?: return "فضای ذخیره‌سازی برنامه در دسترس نیست."
        val stats = android.os.StatFs(directory.absolutePath)
        val label = if (choice == STORAGE_DOCUMENTS) "اسناد برنامه" else "دانلودهای برنامه"
        return "محل ذخیره فعلی: " + label + "؛ فضای آزاد: " + formatBytes(stats.availableBytes) + "."
    }

    private const val PACKAGE_TREE_URI_KEY = "offline_package_tree_uri"

    /** Stores the user-selected SAF folder where independent source packages are kept. */
    @JvmStatic
    fun setPackageDirectoryUri(context: Context, uri: Uri?) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(PACKAGE_TREE_URI_KEY, uri?.toString()).apply()
    }

    @JvmStatic
    fun getPackageDirectoryLabel(context: Context): String {
        val raw = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(PACKAGE_TREE_URI_KEY, null)
        return if (raw.isNullOrBlank()) "پوشهٔ مستقل بانک‌ها انتخاب نشده؛ بسته‌ها در فضای اختصاصی رانی می‌مانند."
        else "پوشهٔ مستقل بانک‌ها انتخاب شده است؛ رانی مجوز پایدار خواندن و نوشتن آن را دارد."
    }

    /**
     * Mirrors a validated source package into the user-selected SAF folder.
     * The app-private copy remains the recovery copy if external storage is unavailable.
     */
    private fun mirrorPackageToSelectedFolder(context: Context, sourceId: String, packageFile: File): Boolean {
        val raw = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(PACKAGE_TREE_URI_KEY, null) ?: return false
        return try {
            val tree = Uri.parse(raw)
            val resolver = context.contentResolver
            val rootId = android.provider.DocumentsContract.getTreeDocumentId(tree)
            val root = android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, rootId)
            // Versioned filenames preserve the previous package if this copy is interrupted.
            val packageName = "rani_" + sourceId + "_" + System.currentTimeMillis() + ".jsonl"
            val created = android.provider.DocumentsContract.createDocument(
                resolver, root, "application/x-ndjson", packageName
            ) ?: return false
            resolver.openOutputStream(created, "w")?.use { output ->
                packageFile.inputStream().use { input -> input.copyTo(output) }
            } ?: return false
            true
        } catch (_: Exception) {
            false
        }
    }

    @JvmStatic
    fun enqueueGeoNames(context: Context): Long {
        val app = context.applicationContext
        val selectedDirectoryType = getStorageChoice(app)
        val destinationDirectory = app.getExternalFilesDir(selectedDirectoryType)
            ?: throw IllegalStateException("فضای ذخیره‌سازی برنامه در دسترس نیست.")
        val availableBytes = android.os.StatFs(destinationDirectory.absolutePath).availableBytes
        if (availableBytes < 128L * 1024L * 1024L) {
            throw IllegalStateException("برای دانلود و نصب پایگاه دانش، دست‌کم ۱۲۸ مگابایت فضای آزاد لازم است.")
        }
        val manager = app.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val oldId = prefs.getLong(DOWNLOAD_ID_KEY, -1L)
        if (oldId > 0L) {
            val oldStatus = queryStatus(manager, oldId)
            if (oldStatus == DownloadManager.STATUS_PENDING ||
                oldStatus == DownloadManager.STATUS_RUNNING ||
                oldStatus == DownloadManager.STATUS_PAUSED) return oldId
            if (oldStatus != DownloadManager.STATUS_SUCCESSFUL) manager.remove(oldId)
        }

        val request = DownloadManager.Request(Uri.parse(SOURCE_URL))
            .setTitle("دانش آفلاین رانی — شهرهای جهان")
            .setDescription("دریافت پایگاه جغرافیایی GeoNames (cities500)")
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(app, selectedDirectoryType, FILE_NAME)
        val id = manager.enqueue(request)
        prefs.edit()
            .putLong(DOWNLOAD_ID_KEY, id)
            .putString(DOWNLOAD_DIR_TYPE_KEY, selectedDirectoryType)
            .apply()
        return id
    }

    @JvmStatic
    fun getGeoNamesStatus(context: Context): String {
        if (OfflineKnowledgeStore.hasGeoNames(context)) {
            return "پایگاه شهرهای GeoNames نصب و ایندکس شده است؛ تعداد رکوردها: " +
                OfflineKnowledgeStore.geoNamesRecordCount(context) + "."
        }
        val app = context.applicationContext
        val id = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(DOWNLOAD_ID_KEY, -1L)
        if (id <= 0L) return "هنوز بستهٔ GeoNames دانلود نشده است."
        val manager = app.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val cursor = manager.query(DownloadManager.Query().setFilterById(id)) ?: return "وضعیت دانلود در دسترس نیست."
        cursor.use {
            if (!it.moveToFirst()) return "دانلود قبلی پیدا نشد؛ می‌توانی دوباره دانلود را شروع کنی."
            val status = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            val downloaded = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            val total = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
            val percent = if (total > 0L) (downloaded * 100L / total).coerceIn(0L, 100L) else -1L
            return when (status) {
                DownloadManager.STATUS_PENDING -> "دانلود در صف انتظار است."
                DownloadManager.STATUS_RUNNING -> "در حال دانلود GeoNames: " +
                    (if (percent >= 0L) "$percent٪" else formatBytes(downloaded)) + "."
                DownloadManager.STATUS_PAUSED -> "دانلود موقتاً متوقف شده است؛ دانلود منیجر اندروید ادامه‌اش می‌دهد."
                DownloadManager.STATUS_SUCCESSFUL -> "دانلود کامل شد؛ حالا «نصب و ایندکس» را بزن."
                DownloadManager.STATUS_FAILED -> {
                    val reason = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                    "دانلود ناموفق بود (کد $reason). می‌توانی دوباره تلاش کنی."
                }
                else -> "وضعیت دانلود نامشخص است."
            }
        }
    }

    @JvmStatic
    fun installGeoNames(context: Context): String {
        val app = context.applicationContext
        if (OfflineKnowledgeStore.hasGeoNames(app)) {
            return "پایگاه GeoNames از قبل نصب و قابل جست‌وجو است."
        }
        val id = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(DOWNLOAD_ID_KEY, -1L)
        if (id <= 0L) return "اول بستهٔ GeoNames را دانلود کن."
        val manager = app.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        if (queryStatus(manager, id) != DownloadManager.STATUS_SUCCESSFUL) {
            return "دانلود هنوز کامل نشده است؛ ابتدا وضعیت دانلود را بررسی کن."
        }
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val savedDirectoryType = prefs.getString(
            DOWNLOAD_DIR_TYPE_KEY, STORAGE_DOWNLOADS
        ) ?: STORAGE_DOWNLOADS
        val downloadDirectory = app.getExternalFilesDir(savedDirectoryType)
            ?: return "فضای ذخیره‌سازی برنامه در دسترس نیست."
        val archive = File(downloadDirectory, FILE_NAME)
        return try {
            val imported = OfflineKnowledgeStore.importGeoNamesCities(app, archive)
            archive.delete()
            "پایگاه GeoNames با موفقیت نصب و ایندکس شد؛ $imported شهر/مکان اکنون به‌صورت آفلاین قابل جست‌وجو است. فایل فشردهٔ موقت حذف شد. منبع: GeoNames، مجوز CC BY 4.0."
        } catch (error: Exception) {
            "نصب پایگاه GeoNames انجام نشد: " +
                (error.message ?: "فایل نامعتبر است.") +
                "؛ دادهٔ قبلی در صورت وجود حفظ شده است."
        }
    }

    @JvmStatic
    fun search(context: Context, query: String): String? =
        OfflineKnowledgeStore.search(context, query)

    private data class TopicDefinition(val id: String, val title: String, val search: String)
    private val topicDefinitions = mapOf(
        "history_fa" to TopicDefinition("history_fa", "بانک تاریخی فارسی", "تاریخ ایران OR تاریخ جهان OR تمدن OR امپراتوری OR انقلاب OR جنگ جهانی"),
        "geography_fa" to TopicDefinition("geography_fa", "بانک جغرافیایی فارسی", "جغرافیا OR قاره OR کشورها OR رودخانه OR کوهستان OR دریاچه OR آب و هوا"),
        "technology_fa" to TopicDefinition("technology_fa", "بانک فناوری فارسی", "فناوری OR فناوری اطلاعات OR رایانه OR اینترنت OR هوش مصنوعی OR مخابرات OR رباتیک"),
        "science_fa" to TopicDefinition("science_fa", "بانک علمی فارسی", "علوم OR فیزیک OR شیمی OR زیست شناسی OR نجوم OR ریاضیات OR زمین شناسی")
    )

    @JvmStatic fun isSupportedTopic(sourceId: String?): Boolean = sourceId != null && topicDefinitions.containsKey(sourceId)
    @JvmStatic fun topicIdsForTest(): List<String> = topicDefinitions.keys.toList()

    @JvmStatic
    fun downloadAndInstallTopic(context: Context, sourceId: String): String {
        val topic = topicDefinitions[sourceId] ?: return "شناسهٔ بانک دانش پشتیبانی نمی‌شود."
        val app = context.applicationContext
        val directory = app.getExternalFilesDir(getStorageChoice(app)) ?: return "فضای ذخیره‌سازی برنامه در دسترس نیست."
        if (android.os.StatFs(directory.absolutePath).availableBytes < 32L * 1024L * 1024L) return "برای دریافت و نصب این بانک دست‌کم ۳۲ مگابایت فضای آزاد لازم است."
        val packageFile = File(directory, "rani_" + sourceId + ".jsonl")
        val partialFile = File(directory, "rani_" + sourceId + ".jsonl.part")
        var imported = 0
        var pageCount = 0
        val continuation = linkedMapOf<String, String>()
        try {
            partialFile.parentFile?.mkdirs()
            partialFile.outputStream().bufferedWriter(Charsets.UTF_8).use { writer ->
                while (pageCount < 20 && imported < 1000) {
                    val params = linkedMapOf("action" to "query", "generator" to "search", "gsrsearch" to topic.search, "gsrnamespace" to "0", "gsrlimit" to "50", "prop" to "extracts", "explaintext" to "1", "exchars" to "4000", "format" to "json", "formatversion" to "2")
                    params.putAll(continuation)
                    val query = params.entries.joinToString("&") { java.net.URLEncoder.encode(it.key, "UTF-8") + "=" + java.net.URLEncoder.encode(it.value, "UTF-8") }
                    val root = org.json.JSONObject(fetchWikipediaJson(app, "https://fa.wikipedia.org/w/api.php?" + query))
                    val pages = root.optJSONObject("query")?.optJSONArray("pages") ?: break
                    if (pages.length() == 0) break
                    for (i in 0 until pages.length()) {
                        if (imported >= 1000) break
                        val page = pages.optJSONObject(i) ?: continue
                        val title = page.optString("title").trim()
                        val extract = page.optString("extract").trim().replace(Regex("\\s+"), " ")
                        if (title.isBlank() || extract.length < 100) continue
                        val pageId = page.optLong("pageid", 0L)
                        val pageUrl = if (pageId > 0L) "https://fa.wikipedia.org/w/index.php?curid=" + pageId else "https://fa.wikipedia.org/wiki/" + java.net.URLEncoder.encode(title.replace(" ", "_"), "UTF-8")
                        val content = (extract.take(3500) + " منبع صفحه: " + pageUrl).take(3900)
                        writer.write(org.json.JSONObject().put("title", title).put("content", content).toString())
                        writer.newLine()
                        imported++
                    }
                    continuation.clear()
                    val next = root.optJSONObject("continue") ?: break
                    val keys = next.keys()
                    while (keys.hasNext()) { val key = keys.next(); continuation[key] = next.optString(key) }
                    pageCount++
                    if (continuation.isEmpty()) break
                }
            }
            if (imported < 10) throw IllegalStateException("منبع فارسی کمتر از ۱۰ مقالهٔ قابل استفاده برگرداند؛ بانک نصب نشد.")
            if (packageFile.exists() && !packageFile.delete()) throw IllegalStateException("نسخهٔ قبلی بسته قابل جایگزینی نیست.")
            if (!partialFile.renameTo(packageFile)) throw IllegalStateException("فایل بانک دانلودشده نهایی نشد.")
            val count = OfflineKnowledgeStore.importRecords(app, sourceId, topic.title, "fa-wikipedia-" + System.currentTimeMillis(), "CC BY-SA 4.0", "ویکی‌پدیای فارسی؛ عنوان و پیوند صفحهٔ اصلی در هر رکورد درج شده است", readJsonLines(packageFile))
            val mirrored = mirrorPackageToSelectedFolder(app, sourceId, packageFile)
            return topic.title + " با موفقیت نصب و ایندکس شد؛ " + count + " مقالهٔ فارسی اکنون آفلاین قابل جست‌وجو است. " + (if (mirrored) "نسخهٔ مستقل بسته نیز در پوشهٔ انتخابی ذخیره شد." else "نسخهٔ بازیابی بسته در فضای اختصاصی رانی نگهداری می‌شود؛ برای نگهداری فایل مستقل، پوشهٔ بانک‌ها را در تنظیمات انتخاب کن.") + " مجوز محتوا: CC BY-SA 4.0."
        } catch (error: Exception) {
            partialFile.delete()
            return "دریافت یا نصب " + topic.title + " ناموفق بود: " + (error.message ?: error.javaClass.simpleName) + "؛ بانک قبلی در صورت وجود حفظ شده است."
        }
    }

    /**
     * Serializes requests across all four topic banks and backs off on HTTP 429/503.
     * The timestamp is persisted so a quick app restart cannot immediately repeat the burst.
     */
    @Synchronized
    private fun fetchWikipediaJson(context: Context, address: String): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        var lastError = "درخواست ناموفق بود."
        for (attempt in 0 until MAX_WIKI_RETRIES) {
            val now = System.currentTimeMillis()
            val last = prefs.getLong(LAST_WIKI_REQUEST_AT, 0L)
            val gap = MIN_WIKI_REQUEST_GAP_MS - (now - last)
            if (gap > 0L) Thread.sleep(gap)
            val connection = (java.net.URL(address).openConnection() as java.net.HttpURLConnection)
            connection.connectTimeout = 20000
            connection.readTimeout = 45000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", "RANI-AI/2.11 (Android; offline knowledge importer)")
            connection.setRequestProperty("Accept", "application/json")
            try {
                prefs.edit().putLong(LAST_WIKI_REQUEST_AT, System.currentTimeMillis()).commit()
                val status = connection.responseCode
                if (status == java.net.HttpURLConnection.HTTP_OK) {
                    return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                }
                lastError = "HTTP $status"
                if (status != 429 && status != 503) throw java.io.IOException(lastError)
                val retryHeader = connection.getHeaderField("Retry-After")
                val retrySeconds = retryHeader?.trim()?.toLongOrNull()
                val fallbackDelay = when (attempt) { 0 -> 10000L; 1 -> 25000L; else -> 45000L }
                val retryDelay = if (retrySeconds != null) maxOf(fallbackDelay, retrySeconds * 1000L)
                    else fallbackDelay
                if (attempt == MAX_WIKI_RETRIES - 1) {
                    throw java.io.IOException("$lastError پس از $MAX_WIKI_RETRIES تلاش؛ سرور هنوز محدودیت درخواست دارد.")
                }
                connection.disconnect()
                Thread.sleep(retryDelay.coerceAtMost(120000L))
            } finally {
                connection.disconnect()
            }
        }
        throw java.io.IOException(lastError)
    }

    private fun readJsonLines(file: File): Sequence<OfflineKnowledgeRecord> = sequence {
        val reader = file.bufferedReader(Charsets.UTF_8)
        try {
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isBlank()) continue
                val json = org.json.JSONObject(line)
                yield(OfflineKnowledgeRecord(json.optString("title"), json.optString("content")))
            }
        } finally { reader.close() }
    }

    @JvmStatic
    fun getTopicStatus(context: Context, sourceId: String): String {
        if (!isSupportedTopic(sourceId)) return "بانک دانش ناشناخته است."
        val installed = OfflineKnowledgeStore.installedSources(context).firstOrNull { it.sourceId == sourceId }
        return if (installed == null) "هنوز دانلود و نصب نشده است." else "نصب‌شده و قابل جست‌وجوی آفلاین؛ " + installed.recordCount + " مقاله؛ نسخه " + installed.version + "."
    }

    private fun queryStatus(manager: DownloadManager, id: Long): Int {
        val cursor = manager.query(DownloadManager.Query().setFilterById(id)) ?: return -1
        cursor.use {
            return if (it.moveToFirst()) {
                it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            } else -1
        }
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes بایت"
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(java.util.Locale.US, "%.1f مگابایت", mb)
    }
}
