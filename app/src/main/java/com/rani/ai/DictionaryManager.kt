package com.rani.ai

import android.content.Context
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

object DictionaryManager {
    private const val FILE_NAME = "rani_en_fa_dictionary_v31.tsv"
    private const val PART_NAME = "$FILE_NAME.part"
    private const val EXPECTED_BYTES = 17_899_907L
    private const val DATA_URL = "https://raw.githubusercontent.com/shahabahreini/English-Persian-Dictionary/main/data/English-Persian.v3.1.tsv"
    interface DownloadListener {
        fun onProgress(percent: Int, downloadedBytes: Long, totalBytes: Long)
        fun onComplete(success: Boolean, message: String)
    }
    @Volatile private var stopRequested = false
    @Volatile private var downloading = false
    private val lock = Any()

    @JvmStatic fun isDownloaded(context: Context): Boolean {
        val f = File(context.filesDir, FILE_NAME)
        return f.isFile && f.length() >= EXPECTED_BYTES
    }
    @JvmStatic fun downloadedBytes(context: Context): Long =
        File(context.filesDir, PART_NAME).takeIf { it.exists() }?.length() ?: 0L

    @JvmStatic fun startDownload(context: Context, listener: DownloadListener) {
        synchronized(lock) {
            if (downloading) { listener.onComplete(false, "دانلود از قبل در حال اجراست."); return }
            if (isDownloaded(context)) { listener.onComplete(true, "دیکشنری از قبل نصب است."); return }
            downloading = true
            stopRequested = false
        }
        Thread({
            var connection: HttpURLConnection? = null
            val partial = File(context.filesDir, PART_NAME)
            try {
                val existing = partial.length()
                connection = (URL(DATA_URL).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 25000
                    readTimeout = 45000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "RANI-AI-Android")
                    if (existing > 0) setRequestProperty("Range", "bytes=$existing-")
                }
                connection.connect()
                val code = connection.responseCode
                if (code != HttpURLConnection.HTTP_OK && code != 206) throw IllegalStateException("سرور دانلود پاسخ $code داد.")
                val append = existing > 0 && code == 206
                val total = if (connection.contentLengthLong > 0) connection.contentLengthLong + if (append) existing else 0L else EXPECTED_BYTES
                if (!append && partial.exists()) partial.delete()
                connection.inputStream.use { input ->
                    FileOutputStream(partial, append).buffered().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var count: Int
                        var downloaded = if (append) existing else 0L
                        var lastPercent = -1
                        while (input.read(buffer).also { count = it } != -1) {
                            if (stopRequested) break
                            output.write(buffer, 0, count)
                            downloaded += count
                            val percent = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                            if (percent != lastPercent) {
                                lastPercent = percent
                                listener.onProgress(percent, downloaded, total)
                            }
                        }
                        output.flush()
                    }
                }
                if (stopRequested) {
                    listener.onComplete(false, "دانلود متوقف شد؛ فایل نیمه‌کاره برای ادامه نگه داشته شد.")
                } else {
                    if (partial.length() < EXPECTED_BYTES) throw IllegalStateException("فایل ناقص دریافت شد (${partial.length()} بایت). دوباره ادامه بده.")
                    val target = File(context.filesDir, FILE_NAME)
                    if (target.exists()) target.delete()
                    if (!partial.renameTo(target)) { partial.copyTo(target, overwrite = true); partial.delete() }
                    listener.onProgress(100, target.length(), EXPECTED_BYTES)
                    listener.onComplete(true, "دیکشنری نصب شد؛ جست‌وجو از این پس بدون اینترنت انجام می‌شود.")
                }
            } catch (e: Exception) {
                listener.onComplete(false, "دانلود ناموفق بود: ${e.message ?: "خطای نامشخص"}")
            } finally {
                connection?.disconnect()
                synchronized(lock) { downloading = false }
            }
        }, "RaniDictionaryDownload").start()
    }
    @JvmStatic fun pauseDownload() { stopRequested = true }
    @JvmStatic fun deleteDictionary(context: Context): Boolean {
        pauseDownload()
        val full = File(context.filesDir, FILE_NAME)
        val part = File(context.filesDir, PART_NAME)
        return (!full.exists() || full.delete()) && (!part.exists() || part.delete())
    }
    @JvmStatic fun search(context: Context, query: String, reverse: Boolean, limit: Int): List<String> {
        val q = normalize(query)
        if (q.isEmpty() || !isDownloaded(context)) return emptyList()
        val exact = ArrayList<String>()
        val partial = ArrayList<String>()
        try {
            BufferedReader(InputStreamReader(File(context.filesDir, FILE_NAME).inputStream(), Charsets.UTF_8), 131072).use { reader ->
                reader.readLine()
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    val cols = line!!.split('\t')
                    if (cols.size < 2) continue
                    val head = cols[0].trim()
                    val definition = cols[1].trim()
                    if (head.isEmpty() || definition.isEmpty()) continue
                    if (reverse) {
                        val value = normalize(definition)
                        if (value == q || value.split(Regex("[،؛,;/ ]+")).any { it == q }) exact.add("$head\n$definition")
                        else if (value.contains(q) && partial.size < limit) partial.add("$head\n$definition")
                    } else {
                        val key = normalize(head)
                        val alternates = if (cols.size > 4) normalize(cols[4]) else ""
                        if (key == q || alternates.split(Regex("[,;| ]+")).any { it == q }) exact.add("$head\n$definition")
                        else if (key.startsWith(q) && partial.size < limit) partial.add("$head\n$definition")
                    }
                    if (exact.size >= limit) break
                }
            }
        } catch (_: Exception) { return emptyList() }
        return (exact + partial).distinct().take(limit)
    }
    private fun normalize(value: String): String = value.trim().lowercase(Locale.ROOT)
        .replace('ي', 'ی').replace('ك', 'ک').replace(Regex("\\s+"), " ")
}
