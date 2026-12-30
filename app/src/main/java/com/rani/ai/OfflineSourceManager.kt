package com.rani.ai

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import java.io.File

/** User-initiated downloads and installation for offline open-data packages. */
object OfflineSourceManager {
    private const val PREFS = "rani_offline_sources"
    private const val DOWNLOAD_ID_KEY = "geonames_cities500_download_id"
    private const val DOWNLOAD_DIR_TYPE_KEY = "geonames_cities500_download_dir_type"
    private const val STORAGE_CHOICE_KEY = "offline_knowledge_storage_choice"
    private const val STORAGE_DOWNLOADS = "Download"
    private const val STORAGE_DOCUMENTS = "Documents"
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
        ) ?: Environment.DIRECTORY_DOWNLOADS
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
