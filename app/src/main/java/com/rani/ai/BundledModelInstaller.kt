package com.rani.ai

import android.content.Context
import android.os.StatFs
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * Installs model files that were verified and bundled into the APK at build time.
 * This class never opens a network connection. A model becomes ready only after
 * every file in its group passes its pinned SHA-256 check.
 */
object BundledModelInstaller {
    private const val ASR_ASSET_ROOT = "rani_models/nava_nano_q8"
    private const val QWEN_ASSET_ROOT = "rani_models/qwen35"
    private const val STORAGE_ROOT = "rani_models"
    private const val STORAGE_SAFETY_MARGIN = 128L * 1024L * 1024L
    @Volatile private var lastErrorMessage: String = ""

    private const val QWEN_FILE = "Qwen3.5-0.8B_mixed48_h1024.litertlm"
    private const val QWEN_SHA256 =
        "61c65dbcaa86461184df1b60a82941c5d3e65fb535411d1b2192ccf222e98b35"
    private const val QWEN_MIN_BYTES = 486_539_264L

    private data class ModelAsset(
        val assetName: String,
        val relativePath: String,
        val sha256: String,
        val minBytes: Long
    )

    private val asrAssets = listOf(
        ModelAsset(
            "$ASR_ASSET_ROOT/encoder.int8.onnx",
            "nava_nano_q8/encoder.int8.onnx",
            "bd3109e2884bc24ede4c106a85bdc092c3e9fd9b1283190de17d50f81d1cb356",
            70_489_381L
        ),
        ModelAsset(
            "$ASR_ASSET_ROOT/decoder.int8.onnx",
            "nava_nano_q8/decoder.int8.onnx",
            "437b56fea3046342df20362a6dfb42cc0b252651c92615d203b03d67142168e8",
            1_333_331L
        ),
        ModelAsset(
            "$ASR_ASSET_ROOT/joiner.int8.onnx",
            "nava_nano_q8/joiner.int8.onnx",
            "f13b0cb908e8beddf161ec9f97279459a5856ca218c911e08c3b00e72f504705",
            1_058_251L
        ),
        ModelAsset(
            "$ASR_ASSET_ROOT/tokens.txt",
            "nava_nano_q8/tokens.txt",
            "fb632348a1aea97e363b5d525b66edd6f712789fc232ab5b9c02b79514e48fb4",
            29_118L
        )
    )

    @Synchronized
    @JvmStatic
    fun ensureAsrInstalled(context: Context): Boolean =
        installGroup(context, "nava_nano_q8", asrAssets)

    @Synchronized
    @JvmStatic
    fun ensureQwenInstalled(context: Context): Boolean {
        val asset = ModelAsset(
            "$QWEN_ASSET_ROOT/$QWEN_FILE",
            "qwen35/$QWEN_FILE",
            QWEN_SHA256,
            QWEN_MIN_BYTES
        )
        return installGroup(context, "qwen35", listOf(asset))
    }

    @JvmStatic
    fun isAsrReady(context: Context): Boolean {
        val marker = File(File(context.filesDir, STORAGE_ROOT), ".nava_nano_q8.verified")
        return marker.isFile && marker.readText().trim() == asrAssets.joinToString("\n") { it.sha256 } &&
            asrAssets.all { asset ->
                val file = File(File(context.filesDir, STORAGE_ROOT), asset.relativePath)
                file.isFile && file.length() >= asset.minBytes
            }
    }

    @JvmStatic
    fun isQwenReady(context: Context): Boolean {
        val file = getQwenFile(context)
        val marker = File(File(context.filesDir, STORAGE_ROOT), ".qwen35.verified")
        return file.isFile && file.length() >= QWEN_MIN_BYTES &&
            marker.isFile && marker.readText().trim() == QWEN_SHA256
    }

    @JvmStatic
    fun getLastErrorMessage(): String = lastErrorMessage

    @JvmStatic
    fun getAsrDirectory(context: Context): File =
        File(File(context.filesDir, STORAGE_ROOT), "nava_nano_q8")

    @JvmStatic
    fun getQwenFile(context: Context): File =
        File(File(context.filesDir, STORAGE_ROOT), "qwen35/$QWEN_FILE")

    private fun installGroup(context: Context, group: String, assets: List<ModelAsset>): Boolean {
        lastErrorMessage = ""
        return try {
            val missing = assets.filterNot { isAssetValid(context, it) }
            if (missing.isNotEmpty()) {
                val requiredBytes = missing.sumOf { it.minBytes } + STORAGE_SAFETY_MARGIN
                val availableBytes = StatFs(context.filesDir.absolutePath).availableBytes
                if (availableBytes < requiredBytes) {
                    lastErrorMessage = "فضای خالی گوشی برای آماده‌سازی مدل آفلاین کافی نیست؛ حداقل حدود " +
                        String.format(java.util.Locale.US, "%.0f", requiredBytes / (1024.0 * 1024.0)) +
                        " مگابایت فضای آزاد لازم است."
                    return false
                }
            }
            for (asset in missing) copyAndVerify(context, asset)
            if (!assets.all { isAssetValid(context, it) }) {
                lastErrorMessage = "اعتبارسنجی فایل‌های مدل بسته‌بندی‌شده ناموفق بود؛ برنامه را دوباره نصب کن."
                return false
            }
            val marker = File(File(context.filesDir, STORAGE_ROOT), ".$group.verified")
            marker.parentFile?.mkdirs()
            marker.writeText(assets.joinToString("\n") { it.sha256 })
            // Remove the previous bundled LLM only after the replacement has
            // passed its exact SHA-256 check and the new marker is durable.
            if (group == "qwen35" && assets.all { isAssetValid(context, it) }) {
                val legacy = File(File(context.filesDir, STORAGE_ROOT),
                    "qwen3/Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm")
                val legacyMarker = File(File(context.filesDir, STORAGE_ROOT), ".qwen3.verified")
                val hadLegacyModel = legacy.exists()
                val hadLegacyMarker = legacyMarker.exists()
                if (hadLegacyModel && !legacy.delete()) {
                    throw IllegalStateException("Unable to remove the previous LLM after verifying its replacement")
                }
                if (hadLegacyMarker && !legacyMarker.delete()) {
                    throw IllegalStateException("Unable to remove the previous LLM verification marker")
                }
                if (hadLegacyModel || hadLegacyMarker) {
                    // This cache belongs to the old LiteRT model; clear it once
                    // during migration, never on ordinary subsequent starts.
                    File(context.cacheDir, "rani_litert_cache").deleteRecursively()
                }
                val legacyDirectory = legacy.parentFile
                if (legacyDirectory?.isDirectory == true && legacyDirectory.list().isNullOrEmpty()) {
                    legacyDirectory.delete()
                }
            }
            true
        } catch (error: Throwable) {
            lastErrorMessage = error.message?.takeIf { it.isNotBlank() }
                ?: "آماده‌سازی مدل بسته‌بندی‌شده ناموفق بود؛ برنامه را دوباره نصب کن."
            false
        }
    }

    private fun isAssetValid(context: Context, asset: ModelAsset): Boolean {
        val file = File(File(context.filesDir, STORAGE_ROOT), asset.relativePath)
        return file.isFile && file.length() >= asset.minBytes && sha256(file) == asset.sha256
    }

    private fun copyAndVerify(context: Context, asset: ModelAsset) {
        val destination = File(File(context.filesDir, STORAGE_ROOT), asset.relativePath)
        val parent = destination.parentFile ?: throw IllegalStateException("Invalid model destination")
        if (!parent.exists() && !parent.mkdirs()) {
            throw IllegalStateException("Unable to create private model directory")
        }

        val partial = File(parent, destination.name + ".part")
        if (partial.exists()) partial.delete()
        val digest = MessageDigest.getInstance("SHA-256")
        var copied = 0L

        context.assets.open(asset.assetName).buffered().use { input ->
            FileOutputStream(partial).use { output ->
                val buffer = ByteArray(128 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    digest.update(buffer, 0, count)
                    copied += count
                }
                output.flush()
                output.fd.sync()
            }
        }

        val actualHash = toHex(digest.digest())
        if (copied < asset.minBytes || actualHash != asset.sha256) {
            partial.delete()
            throw IllegalStateException("Bundled model integrity check failed: ${asset.relativePath}")
        }

        if (destination.exists() && !destination.delete()) {
            partial.delete()
            throw IllegalStateException("Unable to replace invalid model file")
        }
        if (!partial.renameTo(destination)) {
            partial.delete()
            throw IllegalStateException("Unable to finalize bundled model file")
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(128 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return toHex(digest.digest())
    }

    private fun toHex(bytes: ByteArray): String {
        val hex = "0123456789abcdef"
        val output = StringBuilder(bytes.size * 2)
        for (byte in bytes) {
            val value = byte.toInt() and 0xff
            output.append(hex[value ushr 4]).append(hex[value and 0x0f])
        }
        return output.toString()
    }
}
