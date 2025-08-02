package com.example.athu.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.athu.data.TotpAccount
import com.example.athu.data.PasswordEntry
import com.example.athu.util.CsvStorage
import com.example.athu.util.TotpGenerator
import com.example.athu.util.PasswordGenerator
import com.example.athu.util.BackupManager
import com.example.athu.util.FileManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

class AuthViewModel(application: Application) : AndroidViewModel(application) {
    private val csvStorage = CsvStorage(application)
    private val backupManager = BackupManager(application)
    private val fileManager = FileManager(application)
    
    // TOTP Accounts
    private val _totpAccounts = MutableStateFlow<List<TotpAccount>>(emptyList())
    val totpAccounts: StateFlow<List<TotpAccount>> = _totpAccounts.asStateFlow()
    
    // Passwords
    private val _passwords = MutableStateFlow<List<PasswordEntry>>(emptyList())
    val passwords: StateFlow<List<PasswordEntry>> = _passwords.asStateFlow()
    
    // UI State
    private val _timeRemaining = MutableStateFlow(30L)
    val timeRemaining: StateFlow<Long> = _timeRemaining.asStateFlow()
    
    private val _showAddTotpDialog = MutableStateFlow(false)
    val showAddTotpDialog: StateFlow<Boolean> = _showAddTotpDialog.asStateFlow()
    
    private val _showAddPasswordDialog = MutableStateFlow(false)
    val showAddPasswordDialog: StateFlow<Boolean> = _showAddPasswordDialog.asStateFlow()
    
    private val _showBackupDialog = MutableStateFlow(false)
    val showBackupDialog: StateFlow<Boolean> = _showBackupDialog.asStateFlow()
    
    private val _showPasswordGenerator = MutableStateFlow(false)
    val showPasswordGenerator: StateFlow<Boolean> = _showPasswordGenerator.asStateFlow()
    
    private val _currentTab = MutableStateFlow(0) // 0 = TOTP, 1 = Passwords
    val currentTab: StateFlow<Int> = _currentTab.asStateFlow()
    
    private val _generatedPassword = MutableStateFlow("")
    val generatedPassword: StateFlow<String> = _generatedPassword.asStateFlow()
    
    init {
        loadData()
        startTimer()
    }
    
    private fun loadData() {
        _totpAccounts.value = csvStorage.loadTotpAccounts()
        _passwords.value = csvStorage.loadPasswords()
    }
    
    private fun saveData() {
        csvStorage.saveTotpAccounts(_totpAccounts.value)
        csvStorage.savePasswords(_passwords.value)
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
    
    fun deleteTotpAccount(account: TotpAccount) {
        _totpAccounts.value = _totpAccounts.value.filter { it.id != account.id }
        saveData()
    }
    
    fun updateTotpAccount(account: TotpAccount) {
        val updatedAccount = account.copy(lastModified = System.currentTimeMillis())
        _totpAccounts.value = _totpAccounts.value.map { 
            if (it.id == account.id) updatedAccount else it 
        }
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
    
    fun deletePassword(password: PasswordEntry) {
        _passwords.value = _passwords.value.filter { it.id != password.id }
        saveData()
    }
    
    fun updatePassword(password: PasswordEntry) {
        val updatedPassword = password.copy(lastModified = System.currentTimeMillis())
        _passwords.value = _passwords.value.map { 
            if (it.id == password.id) updatedPassword else it 
        }
        saveData()
    }
    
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
    
    // Backup and Restore
    fun exportToJson(): String {
        return backupManager.exportToJson(_totpAccounts.value, _passwords.value)
    }
    
    fun exportToCsv(): String {
        return backupManager.exportToCsv(_totpAccounts.value, _passwords.value)
    }
    
    fun importFromJson(jsonData: String): Boolean {
        try {
            println("JSON Import: Starting universal JSON import")
            
            // First try app's own format
            val backupData = backupManager.importFromJson(jsonData)
            if (backupData != null) {
                println("JSON Import: Detected app's own format")
                return mergeAndSaveData(backupData.totpAccounts, backupData.passwords, "App Format JSON")
            }
            
            // Try browser password manager formats
            return tryBrowserPasswordJson(jsonData)
            
        } catch (e: Exception) {
            println("JSON Import: Error: ${e.message}")
            e.printStackTrace()
            return false
        }
    }
    
    private fun tryBrowserPasswordJson(jsonData: String): Boolean {
        try {
            // Try to parse as generic JSON and look for common patterns
            val json = org.json.JSONObject(jsonData)
            val passwords = mutableListOf<PasswordEntry>()
            
            // Check if it's a list of passwords
            if (json.has("logins") || json.has("passwords") || json.has("entries")) {
                val entries = json.optJSONArray("logins") ?: 
                             json.optJSONArray("passwords") ?: 
                             json.optJSONArray("entries")
                
                if (entries != null) {
                    for (i in 0 until entries.length()) {
                        val entry = entries.getJSONObject(i)
                        val password = parseBrowserPasswordEntry(entry)
                        if (password != null) {
                            passwords.add(password)
                        }
                    }
                }
            }
            // Check if it's a direct array
            else if (jsonData.trim().startsWith("[")) {
                val array = org.json.JSONArray(jsonData)
                for (i in 0 until array.length()) {
                    val entry = array.getJSONObject(i)
                    val password = parseBrowserPasswordEntry(entry)
                    if (password != null) {
                        passwords.add(password)
                    }
                }
            }
            // Check if it's a single password entry
            else {
                val password = parseBrowserPasswordEntry(json)
                if (password != null) {
                    passwords.add(password)
                }
            }
            
            if (passwords.isNotEmpty()) {
                return mergeAndSaveData(emptyList(), passwords, "Browser Password JSON")
            }
            
            println("JSON Import: No recognizable password format found")
            return false
            
        } catch (e: Exception) {
            println("JSON Import: Browser format parsing failed: ${e.message}")
            return false
        }
    }
    
    private fun parseBrowserPasswordEntry(entry: org.json.JSONObject): PasswordEntry? {
        try {
            // Try common field names used by password managers
            val title = entry.optString("name", "")
                .ifEmpty { entry.optString("title", "") }
                .ifEmpty { entry.optString("website", "") }
                .ifEmpty { entry.optString("site", "") }
                .ifEmpty { entry.optString("url", "") }
            
            val username = entry.optString("username", "")
                .ifEmpty { entry.optString("login", "") }
                .ifEmpty { entry.optString("user", "") }
                .ifEmpty { entry.optString("email", "") }
            
            val password = entry.optString("password", "")
                .ifEmpty { entry.optString("pass", "") }
            
            val url = entry.optString("url", "")
                .ifEmpty { entry.optString("website", "") }
                .ifEmpty { entry.optString("site", "") }
                .ifEmpty { entry.optString("address", "") }
            
            val notes = entry.optString("notes", "")
                .ifEmpty { entry.optString("comment", "") }
                .ifEmpty { entry.optString("description", "") }
            
            if (title.isNotEmpty() && (username.isNotEmpty() || password.isNotEmpty())) {
                return PasswordEntry(
                    title = title,
                    username = username,
                    password = password,
                    url = url,
                    notes = notes,
                    category = "Imported"
                )
            }
            
            return null
        } catch (e: Exception) {
            println("JSON Import: Error parsing password entry: ${e.message}")
            return null
        }
    }
    
    fun importFromCsv(csvData: String): Boolean {
        try {
            println("CSV Import: Starting universal CSV import")
            val lines = csvData.trim().split("\n")
            if (lines.size < 2) {
                println("CSV Import: Not enough lines")
                return false
            }
            
            val totpAccounts = mutableListOf<TotpAccount>()
            val passwords = mutableListOf<PasswordEntry>()
            
            // First, try to detect the format
            val firstLine = lines[0].trim().lowercase()
            println("CSV Import: First line: $firstLine")
            
            when {
                // App's own format
                firstLine.contains("totp accounts") -> {
                    println("CSV Import: Detected app's own format")
                    return importAppFormatCsv(csvData)
                }
                // Microsoft Edge format (common headers)
                firstLine.contains("name") || firstLine.contains("url") || firstLine.contains("username") || 
                firstLine.contains("password") || firstLine.contains("login") -> {
                    println("CSV Import: Detected browser password format")
                    return importBrowserPasswordCsv(csvData)
                }
                // Generic CSV with comma separation
                firstLine.contains(",") -> {
                    println("CSV Import: Detected generic CSV format")
                    return importGenericCsv(csvData)
                }
                else -> {
                    println("CSV Import: Unknown format, trying generic parser")
                    return importGenericCsv(csvData)
                }
            }
        } catch (e: Exception) {
            println("CSV Import: General error: ${e.message}")
            e.printStackTrace()
            return false
        }
    }
    
    private fun importAppFormatCsv(csvData: String): Boolean {
        try {
            val lines = csvData.trim().split("\n")
            val totpAccounts = mutableListOf<TotpAccount>()
            val passwords = mutableListOf<PasswordEntry>()
            
            var currentSection = ""
            var lineIndex = 0
            
            for (line in lines) {
                lineIndex++
                val trimmedLine = line.trim()
                
                when {
                    trimmedLine.contains("TOTP Accounts") -> {
                        currentSection = "TOTP"
                        println("CSV Import: Found TOTP section")
                    }
                    trimmedLine.contains("Passwords") -> {
                        currentSection = "PASSWORDS"
                        println("CSV Import: Found Passwords section")
                    }
                    trimmedLine.startsWith("id,") -> {
                        println("CSV Import: Skipping header line")
                        continue
                    }
                    currentSection == "TOTP" && trimmedLine.contains(",") -> {
                        try {
                            val parts = trimmedLine.split(",")
                            if (parts.size >= 9) {
                                val account = TotpAccount(
                                    id = parts[0].trim(),
                                    accountName = parts[1].trim(),
                                    secretKey = parts[2].trim(),
                                    issuer = parts[3].trim(),
                                    username = parts[4].trim(),
                                    password = parts[5].trim(),
                                    notes = parts[6].trim(),
                                    createdAt = parts[7].trim().toLongOrNull() ?: System.currentTimeMillis(),
                                    lastModified = parts[8].trim().toLongOrNull() ?: System.currentTimeMillis()
                                )
                                totpAccounts.add(account)
                                println("CSV Import: Added TOTP account: ${account.accountName}")
                            }
                        } catch (e: Exception) {
                            println("CSV Import: Error parsing TOTP line $lineIndex: ${e.message}")
                        }
                    }
                    currentSection == "PASSWORDS" && trimmedLine.contains(",") -> {
                        try {
                            val parts = trimmedLine.split(",")
                            if (parts.size >= 9) {
                                val password = PasswordEntry(
                                    id = parts[0].trim(),
                                    title = parts[1].trim(),
                                    username = parts[2].trim(),
                                    password = parts[3].trim(),
                                    url = parts[4].trim(),
                                    notes = parts[5].trim(),
                                    category = parts[6].trim(),
                                    createdAt = parts[7].trim().toLongOrNull() ?: System.currentTimeMillis(),
                                    lastModified = parts[8].trim().toLongOrNull() ?: System.currentTimeMillis()
                                )
                                passwords.add(password)
                                println("CSV Import: Added password: ${password.title}")
                            }
                        } catch (e: Exception) {
                            println("CSV Import: Error parsing password line $lineIndex: ${e.message}")
                        }
                    }
                }
            }
            
            return mergeAndSaveData(totpAccounts, passwords, "App Format CSV")
        } catch (e: Exception) {
            println("CSV Import: App format error: ${e.message}")
            return false
        }
    }
    
    private fun importBrowserPasswordCsv(csvData: String): Boolean {
        try {
            val lines = csvData.trim().split("\n")
            if (lines.size < 2) return false
            
            val headers = lines[0].split(",").map { it.trim().lowercase() }
            println("CSV Import: Browser headers: $headers")
            
            val passwords = mutableListOf<PasswordEntry>()
            
            for (i in 1 until lines.size) {
                val line = lines[i].trim()
                if (line.isEmpty()) continue
                
                try {
                    val parts = line.split(",")
                    if (parts.size < 3) continue
                    
                    // Map common browser CSV headers to our format
                    val title = getValueByHeader(parts, headers, listOf("name", "title", "website", "site"))
                    val username = getValueByHeader(parts, headers, listOf("username", "login", "user", "email"))
                    val password = getValueByHeader(parts, headers, listOf("password", "pass"))
                    val url = getValueByHeader(parts, headers, listOf("url", "website", "site", "address"))
                    val notes = getValueByHeader(parts, headers, listOf("notes", "comment", "description"))
                    
                    if (title.isNotEmpty() && username.isNotEmpty() && password.isNotEmpty()) {
                        val passwordEntry = PasswordEntry(
                            title = title,
                            username = username,
                            password = password,
                            url = url,
                            notes = notes,
                            category = "Imported"
                        )
                        passwords.add(passwordEntry)
                        println("CSV Import: Added browser password: $title")
                    }
                } catch (e: Exception) {
                    println("CSV Import: Error parsing browser line $i: ${e.message}")
                }
            }
            
            return mergeAndSaveData(emptyList(), passwords, "Browser Password CSV")
        } catch (e: Exception) {
            println("CSV Import: Browser format error: ${e.message}")
            return false
        }
    }
    
    private fun importGenericCsv(csvData: String): Boolean {
        try {
            val lines = csvData.trim().split("\n")
            if (lines.size < 2) return false
            
            val headers = lines[0].split(",").map { it.trim().lowercase() }
            println("CSV Import: Generic headers: $headers")
            
            val passwords = mutableListOf<PasswordEntry>()
            
            for (i in 1 until lines.size) {
                val line = lines[i].trim()
                if (line.isEmpty()) continue
                
                try {
                    val parts = line.split(",")
                    if (parts.size < 2) continue
                    
                    // Try to extract any useful data
                    val title = if (parts.size > 0) parts[0].trim() else ""
                    val username = if (parts.size > 1) parts[1].trim() else ""
                    val password = if (parts.size > 2) parts[2].trim() else ""
                    val url = if (parts.size > 3) parts[3].trim() else ""
                    
                    if (title.isNotEmpty() && (username.isNotEmpty() || password.isNotEmpty())) {
                        val passwordEntry = PasswordEntry(
                            title = title,
                            username = username,
                            password = password,
                            url = url,
                            notes = "Imported from CSV",
                            category = "Imported"
                        )
                        passwords.add(passwordEntry)
                        println("CSV Import: Added generic password: $title")
                    }
                } catch (e: Exception) {
                    println("CSV Import: Error parsing generic line $i: ${e.message}")
                }
            }
            
            return mergeAndSaveData(emptyList(), passwords, "Generic CSV")
        } catch (e: Exception) {
            println("CSV Import: Generic format error: ${e.message}")
            return false
        }
    }
    
    private fun getValueByHeader(parts: List<String>, headers: List<String>, possibleHeaders: List<String>): String {
        for (header in possibleHeaders) {
            val index = headers.indexOf(header)
            if (index >= 0 && index < parts.size) {
                return parts[index].trim()
            }
        }
        return ""
    }
    
    private fun mergeAndSaveData(newTotpAccounts: List<TotpAccount>, newPasswords: List<PasswordEntry>, source: String): Boolean {
        try {
            println("$source Import: Found ${newTotpAccounts.size} TOTP accounts and ${newPasswords.size} passwords")
            
            // Merge with existing data instead of replacing
            val existingTotpAccounts = _totpAccounts.value.toMutableList()
            val existingPasswords = _passwords.value.toMutableList()
            
            // Add new TOTP accounts (avoiding duplicates by ID)
            newTotpAccounts.forEach { newAccount ->
                if (!existingTotpAccounts.any { existing -> existing.id == newAccount.id }) {
                    existingTotpAccounts.add(newAccount)
                    println("$source Import: Added TOTP account: ${newAccount.accountName}")
                } else {
                    println("$source Import: Skipped duplicate TOTP account: ${newAccount.accountName}")
                }
            }
            
            // Add new passwords (avoiding duplicates by title+username combination)
            newPasswords.forEach { newPassword ->
                val isDuplicate = existingPasswords.any { existing -> 
                    existing.title == newPassword.title && existing.username == newPassword.username
                }
                if (!isDuplicate) {
                    existingPasswords.add(newPassword)
                    println("$source Import: Added password: ${newPassword.title}")
                } else {
                    println("$source Import: Skipped duplicate password: ${newPassword.title}")
                }
            }
            
            _totpAccounts.value = existingTotpAccounts
            _passwords.value = existingPasswords
            saveData()
            return true
        } catch (e: Exception) {
            println("$source Import: Merge error: ${e.message}")
            return false
        }
    }
    
    // File Operations
    fun getFileManager(): FileManager {
        return fileManager
    }
    
    fun createExportIntent(format: String): android.content.Intent {
        val timestamp = System.currentTimeMillis()
        val filename = "quintel_backup_$timestamp.$format"
        val mimeType = when (format) {
            "json" -> "application/json"
            "csv" -> "text/csv"
            else -> "text/plain"
        }
        return fileManager.createFileIntent(filename, mimeType)
    }
    
    fun createImportIntent(format: String): android.content.Intent {
        // Use the new file picker that shows all files
        return fileManager.openAllFilesIntent()
    }
    
    fun createEncryptedBackup(password: String): ByteArray? {
        return backupManager.createEncryptedBackup(_totpAccounts.value, _passwords.value, password)
    }
    
    fun restoreFromEncryptedBackup(backupData: ByteArray, password: String): Boolean {
        val backup = backupManager.restoreFromEncryptedBackup(backupData, password)
        backup?.let {
            _totpAccounts.value = it.totpAccounts
            _passwords.value = it.passwords
            saveData()
            return true
        }
        return false
    }
    
    // UI State Management
    fun showAddTotpDialog() {
        _showAddTotpDialog.value = true
    }
    
    fun hideAddTotpDialog() {
        _showAddTotpDialog.value = false
    }
    
    fun showAddPasswordDialog() {
        _showAddPasswordDialog.value = true
    }
    
    fun hideAddPasswordDialog() {
        _showAddPasswordDialog.value = false
    }
    
    fun showBackupDialog() {
        _showBackupDialog.value = true
    }
    
    fun hideBackupDialog() {
        _showBackupDialog.value = false
    }
    
    fun showPasswordGenerator() {
        _showPasswordGenerator.value = true
    }
    
    fun hidePasswordGenerator() {
        _showPasswordGenerator.value = false
    }
    
    fun setGeneratedPassword(password: String) {
        _generatedPassword.value = password
    }
    
    fun clearGeneratedPassword() {
        _generatedPassword.value = ""
    }
    
    fun setCurrentTab(tab: Int) {
        _currentTab.value = tab
    }
    
    // TOTP Generation
    fun generateCode(secretKey: String): String {
        return TotpGenerator.generateCode(secretKey)
    }
    
    private fun startTimer() {
        viewModelScope.launch {
            while (true) {
                _timeRemaining.value = TotpGenerator.getTimeRemaining()
                delay(1000) // Update every second
            }
        }
    }
} 