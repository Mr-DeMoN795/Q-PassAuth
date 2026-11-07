package com.example.athu

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.athu.data.PasswordEntry
import com.example.athu.data.TotpAccount
import com.example.athu.ui.AuthViewModel
import com.example.athu.ui.components.*
import com.example.athu.ui.theme.*
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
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
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        authViewModel = AuthViewModel(application)

        setContent {
            AthuTheme {
                val isAppLocked by authViewModel.isAppLocked.collectAsState()
                val isFingerprintEnabled by authViewModel.isFingerprintEnabled.collectAsState()

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    AuthenticatorApp(
                        viewModel = authViewModel,
                        onExportJson = { launchExport("json") },
                        onExportCsv = { launchExport("csv") },
                        onImport = { launchImport() }
                    )

                    // Lock Screen Overlay with M3 animated visibility
                    AnimatedVisibility(
                        visible = isAppLocked,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        LockScreenView(
                            isFingerprintEnabled = isFingerprintEnabled,
                            onVerifyPin = { enteredPin -> authViewModel.verifyPin(enteredPin) },
                            onUnlock = { authViewModel.unlockApp() },
                            onRequestBiometric = { showBiometricPrompt() }
                        )
                    }
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        authViewModel.onAppPaused()
    }

    override fun onResume() {
        super.onResume()
        authViewModel.onAppResumed()
    }

    private fun showBiometricPrompt() {
        val biometricManager = BiometricManager.from(this)
        if (biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK)
            != BiometricManager.BIOMETRIC_SUCCESS) {
            return
        }

        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(this, executor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                authViewModel.unlockApp()
            }
        })

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Q-PassAuth")
            .setSubtitle("Confirm fingerprint to access vault")
            .setNegativeButtonText("Use PIN")
            .build()

        prompt.authenticate(promptInfo)
    }

    private fun launchExport(format: String) {
        val intent = authViewModel.createExportIntent(format)
        exportLauncher.launch(intent)
    }

    private fun launchImport() {
        try {
            val intent = authViewModel.createImportIntent()
            importLauncher.launch(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Could not open file selector", Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleExport(uri: Uri) {
        try {
            val data = if (uri.toString().contains(".csv")) {
                authViewModel.exportToCsv()
            } else {
                authViewModel.exportToJson()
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
            val content = contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
            if (content.isNullOrBlank()) {
                Toast.makeText(this, "File is empty", Toast.LENGTH_SHORT).show()
                return
            }

            val success = when {
                content.trim().startsWith("{") || content.trim().startsWith("[") -> authViewModel.importFromJson(content)
                else -> authViewModel.importFromCsv(content)
            }

            if (success) {
                Toast.makeText(this, "Data imported successfully", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Could not import data from file", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Import error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthenticatorApp(
    viewModel: AuthViewModel,
    onExportJson: () -> Unit = {},
    onExportCsv: () -> Unit = {},
    onImport: () -> Unit = {}
) {
    val totpAccounts by viewModel.totpAccounts.collectAsState()
    val passwords by viewModel.passwords.collectAsState()
    val timeRemaining by viewModel.timeRemaining.collectAsState()
    val currentTab by viewModel.currentTab.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()

    val showAddTotpDialog by viewModel.showAddTotpDialog.collectAsState()
    val showAddPasswordDialog by viewModel.showAddPasswordDialog.collectAsState()
    val showBackupDialog by viewModel.showBackupDialog.collectAsState()
    val showSettingsDialog by viewModel.showSettingsDialog.collectAsState()
    val showPasswordGenerator by viewModel.showPasswordGenerator.collectAsState()
    val showPinSetupDialog by viewModel.showPinSetupDialog.collectAsState()

    val editingTotpAccount by viewModel.editingTotpAccount.collectAsState()
    val editingPassword by viewModel.editingPassword.collectAsState()
    val generatedPassword by viewModel.generatedPassword.collectAsState()

    val isLockScreenEnabled by viewModel.isLockScreenEnabled.collectAsState()
    val isFingerprintEnabled by viewModel.isFingerprintEnabled.collectAsState()
    val lockTimeoutSeconds by viewModel.lockTimeoutSeconds.collectAsState()

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // 2-page horizontal pager for sliding between TOTP and Passwords
    val pagerState = rememberPagerState(initialPage = currentTab) { 2 }

    // Synchronize pager page with viewModel tab
    LaunchedEffect(pagerState.currentPage) {
        viewModel.setCurrentTab(pagerState.currentPage)
    }

    LaunchedEffect(currentTab) {
        if (pagerState.currentPage != currentTab) {
            pagerState.animateScrollToPage(currentTab)
        }
    }

    fun copyToClipboard(text: String, label: String = "Copied text") {
        val clipboardManager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(label, text)
        clipboardManager.setPrimaryClip(clip)
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            snackbarHostState.showSnackbar(
                message = "$label copied to clipboard",
                duration = SnackbarDuration.Short
            )
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(16.dp)
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = MaterialTheme.shapes.medium,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    actionColor = M3CodeBlue
                )
            }
        },
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .widthIn(max = 640.dp)
            ) {
                // Top App Bar matching Screenshot & M3 Guidelines
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Q-PassAuth",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (pagerState.currentPage == 0) {
                                    viewModel.showAddTotpDialog()
                                } else {
                                    viewModel.showAddPasswordDialog()
                                }
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Add Entry",
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.showPasswordGenerator()
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = AppIcons.Key,
                                contentDescription = "Password Generator",
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.showSettingsDialog()
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Settings",
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // Official M3 PrimaryTabRow with Animated Indicator Line
                PrimaryTabRow(
                    selectedTabIndex = pagerState.currentPage,
                    containerColor = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                    indicator = {
                        TabRowDefaults.PrimaryIndicator(
                            modifier = Modifier.tabIndicatorOffset(pagerState.currentPage),
                            color = M3CodeBlue,
                            width = 64.dp,
                            height = 3.dp,
                            shape = RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)
                        )
                    },
                    divider = {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            thickness = 1.dp
                        )
                    }
                ) {
                    // TOTP Tab (with LockClock icon)
                    Tab(
                        selected = pagerState.currentPage == 0,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            scope.launch {
                                pagerState.animateScrollToPage(0)
                            }
                        },
                        text = {
                            Text(
                                text = "TOTP",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (pagerState.currentPage == 0) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        icon = {
                            Icon(
                                imageVector = AppIcons.LockClock,
                                contentDescription = "Time-based One Time Password",
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        selectedContentColor = M3CodeBlue,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Passwords Tab (with Password icon and "Passwords" text)
                    Tab(
                        selected = pagerState.currentPage == 1,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            scope.launch {
                                pagerState.animateScrollToPage(1)
                            }
                        },
                        text = {
                            Text(
                                text = "Passwords",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (pagerState.currentPage == 1) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        icon = {
                            Icon(
                                imageVector = AppIcons.Password,
                                contentDescription = "Passwords Vault",
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        selectedContentColor = M3CodeBlue,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // M3 Search Bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { viewModel.setSearchQuery(it) },
                    placeholder = {
                        Text(
                            text = if (pagerState.currentPage == 0) "Search TOTP accounts..." else "Search passwords...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.setSearchQuery("")
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear search",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    shape = MaterialTheme.shapes.large,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        focusedBorderColor = MaterialTheme.colorScheme.secondary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        cursorColor = MaterialTheme.colorScheme.secondary
                    )
                )
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
            ) {
                // HorizontalPager enables sliding/swiping between TOTP and Passwords
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    when (page) {
                        0 -> {
                            val filteredAccounts = remember(totpAccounts, searchQuery) {
                                if (searchQuery.isBlank()) totpAccounts
                                else totpAccounts.filter {
                                    it.accountName.contains(searchQuery, ignoreCase = true) ||
                                    it.issuer.contains(searchQuery, ignoreCase = true)
                                }
                            }

                            if (filteredAccounts.isEmpty()) {
                                EmptyVaultState(
                                    message = if (searchQuery.isEmpty()) "No TOTP accounts yet" else "No matching accounts found",
                                    subMessage = if (searchQuery.isEmpty()) "Tap + in the top bar to add your first 2FA code" else "Try searching with a different term"
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp)
                                ) {
                                    items(filteredAccounts, key = { it.id }) { account ->
                                        AccountCard(
                                            account = account,
                                            timeRemaining = timeRemaining,
                                            onEdit = { viewModel.showEditTotp(account) },
                                            onDelete = {
                                                viewModel.deleteTotpAccount(account)
                                                scope.launch {
                                                    val result = snackbarHostState.showSnackbar(
                                                        message = "Deleted ${account.accountName}",
                                                        actionLabel = "Undo",
                                                        duration = SnackbarDuration.Short
                                                    )
                                                    if (result == SnackbarResult.ActionPerformed) {
                                                        viewModel.addTotpAccount(
                                                            account.accountName,
                                                            account.secretKey,
                                                            account.issuer,
                                                            account.username,
                                                            account.password,
                                                            account.notes
                                                        )
                                                    }
                                                }
                                            },
                                            onCopyCode = { code -> copyToClipboard(code, "TOTP Code") }
                                        )
                                    }
                                }
                            }
                        }
                        1 -> {
                            val filteredPasswords = remember(passwords, searchQuery) {
                                if (searchQuery.isBlank()) passwords
                                else passwords.filter {
                                    it.title.contains(searchQuery, ignoreCase = true) ||
                                    it.username.contains(searchQuery, ignoreCase = true) ||
                                    it.url.contains(searchQuery, ignoreCase = true) ||
                                    it.notes.contains(searchQuery, ignoreCase = true) ||
                                    it.category.contains(searchQuery, ignoreCase = true)
                                }
                            }

                            if (filteredPasswords.isEmpty()) {
                                EmptyVaultState(
                                    message = if (searchQuery.isEmpty()) "No passwords yet" else "No matching passwords found",
                                    subMessage = if (searchQuery.isEmpty()) "Tap + in the top bar to save a new credential" else "Try searching with a different term"
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp)
                                ) {
                                    items(filteredPasswords, key = { it.id }) { password ->
                                        PasswordCard(
                                            password = password,
                                            onEdit = { viewModel.showEditPassword(password) },
                                            onDelete = {
                                                viewModel.deletePassword(password)
                                                scope.launch {
                                                    val result = snackbarHostState.showSnackbar(
                                                        message = "Deleted ${password.title}",
                                                        actionLabel = "Undo",
                                                        duration = SnackbarDuration.Short
                                                    )
                                                    if (result == SnackbarResult.ActionPerformed) {
                                                        viewModel.addPassword(
                                                            password.title,
                                                            password.username,
                                                            password.password,
                                                            password.url,
                                                            password.notes,
                                                            password.category
                                                        )
                                                    }
                                                }
                                            },
                                            onCopyPassword = { pass -> copyToClipboard(pass, "Password") }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Dialogs Management
        if (showAddTotpDialog) {
            AddAccountDialog(
                onDismiss = { viewModel.hideAddTotpDialog() },
                onSave = { name, key, issuer ->
                    viewModel.addTotpAccount(name, key, issuer)
                    scope.launch {
                        snackbarHostState.showSnackbar("Added $name")
                    }
                }
            )
        }

        if (editingTotpAccount != null) {
            AddAccountDialog(
                initialAccount = editingTotpAccount,
                onDismiss = { viewModel.hideEditTotp() },
                onSave = { name, key, issuer ->
                    editingTotpAccount?.let {
                        viewModel.updateTotpAccount(
                            it.copy(accountName = name, secretKey = key, issuer = issuer)
                        )
                        scope.launch {
                            snackbarHostState.showSnackbar("Updated $name")
                        }
                    }
                }
            )
        }

        if (showAddPasswordDialog) {
            AddPasswordDialog(
                generatedPassword = generatedPassword,
                onDismiss = {
                    viewModel.hideAddPasswordDialog()
                    viewModel.clearGeneratedPassword()
                },
                onSave = { title, username, pass, url, notes, cat ->
                    viewModel.addPassword(title, username, pass, url, notes, cat)
                    viewModel.clearGeneratedPassword()
                    scope.launch {
                        snackbarHostState.showSnackbar("Saved password for $title")
                    }
                }
            )
        }

        if (editingPassword != null) {
            AddPasswordDialog(
                initialEntry = editingPassword,
                onDismiss = { viewModel.hideEditPassword() },
                onSave = { title, username, pass, url, notes, cat ->
                    editingPassword?.let {
                        viewModel.updatePassword(
                            it.copy(
                                title = title,
                                username = username,
                                password = pass,
                                url = url,
                                notes = notes,
                                category = cat
                            )
                        )
                        scope.launch {
                            snackbarHostState.showSnackbar("Updated password for $title")
                        }
                    }
                }
            )
        }

        if (showSettingsDialog) {
            SettingsDialog(
                isLockScreenEnabled = isLockScreenEnabled,
                isFingerprintEnabled = isFingerprintEnabled,
                lockTimeoutSeconds = lockTimeoutSeconds,
                onToggleLockScreen = { viewModel.toggleLockScreen(it) },
                onToggleFingerprint = { viewModel.toggleFingerprint(it) },
                onSetLockTimeout = { viewModel.setLockTimeout(it) },
                onResetPin = {
                    viewModel.hideSettingsDialog()
                    viewModel.showPinSetup()
                },
                onOpenBackupRestore = {
                    viewModel.hideSettingsDialog()
                    viewModel.showBackupDialog()
                },
                onDismiss = { viewModel.hideSettingsDialog() }
            )
        }

        if (showBackupDialog) {
            BackupDialog(
                onDismiss = { viewModel.hideBackupDialog() },
                onExportJson = onExportJson,
                onExportCsv = onExportCsv,
                onImport = onImport
            )
        }

        if (showPasswordGenerator) {
            PasswordGeneratorDialog(
                onDismiss = { viewModel.hidePasswordGenerator() },
                onGeneratePassword = { pass ->
                    viewModel.setGeneratedPassword(pass)
                    viewModel.hidePasswordGenerator()
                    viewModel.showAddPasswordDialog()
                },
                onCopyPassword = { pass ->
                    copyToClipboard(pass, "Generated Password")
                }
            )
        }

        if (showPinSetupDialog) {
            PinSetupDialog(
                onDismiss = { viewModel.hidePinSetup() },
                onSavePin = { pin ->
                    viewModel.setLockPin(pin)
                    scope.launch {
                        snackbarHostState.showSnackbar("Lock PIN updated successfully")
                    }
                }
            )
        }
    }
}

@Composable
private fun EmptyVaultState(
    message: String,
    subMessage: String
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 32.dp)
        ) {
            Icon(
                imageVector = AppIcons.Security,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.size(64.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}