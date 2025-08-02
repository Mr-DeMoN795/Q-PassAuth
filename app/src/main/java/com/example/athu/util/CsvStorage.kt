package com.example.athu.util

import android.content.Context
import com.example.athu.data.TotpAccount
import com.example.athu.data.PasswordEntry
import java.io.File
import java.io.FileWriter
import java.io.BufferedReader
import java.io.FileReader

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
                    writer.write("${account.id},${account.accountName},${account.secretKey},${account.issuer},")
                    writer.write("${account.username},${account.password},${account.notes},${account.createdAt},${account.lastModified}\n")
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
            
            val accounts = mutableListOf<TotpAccount>()
            BufferedReader(FileReader(file)).use { reader ->
                // Skip header
                reader.readLine()
                
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    val parts = line!!.split(",")
                    if (parts.size >= 9) {
                        accounts.add(
                            TotpAccount(
                                id = parts[0],
                                accountName = parts[1],
                                secretKey = parts[2],
                                issuer = parts[3],
                                username = parts[4],
                                password = parts[5],
                                notes = parts[6],
                                createdAt = parts[7].toLongOrNull() ?: System.currentTimeMillis(),
                                lastModified = parts[8].toLongOrNull() ?: System.currentTimeMillis()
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
                    writer.write("${password.id},${password.title},${password.username},${password.password},")
                    writer.write("${password.url},${password.notes},${password.category},${password.createdAt},${password.lastModified}\n")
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
            
            val passwords = mutableListOf<PasswordEntry>()
            BufferedReader(FileReader(file)).use { reader ->
                // Skip header
                reader.readLine()
                
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    val parts = line!!.split(",")
                    if (parts.size >= 9) {
                        passwords.add(
                            PasswordEntry(
                                id = parts[0],
                                title = parts[1],
                                username = parts[2],
                                password = parts[3],
                                url = parts[4],
                                notes = parts[5],
                                category = parts[6],
                                createdAt = parts[7].toLongOrNull() ?: System.currentTimeMillis(),
                                lastModified = parts[8].toLongOrNull() ?: System.currentTimeMillis()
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
    
    // Legacy support for old format
    fun saveAccounts(accounts: List<TotpAccount>) {
        saveTotpAccounts(accounts)
    }
    
    fun loadAccounts(): List<TotpAccount> {
        return loadTotpAccounts()
    }
} 