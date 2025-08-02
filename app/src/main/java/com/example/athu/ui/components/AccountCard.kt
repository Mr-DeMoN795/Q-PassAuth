package com.example.athu.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.athu.data.TotpAccount
import com.example.athu.util.TotpGenerator

@Composable
fun AccountCard(
    account: TotpAccount,
    timeRemaining: Long,
    onDelete: () -> Unit,
    onCopyCode: (String) -> Unit = {}
) {
    val currentCode = remember(account.secretKey, timeRemaining) {
        TotpGenerator.generateCode(account.secretKey)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(8.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = account.accountName,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (account.issuer.isNotEmpty()) {
                        Text(
                            text = account.issuer,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete account"
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = currentCode,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clickable { onCopyCode(currentCode) }
                        .padding(8.dp)
                )

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${timeRemaining}s",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    LinearProgressIndicator(
                        progress = { timeRemaining / 30f },
                        modifier = Modifier
                            .width(60.dp)
                            .height(4.dp)
                    )
                }
            }
        }
    }
} 