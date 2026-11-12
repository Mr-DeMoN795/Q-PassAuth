package com.example.athu.util

import android.content.Context
import android.content.SharedPreferences

enum class DriveBackupFrequency(val label: String, val intervalDays: Long) {
    OFF("Off", 0),
    DAILY("Daily", 1),
    WEEKLY("Weekly", 7),
    MONTHLY("Monthly", 30);

    companion object {
        fun fromString(value: String?): DriveBackupFrequency {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: WEEKLY
        }
    }
}

class DriveBackupPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("google_drive_backup_prefs", Context.MODE_PRIVATE)

    var isDriveBackupEnabled: Boolean
        get() = prefs.getBoolean(KEY_IS_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_IS_ENABLED, value).apply()

    var connectedEmail: String?
        get() = prefs.getString(KEY_CONNECTED_EMAIL, null)
        set(value) = prefs.edit().putString(KEY_CONNECTED_EMAIL, value).apply()

    var connectedAccountId: String?
        get() = prefs.getString(KEY_CONNECTED_ACCOUNT_ID, null)
        set(value) = prefs.edit().putString(KEY_CONNECTED_ACCOUNT_ID, value).apply()

    var connectedDisplayName: String?
        get() = prefs.getString(KEY_CONNECTED_DISPLAY_NAME, null)
        set(value) = prefs.edit().putString(KEY_CONNECTED_DISPLAY_NAME, value).apply()

    var connectedPhotoUrl: String?
        get() = prefs.getString(KEY_CONNECTED_PHOTO_URL, null)
        set(value) = prefs.edit().putString(KEY_CONNECTED_PHOTO_URL, value).apply()

    var lastBackupTimeMillis: Long
        get() = prefs.getLong(KEY_LAST_BACKUP_TIME, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_BACKUP_TIME, value).apply()

    var backupFrequency: DriveBackupFrequency
        get() = DriveBackupFrequency.fromString(prefs.getString(KEY_BACKUP_FREQUENCY, "WEEKLY"))
        set(value) = prefs.edit().putString(KEY_BACKUP_FREQUENCY, value.name).apply()

    var lastSyncStatusMessage: String?
        get() = prefs.getString(KEY_LAST_SYNC_STATUS, null)
        set(value) = prefs.edit().putString(KEY_LAST_SYNC_STATUS, value).apply()

    fun clear() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val KEY_IS_ENABLED = "key_is_enabled"
        private const val KEY_CONNECTED_EMAIL = "key_connected_email"
        private const val KEY_CONNECTED_ACCOUNT_ID = "key_connected_account_id"
        private const val KEY_CONNECTED_DISPLAY_NAME = "key_connected_display_name"
        private const val KEY_CONNECTED_PHOTO_URL = "key_connected_photo_url"
        private const val KEY_LAST_BACKUP_TIME = "key_last_backup_time"
        private const val KEY_BACKUP_FREQUENCY = "key_backup_frequency"
        private const val KEY_LAST_SYNC_STATUS = "key_last_sync_status"
    }
}
