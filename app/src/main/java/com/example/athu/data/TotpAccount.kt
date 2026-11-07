package com.example.athu.data

import java.util.UUID

data class TotpAccount(
    val accountName: String,
    val secretKey: String,
    val issuer: String = "",
    val id: String = UUID.randomUUID().toString(),
    val username: String = "",
    val password: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val lastModified: Long = System.currentTimeMillis()
)

data class PasswordEntry(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val username: String,
    val password: String,
    val url: String = "",
    val notes: String = "",
    val category: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val lastModified: Long = System.currentTimeMillis()
)

data class BackupData(
    val version: String = "1.0",
    val timestamp: Long = System.currentTimeMillis(),
    val totpAccounts: List<TotpAccount>,
    val passwords: List<PasswordEntry>
) 