package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class DriveDiagramFile(
    val id: String,
    val name: String,
    val modifiedTime: String,
    val sizeBytes: Long,
)

/**
 * Optional Google Drive API v3 client using the least-privilege drive.file OAuth scope.
 * Never performs network requests unless the user explicitly connects and triggers sync.
 */
class GoogleDriveClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    suspend fun verifyUserEmail(accessToken: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/about?fields=user(emailAddress)")
                .addHeader("Authorization", "Bearer $accessToken")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Drive auth failed (${resp.code}). Verify OAuth token & drive.file scope.")
                JSONObject(body).optJSONObject("user")?.optString("emailAddress").orEmpty().ifBlank { "Google Drive Account" }
            }
        }
    }

    suspend fun listDrawioFiles(accessToken: String): Result<List<DriveDiagramFile>> = withContext(Dispatchers.IO) {
        runCatching {
            val query = URLEncoder.encode(
                "trashed = false and (name contains '.gdesk' or name contains '.drawio' or name contains '.xml' or mimeType = 'application/vnd.jgraph.mxfile')",
                Charsets.UTF_8.name()
            )
            val url = "https://www.googleapis.com/drive/v3/files?q=$query&fields=files(id,name,modifiedTime,size)&orderBy=modifiedTime%20desc&pageSize=50"
            val req = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer $accessToken")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Could not list Drive files (${resp.code}).")
                val arr = JSONObject(body).optJSONArray("files") ?: return@runCatching emptyList()
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        add(
                            DriveDiagramFile(
                                id = obj.optString("id"),
                                name = obj.optString("name", "Untitled.drawio"),
                                modifiedTime = obj.optString("modifiedTime"),
                                sizeBytes = obj.optString("size", "0").toLongOrNull() ?: 0L,
                            )
                        )
                    }
                }
            }
        }
    }

    suspend fun downloadFile(accessToken: String, fileId: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files/$fileId?alt=media")
                .addHeader("Authorization", "Bearer $accessToken")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Download failed (${resp.code}).")
                body
            }
        }
    }

    suspend fun createOrUpdateFile(
        accessToken: String,
        existingFileId: String?,
        fileName: String,
        xmlContent: String,
    ): Result<DriveDiagramFile> = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = if (fileName.endsWith(".gdesk") || fileName.endsWith(".drawio") || fileName.endsWith(".xml")) fileName else "$fileName.gdesk"
            val request = if (existingFileId.isNullOrBlank()) {
                val metadata = JSONObject()
                    .put("name", safeName)
                    .put("mimeType", "application/xml")
                    .toString()
                val body = MultipartBody.Builder()
                    .setType("multipart/related".toMediaType())
                    .addPart(metadata.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .addPart(xmlContent.toRequestBody("application/xml; charset=utf-8".toMediaType()))
                    .build()
                Request.Builder()
                    .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,modifiedTime,size")
                    .addHeader("Authorization", "Bearer $accessToken")
                    .post(body)
                    .build()
            } else {
                Request.Builder()
                    .url("https://www.googleapis.com/upload/drive/v3/files/$existingFileId?uploadType=media&fields=id,name,modifiedTime,size")
                    .addHeader("Authorization", "Bearer $accessToken")
                    .patch(xmlContent.toRequestBody("application/xml; charset=utf-8".toMediaType()))
                    .build()
            }

            client.newCall(request).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Drive upload failed (${resp.code}).")
                val obj = JSONObject(text)
                DriveDiagramFile(
                    id = obj.optString("id"),
                    name = obj.optString("name", safeName),
                    modifiedTime = obj.optString("modifiedTime"),
                    sizeBytes = obj.optString("size", "0").toLongOrNull() ?: 0L,
                )
            }
        }
    }
}
