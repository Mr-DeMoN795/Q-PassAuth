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
import com.example.athu.util.FileManager
import com.example.athu.util.PasswordGenerator
import com.example.athu.util.TotpGenerator
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AuthViewModel(application: Application) : AndroidViewModel(application) {
    private val csvStorage = CsvStorage(application)
    private val backupManager = BackupManager(application)
    private val fileManager = FileManager(application)
    private val prefs: SharedPreferences = application.getSharedPreferences("q_passauth_prefs", Context.MODE_PRIVATE)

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
        val demoAccountNames = setOf("Instagram", "no.ip", "Discord", "visa", "Amazon")
        val demoPasswordTitles = setOf("MadfooatCom.dreamtechs.com", "account.riotgames.com", "accounts.bethesda.net")

        // Load existing stored entries and ensure any virtual/demo entries are purged
        val loadedAccounts = csvStorage.loadTotpAccounts().filterNot { it.accountName in demoAccountNames }
        val loadedPasswords = csvStorage.loadPasswords().filterNot { it.title in demoPasswordTitles }

        _totpAccounts.value = loadedAccounts
        _passwords.value = loadedPasswords
        saveData()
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

    // Security & App Lock
    fun setLockPin(pin: String) {
        _lockPin.value = pin
        prefs.edit().putString("lock_pin", pin).apply()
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

    // Backup & Restore
    fun exportToJson(): String = backupManager.exportToJson(_totpAccounts.value, _passwords.value)
    fun exportToCsv(): String = backupManager.exportToCsv(_totpAccounts.value, _passwords.value)

    fun importFromJson(jsonData: String): Boolean {
        return try {
            val backupData = backupManager.importFromJson(jsonData)
            if (backupData != null) {
                mergeAndSaveData(backupData.totpAccounts, backupData.passwords)
            } else {
                false
            }
        } catch (e: Exception) {
            false
        }
    }

    fun importFromCsv(csvData: String): Boolean {
        return try {
            val lines = csvData.trim().split("\n")
            if (lines.size < 2) return false

            val totpAccounts = mutableListOf<TotpAccount>()
            val passwords = mutableListOf<PasswordEntry>()
            var currentSection = ""

            for (line in lines) {
                val trimmed = line.trim()
                when {
                    trimmed.contains("TOTP Accounts") -> currentSection = "TOTP"
                    trimmed.contains("Passwords") -> currentSection = "PASSWORDS"
                    trimmed.startsWith("id,") -> continue
                    currentSection == "TOTP" && trimmed.contains(",") -> {
                        val parts = trimmed.split(",")
                        if (parts.size >= 4) {
                            totpAccounts.add(
                                TotpAccount(
                                    id = parts[0].trim(),
                                    accountName = parts[1].trim(),
                                    secretKey = parts[2].trim(),
                                    issuer = parts[3].trim()
                                )
                            )
                        }
                    }
                    currentSection == "PASSWORDS" && trimmed.contains(",") -> {
                        val parts = trimmed.split(",")
                        if (parts.size >= 4) {
                            passwords.add(
                                PasswordEntry(
                                    id = parts[0].trim(),
                                    title = parts[1].trim(),
                                    username = parts[2].trim(),
                                    password = parts[3].trim(),
                                    url = if (parts.size > 4) parts[4].trim() else "",
                                    notes = if (parts.size > 5) parts[5].trim() else "",
                                    category = if (parts.size > 6) parts[6].trim() else "Imported"
                                )
                            )
                        }
                    }
                }
            }
            mergeAndSaveData(totpAccounts, passwords)
        } catch (e: Exception) {
            false
        }
    }

    private fun mergeAndSaveData(newAccounts: List<TotpAccount>, newPasswords: List<PasswordEntry>): Boolean {
        val existingAccounts = _totpAccounts.value.toMutableList()
        val existingPasswords = _passwords.value.toMutableList()

        newAccounts.forEach { newAcc ->
            if (!existingAccounts.any { it.accountName.equals(newAcc.accountName, ignoreCase = true) }) {
                existingAccounts.add(newAcc)
            }
        }

        newPasswords.forEach { newPass ->
            if (!existingPasswords.any { it.title.equals(newPass.title, ignoreCase = true) && it.username == newPass.username }) {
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
        val filename = "q_passauth_backup_$timestamp.$format"
        val mimeType = when (format) {
            "json" -> "application/json"
            "csv" -> "text/csv"
            else -> "text/plain"
        }
        return fileManager.createFileIntent(filename, mimeType)
    }

    fun createImportIntent(): android.content.Intent {
        return fileManager.openFileIntent("*/*")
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