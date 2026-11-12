package com.example.athu.util

import android.content.Context
import com.example.athu.data.TotpAccount
import com.example.athu.data.PasswordEntry
import java.io.File
import java.io.FileWriter
import java.util.UUID

class CsvStorage(private val context: Context) {
    private val totpFileName = "totp_accounts.csv"
    private val passwordsFileName = "passwords.csv"

    // TOTP Accounts Storage
    fun saveTotpAccounts(accounts: List<TotpAccount>) {
        try {
            val file = File(context.filesDir, totpFileName)
            FileWriter(file).use { writer ->
                writer.write("id,accountName,secretKey,issuer,username,password,notes,createdAt,lastModified\n")
                accounts.forEach { account ->
                    val row = listOf(
                        account.id,
                        account.accountName,
                        account.secretKey,
                        account.issuer,
                        account.username,
                        account.password,
                        account.notes,
                        account.createdAt.toString(),
                        account.lastModified.toString()
                    )
                    writer.write(CsvUtils.joinRow(row) + "\n")
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun loadTotpAccounts(): List<TotpAccount> {
        return try {
            val file = File(context.filesDir, totpFileName)
            if (!file.exists()) {
                return emptyList()
            }

            val content = file.readText()
            val rows = CsvUtils.parse(content)
            if (rows.isEmpty()) return emptyList()

            // Skip header if it matches header keywords
            val dataRows = if (rows[0].getOrNull(0)?.lowercase() == "id" ||
                rows[0].getOrNull(1)?.lowercase()?.contains("name") == true) {
                rows.drop(1)
            } else {
                rows
            }

            val accounts = mutableListOf<TotpAccount>()
            for (parts in dataRows) {
                if (parts.size >= 2) {
                    val id = parts.getOrNull(0)?.ifBlank { UUID.randomUUID().toString() } ?: UUID.randomUUID().toString()
                    val accountName = parts.getOrElse(1) { "" }
                    val secretKey = parts.getOrElse(2) { "" }
                    val issuer = parts.getOrElse(3) { "" }
                    val username = parts.getOrElse(4) { "" }
                    val password = parts.getOrElse(5) { "" }
                    val notes = parts.getOrElse(6) { "" }
                    val createdAt = parts.getOrNull(7)?.toLongOrNull() ?: System.currentTimeMillis()
                    val lastModified = parts.getOrNull(8)?.toLongOrNull() ?: System.currentTimeMillis()

                    if (accountName.isNotBlank() || secretKey.isNotBlank()) {
                        accounts.add(
                            TotpAccount(
                                id = id,
                                accountName = accountName,
                                secretKey = secretKey,
                                issuer = issuer,
                                username = username,
                                password = password,
                                notes = notes,
                                createdAt = createdAt,
                                lastModified = lastModified
                            )
                        )
                    }
                }
            }
            accounts
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    // Passwords Storage
    fun savePasswords(passwords: List<PasswordEntry>) {
        try {
            val file = File(context.filesDir, passwordsFileName)
            FileWriter(file).use { writer ->
                writer.write("id,title,username,password,url,notes,category,createdAt,lastModified\n")
                passwords.forEach { password ->
                    val row = listOf(
                        password.id,
                        password.title,
                        password.username,
                        password.password,
                        password.url,
                        password.notes,
                        password.category,
                        password.createdAt.toString(),
                        password.lastModified.toString()
                    )
                    writer.write(CsvUtils.joinRow(row) + "\n")
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun loadPasswords(): List<PasswordEntry> {
        return try {
            val file = File(context.filesDir, passwordsFileName)
            if (!file.exists()) {
                return emptyList()
            }

            val content = file.readText()
            val rows = CsvUtils.parse(content)
            if (rows.isEmpty()) return emptyList()

            // Skip header
            val dataRows = if (rows[0].getOrNull(0)?.lowercase() == "id" ||
                rows[0].getOrNull(1)?.lowercase()?.contains("title") == true) {
                rows.drop(1)
            } else {
                rows
            }

            val passwords = mutableListOf<PasswordEntry>()
            for (parts in dataRows) {
                if (parts.size >= 2) {
                    val id = parts.getOrNull(0)?.ifBlank { UUID.randomUUID().toString() } ?: UUID.randomUUID().toString()
                    val title = parts.getOrElse(1) { "" }
                    val username = parts.getOrElse(2) { "" }
                    val password = parts.getOrElse(3) { "" }
                    val url = parts.getOrElse(4) { "" }
                    val notes = parts.getOrElse(5) { "" }
                    val category = parts.getOrElse(6) { "" }
                    val createdAt = parts.getOrNull(7)?.toLongOrNull() ?: System.currentTimeMillis()
                    val lastModified = parts.getOrNull(8)?.toLongOrNull() ?: System.currentTimeMillis()

                    if (title.isNotBlank() || username.isNotBlank() || password.isNotBlank()) {
                        passwords.add(
                            PasswordEntry(
                                id = id,
                                title = title,
                                username = username,
                                password = password,
                                url = url,
                                notes = notes,
                                category = category,
                                createdAt = createdAt,
                                lastModified = lastModified
                            )
                        )
                    }
                }
            }
            passwords
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    // Legacy support
    fun saveAccounts(accounts: List<TotpAccount>) = saveTotpAccounts(accounts)
    fun loadAccounts(): List<TotpAccount> = loadTotpAccounts()
}