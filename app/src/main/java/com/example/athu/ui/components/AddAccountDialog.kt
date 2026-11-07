package com.example.athu.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

@Composable
fun AddAccountDialog(
    onDismiss: () -> Unit,
    onAdd: (accountName: String, secretKey: String, issuer: String) -> Unit
) {
    var accountName by remember { mutableStateOf("") }
    var secretKey by remember { mutableStateOf("") }
    var issuer by remember { mutableStateOf("") }
    var isAccountNameError by remember { mutableStateOf(false) }
    var isSecretKeyError by remember { mutableStateOf(false) }
    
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
                    text = "Add TOTP Account",
                    style = MaterialTheme.typography.headlineSmall
                )
                
                Spacer(modifier = Modifier.height(16.dp))
                
                OutlinedTextField(
                    value = accountName,
                    onValueChange = { 
                        accountName = it
                        isAccountNameError = false
                    },
                    label = { Text("Account Name") },
                    isError = isAccountNameError,
                    modifier = Modifier.fillMaxWidth()
                )
                
                Spacer(modifier = Modifier.height(8.dp))
                
                OutlinedTextField(
                    value = secretKey,
                    onValueChange = { 
                        secretKey = it.uppercase()
                        isSecretKeyError = false
                    },
                    label = { Text("Secret Key (Base32)") },
                    isError = isSecretKeyError,
                    modifier = Modifier.fillMaxWidth()
                )
                
                Spacer(modifier = Modifier.height(8.dp))
                
                OutlinedTextField(
                    value = issuer,
                    onValueChange = { issuer = it },
                    label = { Text("Issuer (Optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
                
                Spacer(modifier = Modifier.height(16.dp))
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                    
                    Spacer(modifier = Modifier.width(8.dp))
                    
                    Button(
                        onClick = {
                            var hasError = false
                            
                            if (accountName.isBlank()) {
                                isAccountNameError = true
                                hasError = true
                            }
                            
                            if (secretKey.isBlank()) {
                                isSecretKeyError = true
                                hasError = true
                            }
                            
                            if (!hasError) {
                                onAdd(accountName.trim(), secretKey.trim(), issuer.trim())
                            }
                        }
                    ) {
                        Text("Add")
                    }
                }
            }
        }
    }
} 