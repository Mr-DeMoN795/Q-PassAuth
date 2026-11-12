package com.example.athu.util

import android.accounts.Account
import android.content.Context
import android.util.Log
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.UserRecoverableAuthException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class DriveFileMetadata(
    val id: String,
    val name: String,
    val modifiedTime: String?,
    val sizeBytes: Long
)

/**
 * Handles interactions with Google Drive AppData folder:
 * - Uses dedicated private AppData folder (https://www.googleapis.com/auth/drive.appdata)
 * - Encrypted with client-side zero-knowledge AES-256-GCM
 * - Supports upload, search, download, and update using X-HTTP-Method-Override for PATCH compatibility
 */
object GoogleDriveClient {

    private const val TAG = "GoogleDriveClient"
    const val BACKUP_FILENAME = "vault_backup.enc"
    const val DRIVE_APPDATA_SCOPE = "oauth2:https://www.googleapis.com/auth/drive.appdata"

    /**
     * Obtains an OAuth 2.0 Bearer access token for the given account email.
     * Must be called from a background thread (Dispatchers.IO).
     * If consent is required, GoogleAuthUtil throws UserRecoverableAuthException
     * which callers catch to present the consent dialog.
     */
    suspend fun getAccessToken(context: Context, accountEmail: String): Result<String> {
        return withContext(Dispatchers.IO) {
            try {
                val cleanEmail = accountEmail.trim()
                val account = Account(cleanEmail, "com.google")
                val token = GoogleAuthUtil.getToken(context, account, DRIVE_APPDATA_SCOPE)

                if (token.isNullOrBlank()) {
                    Result.failure(IllegalStateException("Empty token received from Google Play Services."))
                } else {
                    Result.success(token)
                }
            } catch (e: UserRecoverableAuthException) {
                Log.w(TAG, "User consent needed for Google Drive scope: ${e.message}")
                Result.failure(e)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get Google Auth token for $accountEmail", e)
                Result.failure(e)
            }
        }
    }

    /**
     * Finds the existing vault_backup.enc file in the AppData folder.
     */
    suspend fun findBackupFile(accessToken: String): Result<DriveFileMetadata?> {
        return withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                val query = URLEncoder.encode("name = '$BACKUP_FILENAME' and trashed = false", "UTF-8")
                val urlString = "https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&q=$query&fields=files(id,name,size,modifiedTime)"
                val url = URL(urlString)

                connection = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("Authorization", "Bearer $accessToken")
                    setRequestProperty("Accept", "application/json")
                    connectTimeout = 15000
                    readTimeout = 20000
                }

                val responseCode = connection.responseCode
                if (responseCode in 200..299) {
                    val responseText = connection.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(responseText)
                    val filesArray = json.optJSONArray("files")
                    if (filesArray != null && filesArray.length() > 0) {
                        val fileObj = filesArray.getJSONObject(0)
                        val metadata = DriveFileMetadata(
                            id = fileObj.getString("id"),
                            name = fileObj.getString("name"),
                            modifiedTime = fileObj.optString("modifiedTime", null),
                            sizeBytes = fileObj.optLong("size", 0L)
                        )
                        Result.success(metadata)
                    } else {
                        Result.success(null)
                    }
                } else {
                    val errText = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    Log.w(TAG, "Search files error ($responseCode): $errText")
                    Result.failure(IllegalStateException("Drive search error ($responseCode): $errText"))
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to query AppData folder: ${e.message}")
                Result.failure(e)
            } finally {
                connection?.disconnect()
            }
        }
    }

    /**
     * Uploads the encrypted backup bytes to Google Drive AppData folder.
     * Updates the existing file if fileId is provided, or creates a new one.
     */
    suspend fun uploadBackup(
        accessToken: String,
        data: ByteArray,
        existingFileId: String?
    ): Result<DriveFileMetadata> {
        return withContext(Dispatchers.IO) {
            if (!existingFileId.isNullOrBlank()) {
                val updateRes = updateExistingFile(accessToken, data, existingFileId)
                if (updateRes.isSuccess) {
                    return@withContext updateRes
                }
                Log.w(TAG, "Update existing file failed, falling back to creating new multipart file: ${updateRes.exceptionOrNull()?.message}")
            }
            createNewMultipartFile(accessToken, data)
        }
    }

    private fun updateExistingFile(
        accessToken: String,
        data: ByteArray,
        fileId: String
    ): Result<DriveFileMetadata> {
        var connection: HttpURLConnection? = null
        return try {
            val urlString = "https://www.googleapis.com/upload/drive/v3/files/$fileId?uploadType=media&fields=id,name,size,modifiedTime"
            val url = URL(urlString)

            // CRITICAL: Android's HttpURLConnection does not support "PATCH" directly and throws ProtocolException.
            // Google REST APIs accept "POST" with "X-HTTP-Method-Override: PATCH".
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("X-HTTP-Method-Override", "PATCH")
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("Content-Type", "application/octet-stream")
                setRequestProperty("Content-Length", data.size.toString())
                connectTimeout = 15000
                readTimeout = 30000
                doOutput = true
            }

            connection.outputStream.use { it.write(data) }

            val responseCode = connection.responseCode
            if (responseCode in 200..299) {
                val responseText = connection.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(responseText)
                val id = json.getString("id")
                val name = json.optString("name", BACKUP_FILENAME)
                val modifiedTime = json.optString("modifiedTime", null)
                val size = json.optLong("size", data.size.toLong())
                Result.success(DriveFileMetadata(id, name, modifiedTime, size))
            } else {
                val errText = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                Log.e(TAG, "updateExistingFile error ($responseCode): $errText")
                Result.failure(IllegalStateException("Drive update returned code $responseCode: $errText"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to update backup file on Drive", e)
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }

    private fun createNewMultipartFile(
        accessToken: String,
        data: ByteArray
    ): Result<DriveFileMetadata> {
        var connection: HttpURLConnection? = null
        return try {
            val boundary = "====DriveBackupBoundary${System.currentTimeMillis()}===="
            val urlString = "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,size,modifiedTime"
            val url = URL(urlString)

            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
                connectTimeout = 15000
                readTimeout = 30000
                doOutput = true
            }

            val metadataJson = JSONObject().apply {
                put("name", BACKUP_FILENAME)
                put("description", "Encrypted Offline Password Manager vault backup")
                put("parents", org.json.JSONArray().put("appDataFolder"))
            }.toString()

            val bos = ByteArrayOutputStream()
            // Part 1: Metadata
            bos.write("--$boundary\r\n".toByteArray(Charsets.UTF_8))
            bos.write("Content-Type: application/json; charset=UTF-8\r\n\r\n".toByteArray(Charsets.UTF_8))
            bos.write(metadataJson.toByteArray(Charsets.UTF_8))
            bos.write("\r\n".toByteArray(Charsets.UTF_8))

            // Part 2: Media
            bos.write("--$boundary\r\n".toByteArray(Charsets.UTF_8))
            bos.write("Content-Type: application/octet-stream\r\n\r\n".toByteArray(Charsets.UTF_8))
            bos.write(data)
            bos.write("\r\n".toByteArray(Charsets.UTF_8))
            bos.write("--$boundary--\r\n".toByteArray(Charsets.UTF_8))

            val fullBody = bos.toByteArray()
            connection.setRequestProperty("Content-Length", fullBody.size.toString())
            connection.outputStream.use { it.write(fullBody) }

            val responseCode = connection.responseCode
            if (responseCode in 200..299) {
                val responseText = connection.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(responseText)
                val id = json.getString("id")
                val name = json.optString("name", BACKUP_FILENAME)
                val modifiedTime = json.optString("modifiedTime", null)
                val size = json.optLong("size", data.size.toLong())
                Result.success(DriveFileMetadata(id, name, modifiedTime, size))
            } else {
                val errText = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                Log.e(TAG, "Multipart upload error ($responseCode): $errText")
                Result.failure(IllegalStateException("Drive API upload error $responseCode: $errText"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed multipart upload: ${e.message}", e)
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Downloads the encrypted backup payload from the AppData folder.
     */
    suspend fun downloadBackup(accessToken: String, fileId: String): Result<ByteArray> {
        return withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                val urlString = "https://www.googleapis.com/drive/v3/files/$fileId?alt=media"
                val url = URL(urlString)

                connection = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("Authorization", "Bearer $accessToken")
                    connectTimeout = 15000
                    readTimeout = 30000
                }

                val responseCode = connection.responseCode
                if (responseCode in 200..299) {
                    val bytes = readBytes(connection.inputStream)
                    Result.success(bytes)
                } else {
                    val errText = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    Log.e(TAG, "downloadBackup error ($responseCode): $errText")
                    Result.failure(IllegalStateException("Drive download returned code $responseCode: $errText"))
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to download backup file from Drive", e)
                Result.failure(e)
            } finally {
                connection?.disconnect()
            }
        }
    }

    private fun readBytes(inputStream: InputStream): ByteArray {
        val buffer = ByteArrayOutputStream()
        val data = ByteArray(4096)
        var nRead: Int
        while (inputStream.read(data, 0, data.size).also { nRead = it } != -1) {
            buffer.write(data, 0, nRead)
        }
        return buffer.toByteArray()
    }
}
