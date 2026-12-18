package com.example.athu

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import android.view.WindowManager
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.biometric.BiometricPrompt
import android.util.Log
import androidx.lifecycle.lifecycleScope
import com.example.athu.util.GoogleDriveClient
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import com.example.athu.util.TotpGenerator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

    private fun runPendingDriveActionAfterConsent() {
        authViewModel.onDriveConsentGranted()
        when (authViewModel.pendingDriveAction) {
            AuthViewModel.PendingDriveAction.RESTORE -> {
                Toast.makeText(this, "Google Drive authorized. Restoring your vault...", Toast.LENGTH_SHORT).show()
                authViewModel.restoreFromDriveNow { _, message, _, _ ->
                    runOnUiThread {
                        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                    }
                }
            }
            AuthViewModel.PendingDriveAction.BACKUP -> {
                Toast.makeText(this, "Google Drive authorized. Backing up vault...", Toast.LENGTH_SHORT).show()
                authViewModel.backupToDriveNow { _, message ->
                    runOnUiThread {
                        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                    }
                }
            }
            AuthViewModel.PendingDriveAction.NONE -> {
                Toast.makeText(this, "Google Drive authorized & ready!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val driveConsentLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            runPendingDriveActionAfterConsent()
        } else {
            authViewModel.onDriveConsentDenied("Google Drive permission was cancelled.")
        }
    }

    private val drivePendingConsentLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == RESULT_OK && data != null) {
            try {
                val authResult = Identity.getAuthorizationClient(this)
                    .getAuthorizationResultFromIntent(data)
                val token = authResult.accessToken
                if (!token.isNullOrBlank()) {
                    GoogleDriveClient.cacheAccessToken(authViewModel.connectedDriveEmail.value, token)
                    runPendingDriveActionAfterConsent()
                } else {
                    authViewModel.setDriveErrorMessage("Google Drive returned an empty access token.")
                }
            } catch (e: ApiException) {
                val info = GoogleDriveClient.formatAuthException(this, e)
                if (info.isUserCancelled) {
                    authViewModel.onDriveConsentDenied(info.userMessage)
                } else {
                    authViewModel.setDriveErrorMessage(info.userMessage)
                    Toast.makeText(this, info.userMessage, Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                val msg = "Google Drive authorization error: ${e.message}"
                authViewModel.setDriveErrorMessage(msg)
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            }
            return@registerForActivityResult
        }

        if (data != null) {
            try {
                Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(data)
                authViewModel.onDriveConsentDenied("Google Drive permission was cancelled.")
            } catch (e: ApiException) {
                val info = GoogleDriveClient.formatAuthException(this, e)
                if (info.isUserCancelled) {
                    authViewModel.onDriveConsentDenied(info.userMessage)
                } else {
                    authViewModel.setDriveErrorMessage(info.userMessage)
                    Toast.makeText(this, info.userMessage, Toast.LENGTH_LONG).show()
                }
            } catch (_: Exception) {
                authViewModel.onDriveConsentDenied("Google Drive permission was cancelled.")
            }
        } else {
            authViewModel.onDriveConsentDenied("Google Drive permission was cancelled.")
        }
    }

    private val driveScope = Scope("https://www.googleapis.com/auth/drive.appdata")
    private val emailScope = Scope("https://www.googleapis.com/auth/userinfo.email")
    private val profileScope = Scope("https://www.googleapis.com/auth/userinfo.profile")
    private val openIdScope = Scope("openid")

    private val authorizationSignInLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == RESULT_OK && data != null) {
            try {
                val authResult = Identity.getAuthorizationClient(this)
                    .getAuthorizationResultFromIntent(data)
                val token = authResult.accessToken
                if (!token.isNullOrBlank()) {
                    completeSignInWithAccessToken(token)
                } else {
                    authViewModel.setDriveErrorMessage("Google Sign-In did not return an access token.")
                }
            } catch (e: ApiException) {
                val info = GoogleDriveClient.formatAuthException(this, e)
                if (info.isUserCancelled) {
                    authViewModel.onDriveConsentDenied(info.userMessage)
                } else {
                    authViewModel.setDriveErrorMessage(info.userMessage)
                    Toast.makeText(this, info.userMessage, Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                val msg = "Google Sign-In error: ${e.message}"
                authViewModel.setDriveErrorMessage(msg)
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            }
            return@registerForActivityResult
        }

        // Handle RESULT_CANCELED without cascading into multiple redundant account pickers
        if (data != null) {
            try {
                Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(data)
                authViewModel.onDriveConsentDenied("Google Sign-In was cancelled.")
            } catch (e: ApiException) {
                val info = GoogleDriveClient.formatAuthException(this, e)
                if (info.isUserCancelled) {
                    authViewModel.onDriveConsentDenied(info.userMessage)
                } else {
                    authViewModel.setDriveErrorMessage(info.userMessage)
                    Toast.makeText(this, info.userMessage, Toast.LENGTH_LONG).show()
                }
            } catch (_: Exception) {
                authViewModel.onDriveConsentDenied("Google Sign-In was cancelled.")
            }
        } else {
            authViewModel.onDriveConsentDenied("Google Sign-In was cancelled.")
        }
    }

    private val googleSignInLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (data != null) {
            val task = GoogleSignIn.getSignedInAccountFromIntent(data)
            try {
                val account = task.getResult(ApiException::class.java)
                val resolvedEmail = account?.email ?: account?.account?.name
                if (!resolvedEmail.isNullOrBlank()) {
                    val accountId = account?.id ?: resolvedEmail
                    authViewModel.onGoogleAccountConnected(
                        resolvedEmail,
                        accountId,
                        account?.displayName,
                        account?.photoUrl?.toString()
                    )
                    Toast.makeText(this, "Connected Google Account: $resolvedEmail", Toast.LENGTH_SHORT).show()
                    authViewModel.verifyDriveAccessAfterSignIn()
                } else {
                    authViewModel.setDriveErrorMessage("Google Sign-In did not return an account email.")
                }
            } catch (e: ApiException) {
                val info = GoogleDriveClient.formatAuthException(this, e)
                if (info.isUserCancelled) {
                    authViewModel.onDriveConsentDenied(info.userMessage)
                } else {
                    authViewModel.setDriveErrorMessage(info.userMessage)
                    Toast.makeText(this, info.userMessage, Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                authViewModel.setDriveErrorMessage("Google Sign-In failed: ${e.message}")
            }
        } else {
            authViewModel.onDriveConsentDenied("Google Sign-In was cancelled.")
        }
    }

    private fun completeSignInWithAccessToken(token: String) {
        lifecycleScope.launch(Dispatchers.IO) {
            val userInfoResult = GoogleDriveClient.fetchUserInfo(token)
            withContext(Dispatchers.Main) {
                if (userInfoResult.isSuccess) {
                    val info = userInfoResult.getOrThrow()
                    GoogleDriveClient.cacheAccessToken(info.email, token)
                    authViewModel.onGoogleAccountConnected(
                        email = info.email,
                        accountId = info.sub,
                        displayName = info.name,
                        photoUrl = info.pictureUrl
                    )
                    authViewModel.onDriveConsentGranted()
                    Toast.makeText(this@MainActivity, "Connected Google Account: ${info.email}", Toast.LENGTH_SHORT).show()
                } else {
                    val cached = GoogleSignIn.getLastSignedInAccount(this@MainActivity)
                    val fallbackEmail = cached?.email ?: cached?.account?.name
                    if (!fallbackEmail.isNullOrBlank()) {
                        GoogleDriveClient.cacheAccessToken(fallbackEmail, token)
                        authViewModel.onGoogleAccountConnected(
                            email = fallbackEmail,
                            accountId = cached?.id ?: fallbackEmail,
                            displayName = cached?.displayName,
                            photoUrl = cached?.photoUrl?.toString()
                        )
                        authViewModel.onDriveConsentGranted()
                        Toast.makeText(this@MainActivity, "Connected Google Account: $fallbackEmail", Toast.LENGTH_SHORT).show()
                    } else {
                        val err = userInfoResult.exceptionOrNull()?.message ?: "Could not retrieve Google profile"
                        authViewModel.setDriveErrorMessage("Google profile lookup failed: $err")
                        Toast.makeText(this@MainActivity, "Sign-in profile error: $err", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    private fun launchGoogleSignIn() {
        if (authViewModel.isDriveSyncing.value) return
        authViewModel.setAuthInProgress(true, "Connecting to Google...")

        try {
            val authRequest = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(driveScope, emailScope, profileScope, openIdScope))
                .build()
            Identity.getAuthorizationClient(this)
                .authorize(authRequest)
                .addOnSuccessListener { authResult ->
                    if (authResult.hasResolution() && authResult.pendingIntent != null) {
                        authorizationSignInLauncher.launch(
                            IntentSenderRequest.Builder(authResult.pendingIntent!!.intentSender).build()
                        )
                    } else if (!authResult.accessToken.isNullOrBlank()) {
                        completeSignInWithAccessToken(authResult.accessToken!!)
                    } else {
                        authViewModel.setDriveErrorMessage("Google authorization returned an empty response.")
                    }
                }
                .addOnFailureListener { e ->
                    Log.w("MainActivity", "AuthorizationClient failure: ${e.message}")
                    val isApiUnavailable = e is UnsupportedOperationException ||
                        (e is ApiException && e.statusCode == CommonStatusCodes.API_NOT_CONNECTED)
                    if (isApiUnavailable) {
                        launchLegacyGoogleSignIn()
                    } else {
                        val info = GoogleDriveClient.formatAuthException(this, e)
                        authViewModel.setDriveErrorMessage(info.userMessage)
                        Toast.makeText(this, info.userMessage, Toast.LENGTH_LONG).show()
                    }
                }
        } catch (e: Exception) {
            Log.w("MainActivity", "AuthorizationClient failed to launch (${e.message})")
            val info = GoogleDriveClient.formatAuthException(this, e)
            authViewModel.setDriveErrorMessage(info.userMessage)
            Toast.makeText(this, info.userMessage, Toast.LENGTH_LONG).show()
        }
    }

    private fun launchLegacyGoogleSignIn() {
        try {
            val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestEmail()
                .requestProfile()
                .build()
            val client = GoogleSignIn.getClient(this, gso)
            client.signOut().addOnCompleteListener {
                googleSignInLauncher.launch(client.signInIntent)
            }
        } catch (e: Exception) {
            Log.w("MainActivity", "Failed to launch Google Sign-In intent: ${e.message}")
            authViewModel.setDriveErrorMessage("Google Sign-In unavailable on this device: ${e.message}")
            Toast.makeText(this, "Google Sign-In unavailable: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        authViewModel = AuthViewModel(application)

        setContent {
            val primaryColor by authViewModel.themePrimaryColor.collectAsState()
            AthuTheme(primaryColor = primaryColor) {
                val isAppLocked by authViewModel.isAppLocked.collectAsState()
                val isFingerprintEnabled by authViewModel.isFingerprintEnabled.collectAsState()
                val recoverableIntent by authViewModel.recoverableAuthIntent.collectAsState()
                val recoverablePendingIntent by authViewModel.recoverablePendingIntent.collectAsState()

                LaunchedEffect(recoverableIntent) {
                    recoverableIntent?.let { intent ->
                        authViewModel.clearRecoverableAuthIntent()
                        driveConsentLauncher.launch(intent)
                    }
                }

                LaunchedEffect(recoverablePendingIntent) {
                    recoverablePendingIntent?.let { pendingIntent ->
                        authViewModel.clearRecoverablePendingIntent()
                        drivePendingConsentLauncher.launch(
                            IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    AuthenticatorApp(
                        viewModel = authViewModel,
                        onExportJson = { launchExport("json") },
                        onExportCsv = { launchExport("csv") },
                        onExportBitwardenCsv = { launchExport("bitwarden") },
                        onImport = { launchImport() },
                        onConnectGoogleDrive = { launchGoogleSignIn() }
                    )

                    // In-layout Lock Screen Overlay with M3 animated visibility
                    // Sits on top of everything at zIndex 9999f while keeping underlying state preserved
                    AnimatedVisibility(
                        visible = isAppLocked,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(9999f)
                                .background(Color(0xFF0F1017))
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
            .setTitle("Unlock Offline Password Manager")
            .setSubtitle("Confirm fingerprint to access vault")
            .setNegativeButtonText("Use PIN")
            .build()

        prompt.authenticate(promptInfo)
    }

    private var lastExportFormat: String = "json"

    private fun launchExport(format: String) {
        lastExportFormat = format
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
            val data = when (lastExportFormat) {
                "bitwarden" -> authViewModel.exportToBitwardenCsv()
                "csv" -> authViewModel.exportToCsv()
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
            val content = contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
            if (content.isNullOrBlank()) {
                Toast.makeText(this, "File is empty", Toast.LENGTH_SHORT).show()
                return
            }

            val success = authViewModel.importFromContent(content)

            if (success) {
                Toast.makeText(this, "Data restored successfully", Toast.LENGTH_SHORT).show()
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
    onExportBitwardenCsv: () -> Unit = {},
    onImport: () -> Unit = {},
    onConnectGoogleDrive: () -> Unit = {}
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
    val themeColors = LocalAppThemeColors.current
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

    fun shareText(content: String, chooserTitle: String = "Share via") {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        try {
            val sendIntent = Intent().apply {
                action = Intent.ACTION_SEND
                putExtra(Intent.EXTRA_TEXT, content)
                type = "text/plain"
            }
            val shareIntent = Intent.createChooser(sendIntent, chooserTitle)
            context.startActivity(shareIntent)
        } catch (e: Exception) {
            Toast.makeText(context, "Unable to share", Toast.LENGTH_SHORT).show()
        }
    }

    var isSettingsOpen by remember { mutableStateOf(false) }
    var showPasswordCreationSheet by remember { mutableStateOf(false) }

    var selectedPasswordIds by remember { mutableStateOf(emptySet<String>()) }
    var selectedTotpIds by remember { mutableStateOf(emptySet<String>()) }

    BackHandler(enabled = selectedPasswordIds.isNotEmpty() || selectedTotpIds.isNotEmpty()) {
        if (pagerState.currentPage == 0) {
            selectedPasswordIds = emptySet()
        } else {
            selectedTotpIds = emptySet()
        }
    }

    val autofillManager = remember {
        context.getSystemService(android.view.autofill.AutofillManager::class.java)
    }
    var isAutofillEnabled by remember {
        mutableStateOf(autofillManager?.hasEnabledAutofillServices() == true)
    }

    // Active lifecycle observer: re-evaluate immediately whenever app resumes from Android settings
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isAutofillEnabled = autofillManager?.hasEnabledAutofillServices() == true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    if (isSettingsOpen) {
        SettingsScreen(
            viewModel = viewModel,
            onBack = {
                isSettingsOpen = false
                isAutofillEnabled = autofillManager?.hasEnabledAutofillServices() == true
            },
            onExportJson = onExportJson,
            onExportCsv = onExportCsv,
            onExportBitwardenCsv = onExportBitwardenCsv,
            onImport = onImport,
            onConnectGoogleDrive = onConnectGoogleDrive,
            isAutofillEnabled = isAutofillEnabled
        )
    } else {
        // Ambient Theme Glow Background Brush
        val ambientCherryBrush = Brush.verticalGradient(
            0.0f to themeColors.gradientTop,
            0.24f to themeColors.gradientMid,
            0.42f to themeColors.gradientDark,
            0.65f to Color(0xFF14151E),
            1.0f to Color(0xFF0F1017)
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ambientCherryBrush)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
                    .align(Alignment.TopCenter)
            ) {
                // 1. Clean App Title (Corner icons removed, emojis/badges removed, clean prominent app name)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Offline Password Manager",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        letterSpacing = (-0.4).sp
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                // 2. Search Bar: Clean capsule with Magnifier on left & clear button (Filter icon removed)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .height(52.dp)
                        .background(Color(0x28FFFFFF), RoundedCornerShape(26.dp))
                        .border(1.dp, Color(0x35FFFFFF), RoundedCornerShape(26.dp)),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            tint = Color(0xDDFFFFFF),
                            modifier = Modifier.size(20.dp)
                        )

                        Spacer(modifier = Modifier.width(10.dp))

                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { viewModel.setSearchQuery(it) },
                            placeholder = {
                                Text(
                                    text = if (pagerState.currentPage == 0) "Search passwords..." else "Search 2FA accounts...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontSize = 15.sp,
                                    color = Color(0x99FFFFFF)
                                )
                            },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedBorderColor = Color.Transparent,
                                unfocusedBorderColor = Color.Transparent,
                                cursorColor = Color.White
                            )
                        )

                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.setSearchQuery("")
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear search",
                                    tint = Color(0xCCFFFFFF),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // 3. AutoFill Promotional Banner: Automatically hidden and smoothly animated away when active
                AnimatedVisibility(
                    visible = !isAutofillEnabled,
                    enter = fadeIn(tween(300)),
                    exit = fadeOut(tween(350)) + shrinkVertically(tween(350))
                ) {
                    Column {
                        Spacer(modifier = Modifier.height(14.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .clip(RoundedCornerShape(26.dp))
                                .background(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(themeColors.bannerStart, themeColors.bannerEnd)
                                    )
                                )
                                .border(1.dp, Color(0x40FFFFFF), RoundedCornerShape(26.dp))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    try {
                                        val intent = Intent(android.provider.Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE).apply {
                                            data = Uri.parse("package:${context.packageName}")
                                        }
                                        context.startActivity(intent)
                                    } catch (e: Exception) {
                                        try {
                                            context.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS))
                                        } catch (_: Exception) {}
                                    }
                                    Toast.makeText(context, "Select 'Offline Password Manager' as AutoFill service", Toast.LENGTH_LONG).show()
                                }
                                .padding(horizontal = 16.dp, vertical = 13.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .background(Color(0x35FFFFFF), CircleShape)
                                        .border(1.dp, Color(0x44FFFFFF), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = AppIcons.MagicWand,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(14.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Enjoy the magic of AutoFill",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Spacer(modifier = Modifier.height(1.dp))
                                    Text(
                                        text = "Stay Safe, Stay Secure",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Normal,
                                        color = Color.White.copy(alpha = 0.88f)
                                    )
                                }

                                Icon(
                                    imageVector = AppIcons.ChevronRight,
                                    contentDescription = "Enable Autofill",
                                    tint = Color.White.copy(alpha = 0.9f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Filtered lists computed for selection awareness and counts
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

                val filteredAccounts = remember(totpAccounts, searchQuery) {
                    if (searchQuery.isBlank()) totpAccounts
                    else totpAccounts.filter {
                        it.accountName.contains(searchQuery, ignoreCase = true) ||
                        it.issuer.contains(searchQuery, ignoreCase = true)
                    }
                }

                val isSelectionMode = if (pagerState.currentPage == 0) {
                    selectedPasswordIds.isNotEmpty()
                } else {
                    selectedTotpIds.isNotEmpty()
                }

                // 4. Section Header: When in selection mode, shows selection toolbar; otherwise "Today" & "See All"
                if (isSelectionMode) {
                    val selectedCount = if (pagerState.currentPage == 0) selectedPasswordIds.size else selectedTotpIds.size
                    val totalCount = if (pagerState.currentPage == 0) filteredPasswords.size else filteredAccounts.size
                    val isAllSelected = totalCount > 0 && selectedCount >= totalCount

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFF222432),
                        border = BorderStroke(1.dp, Color(0x35FFFFFF))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (pagerState.currentPage == 0) selectedPasswordIds = emptySet()
                                        else selectedTotpIds = emptySet()
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Cancel selection",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "$selectedCount selected",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (pagerState.currentPage == 0) {
                                            selectedPasswordIds = if (isAllSelected) emptySet() else filteredPasswords.map { it.id }.toSet()
                                        } else {
                                            selectedTotpIds = if (isAllSelected) emptySet() else filteredAccounts.map { it.id }.toSet()
                                        }
                                    }
                                ) {
                                    Text(
                                        text = if (isAllSelected) "Deselect All" else "Select All",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color.White
                                    )
                                }

                                Spacer(modifier = Modifier.width(6.dp))

                                // Multi-Share Button (Only for Passwords tab as requested)
                                if (pagerState.currentPage == 0) {
                                    IconButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            val toShare = passwords.filter { it.id in selectedPasswordIds }
                                            if (toShare.isNotEmpty()) {
                                                val formattedText = buildString {
                                                    appendLine("🔐 Shared Credentials (${toShare.size})")
                                                    appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                                                    toShare.forEachIndexed { index, entry ->
                                                        if (index > 0) appendLine("────────────────────────────")
                                                        appendLine("Service: ${entry.title}")
                                                        if (entry.username.isNotBlank()) appendLine("Username: ${entry.username}")
                                                        appendLine("Password: ${entry.password}")
                                                        if (entry.url.isNotBlank()) appendLine("URL: ${entry.url}")
                                                        if (entry.notes.isNotBlank()) appendLine("Notes: ${entry.notes}")
                                                    }
                                                }
                                                shareText(formattedText, "Share ${toShare.size} Passwords")
                                            }
                                        },
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF283248))
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Share,
                                            contentDescription = "Share selected passwords",
                                            tint = Color(0xFF7CB6FF),
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(6.dp))
                                }

                                // Bulk Delete Button (Trash icon)
                                IconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        if (pagerState.currentPage == 0) {
                                            val toDelete = passwords.filter { it.id in selectedPasswordIds }
                                            val count = toDelete.size
                                            viewModel.deleteMultiplePasswords(selectedPasswordIds)
                                            selectedPasswordIds = emptySet()
                                            scope.launch {
                                                val result = snackbarHostState.showSnackbar(
                                                    message = if (count == 1) "Deleted ${toDelete.first().title}" else "Deleted $count passwords",
                                                    actionLabel = "Undo",
                                                    duration = SnackbarDuration.Short
                                                )
                                                if (result == SnackbarResult.ActionPerformed) {
                                                    viewModel.restoreMultiplePasswords(toDelete)
                                                }
                                            }
                                        } else {
                                            val toDelete = totpAccounts.filter { it.id in selectedTotpIds }
                                            val count = toDelete.size
                                            viewModel.deleteMultipleTotpAccounts(selectedTotpIds)
                                            selectedTotpIds = emptySet()
                                            scope.launch {
                                                val result = snackbarHostState.showSnackbar(
                                                    message = if (count == 1) "Deleted ${toDelete.first().accountName}" else "Deleted $count accounts",
                                                    actionLabel = "Undo",
                                                    duration = SnackbarDuration.Short
                                                )
                                                if (result == SnackbarResult.ActionPerformed) {
                                                    viewModel.restoreMultipleTotpAccounts(toDelete)
                                                }
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(themeColors.primary)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Delete selected items",
                                        tint = Color.White,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (pagerState.currentPage == 0) "Passwords" else "2FA Codes",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )

                        Text(
                            text = if (pagerState.currentPage == 0) "2FA Codes" else "Passwords",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val targetPage = if (pagerState.currentPage == 0) 1 else 0
                                    scope.launch { pagerState.animateScrollToPage(targetPage) }
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // 5. Items List (Horizontal Pager between Passwords & TOTP with bottom dock padding)
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) { page ->
                    when (page) {
                        0 -> {
                            if (filteredPasswords.isEmpty()) {
                                EmptyVaultState(
                                    message = if (searchQuery.isEmpty()) "No passwords yet" else "No matching passwords found",
                                    subMessage = if (searchQuery.isEmpty()) "Tap the + button to save your first password" else "Try searching with a different term"
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp)
                                ) {
                                    items(filteredPasswords, key = { it.id }) { password ->
                                        PasswordCard(
                                            password = password,
                                            isSelected = password.id in selectedPasswordIds,
                                            isSelectionMode = selectedPasswordIds.isNotEmpty(),
                                            onToggleSelect = {
                                                selectedPasswordIds = if (password.id in selectedPasswordIds) {
                                                    selectedPasswordIds - password.id
                                                } else {
                                                    selectedPasswordIds + password.id
                                                }
                                            },
                                            onLongClick = {
                                                selectedPasswordIds = selectedPasswordIds + password.id
                                            },
                                            onShare = {
                                                val formattedText = buildString {
                                                    appendLine("🔐 Saved Credentials")
                                                    appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                                                    appendLine("Service: ${password.title}")
                                                    if (password.username.isNotBlank()) appendLine("Username: ${password.username}")
                                                    appendLine("Password: ${password.password}")
                                                    if (password.url.isNotBlank()) appendLine("URL: ${password.url}")
                                                    if (password.notes.isNotBlank()) appendLine("Notes: ${password.notes}")
                                                }
                                                shareText(formattedText, "Share ${password.title}")
                                            },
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
                        1 -> {
                            if (filteredAccounts.isEmpty()) {
                                EmptyVaultState(
                                    message = if (searchQuery.isEmpty()) "No TOTP accounts yet" else "No matching accounts found",
                                    subMessage = if (searchQuery.isEmpty()) "Tap the + button to add a 2FA authenticator" else "Try searching with a different term"
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp)
                                ) {
                                    items(filteredAccounts, key = { it.id }) { account ->
                                        AccountCard(
                                            account = account,
                                            timeRemaining = timeRemaining,
                                            isSelected = account.id in selectedTotpIds,
                                            isSelectionMode = selectedTotpIds.isNotEmpty(),
                                            onToggleSelect = {
                                                selectedTotpIds = if (account.id in selectedTotpIds) {
                                                    selectedTotpIds - account.id
                                                } else {
                                                    selectedTotpIds + account.id
                                                }
                                            },
                                            onLongClick = {
                                                selectedTotpIds = selectedTotpIds + account.id
                                            },
                                            onShare = {
                                                val code = TotpGenerator.generateCode(account.secretKey)
                                                val formattedText = buildString {
                                                    appendLine("🛡️ 2FA Verification Code")
                                                    appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                                                    val label = if (account.issuer.isNotBlank()) "${account.accountName} (${account.issuer})" else account.accountName
                                                    appendLine("Account: $label")
                                                    appendLine("Code: $code")
                                                    appendLine("(Expires in ${timeRemaining}s)")
                                                }
                                                shareText(formattedText, "Share ${account.accountName} Code")
                                            },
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
                    }
                }
            }

            // 6. Floating Glassmorphic Bottom Dock (Cherry Red glowing pill & settings transition)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 18.dp)
                    .shadow(elevation = 16.dp, shape = RoundedCornerShape(32.dp))
                    .background(FloatingDockBackground, RoundedCornerShape(32.dp))
                    .border(1.dp, Color(0x35FFFFFF), RoundedCornerShape(32.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Tab 1: Passwords (Active Cherry Red Capsule Pill)
                    val isPasswordsSelected = pagerState.currentPage == 0
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .then(
                                if (isPasswordsSelected) {
                                    Modifier.background(
                                        brush = Brush.horizontalGradient(
                                            listOf(themeColors.primary, themeColors.dark)
                                        )
                                    )
                                } else {
                                    Modifier.background(Color.Transparent)
                                }
                            )
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                scope.launch { pagerState.animateScrollToPage(0) }
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = AppIcons.Key,
                            contentDescription = "Passwords Vault",
                            tint = if (isPasswordsSelected) Color.White else DockIconInactive,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Tab 2: 2FA TOTP Authenticator Shield
                    val isTotpSelected = pagerState.currentPage == 1
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .then(
                                if (isTotpSelected) {
                                    Modifier.background(
                                        brush = Brush.horizontalGradient(
                                            listOf(themeColors.primary, themeColors.dark)
                                        )
                                    )
                                } else {
                                    Modifier.background(Color.Transparent)
                                }
                            )
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                scope.launch { pagerState.animateScrollToPage(1) }
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = AppIcons.Shield,
                            contentDescription = "2FA Authenticator",
                            tint = if (isTotpSelected) Color.White else DockIconInactive,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Tab 3: Settings (Switches to full-screen Settings page)
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            isSettingsOpen = true
                        },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings",
                            tint = DockIconInactive,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Tab 4: Bright Glowing Accent "+" Add Button
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                brush = Brush.linearGradient(
                                    listOf(themeColors.vibrant, themeColors.primary)
                                )
                            )
                            .border(1.dp, Color(0x40FFFFFF), CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (pagerState.currentPage == 0) {
                                    showPasswordCreationSheet = true
                                } else {
                                    viewModel.showAddTotpDialog()
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Add New Item",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Two-Way Slider Password Creation Sheet (Manual Entry <-> Password Generator)
            if (showPasswordCreationSheet) {
                PasswordCreationSheet(
                    onDismiss = { showPasswordCreationSheet = false },
                    onSavePassword = { title, username, pass, url, notes, cat ->
                        viewModel.addPassword(title, username, pass, url, notes, cat)
                        scope.launch {
                            snackbarHostState.showSnackbar("Saved password for $title")
                        }
                    },
                    onCopyGeneratedPassword = { pass ->
                        copyToClipboard(pass, "Generated Password")
                    }
                )
            }

            // Snackbar Host: Located right above the bottom dock console
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 84.dp, start = 16.dp, end = 16.dp)
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(16.dp),
                    containerColor = Color(0xFF222432),
                    contentColor = Color.White,
                    actionColor = themeColors.light
                )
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

        val isDriveConnected by viewModel.isDriveConnected.collectAsState()
        val connectedDriveEmail by viewModel.connectedDriveEmail.collectAsState()
        val lastDriveBackupTime by viewModel.lastDriveBackupTime.collectAsState()
        val driveBackupFrequency by viewModel.driveBackupFrequency.collectAsState()
        val isDriveSyncing by viewModel.isDriveSyncing.collectAsState()
        val driveSyncMessage by viewModel.driveSyncMessage.collectAsState()

        if (showBackupDialog) {
            BackupDialog(
                onDismiss = { viewModel.hideBackupDialog() },
                onExportJson = onExportJson,
                onExportCsv = onExportCsv,
                onExportBitwardenCsv = onExportBitwardenCsv,
                onImport = onImport,
                isDriveConnected = isDriveConnected,
                connectedEmail = connectedDriveEmail,
                lastBackupTimeMillis = lastDriveBackupTime,
                backupFrequency = driveBackupFrequency,
                isDriveSyncing = isDriveSyncing,
                driveSyncMessage = driveSyncMessage,
                onConnectGoogleDrive = onConnectGoogleDrive,
                onDisconnectGoogleDrive = {
                    viewModel.disconnectGoogleDrive()
                    Toast.makeText(context, "Google Drive disconnected", Toast.LENGTH_SHORT).show()
                },
                onSetDriveBackupFrequency = { freq ->
                    viewModel.setDriveBackupFrequency(freq)
                    Toast.makeText(context, "Auto-backup set to ${freq.label}", Toast.LENGTH_SHORT).show()
                },
                onBackupToDriveNow = {
                    viewModel.backupToDriveNow { _, message ->
                        (context as? android.app.Activity)?.runOnUiThread {
                            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                        }
                    }
                },
                onRestoreFromDriveNow = {
                    viewModel.restoreFromDriveNow { _, message, _, _ ->
                        (context as? android.app.Activity)?.runOnUiThread {
                            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                        }
                    }
                },
                onConnectManualEmail = { email ->
                    viewModel.onGoogleAccountConnected(email, email, email.substringBefore("@"))
                    viewModel.verifyDriveAccessAfterSignIn()
                    Toast.makeText(context, "Connected Google Account: $email", Toast.LENGTH_SHORT).show()
                }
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

        val showRestorePinDialog by viewModel.showRestorePinDialog.collectAsState()
        val restorePinErrorMessage by viewModel.restorePinErrorMessage.collectAsState()

        if (showRestorePinDialog) {
            RestorePinDialog(
                onDismiss = { viewModel.hideRestorePinDialog() },
                onRestoreWithPin = { pin ->
                    viewModel.restoreFromDriveWithPin(pin) { success, msg, _, _ ->
                        (context as? android.app.Activity)?.runOnUiThread {
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                    }
                },
                errorMessage = restorePinErrorMessage
            )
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