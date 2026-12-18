package com.example.athu.ui.components

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.athu.ui.AuthViewModel
import com.example.athu.ui.theme.*
import com.example.athu.util.DriveBackupFrequency
import com.example.athu.util.GoogleDriveClient
import java.text.SimpleDateFormat
import java.util.*

/**
 * Dedicated full-screen Settings & Security page.
 * Displays Google profile with photo, username, and email when connected,
 * manages AutoFill, PIN/Biometrics, and Backup/Restore without popup modals.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: AuthViewModel,
    onBack: () -> Unit,
    onExportJson: () -> Unit,
    onExportCsv: () -> Unit,
    onExportBitwardenCsv: () -> Unit,
    onImport: () -> Unit,
    onConnectGoogleDrive: () -> Unit,
    isAutofillEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    val isLockScreenEnabled by viewModel.isLockScreenEnabled.collectAsState()
    val isFingerprintEnabled by viewModel.isFingerprintEnabled.collectAsState()
    val lockTimeoutSeconds by viewModel.lockTimeoutSeconds.collectAsState()

    val isDriveConnected by viewModel.isDriveConnected.collectAsState()
    val connectedDriveEmail by viewModel.connectedDriveEmail.collectAsState()
    val connectedDisplayName by viewModel.connectedDriveDisplayName.collectAsState()
    val connectedPhotoUrl by viewModel.connectedDrivePhotoUrl.collectAsState()
    val lastDriveBackupTime by viewModel.lastDriveBackupTime.collectAsState()
    val driveBackupFrequency by viewModel.driveBackupFrequency.collectAsState()
    val isDriveSyncing by viewModel.isDriveSyncing.collectAsState()
    val driveSyncMessage by viewModel.driveSyncMessage.collectAsState()
    val driveStatusIsError by viewModel.driveStatusIsError.collectAsState()
    val vaultPasswords by viewModel.passwords.collectAsState()
    val vaultTotpAccounts by viewModel.totpAccounts.collectAsState()

    var showManualEmailDialog by remember { mutableStateOf(false) }
    var manualEmailInput by remember { mutableStateOf("") }
    var showFrequencyDropdown by remember { mutableStateOf(false) }

    val themeColors = LocalAppThemeColors.current
    val currentThemePrimaryColor by viewModel.themePrimaryColor.collectAsState()
    val showRestorePinDialog by viewModel.showRestorePinDialog.collectAsState()
    val restorePinErrorMessage by viewModel.restorePinErrorMessage.collectAsState()

    val ambientBackground = Brush.verticalGradient(
        0.0f to themeColors.gradientTop,
        0.20f to themeColors.gradientMid,
        0.45f to themeColors.gradientDark,
        1.0f to M3ObsidianDark
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ambientBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter)
        ) {
            // Top App Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onBack()
                    },
                    modifier = Modifier.size(42.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to Vault",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = "Settings & Security",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = Color.White
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 8.dp, bottom = 48.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // SECTION 1: GOOGLE ACCOUNT & CLOUD BACKUP
                item {
                    SettingsCard(title = "Google Account & Cloud Backup", icon = AppIcons.CloudSync) {
                        if (isDriveConnected && !connectedDriveEmail.isNullOrBlank()) {
                            // Connected Google Profile Header
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier.size(54.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!connectedPhotoUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(connectedPhotoUrl)
                                                .crossfade(true)
                                                .build(),
                                            contentDescription = "Google Profile Picture",
                                            modifier = Modifier
                                                .size(52.dp)
                                                .clip(CircleShape)
                                                .border(1.5.dp, Color(0x45FFFFFF), CircleShape),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        val initial = (connectedDisplayName?.trim()?.take(1)
                                            ?: connectedDriveEmail?.trim()?.take(1) ?: "G").uppercase()
                                        Box(
                                            modifier = Modifier
                                                .size(52.dp)
                                                .background(
                                                    brush = Brush.linearGradient(
                                                        listOf(Color(0xFFEA4335), Color(0xFF4285F4))
                                                    ),
                                                    shape = CircleShape
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = initial,
                                                fontSize = 22.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                        }
                                    }

                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .align(Alignment.BottomEnd)
                                            .background(Color(0xFF1B1C26), CircleShape)
                                            .border(1.5.dp, Color(0xFF1B1C26), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        BrandAvatar(title = "Google", modifier = Modifier.size(16.dp))
                                    }
                                }

                                Spacer(modifier = Modifier.width(14.dp))

                                val displayUserName = connectedDisplayName?.ifBlank { null }
                                    ?: connectedDriveEmail?.substringBefore("@")
                                    ?: "Google User"

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = displayUserName,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = Color.White
                                    )
                                    Spacer(modifier = Modifier.height(1.dp))
                                    Text(
                                        text = connectedDriveEmail!!,
                                        fontSize = 13.sp,
                                        color = M3TextSecondary
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .background(
                                                    if (driveStatusIsError) Color(0xFFFFB300) else M3Success,
                                                    CircleShape
                                                )
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Google Drive AppData",
                                            fontSize = 11.sp,
                                            color = if (driveStatusIsError) Color(0xFFFFB300) else M3Success,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }

                                TextButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.disconnectGoogleDrive()
                                        Toast.makeText(context, "Signed out of Google Drive", Toast.LENGTH_SHORT).show()
                                    }
                                ) {
                                    Text("Sign Out", color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            // Sync Status & Local Vault Summary Card
                            val statusBorderColor = if (driveStatusIsError) {
                                MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
                            } else {
                                Color(0x24FFFFFF)
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF13141E),
                                border = BorderStroke(1.dp, statusBorderColor),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Cloud Sync Status", fontSize = 13.sp, color = M3TextSecondary)
                                        if (isDriveSyncing) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(14.dp),
                                                    strokeWidth = 2.dp,
                                                    color = themeColors.light
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Syncing...", fontSize = 12.sp, color = themeColors.light, fontWeight = FontWeight.SemiBold)
                                            }
                                        } else if (driveStatusIsError) {
                                            Text("Attention Needed", fontSize = 12.sp, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                                        } else {
                                            Text("Ready", fontSize = 12.sp, color = M3Success, fontWeight = FontWeight.SemiBold)
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Local vault: ${vaultPasswords.size} passwords · ${vaultTotpAccounts.size} 2FA codes",
                                        fontSize = 12.sp,
                                        color = Color.White.copy(alpha = 0.8f)
                                    )

                                    if (lastDriveBackupTime > 0) {
                                        Spacer(modifier = Modifier.height(3.dp))
                                        val formattedDate = SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault())
                                            .format(Date(lastDriveBackupTime))
                                        Text(
                                            text = "Last backup: $formattedDate",
                                            fontSize = 12.sp,
                                            color = Color.White.copy(alpha = 0.85f)
                                        )
                                    }

                                    if (!driveSyncMessage.isNullOrBlank()) {
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = driveSyncMessage!!,
                                            fontSize = 12.sp,
                                            color = if (driveStatusIsError) MaterialTheme.colorScheme.error else M3TextSecondary
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            // Action Buttons: Backup Now & Restore
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        viewModel.backupToDriveNow { _, message ->
                                            (context as? Activity)?.runOnUiThread {
                                                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = themeColors.primary),
                                    shape = RoundedCornerShape(14.dp),
                                    enabled = !isDriveSyncing
                                ) {
                                    Icon(AppIcons.FileUpload, null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Backup Now", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }

                                OutlinedButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        viewModel.restoreFromDriveNow { _, message, _, _ ->
                                            (context as? Activity)?.runOnUiThread {
                                                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, Color(0x40FFFFFF)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                    enabled = !isDriveSyncing
                                ) {
                                    Icon(AppIcons.FileDownload, null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Restore", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Auto-Backup Frequency Selector
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showFrequencyDropdown = true }
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Auto-Backup Frequency", fontSize = 14.sp, color = Color.White)
                                    Text(driveBackupFrequency.label, fontSize = 12.sp, color = themeColors.light)
                                }

                                Box {
                                    IconButton(onClick = { showFrequencyDropdown = true }) {
                                        Icon(Icons.Default.ArrowDropDown, contentDescription = "Select Frequency", tint = Color.White)
                                    }
                                    DropdownMenu(
                                        expanded = showFrequencyDropdown,
                                        onDismissRequest = { showFrequencyDropdown = false },
                                        modifier = Modifier.background(Color(0xFF222432))
                                    ) {
                                        DriveBackupFrequency.entries.forEach { freq ->
                                            DropdownMenuItem(
                                                text = { Text(freq.label, color = Color.White) },
                                                onClick = {
                                                    showFrequencyDropdown = false
                                                    viewModel.setDriveBackupFrequency(freq)
                                                    Toast.makeText(context, "Frequency: ${freq.label}", Toast.LENGTH_SHORT).show()
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            // Disconnected State
                            Text(
                                text = "Sign in with your Google account to back up and restore your passwords & 2FA codes directly to your private Google Drive.",
                                fontSize = 13.sp,
                                color = M3TextSecondary,
                                lineHeight = 18.sp
                            )

                            if (driveStatusIsError && !driveSyncMessage.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                val sha1 = remember(context) { GoogleDriveClient.getAppSigningSha1(context) }
                                val isConfigError = driveSyncMessage!!.contains("SHA-1", ignoreCase = true)
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                        Text(
                                            text = driveSyncMessage!!,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.error,
                                            lineHeight = 16.sp
                                        )
                                        if (isConfigError && !sha1.isNullOrBlank()) {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            OutlinedButton(
                                                onClick = {
                                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                                    clipboard.setPrimaryClip(
                                                        android.content.ClipData.newPlainText(
                                                            "Android OAuth Info",
                                                            "Package: ${context.packageName}\nSHA-1: $sha1"
                                                        )
                                                    )
                                                    Toast.makeText(context, "Copied package & SHA-1 fingerprint", Toast.LENGTH_SHORT).show()
                                                },
                                                modifier = Modifier.height(36.dp),
                                                shape = RoundedCornerShape(10.dp),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                                            ) {
                                                Icon(
                                                    AppIcons.ContentCopy,
                                                    contentDescription = "Copy Package and SHA-1",
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    "Copy Package & SHA-1",
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Button(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onConnectGoogleDrive()
                                },
                                enabled = !isDriveSyncing,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = themeColors.primary),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                if (isDriveSyncing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.White
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Connecting...", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                } else {
                                    Icon(AppIcons.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Sign In with Google", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            TextButton(
                                onClick = { showManualEmailDialog = true },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !isDriveSyncing
                            ) {
                                Text("Or connect manually with email", fontSize = 12.sp, color = M3TextSecondary)
                            }
                        }
                    }
                }

                // SECTION 2: APP COLOR THEME & SEGMENT PICKER
                item {
                    ColorThemeCard(
                        currentThemeColor = currentThemePrimaryColor,
                        onApplyColor = { chosenColor ->
                            viewModel.setThemePrimaryColor(chosenColor.toArgb())
                            Toast.makeText(context, "Theme color updated!", Toast.LENGTH_SHORT).show()
                        },
                        onResetColor = {
                            viewModel.resetThemeColor()
                            Toast.makeText(context, "Reset to default Cherry Red", Toast.LENGTH_SHORT).show()
                        }
                    )
                }

                // SECTION 3: SYSTEM AUTOFILL STATUS & SETUP
                item {
                    SettingsCard(title = "AutoFill Service", icon = AppIcons.MagicWand) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Android AutoFill Service", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                                Text(
                                    text = if (isAutofillEnabled) "Active · Passwords will autofill in apps & browsers" else "Disabled · Tap below to enable in system settings",
                                    fontSize = 12.sp,
                                    color = if (isAutofillEnabled) M3Success else M3TextSecondary
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .background(
                                        if (isAutofillEnabled) Color(0x2200E676) else Color(0x22FFA000),
                                        RoundedCornerShape(8.dp)
                                    )
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = if (isAutofillEnabled) "Enabled" else "Not Active",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isAutofillEnabled) M3Success else Color(0xFFFFB300)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                try {
                                    val intent = Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    }
                                    context.startActivity(intent)
                                } catch (_: Exception) {
                                    try {
                                        context.startActivity(Intent(Settings.ACTION_SETTINGS))
                                    } catch (_: Exception) {}
                                }
                                Toast.makeText(context, "Select 'Offline Password Manager' as AutoFill provider", Toast.LENGTH_LONG).show()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0x35FFFFFF)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                        ) {
                            Text("Open Android AutoFill Settings", fontSize = 13.sp)
                        }
                    }
                }

                // SECTION 3: APP SECURITY, PIN & BIOMETRICS
                item {
                    SettingsCard(title = "Security & PIN Lock", icon = AppIcons.Security) {
                        // Toggle App Lock
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Require PIN to Open App", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                                Text("Encrypt and lock the vault on exit", fontSize = 12.sp, color = M3TextSecondary)
                            }
                            Switch(
                                checked = isLockScreenEnabled,
                                onCheckedChange = { checked ->
                                    viewModel.toggleLockScreen(checked)
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = themeColors.primary,
                                    checkedBorderColor = themeColors.primary,
                                    uncheckedThumbColor = Color(0xFFD6D9E6),
                                    uncheckedTrackColor = Color(0xFF2B2E3F),
                                    uncheckedBorderColor = Color(0xFF6E7491)
                                )
                            )
                        }

                        if (isLockScreenEnabled) {
                            Spacer(modifier = Modifier.height(12.dp))

                            // Biometrics Toggle
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Fingerprint / Biometric Unlock", fontSize = 14.sp, color = Color.White)
                                    Text("Unlock instantly with fingerprint", fontSize = 12.sp, color = M3TextSecondary)
                                }
                                Switch(
                                    checked = isFingerprintEnabled,
                                    onCheckedChange = { viewModel.toggleFingerprint(it) },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = themeColors.primary,
                                        checkedBorderColor = themeColors.primary,
                                        uncheckedThumbColor = Color(0xFFD6D9E6),
                                        uncheckedTrackColor = Color(0xFF2B2E3F),
                                        uncheckedBorderColor = Color(0xFF6E7491)
                                    )
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Change PIN Button
                            Button(
                                onClick = {
                                    viewModel.showPinSetup()
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF282C3D)),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(AppIcons.Key, null, modifier = Modifier.size(16.dp), tint = Color.White)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Set or Change Master PIN", fontSize = 13.sp, color = Color.White)
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Auto-Lock Timeout
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Auto-Lock Timeout", fontSize = 14.sp, color = Color.White)
                                val timeoutText = when (lockTimeoutSeconds) {
                                    0 -> "Immediate"
                                    30 -> "30 seconds"
                                    60 -> "1 minute"
                                    300 -> "5 minutes"
                                    else -> "$lockTimeoutSeconds s"
                                }
                                TextButton(
                                    onClick = {
                                        val nextTimeout = when (lockTimeoutSeconds) {
                                            0 -> 30
                                            30 -> 60
                                            60 -> 300
                                            else -> 0
                                        }
                                        viewModel.setLockTimeout(nextTimeout)
                                    }
                                ) {
                                    Text(timeoutText, color = themeColors.light, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }

                // SECTION 4: DATA EXPORT & IMPORT (Tools section was removed per user request)
                item {
                    SettingsCard(title = "Data Management", icon = AppIcons.FileUpload) {
                        Text(
                            text = "Export your passwords for safe offline storage, or restore them from backup files.",
                            fontSize = 12.sp,
                            color = M3TextSecondary
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onExportJson,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Color(0x35FFFFFF)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                            ) {
                                Text("JSON", fontSize = 12.sp)
                            }

                            OutlinedButton(
                                onClick = onExportCsv,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Color(0x35FFFFFF)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                            ) {
                                Text("CSV", fontSize = 12.sp)
                            }

                            OutlinedButton(
                                onClick = onExportBitwardenCsv,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Color(0x35FFFFFF)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                            ) {
                                Text("Bitwarden", fontSize = 11.sp)
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Button(
                            onClick = onImport,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF282C3D))
                        ) {
                            Icon(AppIcons.FileDownload, null, modifier = Modifier.size(16.dp), tint = Color.White)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Import Backup File", fontSize = 13.sp, color = Color.White)
                        }
                    }
                }

                // SECTION 5: IMMEDIATE LOCK VAULT
                item {
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.lockApp()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4A0006)),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                    ) {
                        Icon(AppIcons.Security, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Lock Vault Immediately", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
            }
        }

        // Manual Email Entry Dialog
        if (showManualEmailDialog) {
            AlertDialog(
                onDismissRequest = { showManualEmailDialog = false },
                title = { Text("Connect Google Account Email", color = Color.White) },
                text = {
                    Column {
                        Text(
                            "Enter your Google account email to link it with Cloud Backup:",
                            fontSize = 13.sp,
                            color = M3TextSecondary
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = manualEmailInput,
                            onValueChange = { manualEmailInput = it },
                            placeholder = { Text("user@gmail.com") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val trimmed = manualEmailInput.trim()
                            if (trimmed.isNotBlank() && trimmed.contains("@")) {
                                viewModel.onGoogleAccountConnected(trimmed, trimmed, trimmed.substringBefore("@"))
                                viewModel.verifyDriveAccessAfterSignIn()
                                Toast.makeText(context, "Connected: $trimmed", Toast.LENGTH_SHORT).show()
                                showManualEmailDialog = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = themeColors.primary)
                    ) {
                        Text("Connect")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showManualEmailDialog = false }) {
                        Text("Cancel", color = M3TextSecondary)
                    }
                },
                containerColor = Color(0xFF1F212E)
            )
        }

        // Dedicated PIN/Password Prompt Dialog for Google Drive Decryption
        if (showRestorePinDialog) {
            RestorePinDialog(
                onDismiss = { viewModel.hideRestorePinDialog() },
                onRestoreWithPin = { pin ->
                    viewModel.restoreFromDriveWithPin(pin) { success, msg, _, _ ->
                        (context as? Activity)?.runOnUiThread {
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                    }
                },
                errorMessage = restorePinErrorMessage
            )
        }
    }
}

/**
 * Interactive Color Theme picker with preset segment chips, draggable hue spectrum slider,
 * live preview swatch, and apply button.
 */
@Composable
private fun ColorThemeCard(
    currentThemeColor: Color,
    onApplyColor: (Color) -> Unit,
    onResetColor: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val density = androidx.compose.ui.platform.LocalDensity.current

    val initialHue = remember(currentThemeColor) {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(currentThemeColor.toArgb(), hsv)
        hsv[0]
    }

    var selectedHue by remember(initialHue) { mutableFloatStateOf(initialHue) }
    var pendingColor by remember(currentThemeColor) { mutableStateOf(currentThemeColor) }

    val rainbowBrush = remember {
        Brush.horizontalGradient(
            colors = listOf(
                Color(0xFFFF0000), // 0° Red
                Color(0xFFFF7F00), // 30° Orange
                Color(0xFFFFFF00), // 60° Yellow
                Color(0xFF00FF00), // 120° Green
                Color(0xFF00FFFF), // 180° Cyan
                Color(0xFF0000FF), // 240° Blue
                Color(0xFF7F00FF), // 270° Violet
                Color(0xFFFF00FF), // 300° Magenta
                Color(0xFFFF0000)  // 360° Red
            )
        )
    }

    SettingsCard(title = "App Theme Color", icon = AppIcons.Tune) {
        Text(
            text = "Slide the circle anywhere along the color slider to pick your favorite theme color, then tap Apply.",
            fontSize = 13.sp,
            color = M3TextSecondary,
            lineHeight = 17.sp
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Segment Hue Spectrum Slider with Draggable Circle Thumb
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val thumbSizePx = with(density) { 32.dp.toPx() }
                        val maxTravelPx = (size.width - thumbSizePx).coerceAtLeast(1f)
                        val ratio = ((offset.x - thumbSizePx / 2f) / maxTravelPx).coerceIn(0f, 1f)
                        selectedHue = ratio * 360f
                        val argb = android.graphics.Color.HSVToColor(floatArrayOf(selectedHue, 0.95f, 0.92f))
                        pendingColor = Color(argb)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val thumbSizePx = with(density) { 32.dp.toPx() }
                        val maxTravelPx = (size.width - thumbSizePx).coerceAtLeast(1f)
                        val ratio = ((change.position.x - thumbSizePx / 2f) / maxTravelPx).coerceIn(0f, 1f)
                        selectedHue = ratio * 360f
                        val argb = android.graphics.Color.HSVToColor(floatArrayOf(selectedHue, 0.95f, 0.92f))
                        pendingColor = Color(argb)
                    }
                },
            contentAlignment = Alignment.CenterStart
        ) {
            val totalWidthPx = constraints.maxWidth.toFloat()
            val thumbSizePx = with(density) { 32.dp.toPx() }
            val maxTravelPx = (totalWidthPx - thumbSizePx).coerceAtLeast(1f)
            val thumbXPx = ((selectedHue / 360f) * maxTravelPx).coerceIn(0f, maxTravelPx)

            // Rainbow spectrum track
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(rainbowBrush)
                    .border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(12.dp))
            )

            // Movable circle thumb
            Box(
                modifier = Modifier
                    .offset { IntOffset(thumbXPx.toInt(), 0) }
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(pendingColor)
                    .border(3.5.dp, Color.White, CircleShape)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Color Swatch Preview & Reset Action
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF13141E),
            border = BorderStroke(1.dp, Color(0x25FFFFFF)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(pendingColor)
                            .border(1.5.dp, Color.White, CircleShape)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    val hex = String.format("#%06X", (0xFFFFFF and pendingColor.toArgb()))
                    Column {
                        Text("Selected Color", fontSize = 11.sp, color = M3TextSecondary)
                        Text(hex, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }

                TextButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onResetColor()
                        pendingColor = CherryRedPrimary
                        val hsv = FloatArray(3)
                        android.graphics.Color.colorToHSV(CherryRedPrimary.toArgb(), hsv)
                        selectedHue = hsv[0]
                    }
                ) {
                    Text("Reset to Red", fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Apply Button
        Button(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onApplyColor(pendingColor)
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp),
            shape = RoundedCornerShape(23.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = pendingColor,
                contentColor = Color.White
            )
        ) {
            Icon(AppIcons.Save, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Apply Color",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    val themeColors = LocalAppThemeColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = FrostedPillBackground,
        border = BorderStroke(1.dp, FrostedPillBorder)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 12.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = themeColors.light,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = Color.White
                )
            }
            content()
        }
    }
}
