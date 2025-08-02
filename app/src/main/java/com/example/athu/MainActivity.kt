package com.example.athu

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.athu.ui.AuthViewModel
import com.example.athu.ui.components.*
import com.example.athu.ui.theme.AthuTheme
import android.content.Intent

class MainActivity : ComponentActivity() {
    private lateinit var authViewModel: AuthViewModel
    
    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            result.data?.data?.let { uri ->
                handleExport(uri)
            }
        }
    }
    
    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            result.data?.data?.let { uri ->
                handleImport(uri)
            }
        } else {
            // If the first file picker failed, try the alternative one
            println("Import: First file picker failed, trying alternative")
            tryAlternativeFilePicker()
        }
    }
    
    private val alternativeImportLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            result.data?.data?.let { uri ->
                handleImport(uri)
            }
        } else {
            Toast.makeText(this, "Could not open file picker", Toast.LENGTH_SHORT).show()
        }
    }
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        authViewModel = AuthViewModel(application)
        
        setContent {
            AthuTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AuthenticatorApp(
                        viewModel = authViewModel,
                        onExportJson = { launchExport("json") },
                        onExportCsv = { launchExport("csv") },
                        onImportJson = { launchImport("json") },
                        onImportCsv = { launchImport("csv") }
                    )
                }
            }
        }
    }
    
    private fun launchExport(format: String) {
        val intent = authViewModel.createExportIntent(format)
        exportLauncher.launch(intent)
    }
    
    private fun launchImport(format: String) {
        try {
            val intent = authViewModel.createImportIntent(format)
            println("Import: Launching file picker with intent: $intent")
            println("Import: Intent action: ${intent.action}")
            println("Import: Intent type: ${intent.type}")
            println("Import: Intent categories: ${intent.categories}")
            importLauncher.launch(intent)
        } catch (e: Exception) {
            println("Import: Error launching file picker: ${e.message}")
            e.printStackTrace()
            Toast.makeText(this, "Error opening file picker: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
    
    private fun handleExport(uri: Uri) {
        try {
            val data = when {
                uri.toString().contains(".json") -> authViewModel.exportToJson()
                uri.toString().contains(".csv") -> authViewModel.exportToCsv()
                else -> authViewModel.exportToJson()
            }
            
            contentResolver.openOutputStream(uri)?.use { output ->
                output.write(data.toByteArray())
            }
            
            Toast.makeText(this, "Data exported successfully", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Export failed: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
    
    private fun handleImport(uri: Uri) {
        try {
            println("Import: Starting import from URI: $uri")
            val content = contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
            
            if (content == null) {
                Toast.makeText(this, "Import failed: Could not read file", Toast.LENGTH_SHORT).show()
                return
            }
            
            println("Import: File content length: ${content.length}")
            println("Import: File content preview: ${content.take(200)}...")
            
            // Try to detect format from content first, then fall back to file extension
            val success = when {
                content.trim().startsWith("{") -> {
                    println("Import: Detected JSON format from content")
                    authViewModel.importFromJson(content)
                }
                content.contains("TOTP Accounts") || content.contains("Passwords") -> {
                    println("Import: Detected CSV format from content")
                    authViewModel.importFromCsv(content)
                }
                uri.toString().contains(".json") -> {
                    println("Import: Detected JSON format from extension")
                    authViewModel.importFromJson(content)
                }
                uri.toString().contains(".csv") -> {
                    println("Import: Detected CSV format from extension")
                    authViewModel.importFromCsv(content)
                }
                else -> {
                    println("Import: Unknown format, trying JSON first")
                    if (!authViewModel.importFromJson(content)) {
                        println("Import: JSON failed, trying CSV")
                        authViewModel.importFromCsv(content)
                    } else {
                        true
                    }
                }
            }
            
            if (success) {
                Toast.makeText(this, "Data imported successfully", Toast.LENGTH_SHORT).show()
                println("Import: Success")
            } else {
                Toast.makeText(this, "Import failed: Invalid file format or empty file", Toast.LENGTH_SHORT).show()
                println("Import: Failed - Invalid format or empty file")
            }
        } catch (e: Exception) {
            println("Import: Exception: ${e.message}")
            e.printStackTrace()
            Toast.makeText(this, "Import failed: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun tryAlternativeFilePicker() {
        try {
            val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "*/*"
                addCategory(Intent.CATEGORY_OPENABLE)
            }
            alternativeImportLauncher.launch(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "File picker not available", Toast.LENGTH_SHORT).show()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthenticatorApp(
    viewModel: AuthViewModel,
    onExportJson: () -> Unit = {},
    onExportCsv: () -> Unit = {},
    onImportJson: () -> Unit = {},
    onImportCsv: () -> Unit = {}
) {
    val totpAccounts by viewModel.totpAccounts.collectAsState()
    val passwords by viewModel.passwords.collectAsState()
    val timeRemaining by viewModel.timeRemaining.collectAsState()
    val currentTab by viewModel.currentTab.collectAsState()
    
    val showAddTotpDialog by viewModel.showAddTotpDialog.collectAsState()
    val showAddPasswordDialog by viewModel.showAddPasswordDialog.collectAsState()
    val showBackupDialog by viewModel.showBackupDialog.collectAsState()
    val showPasswordGenerator by viewModel.showPasswordGenerator.collectAsState()
    val generatedPassword by viewModel.generatedPassword.collectAsState()
    
    val context = LocalContext.current
    
    fun copyToClipboard(text: String) {
        val clipboardManager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("Generated Password", text)
        clipboardManager.setPrimaryClip(clip)
        Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
    }
    
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Q-PassAuth") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                ),
                actions = {
                    IconButton(onClick = { viewModel.showBackupDialog() }) {
                        Icon(Icons.Default.Settings, contentDescription = "Backup")
                    }
                    IconButton(onClick = { viewModel.showPasswordGenerator() }) {
                        Icon(Icons.Default.Lock, contentDescription = "Password Generator")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = currentTab == 0,
                    onClick = { viewModel.setCurrentTab(0) },
                    icon = { Icon(Icons.Default.Home, contentDescription = "TOTP") },
                    label = { Text("TOTP") }
                )
                NavigationBarItem(
                    selected = currentTab == 1,
                    onClick = { viewModel.setCurrentTab(1) },
                    icon = { Icon(Icons.Default.Lock, contentDescription = "Passwords") },
                    label = { Text("Passwords") }
                )
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { 
                    if (currentTab == 0) {
                        viewModel.showAddTotpDialog()
                    } else {
                        viewModel.showAddPasswordDialog()
                    }
                }
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add")
            }
        }
    ) { paddingValues ->
        when (currentTab) {
            0 -> TotpTab(
                accounts = totpAccounts,
                timeRemaining = timeRemaining,
                onDeleteAccount = { viewModel.deleteTotpAccount(it) },
                onCopyCode = { copyToClipboard(it) },
                modifier = Modifier.padding(paddingValues)
            )
            1 -> PasswordsTab(
                passwords = passwords,
                onDeletePassword = { viewModel.deletePassword(it) },
                onCopyPassword = { password -> copyToClipboard(password) },
                modifier = Modifier.padding(paddingValues)
            )
        }
        
        // Dialogs
        if (showAddTotpDialog) {
            AddAccountDialog(
                onDismiss = { viewModel.hideAddTotpDialog() },
                onAdd = { accountName, secretKey, issuer ->
                    viewModel.addTotpAccount(accountName, secretKey, issuer)
                }
            )
        }
        
        if (showAddPasswordDialog) {
            AddPasswordDialog(
                onDismiss = { 
                    viewModel.hideAddPasswordDialog()
                    viewModel.clearGeneratedPassword()
                },
                onAdd = { title, username, password, url, notes, category ->
                    viewModel.addPassword(title, username, password, url, notes, category)
                    viewModel.clearGeneratedPassword()
                },
                generatedPassword = generatedPassword
            )
        }
        
        if (showBackupDialog) {
            BackupDialog(
                onDismiss = { viewModel.hideBackupDialog() },
                onExportJson = { onExportJson() },
                onExportCsv = { onExportCsv() },
                onImportJson = { onImportJson() },
                onImportCsv = { onImportCsv() }
            )
        }
        
        if (showPasswordGenerator) {
            PasswordGeneratorDialog(
                onDismiss = { viewModel.hidePasswordGenerator() },
                onGeneratePassword = { password ->
                    viewModel.setGeneratedPassword(password)
                    viewModel.hidePasswordGenerator()
                    viewModel.showAddPasswordDialog()
                },
                onCopyPassword = { password ->
                    copyToClipboard(password)
                }
            )
        }
    }
}

@Composable
fun TotpTab(
    accounts: List<com.example.athu.data.TotpAccount>,
    timeRemaining: Long,
    onDeleteAccount: (com.example.athu.data.TotpAccount) -> Unit,
    onCopyCode: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (accounts.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "No TOTP accounts yet",
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Tap the + button to add your first TOTP account",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    } else {
        LazyColumn(modifier = modifier) {
            items(accounts) { account ->
                AccountCard(
                    account = account,
                    timeRemaining = timeRemaining,
                    onDelete = { onDeleteAccount(account) },
                    onCopyCode = onCopyCode
                )
            }
        }
    }
}

@Composable
fun PasswordsTab(
    passwords: List<com.example.athu.data.PasswordEntry>,
    onDeletePassword: (com.example.athu.data.PasswordEntry) -> Unit,
    onCopyPassword: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    
    // Filter passwords based on search query
    val filteredPasswords = remember(passwords, searchQuery) {
        if (searchQuery.isEmpty()) {
            passwords
        } else {
            passwords.filter { password ->
                password.title.contains(searchQuery, ignoreCase = true) ||
                password.username.contains(searchQuery, ignoreCase = true) ||
                password.url.contains(searchQuery, ignoreCase = true) ||
                password.notes.contains(searchQuery, ignoreCase = true) ||
                password.category.contains(searchQuery, ignoreCase = true)
            }
        }
    }
    
    Column(modifier = modifier) {
        // Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            placeholder = { Text("Search passwords...") },
            leadingIcon = { 
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Search"
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(
                            imageVector = Icons.Default.Clear,
                            contentDescription = "Clear search"
                        )
                    }
                }
            },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline
            )
        )
        
        // Password List
        if (filteredPasswords.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (passwords.isEmpty()) {
                        Text(
                            text = "No passwords yet",
                            style = MaterialTheme.typography.headlineMedium,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Tap the + button to add your first password",
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "No passwords found",
                            style = MaterialTheme.typography.headlineMedium,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Try adjusting your search terms",
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f)
            ) {
                items(filteredPasswords) { password ->
                    PasswordCard(
                        password = password,
                        onDelete = { onDeletePassword(password) },
                        onCopyPassword = onCopyPassword
                    )
                }
            }
        }
    }
}