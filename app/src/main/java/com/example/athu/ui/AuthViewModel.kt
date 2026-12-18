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

    private val _driveStatusIsError = MutableStateFlow(false)
    val driveStatusIsError: StateFlow<Boolean> = _driveStatusIsError.asStateFlow()

    private val _recoverableAuthIntent = MutableStateFlow<android.content.Intent?>(null)
    val recoverableAuthIntent: StateFlow<android.content.Intent?> = _recoverableAuthIntent.asStateFlow()

    private val _recoverablePendingIntent = MutableStateFlow<android.app.PendingIntent?>(null)
    val recoverablePendingIntent: StateFlow<android.app.PendingIntent?> = _recoverablePendingIntent.asStateFlow()

    enum class PendingDriveAction { NONE, BACKUP, RESTORE }
    var pendingDriveAction: PendingDriveAction = PendingDriveAction.NONE

    fun clearRecoverableAuthIntent() {
        _recoverableAuthIntent.value = null
    }

    fun clearRecoverablePendingIntent() {
        _recoverablePendingIntent.value = null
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
        if (_isLockScreenEnabled.value && _lockPin.value.isEmpty()) {
            _isLockScreenEnabled.value = false
            prefs.edit().putBoolean("lock_screen_enabled", false).apply()
        } else if (_isLockScreenEnabled.value && _lockPin.value.isNotEmpty()) {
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
        prefs.edit()
            .putString("lock_pin", pin)
            .putBoolean("lock_screen_enabled", _isLockScreenEnabled.value)
            .apply()
        _showPinSetupDialog.value = false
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
        if (enabled && _lockPin.value.isEmpty()) {
            _isLockScreenEnabled.value = true
            _showPinSetupDialog.value = true
        } else {
            _isLockScreenEnabled.value = enabled
            prefs.edit().putBoolean("lock_screen_enabled", enabled).apply()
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
        if (_lockPin.value.isEmpty() && _isLockScreenEnabled.value) {
            _isLockScreenEnabled.value = false
            prefs.edit().putBoolean("lock_screen_enabled", false).apply()
        }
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

    fun setAuthInProgress(active: Boolean, message: String? = null) {
        _isDriveSyncing.value = active
        if (active) {
            _driveStatusIsError.value = false
        }
        if (message != null) {
            _driveSyncMessage.value = message
        }
    }

    fun onGoogleAccountConnected(email: String, accountId: String, displayName: String?, photoUrl: String? = null) {
        val cleanEmail = email.trim()
        drivePrefs.isDriveBackupEnabled = true
        drivePrefs.connectedEmail = cleanEmail
        drivePrefs.connectedAccountId = accountId.trim().ifBlank { cleanEmail }
        drivePrefs.connectedDisplayName = displayName
        drivePrefs.connectedPhotoUrl = photoUrl
        _isDriveSyncing.value = false
        _isDriveConnected.value = true
        _connectedDriveEmail.value = cleanEmail
        _connectedDriveDisplayName.value = displayName
        _connectedDrivePhotoUrl.value = photoUrl
        _driveStatusIsError.value = false
        val msg = "Connected as $cleanEmail"
        drivePrefs.lastSyncStatusMessage = msg
        _driveSyncMessage.value = msg
        DriveBackupWorker.schedule(getApplication(), drivePrefs.backupFrequency)
    }

    /**
     * Checks Drive access silently without launching another popup loop right after sign-in.
     * If permission hasn't been granted yet, Backup Now / Restore will request it once when tapped.
     */
    fun verifyDriveAccessAfterSignIn() {
        val email = drivePrefs.connectedEmail ?: return
        pendingDriveAction = PendingDriveAction.NONE
        viewModelScope.launch(Dispatchers.IO) {
            val token = GoogleDriveClient.trySilentAccessToken(getApplication(), email)
            if (!token.isNullOrBlank()) {
                val msg = "Google Drive connected & authorized"
                drivePrefs.lastSyncStatusMessage = msg
                _driveStatusIsError.value = false
                _driveSyncMessage.value = msg
            } else {
                val msg = "Linked $email — tap Backup Now or Restore to grant Drive access"
                drivePrefs.lastSyncStatusMessage = msg
                _driveStatusIsError.value = false
                _driveSyncMessage.value = msg
            }
        }
    }

    fun onDriveConsentGranted() {
        _isDriveSyncing.value = false
        _driveStatusIsError.value = false
        val msg = "Google Drive authorized & ready"
        drivePrefs.lastSyncStatusMessage = msg
        _driveSyncMessage.value = msg
    }

    fun onDriveConsentDenied(reason: String? = null) {
        _isDriveSyncing.value = false
        pendingDriveAction = PendingDriveAction.NONE
        _driveStatusIsError.value = true
        _driveSyncMessage.value = reason ?: "Google Drive permission was cancelled."
    }

    fun setDriveErrorMessage(message: String) {
        _isDriveSyncing.value = false
        pendingDriveAction = PendingDriveAction.NONE
        _driveStatusIsError.value = true
        _driveSyncMessage.value = message
    }

    fun disconnectGoogleDrive() {
        val prevEmail = drivePrefs.connectedEmail
        drivePrefs.clear()
        _isDriveConnected.value = false
        _connectedDriveEmail.value = null
        _connectedDriveDisplayName.value = null
        _connectedDrivePhotoUrl.value = null
        _lastDriveBackupTime.value = 0L
        _driveStatusIsError.value = false
        _driveSyncMessage.value = "Google Drive disconnected"
        DriveBackupWorker.schedule(getApplication(), DriveBackupFrequency.OFF)
        viewModelScope.launch(Dispatchers.IO) {
            GoogleDriveClient.invalidateToken(getApplication(), prevEmail, null)
        }
    }

    fun setDriveBackupFrequency(freq: DriveBackupFrequency) {
        drivePrefs.backupFrequency = freq
        _driveBackupFrequency.value = freq
        DriveBackupWorker.schedule(getApplication(), freq)
    }

    fun backupToDriveNow(onResult: (Boolean, String) -> Unit) {
        val email = drivePrefs.connectedEmail
        if (email.isNullOrBlank()) {
            onResult(false, "Please sign in with a Google Account first.")
            return
        }

        val accountsToSave = _totpAccounts.value
        val passwordsToSave = _passwords.value
        val totalCount = accountsToSave.size + passwordsToSave.size

        pendingDriveAction = PendingDriveAction.BACKUP

        viewModelScope.launch(Dispatchers.IO) {
            _isDriveSyncing.value = true
            _driveStatusIsError.value = false
            _driveSyncMessage.value = "Preparing $totalCount vault items..."
            try {
                val jsonPayload = UniversalBackupHandler.exportToJson(accountsToSave, passwordsToSave)
                val jsonBytes = jsonPayload.toByteArray(Charsets.UTF_8)

                val tokenResult = GoogleDriveClient.getAccessToken(getApplication(), email)
                if (tokenResult.isFailure) {
                    handleTokenFailure(tokenResult.exceptionOrNull(), onResult)
                    return@launch
                }
                var token = tokenResult.getOrThrow()

                _driveSyncMessage.value = "Checking Google Drive..."
                var findResult = GoogleDriveClient.findBackupFile(token)
                if (findResult.isUnauthorizedError()) {
                    GoogleDriveClient.invalidateToken(getApplication(), email, token)
                    val retryRes = GoogleDriveClient.getAccessToken(getApplication(), email)
                    if (retryRes.isFailure) {
                        handleTokenFailure(retryRes.exceptionOrNull(), onResult)
                        return@launch
                    }
                    token = retryRes.getOrThrow()
                    findResult = GoogleDriveClient.findBackupFile(token)
                }

                if (findResult.isFailure) {
                    val err = findResult.exceptionOrNull()?.message ?: "Unable to reach Google Drive"
                    _driveStatusIsError.value = true
                    _driveSyncMessage.value = err
                    _isDriveSyncing.value = false
                    onResult(false, "Google Drive error: $err")
                    return@launch
                }

                val existingFile = findResult.getOrNull()

                // SAFETY: Do not overwrite a non-empty cloud backup with an empty local vault
                if (totalCount == 0 && existingFile != null && existingFile.sizeBytes > 50) {
                    _driveStatusIsError.value = false
                    _driveSyncMessage.value = "Existing cloud backup preserved"
                    _isDriveSyncing.value = false
                    onResult(true, "A backup already exists on your Google Drive. An empty vault will not overwrite it. Tap 'Restore' to load your saved data!")
                    return@launch
                }

                _driveSyncMessage.value = "Uploading backup to Google Drive..."
                val targetFileId = if (existingFile?.name == GoogleDriveClient.BACKUP_FILENAME) existingFile.id else null
                var uploadResult = GoogleDriveClient.uploadBackup(token, jsonBytes, targetFileId)
                if (uploadResult.isUnauthorizedError()) {
                    GoogleDriveClient.invalidateToken(getApplication(), email, token)
                    val retryRes = GoogleDriveClient.getAccessToken(getApplication(), email)
                    if (retryRes.isSuccess) {
                        token = retryRes.getOrThrow()
                        uploadResult = GoogleDriveClient.uploadBackup(token, jsonBytes, targetFileId)
                    }
                }

                if (uploadResult.isSuccess) {
                    if (existingFile != null && existingFile.name == GoogleDriveClient.LEGACY_BACKUP_FILENAME) {
                        GoogleDriveClient.deleteFile(token, existingFile.id)
                    }
                    val now = System.currentTimeMillis()
                    drivePrefs.lastBackupTimeMillis = now
                    _lastDriveBackupTime.value = now
                    val status = if (totalCount == 0) {
                        "Backed up (0 items)"
                    } else {
                        "Backed up ${passwordsToSave.size} passwords, ${accountsToSave.size} 2FA"
                    }
                    drivePrefs.lastSyncStatusMessage = status
                    _driveStatusIsError.value = false
                    _driveSyncMessage.value = status
                    _isDriveSyncing.value = false
                    pendingDriveAction = PendingDriveAction.NONE
                    val userMsg = if (totalCount == 0) {
                        "Vault backed up to Google Drive (Vault currently has 0 items)."
                    } else {
                        "Backed up ${passwordsToSave.size} passwords and ${accountsToSave.size} 2FA codes to Google Drive!"
                    }
                    onResult(true, userMsg)
                } else {
                    val err = uploadResult.exceptionOrNull()?.message ?: "Upload failed"
                    _driveStatusIsError.value = true
                    _driveSyncMessage.value = "Upload error: $err"
                    _isDriveSyncing.value = false
                    onResult(false, "Upload to Google Drive failed: $err")
                }
            } catch (e: Exception) {
                _driveStatusIsError.value = true
                _driveSyncMessage.value = "Backup error: ${e.message}"
                _isDriveSyncing.value = false
                onResult(false, "Backup error: ${e.message}")
            }
        }
    }

    fun restoreFromDriveNow(onResult: (Boolean, String, Int, Int) -> Unit) {
        val email = drivePrefs.connectedEmail
        val accountId = drivePrefs.connectedAccountId ?: email
        if (email.isNullOrBlank()) {
            onResult(false, "Please sign in with a Google Account first.", 0, 0)
            return
        }

        pendingDriveAction = PendingDriveAction.RESTORE

        viewModelScope.launch(Dispatchers.IO) {
            _isDriveSyncing.value = true
            _driveStatusIsError.value = false
            _driveSyncMessage.value = "Connecting to Google Drive..."
            try {
                val tokenResult = GoogleDriveClient.getAccessToken(getApplication(), email)
                if (tokenResult.isFailure) {
                    handleTokenFailure(tokenResult.exceptionOrNull()) { ok, msg ->
                        onResult(ok, msg, 0, 0)
                    }
                    return@launch
                }
                var token = tokenResult.getOrThrow()

                _driveSyncMessage.value = "Looking for backup..."
                var findResult = GoogleDriveClient.findBackupFile(token)
                if (findResult.isUnauthorizedError()) {
                    GoogleDriveClient.invalidateToken(getApplication(), email, token)
                    val retryRes = GoogleDriveClient.getAccessToken(getApplication(), email)
                    if (retryRes.isFailure) {
                        handleTokenFailure(retryRes.exceptionOrNull()) { ok, msg ->
                            onResult(ok, msg, 0, 0)
                        }
                        return@launch
                    }
                    token = retryRes.getOrThrow()
                    findResult = GoogleDriveClient.findBackupFile(token)
                }

                if (findResult.isFailure) {
                    val err = findResult.exceptionOrNull()?.message ?: "Drive query failed"
                    _driveStatusIsError.value = true
                    _driveSyncMessage.value = err
                    _isDriveSyncing.value = false
                    onResult(false, "Google Drive error: $err", 0, 0)
                    return@launch
                }

                val file = findResult.getOrNull()
                if (file == null) {
                    _driveStatusIsError.value = false
                    _driveSyncMessage.value = "No backup file found in Drive"
                    _isDriveSyncing.value = false
                    pendingDriveAction = PendingDriveAction.NONE
                    onResult(false, "No backup found in Google Drive AppData.", 0, 0)
                    return@launch
                }

                _driveSyncMessage.value = "Downloading backup..."
                val downloadResult = GoogleDriveClient.downloadBackup(token, file.id)
                if (downloadResult.isFailure) {
                    val err = downloadResult.exceptionOrNull()?.message ?: "Download failed"
                    _driveStatusIsError.value = true
                    _driveSyncMessage.value = "Download error: $err"
                    _isDriveSyncing.value = false
                    onResult(false, "Download failed: $err", 0, 0)
                    return@launch
                }
                val downloadedBytes = downloadResult.getOrThrow()

                // 1. Standard unlocked JSON / CSV backup
                val isLegacyLockedFile = downloadedBytes.size >= 4 &&
                    String(downloadedBytes.copyOfRange(0, 4), Charsets.US_ASCII) == "QENC"

                if (!isLegacyLockedFile) {
                    val plainText = try { String(downloadedBytes, Charsets.UTF_8) } catch (_: Exception) { "" }
                    val backupData = UniversalBackupHandler.importAny(plainText)
                    val importedAccounts = backupData?.totpAccounts ?: emptyList()
                    val importedPasswords = backupData?.passwords ?: emptyList()
                    val totalCount = importedAccounts.size + importedPasswords.size

                    if (totalCount == 0 && plainText.contains("totpAccounts") && plainText.contains("passwords")) {
                        val status = "Drive backup is empty (0 items)"
                        drivePrefs.lastSyncStatusMessage = status
                        _driveStatusIsError.value = false
                        _driveSyncMessage.value = status
                        _isDriveSyncing.value = false
                        pendingBackupBytesForRestore = null
                        pendingDriveAction = PendingDriveAction.NONE
                        onResult(true, "Backup downloaded, but it contains 0 items.", 0, 0)
                        return@launch
                    }

                    if (totalCount > 0) {
                        mergeAndSaveData(importedAccounts, importedPasswords)
                        pendingBackupBytesForRestore = null
                        pendingDriveAction = PendingDriveAction.NONE
                        val status = "Restored ${importedPasswords.size} passwords & ${importedAccounts.size} 2FA"
                        drivePrefs.lastSyncStatusMessage = status
                        _driveStatusIsError.value = false
                        _driveSyncMessage.value = status
                        _isDriveSyncing.value = false
                        onResult(
                            true,
                            "Restored ${importedPasswords.size} passwords and ${importedAccounts.size} TOTP accounts from Google Drive!",
                            importedPasswords.size,
                            importedAccounts.size
                        )
                        return@launch
                    } else {
                        _driveStatusIsError.value = true
                        _driveSyncMessage.value = "Unrecognized backup format"
                        _isDriveSyncing.value = false
                        onResult(false, "Backup file could not be parsed.", 0, 0)
                        return@launch
                    }
                }

                // 2. Legacy encrypted file recovery fallback (only for older vault_backup.enc files)
                pendingBackupBytesForRestore = downloadedBytes
                val candidateIds = listOfNotNull(
                    email,
                    accountId,
                    email.lowercase().trim(),
                    accountId?.lowercase()?.trim(),
                    email.substringBefore("@").lowercase().trim()
                ).filter { it.isNotBlank() }.distinct()

                val candidatePins = listOfNotNull(
                    _lockPin.value.ifBlank { null },
                    "0000"
                ).distinct()

                val decryptResult = DriveCryptoManager.decryptPayloadMulti(downloadedBytes, candidateIds, candidatePins)
                if (decryptResult.isFailure) {
                    _restorePinErrorMessage.value = null
                    _showRestorePinDialog.value = true
                    _driveStatusIsError.value = false
                    _driveSyncMessage.value = "Legacy backup requires old PIN"
                    _isDriveSyncing.value = false
                    onResult(false, "Legacy encrypted backup detected. Enter its PIN to unlock and restore.", 0, 0)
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
                    _driveStatusIsError.value = false
                    _driveSyncMessage.value = status
                    _isDriveSyncing.value = false
                    pendingBackupBytesForRestore = null
                    pendingDriveAction = PendingDriveAction.NONE
                    onResult(true, "Cloud backup contains 0 items.", 0, 0)
                    return@launch
                }

                mergeAndSaveData(importedAccounts, importedPasswords)
                pendingBackupBytesForRestore = null
                pendingDriveAction = PendingDriveAction.NONE

                val status = "Restored ${importedPasswords.size} passwords & ${importedAccounts.size} 2FA"
                drivePrefs.lastSyncStatusMessage = status
                _driveStatusIsError.value = false
                _driveSyncMessage.value = status
                _isDriveSyncing.value = false
                onResult(true, "Successfully restored ${importedPasswords.size} passwords and ${importedAccounts.size} TOTP accounts!", importedPasswords.size, importedAccounts.size)
            } catch (e: Exception) {
                _driveStatusIsError.value = true
                _driveSyncMessage.value = "Restore error: ${e.message}"
                _isDriveSyncing.value = false
                onResult(false, "Restore failed: ${e.message}", 0, 0)
            }
        }
    }

    private fun <T> Result<T>.isUnauthorizedError(): Boolean {
        val ex = exceptionOrNull()
        return ex is GoogleDriveClient.DriveHttpException && ex.statusCode == 401
    }

    private fun handleTokenFailure(ex: Throwable?, onResult: (Boolean, String) -> Unit) {
        when (ex) {
            is com.google.android.gms.auth.UserRecoverableAuthException -> {
                _recoverableAuthIntent.value = ex.intent
                _driveStatusIsError.value = false
                _driveSyncMessage.value = "Waiting for Google Drive permission..."
                _isDriveSyncing.value = false
                onResult(false, "Please grant Google Drive access permission.")
            }
            is GoogleDriveClient.PendingIntentAuthException -> {
                _recoverablePendingIntent.value = ex.pendingIntent
                _driveStatusIsError.value = false
                _driveSyncMessage.value = "Waiting for Google Drive permission..."
                _isDriveSyncing.value = false
                onResult(false, "Please grant Google Drive access permission.")
            }
            else -> {
                val info = GoogleDriveClient.formatAuthException(getApplication(), ex)
                pendingDriveAction = PendingDriveAction.NONE
                _driveStatusIsError.value = true
                _driveSyncMessage.value = info.userMessage
                _isDriveSyncing.value = false
                onResult(false, info.userMessage)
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
            _driveSyncMessage.value = "Unlocking legacy backup..."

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
                    _restorePinErrorMessage.value = "Incorrect PIN or password for this legacy backup. Please try again."
                    _driveStatusIsError.value = true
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

            _showRestorePinDialog.value = false
            _restorePinErrorMessage.value = null
            pendingBackupBytesForRestore = null
            pendingDriveAction = PendingDriveAction.NONE

            val status = "Restored ${importedPasswords.size} passwords & ${importedAccounts.size} 2FA"
            drivePrefs.lastSyncStatusMessage = status
            _driveStatusIsError.value = false
            _driveSyncMessage.value = status
            _isDriveSyncing.value = false

            withContext(Dispatchers.Main) {
                onResult(true, "Successfully restored your vault!", importedPasswords.size, importedAccounts.size)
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