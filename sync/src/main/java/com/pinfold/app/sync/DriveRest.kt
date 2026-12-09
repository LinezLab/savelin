package com.pinfold.app.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.time.OffsetDateTime

data class DriveFile(val id: String, val name: String, val modifiedTime: Long)

/**
 * A Drive request failed. 401/403/404 carry the configuration hint the settings status row shows,
 * so an OAuth project problem is not reported as a generic network error.
 */
fun driveHttpMessage(action: String, code: Int): String = when (code) {
    401 -> "Drive $action failed: HTTP 401 - the token expired, sign in again"
    403 -> "Drive $action failed: HTTP 403 - enable the Google Drive API and the drive.appdata scope for this OAuth project"
    404 -> "Drive $action failed: HTTP 404 - the file no longer exists"
    else -> "Drive $action failed: HTTP $code"
}

/** Minimal Drive v3 REST client for the app-data folder; no Google library is needed at runtime. */
object DriveRest {
    private val client = OkHttpClient()
    private const val BASE = "https://www.googleapis.com/drive/v3"

    suspend fun listAppdata(token: String): Result<Int> = withContext(Dispatchers.IO) {
        listFiles(token).map { it.size }
    }

    suspend fun listBackups(token: String): Result<List<DriveFile>> = withContext(Dispatchers.IO) {
        listFiles(token)
    }

    private fun listFiles(token: String): Result<List<DriveFile>> = runCatching {
        val request = Request.Builder()
            .url("$BASE/files?spaces=appDataFolder&fields=files(id,name,modifiedTime)&orderBy=modifiedTime desc&pageSize=1000")
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error(driveHttpMessage("list", response.code))
            val body = response.body?.string().orEmpty()
            val files = JSONObject(body).optJSONArray("files") ?: return@use emptyList<DriveFile>()
            (0 until files.length()).mapNotNull { index ->
                val item = files.optJSONObject(index) ?: return@mapNotNull null
                DriveFile(
                    id = item.optString("id"),
                    name = item.optString("name"),
                    modifiedTime = parseTime(item.optString("modifiedTime")),
                )
            }
        }
    }

    suspend fun uploadAppdata(token: String, name: String, bytes: ByteArray): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val metadata = "{\"name\":\"$name\",\"parents\":[\"appDataFolder\"]}"
                .toRequestBody("application/json; charset=UTF-8".toMediaType())
            val media = bytes.toRequestBody("application/octet-stream".toMediaType())
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addPart(MultipartBody.Part.createFormData("metadata", null, metadata))
                .addPart(MultipartBody.Part.createFormData("media", null, media))
                .build()
            val request = Request.Builder()
                .url("$BASE/files?uploadType=multipart&fields=id")
                .header("Authorization", "Bearer $token")
                .post(body)
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error(driveHttpMessage("upload", response.code))
                }
            }
        }
    }

    suspend fun downloadAppdata(token: String, id: String): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("$BASE/files/$id?alt=media")
                .header("Authorization", "Bearer $token")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error(driveHttpMessage("download", response.code))
                response.body?.bytes() ?: error("Drive returned an empty body")
            }
        }
    }

    suspend fun deleteAppdata(token: String, id: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("$BASE/files/$id")
                .header("Authorization", "Bearer $token")
                .delete()
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful && response.code != 404) {
                    error(driveHttpMessage("delete", response.code))
                }
            }
        }
    }

    /** Backups to delete so that only the newest [keep] remain. */
    fun retentionPlan(files: List<DriveFile>, keep: Int = 7): List<DriveFile> =
        files.sortedByDescending { it.modifiedTime }.drop(keep)

    private fun parseTime(value: String): Long =
        runCatching { OffsetDateTime.parse(value).toInstant().toEpochMilli() }.getOrDefault(0L)
}
