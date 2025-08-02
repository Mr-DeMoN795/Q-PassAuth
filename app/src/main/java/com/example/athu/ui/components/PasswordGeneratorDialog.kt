package com.example.athu.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.athu.util.PasswordGenerator

@Composable
fun PasswordGeneratorDialog(
    onDismiss: () -> Unit,
    onGeneratePassword: (String) -> Unit,
    onCopyPassword: (String) -> Unit = {}
) {
    var passwordLength by remember { mutableStateOf(16) }
    var includeUppercase by remember { mutableStateOf(true) }
    var includeLowercase by remember { mutableStateOf(true) }
    var includeNumbers by remember { mutableStateOf(true) }
    var includeSymbols by remember { mutableStateOf(true) }
    var generatedPassword by remember { mutableStateOf("") }
    var passwordType by remember { mutableStateOf("password") } // password, passphrase, pin
    var wordCount by remember { mutableStateOf(4) }
    var pinLength by remember { mutableStateOf(6) }
    
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Text(
                    text = "Password Generator",
                    style = MaterialTheme.typography.headlineSmall
                )
                
                Spacer(modifier = Modifier.height(16.dp))
                
                // Password Type Selection
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    FilterChip(
                        selected = passwordType == "password",
                        onClick = { passwordType = "password" },
                        label = { Text("Password") }
                    )
                    FilterChip(
                        selected = passwordType == "passphrase",
                        onClick = { passwordType = "passphrase" },
                        label = { Text("Passphrase") }
                    )
                    FilterChip(
                        selected = passwordType == "pin",
                        onClick = { passwordType = "pin" },
                        label = { Text("PIN") }
                    )
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                
                // Password Options
                when (passwordType) {
                    "password" -> {
                        Text("Length: $passwordLength")
                        Slider(
                            value = passwordLength.toFloat(),
                            onValueChange = { passwordLength = it.toInt() },
                            valueRange = 8f..32f,
                            steps = 24
                        )
                        
                        Spacer(modifier = Modifier.height(8.dp))
                        
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = includeUppercase,
                                    onCheckedChange = { includeUppercase = it }
                                )
                                Text("Uppercase")
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = includeLowercase,
                                    onCheckedChange = { includeLowercase = it }
                                )
                                Text("Lowercase")
                            }
                        }
                        
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = includeNumbers,
                                    onCheckedChange = { includeNumbers = it }
                                )
                                Text("Numbers")
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = includeSymbols,
                                    onCheckedChange = { includeSymbols = it }
                                )
                                Text("Symbols")
                            }
                        }
                    }
                    "passphrase" -> {
                        Text("Word Count: $wordCount")
                        Slider(
                            value = wordCount.toFloat(),
                            onValueChange = { wordCount = it.toInt() },
                            valueRange = 3f..8f,
                            steps = 5
                        )
                        Text("Generate a memorable passphrase")
                    }
                    "pin" -> {
                        Text("PIN Length: $pinLength")
                        Slider(
                            value = pinLength.toFloat(),
                            onValueChange = { pinLength = it.toInt() },
                            valueRange = 4f..12f,
                            steps = 8
                        )
                        Text("Generate a numeric PIN")
                    }
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                
                // Generated Password Display
                if (generatedPassword.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = generatedPassword,
                            onValueChange = { },
                            label = { Text("Generated Password") },
                            modifier = Modifier.weight(1f),
                            readOnly = true
                        )
                        
                        Spacer(modifier = Modifier.width(8.dp))
                        
                        Button(
                            onClick = { onCopyPassword(generatedPassword) }
                        ) {
                            Text("Copy")
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                }
                
                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                    
                    Row {
                        Button(
                            onClick = {
                                generatedPassword = when (passwordType) {
                                    "password" -> {
                                        PasswordGenerator.generatePassword(
                                            length = passwordLength,
                                            includeUppercase = includeUppercase,
                                            includeLowercase = includeLowercase,
                                            includeNumbers = includeNumbers,
                                            includeSymbols = includeSymbols
                                        )
                                    }
                                    "passphrase" -> {
                                        PasswordGenerator.generatePassphrase(wordCount)
                                    }
                                    "pin" -> {
                                        PasswordGenerator.generatePin(pinLength)
                                    }
                                    else -> ""
                                }
                            }
                        ) {
                            Text("Generate")
                        }
                        
                        Spacer(modifier = Modifier.width(8.dp))
                        
                        if (generatedPassword.isNotEmpty()) {
                            Button(
                                onClick = { onGeneratePassword(generatedPassword) }
                            ) {
                                Text("Use")
                            }
                        }
                    }
                }
            }
        }
    }
} 