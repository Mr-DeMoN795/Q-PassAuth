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
        val accountId = prefs.connectedAccountId

        if (email.isNullOrBlank() || accountId.isNullOrBlank()) {
            Log.w(TAG, "No Google Account connected for auto-backup")
            prefs.lastSyncStatusMessage = "No Google Account connected"
            return Result.success()
        }

        val authPrefs = applicationContext.getSharedPreferences("q_passauth_prefs", Context.MODE_PRIVATE)
        val pin = (authPrefs.getString("lock_pin", "") ?: "").ifBlank { "0000" }

        return try {
            val storage = CsvStorage(applicationContext)
            val accounts = storage.loadTotpAccounts()
            val passwords = storage.loadPasswords()

            val primaryId = email.lowercase().trim().ifBlank { accountId.lowercase().trim() }
            val jsonPayload = UniversalBackupHandler.exportToJson(accounts, passwords)
            val encryptedBytes = DriveCryptoManager.encryptPayload(jsonPayload, primaryId, pin)

            val tokenResult = GoogleDriveClient.getAccessToken(applicationContext, email)
            if (tokenResult.isFailure) {
                Log.e(TAG, "Failed to get access token", tokenResult.exceptionOrNull())
                prefs.lastSyncStatusMessage = "Auth failed: ${tokenResult.exceptionOrNull()?.message}"
                return Result.retry()
            }
            val token = tokenResult.getOrThrow()

            val existingFile = GoogleDriveClient.findBackupFile(token).getOrNull()

            // SAFETY: Do not overwrite cloud backup if local vault is empty
            if (accounts.isEmpty() && passwords.isEmpty() && existingFile != null && existingFile.sizeBytes > 50) {
                Log.i(TAG, "Local vault is empty; preserved existing Google Drive cloud backup")
                prefs.lastSyncStatusMessage = "Preserved cloud backup (local vault empty)"
                return Result.success()
            }

            val uploadResult = GoogleDriveClient.uploadBackup(token, encryptedBytes, existingFile?.id)

            if (uploadResult.isSuccess) {
                prefs.lastBackupTimeMillis = System.currentTimeMillis()
                prefs.lastSyncStatusMessage = "Backed up successfully"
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
