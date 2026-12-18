package com.example.athu.util

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

class DriveBackupWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val prefs = DriveBackupPreferences(applicationContext)

        if (!prefs.isDriveBackupEnabled || prefs.backupFrequency == DriveBackupFrequency.OFF) {
            Log.d(TAG, "Drive backup is disabled or frequency is OFF")
            return Result.success()
        }

        val email = prefs.connectedEmail
        if (email.isNullOrBlank()) {
            Log.w(TAG, "No Google Account connected for auto-backup")
            prefs.lastSyncStatusMessage = "No Google Account connected"
            return Result.success()
        }

        return try {
            val storage = CsvStorage(applicationContext)
            val accounts = storage.loadTotpAccounts()
            val passwords = storage.loadPasswords()

            val jsonPayload = UniversalBackupHandler.exportToJson(accounts, passwords)
            val jsonBytes = jsonPayload.toByteArray(Charsets.UTF_8)

            val tokenResult = GoogleDriveClient.getAccessToken(applicationContext, email)
            if (tokenResult.isFailure) {
                Log.e(TAG, "Failed to get access token", tokenResult.exceptionOrNull())
                prefs.lastSyncStatusMessage = "Auth failed: ${tokenResult.exceptionOrNull()?.message}"
                return Result.retry()
            }
            var token = tokenResult.getOrThrow()

            var findResult = GoogleDriveClient.findBackupFile(token)
            if (findResult.exceptionOrNull() is GoogleDriveClient.DriveHttpException &&
                (findResult.exceptionOrNull() as GoogleDriveClient.DriveHttpException).statusCode == 401
            ) {
                GoogleDriveClient.invalidateToken(applicationContext, email, token)
                val retryTokenRes = GoogleDriveClient.getAccessToken(applicationContext, email)
                if (retryTokenRes.isSuccess) {
                    token = retryTokenRes.getOrThrow()
                    findResult = GoogleDriveClient.findBackupFile(token)
                }
            }

            val existingFile = findResult.getOrNull()

            // SAFETY: Do not overwrite cloud backup if local vault is empty
            if (accounts.isEmpty() && passwords.isEmpty() && existingFile != null && existingFile.sizeBytes > 50) {
                Log.i(TAG, "Local vault is empty; preserved existing Google Drive cloud backup")
                prefs.lastSyncStatusMessage = "Preserved cloud backup (local vault empty)"
                return Result.success()
            }

            val targetFileId = if (existingFile?.name == GoogleDriveClient.BACKUP_FILENAME) existingFile.id else null
            val uploadResult = GoogleDriveClient.uploadBackup(token, jsonBytes, targetFileId)

            if (uploadResult.isSuccess) {
                if (existingFile != null && existingFile.name == GoogleDriveClient.LEGACY_BACKUP_FILENAME) {
                    GoogleDriveClient.deleteFile(token, existingFile.id)
                }
                prefs.lastBackupTimeMillis = System.currentTimeMillis()
                prefs.lastSyncStatusMessage = "Backed up ${passwords.size} passwords, ${accounts.size} 2FA"
                Log.i(TAG, "Scheduled Google Drive backup completed successfully")
                Result.success()
            } else {
                prefs.lastSyncStatusMessage = "Upload error: ${uploadResult.exceptionOrNull()?.message}"
                Result.retry()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Auto-backup failed with exception", e)
            prefs.lastSyncStatusMessage = "Error: ${e.message}"
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "DriveBackupWorker"
        const val WORK_NAME = "google_drive_vault_auto_backup"

        fun schedule(context: Context, frequency: DriveBackupFrequency) {
            val workManager = WorkManager.getInstance(context)

            if (frequency == DriveBackupFrequency.OFF) {
                workManager.cancelUniqueWork(WORK_NAME)
                Log.d(TAG, "Cancelled scheduled drive backup")
                return
            }

            val intervalDays = frequency.intervalDays.coerceAtLeast(1)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<DriveBackupWorker>(intervalDays, TimeUnit.DAYS)
                .setConstraints(constraints)
                .build()

            workManager.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
            Log.d(TAG, "Scheduled auto-backup with frequency: ${frequency.name} ($intervalDays days)")
        }
    }
}
