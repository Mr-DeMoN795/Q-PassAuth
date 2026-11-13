package com.example.athu.ui

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.athu.data.PasswordEntry
import com.example.athu.data.TotpAccount
import com.example.athu.util.BackupManager
import com.example.athu.util.CsvStorage
import com.example.athu.util.DriveBackupFrequency
import com.example.athu.util.DriveBackupPreferences
import com.example.athu.util.DriveBackupWorker
import com.example.athu.util.DriveCryptoManager
import com.example.athu.util.FileManager
import com.example.athu.util.GoogleDriveClient
import com.example.athu.util.PasswordGenerator
import com.example.athu.util.TotpGenerator
import com.example.athu.util.UniversalBackupHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.example.athu.ui.theme.CherryRedPrimary
import kotlinx.coroutines.withContext

class AuthViewModel(application: Application) : AndroidViewModel(application) {
    private val csvStorage = CsvStorage(application)
    private val backupManager = BackupManager(application)
    private val fileManager = FileManager(application)
    private val prefs: SharedPreferences = application.getSharedPreferences("q_passauth_prefs", Context.MODE_PRIVATE)
    private val drivePrefs = DriveBackupPreferences(application)

    // App Theme Color Customization (Persisted to SharedPreferences)
    private val _themePrimaryColor = MutableStateFlow(
        Color(prefs.getInt("theme_primary_color", CherryRedPrimary.toArgb()))
    )
    val themePrimaryColor: StateFlow<Color> = _themePrimaryColor.asStateFlow()

    fun setThemePrimaryColor(colorArgb: Int) {
        prefs.edit().putInt("theme_primary_color", colorArgb).apply()
        _themePrimaryColor.value = Color(colorArgb)
    }

    fun resetThemeColor() {
        val defaultArgb = CherryRedPrimary.toArgb()
        prefs.edit().putInt("theme_primary_color", defaultArgb).apply()
        _themePrimaryColor.value = CherryRedPrimary
    }

    // Restore Master PIN Prompt State
    private val _showRestorePinDialog = MutableStateFlow(false)
    val showRestorePinDialog: StateFlow<Boolean> = _showRestorePinDialog.asStateFlow()

    private val _restorePinErrorMessage = MutableStateFlow<String?>(null)
    val restorePinErrorMessage: StateFlow<String?> = _restorePinErrorMessage.asStateFlow()

    private var pendingBackupBytesForRestore: ByteArray? = null

    fun hideRestorePinDialog() {
        _showRestorePinDialog.value = false
        _restorePinErrorMessage.value = null
        pendingBackupBytesForRestore = null
    }

    // Google Drive Cloud Backup States
    private val _isDriveConnected = MutableStateFlow(!drivePrefs.connectedEmail.isNullOrBlank())
    val isDriveConnected: StateFlow<Boolean> = _isDriveConnected.asStateFlow()

    private val _connectedDriveEmail = MutableStateFlow(drivePrefs.connectedEmail)
    val connectedDriveEmail: StateFlow<String?> = _connectedDriveEmail.asStateFlow()

    private val _connectedDriveDisplayName = MutableStateFlow(drivePrefs.connectedDisplayName)
    val connectedDriveDisplayName: StateFlow<String?> = _connectedDriveDisplayName.asStateFlow()

    private val _connectedDrivePhotoUrl = MutableStateFlow(drivePrefs.connectedPhotoUrl)
    val connectedDrivePhotoUrl: StateFlow<String?> = _connectedDrivePhotoUrl.asStateFlow()

    private val _lastDriveBackupTime = MutableStateFlow(drivePrefs.lastBackupTimeMillis)
    val lastDriveBackupTime: StateFlow<Long> = _lastDriveBackupTime.asStateFlow()

    private val _driveBackupFrequency = MutableStateFlow(drivePrefs.backupFrequency)
    val driveBackupFrequency: StateFlow<DriveBackupFrequency> = _driveBackupFrequency.asStateFlow()

    private val _isDriveSyncing = MutableStateFlow(false)
    val isDriveSyncing: StateFlow<Boolean> = _isDriveSyncing.asStateFlow()

    private val _driveSyncMessage = MutableStateFlow<String?>(drivePrefs.lastSyncStatusMessage)
    val driveSyncMessage: StateFlow<String?> = _driveSyncMessage.asStateFlow()

    private val _recoverableAuthIntent = MutableStateFlow<android.content.Intent?>(null)
    val recoverableAuthIntent: StateFlow<android.content.Intent?> = _recoverableAuthIntent.asStateFlow()

    enum class PendingDriveAction { NONE, BACKUP, RESTORE }
    var pendingDriveAction: PendingDriveAction = PendingDriveAction.NONE

    fun clearRecoverableAuthIntent() {
        _recoverableAuthIntent.value = null
    }

    // TOTP Accounts
    private val _totpAccounts = MutableStateFlow<List<TotpAccount>>(emptyList())
    val totpAccounts: StateFlow<List<TotpAccount>> = _totpAccounts.asStateFlow()

    // Passwords
    private val _passwords = MutableStateFlow<List<PasswordEntry>>(emptyList())
    val passwords: StateFlow<List<PasswordEntry>> = _passwords.asStateFlow()

    // UI & Timer State
    private val _timeRemaining = MutableStateFlow(30L)
    val timeRemaining: StateFlow<Long> = _timeRemaining.asStateFlow()

    private val _currentTab = MutableStateFlow(0) // 0 = TOTP, 1 = Passwords
    val currentTab: StateFlow<Int> = _currentTab.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    // Dialog Visibility States
    private val _showAddTotpDialog = MutableStateFlow(false)
    val showAddTotpDialog: StateFlow<Boolean> = _showAddTotpDialog.asStateFlow()

    private val _showAddPasswordDialog = MutableStateFlow(false)
    val showAddPasswordDialog: StateFlow<Boolean> = _showAddPasswordDialog.asStateFlow()

    private val _showBackupDialog = MutableStateFlow(false)
    val showBackupDialog: StateFlow<Boolean> = _showBackupDialog.asStateFlow()

    private val _showSettingsDialog = MutableStateFlow(false)
    val showSettingsDialog: StateFlow<Boolean> = _showSettingsDialog.asStateFlow()

    private val _showPasswordGenerator = MutableStateFlow(false)
    val showPasswordGenerator: StateFlow<Boolean> = _showPasswordGenerator.asStateFlow()

    private val _showPinSetupDialog = MutableStateFlow(false)
    val showPinSetupDialog: StateFlow<Boolean> = _showPinSetupDialog.asStateFlow()

    // Editing targets
    private val _editingTotpAccount = MutableStateFlow<TotpAccount?>(null)
    val editingTotpAccount: StateFlow<TotpAccount?> = _editingTotpAccount.asStateFlow()

    private val _editingPassword = MutableStateFlow<PasswordEntry?>(null)
    val editingPassword: StateFlow<PasswordEntry?> = _editingPassword.asStateFlow()

    private val _generatedPassword = MutableStateFlow("")
    val generatedPassword: StateFlow<String> = _generatedPassword.asStateFlow()

    // Security & App Lock States
    private val _isLockScreenEnabled = MutableStateFlow(prefs.getBoolean("lock_screen_enabled", false))
    val isLockScreenEnabled: StateFlow<Boolean> = _isLockScreenEnabled.asStateFlow()

    private val _isFingerprintEnabled = MutableStateFlow(prefs.getBoolean("fingerprint_enabled", false))
    val isFingerprintEnabled: StateFlow<Boolean> = _isFingerprintEnabled.asStateFlow()

    private val _lockTimeoutSeconds = MutableStateFlow(prefs.getInt("lock_timeout_seconds", 10))
    val lockTimeoutSeconds: StateFlow<Int> = _lockTimeoutSeconds.asStateFlow()

    private val _lockPin = MutableStateFlow(prefs.getString("lock_pin", "") ?: "")
    val lockPin: StateFlow<String> = _lockPin.asStateFlow()

    private val _isAppLocked = MutableStateFlow(false)
    val isAppLocked: StateFlow<Boolean> = _isAppLocked.asStateFlow()

    private var lastBackgroundTime = 0L

    init {
        loadData()
        startTimer()
        if (_isLockScreenEnabled.value && _lockPin.value.isNotEmpty()) {
            _isAppLocked.value = true
        }
    }

    private fun loadData() {
        val loadedAccounts = csvStorage.loadTotpAccounts()
        val loadedPasswords = csvStorage.loadPasswords()

        _totpAccounts.value = loadedAccounts
        _passwords.value = loadedPasswords
    }

    private fun saveData() {
        csvStorage.saveTotpAccounts(_totpAccounts.value)
        csvStorage.savePasswords(_passwords.value)
    }

    // Search query update
    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    // TOTP Account Management
    fun addTotpAccount(accountName: String, secretKey: String, issuer: String, username: String = "", password: String = "", notes: String = "") {
        val newAccount = TotpAccount(
            accountName = accountName,
            secretKey = secretKey,
            issuer = issuer,
            username = username,
            password = password,
            notes = notes
        )
        _totpAccounts.value = _totpAccounts.value + newAccount
        saveData()
        _showAddTotpDialog.value = false
    }

    fun updateTotpAccount(account: TotpAccount) {
        val updatedAccount = account.copy(lastModified = System.currentTimeMillis())
        _totpAccounts.value = _totpAccounts.value.map {
            if (it.id == account.id) updatedAccount else it
        }
        saveData()
        _editingTotpAccount.value = null
    }

    fun deleteTotpAccount(account: TotpAccount) {
        _totpAccounts.value = _totpAccounts.value.filter { it.id != account.id }
        saveData()
    }

    // Password Management
    fun addPassword(title: String, username: String, password: String, url: String = "", notes: String = "", category: String = "") {
        val newPassword = PasswordEntry(
            title = title,
            username = username,
            password = password,
            url = url,
            notes = notes,
            category = category
        )
        _passwords.value = _passwords.value + newPassword
        saveData()
        _showAddPasswordDialog.value = false
    }

    fun updatePassword(password: PasswordEntry) {
        val updatedPassword = password.copy(lastModified = System.currentTimeMillis())
        _passwords.value = _passwords.value.map {
            if (it.id == password.id) updatedPassword else it
        }
        saveData()
        _editingPassword.value = null
    }

    fun deletePassword(password: PasswordEntry) {
        _passwords.value = _passwords.value.filter { it.id != password.id }
        saveData()
    }

    fun deleteMultiplePasswords(ids: Set<String>) {
        if (ids.isEmpty()) return
        _passwords.value = _passwords.value.filter { it.id !in ids }
        saveData()
    }

    fun restoreMultiplePasswords(passwordsToRestore: List<PasswordEntry>) {
        if (passwordsToRestore.isEmpty()) return
        val existingIds = _passwords.value.map { it.id }.toSet()
        val uniqueToRestore = passwordsToRestore.filter { it.id !in existingIds }
        _passwords.value = _passwords.value + uniqueToRestore
        saveData()
    }

    fun deleteMultipleTotpAccounts(ids: Set<String>) {
        if (ids.isEmpty()) return
        _totpAccounts.value = _totpAccounts.value.filter { it.id !in ids }
        saveData()
    }

    fun restoreMultipleTotpAccounts(accountsToRestore: List<TotpAccount>) {
        if (accountsToRestore.isEmpty()) return
        val existingIds = _totpAccounts.value.map { it.id }.toSet()
        val uniqueToRestore = accountsToRestore.filter { it.id !in existingIds }
        _totpAccounts.value = _totpAccounts.value + uniqueToRestore
        saveData()
    }

    // Security & App Lock
    fun setLockPin(pin: String) {
        _lockPin.value = pin
        prefs.edit().putString("lock_pin", pin).apply()
        _showPinSetupDialog.value = false
        // Keep Google Drive backup in sync with updated Master PIN
        if (_isDriveConnected.value && (_totpAccounts.value.isNotEmpty() || _passwords.value.isNotEmpty())) {
            backupToDriveNow { _, _ -> }
        }
    }

    fun verifyPin(enteredPin: String): Boolean {
        return enteredPin == _lockPin.value
    }

    fun unlockApp() {
        _isAppLocked.value = false
    }

    fun lockApp() {
        if (_isLockScreenEnabled.value && _lockPin.value.isNotEmpty()) {
            _isAppLocked.value = true
        }
    }

    fun toggleLockScreen(enabled: Boolean) {
        _isLockScreenEnabled.value = enabled
        prefs.edit().putBoolean("lock_screen_enabled", enabled).apply()
        if (enabled && _lockPin.value.isEmpty()) {
            _showPinSetupDialog.value = true
        }
    }

    fun toggleFingerprint(enabled: Boolean) {
        _isFingerprintEnabled.value = enabled
        prefs.edit().putBoolean("fingerprint_enabled", enabled).apply()
    }

    fun setLockTimeout(seconds: Int) {
        _lockTimeoutSeconds.value = seconds
        prefs.edit().putInt("lock_timeout_seconds", seconds).apply()
    }

    fun showPinSetup() {
        _showPinSetupDialog.value = true
    }

    fun hidePinSetup() {
        _showPinSetupDialog.value = false
    }

    fun onAppPaused() {
        lastBackgroundTime = System.currentTimeMillis()
    }

    fun onAppResumed() {
        if (_isLockScreenEnabled.value && _lockPin.value.isNotEmpty()) {
            val elapsedSeconds = (System.currentTimeMillis() - lastBackgroundTime) / 1000
            val timeout = _lockTimeoutSeconds.value
            if (timeout == 0 || elapsedSeconds >= timeout) {
                _isAppLocked.value = true
            }
        }
    }

    // Dialog state helpers
    fun showSettingsDialog() { _showSettingsDialog.value = true }
    fun hideSettingsDialog() { _showSettingsDialog.value = false }

    fun showAddTotpDialog() { _showAddTotpDialog.value = true }
    fun hideAddTotpDialog() { _showAddTotpDialog.value = false }

    fun showAddPasswordDialog() { _showAddPasswordDialog.value = true }
    fun hideAddPasswordDialog() { _showAddPasswordDialog.value = false }

    fun showBackupDialog() { _showBackupDialog.value = true }
    fun hideBackupDialog() { _showBackupDialog.value = false }

    fun showPasswordGenerator() { _showPasswordGenerator.value = true }
    fun hidePasswordGenerator() { _showPasswordGenerator.value = false }

    fun showEditTotp(account: TotpAccount) { _editingTotpAccount.value = account }
    fun hideEditTotp() { _editingTotpAccount.value = null }

    fun showEditPassword(password: PasswordEntry) { _editingPassword.value = password }
    fun hideEditPassword() { _editingPassword.value = null }

    fun setGeneratedPassword(password: String) { _generatedPassword.value = password }
    fun clearGeneratedPassword() { _generatedPassword.value = "" }

    fun setCurrentTab(tab: Int) { _currentTab.value = tab }

    // Password Generation
    fun generatePassword(
        length: Int = 16,
        includeUppercase: Boolean = true,
        includeLowercase: Boolean = true,
        includeNumbers: Boolean = true,
        includeSymbols: Boolean = true
    ): String {
        return PasswordGenerator.generatePassword(
            length = length,
            includeUppercase = includeUppercase,
            includeLowercase = includeLowercase,
            includeNumbers = includeNumbers,
            includeSymbols = includeSymbols
        )
    }

    fun generatePassphrase(wordCount: Int = 4): String {
        return PasswordGenerator.generatePassphrase(wordCount)
    }

    fun generatePin(length: Int = 6): String {
        return PasswordGenerator.generatePin(length)
    }

    // Universal Backup & Restore
    fun exportToJson(): String = backupManager.exportToJson(_totpAccounts.value, _passwords.value)
    fun exportToCsv(): String = backupManager.exportToCsv(_totpAccounts.value, _passwords.value)
    fun exportToBitwardenCsv(): String = backupManager.exportToBitwardenCsv(_totpAccounts.value, _passwords.value)

    fun importFromContent(content: String): Boolean {
        return try {
            val backupData = backupManager.importAny(content)
            if (backupData != null && (backupData.totpAccounts.isNotEmpty() || backupData.passwords.isNotEmpty())) {
                mergeAndSaveData(backupData.totpAccounts, backupData.passwords)
            } else {
                false
            }
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun importFromJson(jsonData: String): Boolean = importFromContent(jsonData)
    fun importFromCsv(csvData: String): Boolean = importFromContent(csvData)

    private fun mergeAndSaveData(newAccounts: List<TotpAccount>, newPasswords: List<PasswordEntry>): Boolean {
        val existingAccounts = _totpAccounts.value.toMutableList()
        val existingPasswords = _passwords.value.toMutableList()

        newAccounts.forEach { newAcc ->
            val index = existingAccounts.indexOfFirst {
                it.accountName.equals(newAcc.accountName, ignoreCase = true)
            }
            if (index >= 0) {
                val existing = existingAccounts[index]
                existingAccounts[index] = existing.copy(
                    secretKey = newAcc.secretKey.ifBlank { existing.secretKey },
                    issuer = newAcc.issuer.ifBlank { existing.issuer },
                    username = newAcc.username.ifBlank { existing.username },
                    password = newAcc.password.ifBlank { existing.password },
                    notes = newAcc.notes.ifBlank { existing.notes },
                    lastModified = System.currentTimeMillis()
                )
            } else {
                existingAccounts.add(newAcc)
            }
        }

        newPasswords.forEach { newPass ->
            val index = existingPasswords.indexOfFirst {
                it.title.equals(newPass.title, ignoreCase = true) &&
                it.username.equals(newPass.username, ignoreCase = true)
            }
            if (index >= 0) {
                val existing = existingPasswords[index]
                existingPasswords[index] = existing.copy(
                    password = newPass.password.ifBlank { existing.password },
                    url = newPass.url.ifBlank { existing.url },
                    notes = newPass.notes.ifBlank { existing.notes },
                    category = newPass.category.ifBlank { existing.category },
                    lastModified = System.currentTimeMillis()
                )
            } else {
                existingPasswords.add(newPass)
            }
        }

        _totpAccounts.value = existingAccounts
        _passwords.value = existingPasswords
        saveData()
        return true
    }

    fun createExportIntent(format: String): android.content.Intent {
        val timestamp = System.currentTimeMillis()
        val filename = when (format) {
            "bitwarden" -> "passauth_bitwarden_export_$timestamp.csv"
            "csv" -> "passauth_universal_export_$timestamp.csv"
            "json" -> "offline_password_manager_backup_$timestamp.json"
            else -> "passauth_backup_$timestamp.$format"
        }
        val mimeType = when {
            format == "json" -> "application/json"
            format.contains("csv") || format == "bitwarden" -> "text/csv"
            else -> "text/plain"
        }
        return fileManager.createFileIntent(filename, mimeType)
    }

    fun createImportIntent(): android.content.Intent {
        return fileManager.openFileIntent("*/*")
    }

    fun onGoogleAccountConnected(email: String, accountId: String, displayName: String?, photoUrl: String? = null) {
        drivePrefs.isDriveBackupEnabled = true
        drivePrefs.connectedEmail = email
        drivePrefs.connectedAccountId = accountId
        drivePrefs.connectedDisplayName = displayName
        drivePrefs.connectedPhotoUrl = photoUrl
        _isDriveConnected.value = true
        _connectedDriveEmail.value = email
        _connectedDriveDisplayName.value = displayName
        _connectedDrivePhotoUrl.value = photoUrl
        _driveSyncMessage.value = "Connected as $email"
        DriveBackupWorker.schedule(getApplication(), drivePrefs.backupFrequency)
    }

    fun disconnectGoogleDrive() {
        drivePrefs.clear()
        _isDriveConnected.value = false
        _connectedDriveEmail.value = null
        _connectedDriveDisplayName.value = null
        _connectedDrivePhotoUrl.value = null
        _lastDriveBackupTime.value = 0L
        _driveSyncMessage.value = "Google Drive disconnected"
        DriveBackupWorker.schedule(getApplication(), DriveBackupFrequency.OFF)
    }

    fun setDriveBackupFrequency(freq: DriveBackupFrequency) {
        drivePrefs.backupFrequency = freq
        _driveBackupFrequency.value = freq
        DriveBackupWorker.schedule(getApplication(), freq)
    }

    fun backupToDriveNow(onResult: (Boolean, String) -> Unit) {
        val email = drivePrefs.connectedEmail
        val accountId = drivePrefs.connectedAccountId
        if (email.isNullOrBlank() || accountId.isNullOrBlank()) {
            onResult(false, "No Google Account connected.")
            return
        }

        val pin = _lockPin.value.ifBlank { "0000" }

        val accountsToSave = _totpAccounts.value
        val passwordsToSave = _passwords.value
        val totalCount = accountsToSave.size + passwordsToSave.size

        pendingDriveAction = PendingDriveAction.BACKUP

        viewModelScope.launch(Dispatchers.IO) {
            _isDriveSyncing.value = true
            _driveSyncMessage.value = "Encrypting $totalCount vault items..."
            try {
                val candidateId = email.lowercase().trim()
                val jsonPayload = UniversalBackupHandler.exportToJson(accountsToSave, passwordsToSave)
                val encryptedBytes = DriveCryptoManager.encryptPayload(jsonPayload, candidateId, pin)

                val tokenResult = GoogleDriveClient.getAccessToken(getApplication(), email)
                if (tokenResult.isFailure) {
                    val ex = tokenResult.exceptionOrNull()
                    if (ex is com.google.android.gms.auth.UserRecoverableAuthException) {
                        _recoverableAuthIntent.value = ex.intent
                        _driveSyncMessage.value = "Waiting for Google Drive permission..."
                        _isDriveSyncing.value = false
                        onResult(false, "Please grant Google Drive access permission.")
                        return@launch
                    }
                    val err = ex?.message ?: "Authorization failed"
                    _driveSyncMessage.value = "Auth failed: $err"
                    _isDriveSyncing.value = false
                    onResult(false, "Google Drive authorization failed: $err. Please ensure Google Drive access is allowed.")
                    return@launch
                }
                val token = tokenResult.getOrThrow()

                val existingFile = GoogleDriveClient.findBackupFile(token).getOrNull()

                // SAFETY: If the vault is empty locally and an existing backup is already in Google Drive,
                // do NOT overwrite the cloud backup with an empty vault!
                if (totalCount == 0 && existingFile != null && existingFile.sizeBytes > 50) {
                    _driveSyncMessage.value = "Preserved existing backup"
                    _isDriveSyncing.value = false
                    onResult(true, "A backup already exists on your Google Drive. To protect your data, an empty vault will not overwrite it. Tap 'Restore' to load your saved passwords!")
                    return@launch
                }

                val uploadResult = GoogleDriveClient.uploadBackup(token, encryptedBytes, existingFile?.id)

                if (uploadResult.isSuccess) {
                    val now = System.currentTimeMillis()
                    drivePrefs.lastBackupTimeMillis = now
                    _lastDriveBackupTime.value = now
                    val status = if (totalCount == 0) {
                        "Vault backed up (0 items)"
                    } else {
                        "Saved ${passwordsToSave.size} passwords, ${accountsToSave.size} 2FA"
                    }
                    drivePrefs.lastSyncStatusMessage = status
                    _driveSyncMessage.value = status
                    _isDriveSyncing.value = false
                    val userMsg = if (totalCount == 0) {
                        "Vault backed up to Google Drive (Vault currently has 0 items. Add passwords or 2FA codes with '+' first, then tap Backup Now!)"
                    } else {
                        "Encrypted vault saved to Google Drive (${passwordsToSave.size} passwords, ${accountsToSave.size} TOTP accounts)!"
                    }
                    onResult(true, userMsg)
                } else {
                    val err = uploadResult.exceptionOrNull()?.message ?: "Upload failed"
                    _driveSyncMessage.value = "Upload error: $err"
                    _isDriveSyncing.value = false
                    onResult(false, "Upload to Google Drive failed: $err")
                }
            } catch (e: Exception) {
                _driveSyncMessage.value = "Error: ${e.message}"
                _isDriveSyncing.value = false
                onResult(false, "Backup error: ${e.message}")
            }
        }
    }

    fun getEncryptedVaultBytes(): ByteArray? {
        val accountId = drivePrefs.connectedAccountId ?: drivePrefs.connectedEmail ?: return null
        val pin = _lockPin.value.ifBlank { "0000" }
        val jsonPayload = UniversalBackupHandler.exportToJson(_totpAccounts.value, _passwords.value)
        return DriveCryptoManager.encryptPayload(jsonPayload, accountId, pin)
    }

    fun restoreFromEncryptedBytes(bytes: ByteArray, onResult: (Boolean, String, Int, Int) -> Unit) {
        val accountId = drivePrefs.connectedAccountId ?: drivePrefs.connectedEmail
        if (accountId.isNullOrBlank()) {
            onResult(false, "Please link your Google Account first so we can verify the encryption key.", 0, 0)
            return
        }
        val pin = _lockPin.value.ifBlank { "0000" }
        val decryptResult = DriveCryptoManager.decryptPayload(bytes, accountId, pin)
        if (decryptResult.isFailure) {
            val err = decryptResult.exceptionOrNull()?.message ?: "Decryption failed"
            onResult(false, err, 0, 0)
            return
        }
        val decryptedJson = decryptResult.getOrThrow()
        val backupData = UniversalBackupHandler.importAny(decryptedJson)
        val importedAccounts = backupData?.totpAccounts ?: emptyList()
        val importedPasswords = backupData?.passwords ?: emptyList()

        mergeAndSaveData(importedAccounts, importedPasswords)

        val status = "Restored ${importedPasswords.size} passwords & ${importedAccounts.size} TOTP accounts"
        drivePrefs.lastSyncStatusMessage = status
        _driveSyncMessage.value = status
        onResult(true, "Successfully restored and decrypted from Google Drive!", importedPasswords.size, importedAccounts.size)
    }

    fun restoreFromDriveNow(onResult: (Boolean, String, Int, Int) -> Unit) {
        val email = drivePrefs.connectedEmail
        val accountId = drivePrefs.connectedAccountId
        if (email.isNullOrBlank() || accountId.isNullOrBlank()) {
            onResult(false, "No Google Account connected.", 0, 0)
            return
        }

        val pin = _lockPin.value.ifBlank { "0000" }

        pendingDriveAction = PendingDriveAction.RESTORE

        viewModelScope.launch(Dispatchers.IO) {
            _isDriveSyncing.value = true
            _driveSyncMessage.value = "Downloading from Drive..."
            try {
                val tokenResult = GoogleDriveClient.getAccessToken(getApplication(), email)
                if (tokenResult.isFailure) {
                    val ex = tokenResult.exceptionOrNull()
                    if (ex is com.google.android.gms.auth.UserRecoverableAuthException) {
                        _recoverableAuthIntent.value = ex.intent
                        _driveSyncMessage.value = "Waiting for Google Drive permission..."
                        _isDriveSyncing.value = false
                        onResult(false, "Please grant Google Drive access permission.", 0, 0)
                        return@launch
                    }
                    val err = ex?.message ?: "Authorization failed"
                    _driveSyncMessage.value = "Auth failed: $err"
                    _isDriveSyncing.value = false
                    onResult(false, "Authorization failed: $err", 0, 0)
                    return@launch
                }
                val token = tokenResult.getOrThrow()

                val file = GoogleDriveClient.findBackupFile(token).getOrNull()
                if (file == null) {
                    _driveSyncMessage.value = "No backup file found"
                    _isDriveSyncing.value = false
                    onResult(false, "No backup found in Google Drive AppData.", 0, 0)
                    return@launch
                }

                _driveSyncMessage.value = "Decrypting vault..."
                val downloadResult = GoogleDriveClient.downloadBackup(token, file.id)
                if (downloadResult.isFailure) {
                    val err = downloadResult.exceptionOrNull()?.message ?: "Download failed"
                    _driveSyncMessage.value = "Download error: $err"
                    _isDriveSyncing.value = false
                    onResult(false, "Download failed: $err", 0, 0)
                    return@launch
                }
                val encryptedBytes = downloadResult.getOrThrow()
                pendingBackupBytesForRestore = encryptedBytes

                // First check if downloaded payload is plain text JSON or CSV (e.g. unencrypted upload or local export)
                val plainTextAttempt = try { String(encryptedBytes, Charsets.UTF_8) } catch (_: Exception) { "" }
                if (plainTextAttempt.startsWith("{") || plainTextAttempt.startsWith("[") || plainTextAttempt.contains("title,url,username")) {
                    val plainBackup = UniversalBackupHandler.importAny(plainTextAttempt)
                    if (plainBackup != null && (plainBackup.totpAccounts.isNotEmpty() || plainBackup.passwords.isNotEmpty())) {
                        mergeAndSaveData(plainBackup.totpAccounts, plainBackup.passwords)
                        val status = "Restored ${plainBackup.passwords.size} passwords & ${plainBackup.totpAccounts.size} TOTP accounts"
                        drivePrefs.lastSyncStatusMessage = status
                        _driveSyncMessage.value = status
                        _isDriveSyncing.value = false
                        pendingBackupBytesForRestore = null
                        onResult(true, "Successfully restored ${plainBackup.passwords.size} passwords & ${plainBackup.totpAccounts.size} TOTP accounts!", plainBackup.passwords.size, plainBackup.totpAccounts.size)
                        return@launch
                    }
                }

                val candidateIds = listOfNotNull(
                    email,
                    accountId,
                    email.lowercase().trim(),
                    accountId.lowercase().trim(),
                    email.substringBefore("@").lowercase().trim()
                ).filter { it.isNotBlank() }.distinct()

                val candidatePins = listOfNotNull(
                    _lockPin.value.ifBlank { null },
                    "0000"
                ).distinct()

                val decryptResult = DriveCryptoManager.decryptPayloadMulti(encryptedBytes, candidateIds, candidatePins)
                if (decryptResult.isFailure) {
                    // Decryption failed with current app PIN -> open PIN prompt dialog
                    _restorePinErrorMessage.value = null
                    _showRestorePinDialog.value = true
                    _driveSyncMessage.value = "PIN/Password needed to decrypt"
                    _isDriveSyncing.value = false
                    onResult(false, "This backup was encrypted with a Master PIN or password. Enter your PIN to decrypt and restore.", 0, 0)
                    return@launch
                }

                val decryptedJson = decryptResult.getOrThrow()
                val backupData = UniversalBackupHandler.importAny(decryptedJson)
                val importedAccounts = backupData?.totpAccounts ?: emptyList()
                val importedPasswords = backupData?.passwords ?: emptyList()
                val totalCount = importedAccounts.size + importedPasswords.size

                if (totalCount == 0) {
                    val status = "Drive backup is empty (0 items found)"
                    drivePrefs.lastSyncStatusMessage = status
                    _driveSyncMessage.value = status
                    _isDriveSyncing.value = false
                    pendingBackupBytesForRestore = null
                    onResult(true, "Cloud backup was decrypted, but contains 0 items. Please add your passwords or 2FA codes first, then tap 'Backup Now'!", 0, 0)
                    return@launch
                }

                mergeAndSaveData(importedAccounts, importedPasswords)
                pendingBackupBytesForRestore = null

                val status = "Restored ${importedPasswords.size} passwords & ${importedAccounts.size} TOTP accounts"
                drivePrefs.lastSyncStatusMessage = status
                _driveSyncMessage.value = status
                _isDriveSyncing.value = false
                onResult(true, "Successfully restored ${importedPasswords.size} passwords and ${importedAccounts.size} TOTP accounts!", importedPasswords.size, importedAccounts.size)
            } catch (e: Exception) {
                _driveSyncMessage.value = "Restore error: ${e.message}"
                _isDriveSyncing.value = false
                onResult(false, "Restore failed: ${e.message}", 0, 0)
            }
        }
    }

    fun restoreFromDriveWithPin(enteredPin: String, onResult: (Boolean, String, Int, Int) -> Unit) {
        val bytes = pendingBackupBytesForRestore
        if (bytes == null) {
            onResult(false, "No backup file in memory. Please tap Restore again.", 0, 0)
            return
        }

        val email = drivePrefs.connectedEmail.orEmpty()
        val accountId = drivePrefs.connectedAccountId.orEmpty()

        viewModelScope.launch(Dispatchers.IO) {
            _isDriveSyncing.value = true
            _driveSyncMessage.value = "Decrypting with provided PIN..."

            val candidateIds = listOfNotNull(
                email,
                accountId,
                email.lowercase().trim(),
                accountId.lowercase().trim(),
                email.substringBefore("@").lowercase().trim()
            ).filter { it.isNotBlank() }.distinct()

            val candidatePins = listOf(
                enteredPin.trim(),
                enteredPin,
                enteredPin.ifBlank { "0000" }
            ).distinct()

            val decryptResult = DriveCryptoManager.decryptPayloadMulti(bytes, candidateIds, candidatePins)
            if (decryptResult.isFailure) {
                withContext(Dispatchers.Main) {
                    _restorePinErrorMessage.value = "Incorrect PIN or password for this backup. Please try again."
                    _isDriveSyncing.value = false
                    _driveSyncMessage.value = "Incorrect PIN"
                    onResult(false, "Incorrect PIN or password. Please check and try again.", 0, 0)
                }
                return@launch
            }

            val decryptedJson = decryptResult.getOrThrow()
            val backupData = UniversalBackupHandler.importAny(decryptedJson)
            val importedAccounts = backupData?.totpAccounts ?: emptyList()
            val importedPasswords = backupData?.passwords ?: emptyList()

            mergeAndSaveData(importedAccounts, importedPasswords)

            // If app had no PIN set (fresh reinstall), set the entered PIN as the app PIN!
            if (_lockPin.value.isBlank()) {
                _lockPin.value = enteredPin.trim()
                prefs.edit().putString("lock_pin", enteredPin.trim()).apply()
            } else if (_lockPin.value != enteredPin.trim()) {
                // If app already had a new PIN set, keep local PIN and update cloud backup so they match!
                backupToDriveNow { _, _ -> }
            }

            _showRestorePinDialog.value = false
            _restorePinErrorMessage.value = null
            pendingBackupBytesForRestore = null

            val status = "Restored ${importedPasswords.size} passwords & ${importedAccounts.size} TOTP accounts"
            drivePrefs.lastSyncStatusMessage = status
            _driveSyncMessage.value = status
            _isDriveSyncing.value = false

            withContext(Dispatchers.Main) {
                onResult(true, "Successfully unlocked and restored your vault!", importedPasswords.size, importedAccounts.size)
            }
        }
    }

    private fun startTimer() {
        viewModelScope.launch {
            while (true) {
                _timeRemaining.value = TotpGenerator.getTimeRemaining()
                delay(1000)
            }
        }
    }
}