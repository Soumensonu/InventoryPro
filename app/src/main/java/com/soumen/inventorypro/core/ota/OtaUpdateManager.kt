package com.soumen.inventorypro.core.ota

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

data class ReleaseInfo(
    val tagName: String,
    val name: String,
    val changelog: String,
    val apkDownloadUrl: String?,
    val apkSizeBytes: Long,
    val htmlUrl: String
)

/**
 * Checks GitHub Releases API for newer versions, downloads the signed APK into cache
 * with progress reporting, and hands it off safely to Android's Package Installer via FileProvider.
 */
class OtaUpdateManager(
    private val context: Context
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun fetchLatestRelease(ownerRepo: String): Result<ReleaseInfo> = withContext(Dispatchers.IO) {
        val cleanRepo = ownerRepo.trim().removePrefix("https://github.com/").trimEnd('/')
        if (!cleanRepo.contains('/')) {
            return@withContext Result.failure(IllegalArgumentException("Enter repository as owner/repo (e.g. Soumensonu/InventoryPro)."))
        }
        runCatching {
            val url = URL("https://api.github.com/repos/$cleanRepo/releases/latest")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "InventoryPro-Android-OTA")
            }
            try {
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } }.orEmpty()
                if (code !in 200..299) {
                    throw IllegalStateException("GitHub API returned HTTP $code")
                }
                val root = json.parseToJsonElement(text).jsonObject
                val assets = root["assets"]?.jsonArray.orEmpty()
                val apkAsset = assets.firstOrNull { el ->
                    el.jsonObject["name"]?.jsonPrimitive?.contentOrNull?.endsWith(".apk", ignoreCase = true) == true
                }?.jsonObject

                ReleaseInfo(
                    tagName = root["tag_name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    name = root["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    changelog = root["body"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    apkDownloadUrl = apkAsset?.get("browser_download_url")?.jsonPrimitive?.contentOrNull,
                    apkSizeBytes = apkAsset?.get("size")?.jsonPrimitive?.longOrNull ?: 0L,
                    htmlUrl = root["html_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun downloadApk(
        downloadUrl: String,
        fileName: String = "inventory_pro_update.apk",
        onProgress: (percent: Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(downloadUrl.startsWith("https://")) { "Only HTTPS update downloads are allowed." }
            val dir = File(context.cacheDir, "ota").apply { mkdirs() }
            val outFile = File(dir, fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_"))

            val conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 20_000
                readTimeout = 60_000
                setRequestProperty("User-Agent", "InventoryPro-Android-OTA")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException("Download failed with HTTP $code")
                }
                val total = conn.contentLengthLong
                var downloaded = 0L
                val buf = ByteArray(16 * 1024)
                conn.inputStream.use { input ->
                    FileOutputStream(outFile).use { output ->
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            downloaded += read
                            if (total > 0L) {
                                onProgress(((downloaded * 100L) / total).toInt().coerceIn(0, 100))
                            }
                        }
                        output.flush()
                    }
                }
                onProgress(100)
                outFile
            } finally {
                conn.disconnect()
            }
        }
    }

    fun canInstallPackages(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun launchApkInstaller(apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    companion object {
        /**
         * Compares semantic version tags such as "v2.1.0" vs "2.0.0".
         * Returns > 0 if [remoteTag] is newer than [currentVersion], 0 if equal, < 0 if older.
         */
        fun compareSemver(remoteTag: String, currentVersion: String): Int {
            fun parts(raw: String): List<Int> =
                raw.trim()
                    .removePrefix("v")
                    .removePrefix("V")
                    .substringBefore('-')
                    .substringBefore('+')
                    .split('.')
                    .map { it.filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }

            val a = parts(remoteTag)
            val b = parts(currentVersion)
            val maxLen = maxOf(a.size, b.size)
            for (i in 0 until maxLen) {
                val ai = a.getOrElse(i) { 0 }
                val bi = b.getOrElse(i) { 0 }
                if (ai != bi) return ai.compareTo(bi)
            }
            return 0
        }
    }
}
