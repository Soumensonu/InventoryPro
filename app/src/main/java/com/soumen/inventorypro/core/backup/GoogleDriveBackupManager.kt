package com.soumen.inventorypro.core.backup

import android.content.Context
import com.soumen.inventorypro.core.database.AppDatabase
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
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

data class DriveBackupMeta(
    val fileId: String,
    val name: String,
    val modifiedTime: String,
    val sizeBytes: Long
)

/**
 * Google Drive REST API v3 manager scoped strictly to `appDataFolder`.
 * Closes the Room database safely before reading or overwriting `inventory_pro_v2.db`
 * and keeps a local `.backup` rollback copy during restore.
 */
class GoogleDriveBackupManager(
    private val context: Context
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun listBackups(accessToken: String): Result<List<DriveBackupMeta>> = withContext(Dispatchers.IO) {
        val token = accessToken.trim()
        if (token.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Sign in to Google Drive first."))
        runCatching {
            val url = URL(
                "https://www.googleapis.com/drive/v3/files" +
                    "?spaces=appDataFolder&fields=files(id,name,modifiedTime,size)&orderBy=modifiedTime%20desc&pageSize=20"
            )
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("Authorization", "Bearer $token")
            }
            try {
                val body = readResponse(conn)
                val arr = json.parseToJsonElement(body).jsonObject["files"]?.jsonArray ?: return@runCatching emptyList()
                arr.map { el ->
                    val obj = el.jsonObject
                    DriveBackupMeta(
                        fileId = obj["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        modifiedTime = obj["modifiedTime"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        sizeBytes = obj["size"]?.jsonPrimitive?.longOrNull ?: 0L
                    )
                }
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun uploadDatabaseBackup(accessToken: String): Result<DriveBackupMeta> = withContext(Dispatchers.IO) {
        val token = accessToken.trim()
        if (token.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Sign in to Google Drive first."))

        runCatching {
            val dbFile = context.getDatabasePath(AppDatabase.DATABASE_NAME)
            require(dbFile.exists()) { "Local database file not found." }

            // Safely close Room so WAL/SHM pages are flushed before reading the DB file.
            AppDatabase.closeInstance()
            val snapshotFile = File(context.cacheDir, "drive_upload_${System.currentTimeMillis()}.db")
            try {
                copyFile(dbFile, snapshotFile)
            } finally {
                AppDatabase.getInstance(context)
            }

            val fileName = "inventory_pro_v2_${System.currentTimeMillis()}.db"
            val boundary = "----InvProBoundary${System.currentTimeMillis()}"
            val metadataJson = """{"name":"$fileName","parents":["appDataFolder"]}"""

            val url = URL("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,modifiedTime,size")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 20_000
                readTimeout = 60_000
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
            }
            try {
                conn.outputStream.use { out ->
                    val metaPart = buildString {
                        append("--$boundary\r\n")
                        append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                        append(metadataJson)
                        append("\r\n--$boundary\r\n")
                        append("Content-Type: application/octet-stream\r\n\r\n")
                    }
                    out.write(metaPart.toByteArray(Charsets.UTF_8))
                    FileInputStream(snapshotFile).use { fis -> fis.copyTo(out) }
                    out.write("\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8))
                    out.flush()
                }
                val body = readResponse(conn)
                val obj = json.parseToJsonElement(body).jsonObject
                DriveBackupMeta(
                    fileId = obj["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    name = obj["name"]?.jsonPrimitive?.contentOrNull ?: fileName,
                    modifiedTime = obj["modifiedTime"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    sizeBytes = obj["size"]?.jsonPrimitive?.longOrNull ?: snapshotFile.length()
                )
            } finally {
                conn.disconnect()
                snapshotFile.delete()
            }
        }
    }

    suspend fun restoreDatabaseBackup(accessToken: String, fileId: String): Result<String> = withContext(Dispatchers.IO) {
        val token = accessToken.trim()
        if (token.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Sign in to Google Drive first."))
        require(fileId.isNotBlank()) { "Invalid Drive file ID." }

        val dbFile = context.getDatabasePath(AppDatabase.DATABASE_NAME)
        val walFile = File(dbFile.path + "-wal")
        val shmFile = File(dbFile.path + "-shm")
        val tempDownload = File(context.cacheDir, "drive_restore_${System.currentTimeMillis()}.db")
        val rollbackCopy = File(dbFile.path + ".backup")

        runCatching {
            val url = URL("https://www.googleapis.com/drive/v3/files/$fileId?alt=media")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 20_000
                readTimeout = 60_000
                setRequestProperty("Authorization", "Bearer $token")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    val err = conn.errorStream?.bufferedReader()?.readText().orEmpty()
                    throw IllegalStateException("Drive download failed (HTTP $code): $err")
                }
                FileOutputStream(tempDownload).use { fos ->
                    conn.inputStream.use { it.copyTo(fos) }
                }
            } finally {
                conn.disconnect()
            }

            require(tempDownload.length() > 100L) { "Downloaded backup file looks empty or invalid." }

            // Close Room cleanly, keep a .backup rollback copy, swap database, reopen.
            AppDatabase.closeInstance()
            try {
                if (dbFile.exists()) {
                    copyFile(dbFile, rollbackCopy)
                }
                walFile.delete()
                shmFile.delete()
                copyFile(tempDownload, dbFile)
                AppDatabase.getInstance(context)
                "Database restored from Google Drive. Restart app if cached views look stale."
            } catch (ex: Exception) {
                if (rollbackCopy.exists()) {
                    runCatching { copyFile(rollbackCopy, dbFile) }
                }
                AppDatabase.getInstance(context)
                throw ex
            } finally {
                tempDownload.delete()
            }
        }
    }

    private fun readResponse(conn: HttpURLConnection): String {
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } }.orEmpty()
        if (code !in 200..299) {
            throw IllegalStateException("Google Drive API HTTP $code: $text")
        }
        return text
    }

    private fun copyFile(src: File, dst: File) {
        dst.parentFile?.mkdirs()
        FileInputStream(src).use { input ->
            FileOutputStream(dst).use { output ->
                input.copyTo(output)
            }
        }
    }

    companion object {
        const val DRIVE_APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    }
}
