package com.example.athu.util

import android.accounts.Account
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.UserRecoverableAuthException
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

data class DriveFileMetadata(
    val id: String,
    val name: String,
    val modifiedTime: String?,
    val sizeBytes: Long
)

data class GoogleUserInfo(
    val email: String,
    val sub: String,
    val name: String?,
    val pictureUrl: String?
)

data class AuthErrorInfo(
    val isUserCancelled: Boolean,
    val userMessage: String,
    val isConfigError: Boolean = false
)

/**
 * Handles interactions with Google Drive AppData folder:
 * - Uses dedicated private AppData folder (https://www.googleapis.com/auth/drive.appdata)
 * - Stores standard unlocked JSON vault backup (`vault_backup.json`) for seamless cross-device restore
 * - Supports legacy `vault_backup.enc` discovery on restore
 */
object GoogleDriveClient {

    private const val TAG = "GoogleDriveClient"
    const val BACKUP_FILENAME = "vault_backup.json"
    const val LEGACY_BACKUP_FILENAME = "vault_backup.enc"
    const val DRIVE_APPDATA_SCOPE = "oauth2:https://www.googleapis.com/auth/drive.appdata"
    private const val DRIVE_SCOPE_URI = "https://www.googleapis.com/auth/drive.appdata"
    private const val TOKEN_CACHE_TTL_MS = 45 * 60 * 1000L

    private data class CachedToken(val token: String, val timestampMs: Long)
    private val tokenCache = ConcurrentHashMap<String, CachedToken>()

    fun cacheAccessToken(email: String?, token: String) {
        if (email.isNullOrBlank() || token.isBlank()) return
        tokenCache[email.lowercase().trim()] = CachedToken(token, System.currentTimeMillis())
    }

    fun getCachedAccessToken(email: String?): String? {
        if (email.isNullOrBlank()) return null
        val key = email.lowercase().trim()
        val cached = tokenCache[key] ?: return null
        return if (System.currentTimeMillis() - cached.timestampMs < TOKEN_CACHE_TTL_MS) {
            cached.token
        } else {
            tokenCache.remove(key)
            null
        }
    }

    suspend fun invalidateToken(context: Context, email: String?, token: String?) {
        if (!email.isNullOrBlank()) {
            tokenCache.remove(email.lowercase().trim())
        }
        if (!token.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                try {
                    GoogleAuthUtil.clearToken(context, token)
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to clear token: ${e.message}")
                }
            }
        }
    }

    fun getAppSigningSha1(context: Context): String? {
        return try {
            val packageInfo = context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.GET_SIGNING_CERTIFICATES
            )
            val signer = packageInfo.signingInfo?.apkContentsSigners?.firstOrNull() ?: return null
            val digest = MessageDigest.getInstance("SHA-1").digest(signer.toByteArray())
            digest.joinToString(":") { "%02X".format(it) }
        } catch (e: Exception) {
            Log.w(TAG, "Could not read signing SHA-1: ${e.message}")
            null
        }
    }

    fun formatAuthException(context: Context, throwable: Throwable?): AuthErrorInfo {
        val unwrapped = if (throwable is java.util.concurrent.ExecutionException && throwable.cause != null) {
            throwable.cause
        } else {
            throwable
        }

        if (unwrapped is ApiException) {
            val msg = unwrapped.message.orEmpty()
            val isUnregisteredConfig = unwrapped.statusCode == CommonStatusCodes.DEVELOPER_ERROR ||
                unwrapped.statusCode == 12500 ||
                unwrapped.statusCode == 28444 ||
                msg.contains("UNREGISTERED_ON_API_CONSOLE", ignoreCase = true) ||
                msg.contains("DEVELOPER_ERROR", ignoreCase = true)

            if (isUnregisteredConfig) {
                val sha1 = getAppSigningSha1(context) ?: "unknown"
                return AuthErrorInfo(
                    isUserCancelled = false,
                    isConfigError = true,
                    userMessage = "This app build is not registered for Google Drive OAuth yet (UNREGISTERED_ON_API_CONSOLE).\n\n" +
                        "To enable Google Sign-In & Drive Backup:\n" +
                        "1. Open Google Cloud Console → Enable Google Drive API\n" +
                        "2. Create an Android OAuth 2.0 Client ID with:\n" +
                        "   • Package: ${context.packageName}\n" +
                        "   • SHA-1: $sha1\n" +
                        "3. Add your Gmail under OAuth Consent Screen → Test Users"
                )
            }

            return when (unwrapped.statusCode) {
                12501, CommonStatusCodes.CANCELED -> AuthErrorInfo(
                    isUserCancelled = true,
                    userMessage = "Google Sign-In was cancelled."
                )
                CommonStatusCodes.NETWORK_ERROR, CommonStatusCodes.TIMEOUT -> AuthErrorInfo(
                    isUserCancelled = false,
                    userMessage = "Network error contacting Google. Please check your connection and try again."
                )
                CommonStatusCodes.SIGN_IN_REQUIRED -> AuthErrorInfo(
                    isUserCancelled = false,
                    userMessage = "Please sign in with your Google Account first."
                )
                else -> AuthErrorInfo(
                    isUserCancelled = false,
                    userMessage = "Google authorization failed (Error ${unwrapped.statusCode}): " +
                        (unwrapped.localizedMessage ?: CommonStatusCodes.getStatusCodeString(unwrapped.statusCode))
                )
            }
        }

        val rawMsg = unwrapped?.message.orEmpty()
        if (rawMsg.contains("Unknown", ignoreCase = true) ||
            rawMsg.contains("DEVELOPER_ERROR", ignoreCase = true) ||
            rawMsg.contains("UNREGISTERED_ON_API_CONSOLE", ignoreCase = true)
        ) {
            val sha1 = getAppSigningSha1(context) ?: "unknown"
            return AuthErrorInfo(
                isUserCancelled = false,
                isConfigError = true,
                userMessage = "This app build is not registered for Google Drive OAuth yet (UNREGISTERED_ON_API_CONSOLE).\n\n" +
                    "Register an Android OAuth 2.0 Client ID in Google Cloud Console with:\n" +
                    "• Package: ${context.packageName}\n" +
                    "• SHA-1: $sha1\n" +
                    "and enable the Google Drive API."
            )
        }

        return AuthErrorInfo(
            isUserCancelled = false,
            userMessage = rawMsg.ifBlank { "Google authorization failed." }
        )
    }

    /**
     * Fetches the authenticated user's profile (email, sub, name, picture) using an OAuth access token.
     */
    suspend fun fetchUserInfo(accessToken: String): Result<GoogleUserInfo> {
        return withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                val url = URL("https://www.googleapis.com/oauth2/v3/userinfo")
                connection = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("Authorization", "Bearer $accessToken")
                    setRequestProperty("Accept", "application/json")
                    connectTimeout = 15000
                    readTimeout = 15000
                }

                val responseCode = connection.responseCode
                if (responseCode in 200..299) {
                    val body = connection.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(body)
                    val email = json.optString("email", "").trim()
                    if (email.isBlank()) {
                        Result.failure(IllegalStateException("Google account email not returned."))
                    } else {
                        val sub = json.optString("sub", email).ifBlank { email }
                        val name = json.optString("name", "").ifBlank { null }
                        val picture = json.optString("picture", "").ifBlank { null }
                        Result.success(GoogleUserInfo(email, sub, name, picture))
                    }
                } else {
                    val err = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    Result.failure(IllegalStateException("UserInfo error ($responseCode): $err"))
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to fetch Google userinfo: ${e.message}")
                Result.failure(e)
            } finally {
                connection?.disconnect()
            }
        }
    }

    /**
     * Checks if an already-granted access token exists without launching any UI prompt.
     */
    suspend fun trySilentAccessToken(context: Context, accountEmail: String): String? {
        return withContext(Dispatchers.IO) {
            val cleanEmail = accountEmail.trim()
            if (cleanEmail.isBlank()) return@withContext null

            getCachedAccessToken(cleanEmail)?.let { return@withContext it }

            try {
                val account = Account(cleanEmail, "com.google")
                val request = AuthorizationRequest.builder()
                    .setRequestedScopes(listOf(Scope(DRIVE_SCOPE_URI)))
                    .setAccount(account)
                    .build()
                val authResult = Tasks.await(Identity.getAuthorizationClient(context).authorize(request))
                val authToken = authResult.accessToken
                if (!authResult.hasResolution() && !authToken.isNullOrBlank()) {
                    cacheAccessToken(cleanEmail, authToken)
                    return@withContext authToken
                }
            } catch (_: Exception) {
                // Silent check only
            }
            null
        }
    }

    /**
     * Obtains an OAuth 2.0 Bearer access token for the given account email.
     * Checks in-memory cache first, then Identity AuthorizationClient (bound to account),
     * then GoogleAuthUtil fallback.
     */
    suspend fun getAccessToken(context: Context, accountEmail: String): Result<String> {
        return withContext(Dispatchers.IO) {
            val cleanEmail = accountEmail.trim()
            if (cleanEmail.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Google account email is blank."))
            }

            getCachedAccessToken(cleanEmail)?.let { cached ->
                return@withContext Result.success(cached)
            }

            val account = Account(cleanEmail, "com.google")

            try {
                val request = AuthorizationRequest.builder()
                    .setRequestedScopes(listOf(Scope(DRIVE_SCOPE_URI)))
                    .setAccount(account)
                    .build()
                val authResult = Tasks.await(Identity.getAuthorizationClient(context).authorize(request))
                val authToken = authResult.accessToken
                if (!authResult.hasResolution() && !authToken.isNullOrBlank()) {
                    cacheAccessToken(cleanEmail, authToken)
                    return@withContext Result.success(authToken)
                } else if (authResult.hasResolution() && authResult.pendingIntent != null) {
                    return@withContext Result.failure(
                        PendingIntentAuthException(authResult.pendingIntent!!)
                    )
                }
            } catch (authEx: Exception) {
                val unwrapped = (authEx as? java.util.concurrent.ExecutionException)?.cause ?: authEx
                Log.w(TAG, "AuthorizationClient failed for $cleanEmail, trying GoogleAuthUtil: ${unwrapped.message}")
                if (unwrapped is ApiException && (
                        unwrapped.statusCode == CommonStatusCodes.DEVELOPER_ERROR ||
                            unwrapped.statusCode == 12500 ||
                            unwrapped.statusCode == 28444
                        )
                ) {
                    return@withContext Result.failure(unwrapped)
                }
            }

            try {
                val token = GoogleAuthUtil.getToken(context, account, DRIVE_APPDATA_SCOPE)
                if (!token.isNullOrBlank()) {
                    cacheAccessToken(cleanEmail, token)
                    return@withContext Result.success(token)
                }
            } catch (e: UserRecoverableAuthException) {
                Log.w(TAG, "User consent needed for Google Drive scope: ${e.message}")
                return@withContext Result.failure(e)
            } catch (e: Exception) {
                Log.w(TAG, "GoogleAuthUtil failed for $cleanEmail: ${e.message}")
                return@withContext Result.failure(e)
            }

            Result.failure(IllegalStateException("Empty token received from Google Play Services."))
        }
    }

    class PendingIntentAuthException(val pendingIntent: android.app.PendingIntent) :
        Exception("Google Drive authorization consent required.")

    /**
     * Finds the existing vault backup file in the AppData folder.
     * Prefers `vault_backup.json` and falls back to legacy `vault_backup.enc`.
     */
    suspend fun findBackupFile(accessToken: String): Result<DriveFileMetadata?> {
        return withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                val query = URLEncoder.encode(
                    "(name = '$BACKUP_FILENAME' or name = '$LEGACY_BACKUP_FILENAME') and trashed = false",
                    "UTF-8"
                )
                val orderBy = URLEncoder.encode("modifiedTime desc", "UTF-8")
                val urlString =
                    "https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&q=$query&orderBy=$orderBy&fields=files(id,name,size,modifiedTime)"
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
                        val candidates = mutableListOf<DriveFileMetadata>()
                        for (i in 0 until filesArray.length()) {
                            val fileObj = filesArray.getJSONObject(i)
                            candidates.add(
                                DriveFileMetadata(
                                    id = fileObj.getString("id"),
                                    name = fileObj.getString("name"),
                                    modifiedTime = fileObj.optString("modifiedTime").ifBlank { null },
                                    sizeBytes = fileObj.optLong("size", 0L)
                                )
                            )
                        }
                        val preferred = candidates.firstOrNull { it.name == BACKUP_FILENAME }
                            ?: candidates.first()
                        Result.success(preferred)
                    } else {
                        Result.success(null)
                    }
                } else {
                    val errText = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    Log.w(TAG, "Search files error ($responseCode): $errText")
                    Result.failure(DriveHttpException(responseCode, "Drive search error ($responseCode): $errText"))
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to query AppData folder: ${e.message}")
                Result.failure(e)
            } finally {
                connection?.disconnect()
            }
        }
    }

    class DriveHttpException(val statusCode: Int, message: String) : IllegalStateException(message)

    /**
     * Uploads the unlocked JSON backup bytes to Google Drive AppData folder (`vault_backup.json`).
     * Updates the existing JSON file if fileId is provided, or creates a new one.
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
                val ex = updateRes.exceptionOrNull()
                if (ex is DriveHttpException && ex.statusCode == 401) {
                    return@withContext updateRes
                }
                Log.w(TAG, "Update existing file failed, creating new multipart file: ${ex?.message}")
            }
            createNewMultipartFile(accessToken, data)
        }
    }

    suspend fun deleteFile(accessToken: String, fileId: String): Boolean {
        return withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                val url = URL("https://www.googleapis.com/drive/v3/files/$fileId")
                connection = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "DELETE"
                    setRequestProperty("Authorization", "Bearer $accessToken")
                    connectTimeout = 10000
                    readTimeout = 15000
                }
                connection.responseCode in 200..299
            } catch (e: Exception) {
                Log.w(TAG, "Failed to delete file $fileId: ${e.message}")
                false
            } finally {
                connection?.disconnect()
            }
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

            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("X-HTTP-Method-Override", "PATCH")
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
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
                val modifiedTime = json.optString("modifiedTime").ifBlank { null }
                val size = json.optLong("size", data.size.toLong())
                Result.success(DriveFileMetadata(id, name, modifiedTime, size))
            } else {
                val errText = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                Log.e(TAG, "updateExistingFile error ($responseCode): $errText")
                Result.failure(DriveHttpException(responseCode, "Drive update returned code $responseCode: $errText"))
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
                put("mimeType", "application/json")
                put("description", "Offline Password Manager vault backup")
                put("parents", JSONArray().put("appDataFolder"))
            }.toString()

            val bos = ByteArrayOutputStream()
            // Part 1: Metadata
            bos.write("--$boundary\r\n".toByteArray(Charsets.UTF_8))
            bos.write("Content-Type: application/json; charset=UTF-8\r\n\r\n".toByteArray(Charsets.UTF_8))
            bos.write(metadataJson.toByteArray(Charsets.UTF_8))
            bos.write("\r\n".toByteArray(Charsets.UTF_8))

            // Part 2: Media
            bos.write("--$boundary\r\n".toByteArray(Charsets.UTF_8))
            bos.write("Content-Type: application/json; charset=UTF-8\r\n\r\n".toByteArray(Charsets.UTF_8))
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
                val modifiedTime = json.optString("modifiedTime").ifBlank { null }
                val size = json.optLong("size", data.size.toLong())
                Result.success(DriveFileMetadata(id, name, modifiedTime, size))
            } else {
                val errText = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                Log.e(TAG, "Multipart upload error ($responseCode): $errText")
                Result.failure(DriveHttpException(responseCode, "Drive API upload error $responseCode: $errText"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed multipart upload: ${e.message}", e)
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Downloads the backup payload from the AppData folder.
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
                    Result.failure(DriveHttpException(responseCode, "Drive download returned code $responseCode: $errText"))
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
