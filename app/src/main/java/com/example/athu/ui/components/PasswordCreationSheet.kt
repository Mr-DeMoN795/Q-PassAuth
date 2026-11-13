package com.example.athu.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.athu.ui.theme.*
import com.example.athu.util.PasswordGenerator

enum class PasswordCreationMode {
    MANUAL_ENTRY,
    GENERATOR
}

enum class GeneratorType {
    PASSWORD,
    PASSPHRASE,
    PIN
}

/**
 * In-layout bottom sheet for adding a password manually OR generating strong passwords/passphrases/PINs.
 * Rendered within the Activity Compose hierarchy so it remains firmly behind the lock screen when paused.
 */
@Composable
fun PasswordCreationSheet(
    onDismiss: () -> Unit,
    onSavePassword: (title: String, username: String, pass: String, url: String, notes: String, category: String) -> Unit,
    onCopyGeneratedPassword: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val themeColors = LocalAppThemeColors.current
    BackHandler(onBack = onDismiss)

    var mode by remember { mutableStateOf(PasswordCreationMode.MANUAL_ENTRY) }
    var generatorType by remember { mutableStateOf(GeneratorType.PASSWORD) }

    // Manual Entry Form State
    var title by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("General") }
    var showPassword by remember { mutableStateOf(false) }

    // Generator Options State
    var length by remember { mutableIntStateOf(16) }
    var useUppercase by remember { mutableStateOf(true) }
    var useLowercase by remember { mutableStateOf(true) }
    var useDigits by remember { mutableStateOf(true) }
    var useSpecial by remember { mutableStateOf(true) }

    var passphraseWords by remember { mutableIntStateOf(4) }
    var passphraseSeparator by remember { mutableStateOf("-") }

    var pinLength by remember { mutableIntStateOf(6) }

    var currentGeneratedPassword by remember {
        mutableStateOf(
            PasswordGenerator.generatePassword(
                length = 16,
                includeUppercase = true,
                includeLowercase = true,
                includeNumbers = true,
                includeSymbols = true
            )
        )
    }

    fun regenerate() {
        currentGeneratedPassword = when (generatorType) {
            GeneratorType.PASSWORD -> PasswordGenerator.generatePassword(
                length = length,
                includeUppercase = useUppercase,
                includeLowercase = useLowercase,
                includeNumbers = useDigits,
                includeSymbols = useSpecial
            )
            GeneratorType.PASSPHRASE -> PasswordGenerator.generatePassphrase(
                wordCount = passphraseWords,
                separator = passphraseSeparator
            )
            GeneratorType.PIN -> PasswordGenerator.generatePin(
                length = pinLength
            )
        }
    }

    // Full-screen in-layout modal overlay with dark scrim
    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(150f)
            .background(Color(0x99000000))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { /* Intercept clicks on sheet */ }
                ),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = Color(0xFF1B1C26),
            contentColor = Color.White,
            border = BorderStroke(1.dp, Color(0x35FFFFFF))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 12.dp, bottom = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Drag handle pill at top
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0x55FFFFFF))
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Two-Way Segmented Slider Pill at Top: Add Password <-> Password Generator
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .background(Color(0xFF13141E), RoundedCornerShape(24.dp))
                        .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(24.dp))
                        .padding(4.dp)
                ) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        // Slide Choice 1: Add Password
                        val isManual = mode == PasswordCreationMode.MANUAL_ENTRY
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (isManual) themeColors.primary else Color.Transparent)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    mode = PasswordCreationMode.MANUAL_ENTRY
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Add Password",
                                fontSize = 14.sp,
                                fontWeight = if (isManual) FontWeight.Bold else FontWeight.Medium,
                                color = if (isManual) Color.White else M3TextSecondary
                            )
                        }

                        // Slide Choice 2: Password Generator
                        val isGen = mode == PasswordCreationMode.GENERATOR
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (isGen) themeColors.primary else Color.Transparent)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    mode = PasswordCreationMode.GENERATOR
                                    regenerate()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Password Generator",
                                fontSize = 14.sp,
                                fontWeight = if (isGen) FontWeight.Bold else FontWeight.Medium,
                                color = if (isGen) Color.White else M3TextSecondary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                AnimatedContent(
                    targetState = mode,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "mode_switch"
                ) { currentMode ->
                    when (currentMode) {
                        PasswordCreationMode.MANUAL_ENTRY -> {
                            // MANUAL ENTRY FORM
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                OutlinedTextField(
                                    value = title,
                                    onValueChange = { title = it },
                                    label = { Text("Title") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = themeColors.light,
                                        unfocusedBorderColor = Color(0x35FFFFFF),
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White
                                    )
                                )

                                OutlinedTextField(
                                    value = username,
                                    onValueChange = { username = it },
                                    label = { Text("Username or Email") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = themeColors.light,
                                        unfocusedBorderColor = Color(0x35FFFFFF),
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White
                                    )
                                )

                                OutlinedTextField(
                                    value = password,
                                    onValueChange = { password = it },
                                    label = { Text("Password") },
                                    singleLine = true,
                                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        IconButton(onClick = { showPassword = !showPassword }) {
                                            Icon(
                                                imageVector = if (showPassword) AppIcons.VisibilityOff else AppIcons.Visibility,
                                                contentDescription = null,
                                                tint = themeColors.light
                                            )
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = themeColors.light,
                                        unfocusedBorderColor = Color(0x35FFFFFF),
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White
                                    )
                                )

                                OutlinedTextField(
                                    value = url,
                                    onValueChange = { url = it },
                                    label = { Text("Website URL (optional)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = themeColors.light,
                                        unfocusedBorderColor = Color(0x35FFFFFF),
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White
                                    )
                                )

                                OutlinedTextField(
                                    value = notes,
                                    onValueChange = { notes = it },
                                    label = { Text("Notes (optional)") },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = themeColors.light,
                                        unfocusedBorderColor = Color(0x35FFFFFF),
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White
                                    )
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                Button(
                                    onClick = {
                                        if (title.isNotBlank() && password.isNotBlank()) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onSavePassword(title.trim(), username.trim(), password, url.trim(), notes.trim(), category)
                                            onDismiss()
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp),
                                    enabled = title.isNotBlank() && password.isNotBlank(),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = themeColors.primary)
                                ) {
                                    Text("Save Password", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                }
                            }
                        }

                        PasswordCreationMode.GENERATOR -> {
                            // GENERATOR VIEW WITH 3 MODES: PASSWORD, PASSPHRASE, PIN
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                // 3-Mode Selector Tabs
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .background(Color(0xFF13141E), RoundedCornerShape(22.dp))
                                        .border(1.dp, Color(0x20FFFFFF), RoundedCornerShape(22.dp))
                                        .padding(3.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    GeneratorType.values().forEach { type ->
                                        val isSelected = generatorType == type
                                        val label = when (type) {
                                            GeneratorType.PASSWORD -> "Password"
                                            GeneratorType.PASSPHRASE -> "Passphrase"
                                            GeneratorType.PIN -> "PIN"
                                        }
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(18.dp))
                                                .background(if (isSelected) themeColors.primary else Color.Transparent)
                                                .clickable {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    generatorType = type
                                                    regenerate()
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = label,
                                                fontSize = 13.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSelected) Color.White else M3TextSecondary
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                // Generated Value Preview Box
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color(0xFF13141E),
                                    border = BorderStroke(1.dp, Color(0x25FFFFFF)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = currentGeneratedPassword,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = if (currentGeneratedPassword.length > 20) 15.sp else 18.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            modifier = Modifier.weight(1f)
                                        )

                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            IconButton(onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                regenerate()
                                            }) {
                                                Icon(Icons.Default.Refresh, "Regenerate", tint = themeColors.light)
                                            }
                                            IconButton(onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                onCopyGeneratedPassword(currentGeneratedPassword)
                                            }) {
                                                Icon(AppIcons.ContentCopy, "Copy", tint = themeColors.light)
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                // Options depending on GeneratorType
                                when (generatorType) {
                                    GeneratorType.PASSWORD -> {
                                        // Password Length Slider
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("Password Length", fontSize = 14.sp, color = Color.White)
                                            Text("$length chars", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = themeColors.light)
                                        }

                                        Slider(
                                            value = length.toFloat(),
                                            onValueChange = {
                                                length = it.toInt()
                                                regenerate()
                                            },
                                            valueRange = 8f..32f,
                                            steps = 24,
                                            colors = SliderDefaults.colors(
                                                thumbColor = themeColors.primary,
                                                activeTrackColor = themeColors.primary
                                            )
                                        )

                                        Spacer(modifier = Modifier.height(6.dp))

                                        CharacterOptionRow(label = "Uppercase Letters (A-Z)", checked = useUppercase) {
                                            useUppercase = it; regenerate()
                                        }
                                        CharacterOptionRow(label = "Lowercase Letters (a-z)", checked = useLowercase) {
                                            useLowercase = it; regenerate()
                                        }
                                        CharacterOptionRow(label = "Digits & Numbers (0-9)", checked = useDigits) {
                                            useDigits = it; regenerate()
                                        }
                                        CharacterOptionRow(label = "Special Symbols (!@#$)", checked = useSpecial) {
                                            useSpecial = it; regenerate()
                                        }
                                    }

                                    GeneratorType.PASSPHRASE -> {
                                        // Passphrase Word Count
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("Number of Words", fontSize = 14.sp, color = Color.White)
                                            Text("$passphraseWords words", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = themeColors.light)
                                        }

                                        Slider(
                                            value = passphraseWords.toFloat(),
                                            onValueChange = {
                                                passphraseWords = it.toInt()
                                                regenerate()
                                            },
                                            valueRange = 3f..8f,
                                            steps = 5,
                                            colors = SliderDefaults.colors(
                                                thumbColor = themeColors.primary,
                                                activeTrackColor = themeColors.primary
                                            )
                                        )

                                        Spacer(modifier = Modifier.height(8.dp))

                                        // Separator selector
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Separator", fontSize = 14.sp, color = Color.White)
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                listOf("-" to "Hyphen", " " to "Space", "." to "Dot", "_" to "Underscore").forEach { (sep, name) ->
                                                    val isSel = passphraseSeparator == sep
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .background(if (isSel) themeColors.primary else Color(0xFF13141E))
                                                            .border(1.dp, if (isSel) themeColors.light else Color(0x35FFFFFF), RoundedCornerShape(10.dp))
                                                            .clickable {
                                                                passphraseSeparator = sep
                                                                regenerate()
                                                             }
                                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                                    ) {
                                                        Text(name, fontSize = 12.sp, color = if (isSel) Color.White else M3TextSecondary)
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    GeneratorType.PIN -> {
                                        // PIN Length
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("PIN Length", fontSize = 14.sp, color = Color.White)
                                            Text("$pinLength digits", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = themeColors.light)
                                        }

                                        Slider(
                                            value = pinLength.toFloat(),
                                            onValueChange = {
                                                pinLength = it.toInt()
                                                regenerate()
                                            },
                                            valueRange = 4f..12f,
                                            steps = 8,
                                            colors = SliderDefaults.colors(
                                                thumbColor = themeColors.primary,
                                                activeTrackColor = themeColors.primary
                                            )
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(18.dp))

                                // "Use This Password in New Entry" Button
                                Button(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        password = currentGeneratedPassword
                                        mode = PasswordCreationMode.MANUAL_ENTRY
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = themeColors.primary)
                                ) {
                                    Icon(AppIcons.Key, null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Use in Add Password", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CharacterOptionRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val themeColors = LocalAppThemeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 14.sp, color = M3TextSecondary)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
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
}
