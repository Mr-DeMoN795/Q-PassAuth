package com.example.athu.util

import android.content.Context
import com.example.athu.data.BackupData
import com.example.athu.data.PasswordEntry
import com.example.athu.data.TotpAccount
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import java.io.File
import java.io.FileWriter
import java.io.FileReader
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class BackupManager(private val context: Context) {
    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()
    
    fun exportToJson(
        totpAccounts: List<TotpAccount>,
        passwords: List<PasswordEntry>
    ): String {
        val backupData = BackupData(
            totpAccounts = totpAccounts,
            passwords = passwords
        )
        return gson.toJson(backupData)
    }
    
    fun importFromJson(jsonData: String): BackupData? {
        return try {
            println("BackupManager: Parsing JSON data")
            val backupData = gson.fromJson(jsonData, BackupData::class.java)
            println("BackupManager: Successfully parsed JSON")
            backupData
        } catch (e: Exception) {
            println("BackupManager: JSON parsing error: ${e.message}")
            e.printStackTrace()
            null
        }
    }
    
    fun exportToCsv(
        totpAccounts: List<TotpAccount>,
        passwords: List<PasswordEntry>
    ): String {
        val csv = StringBuilder()
        
        // TOTP Accounts CSV
        csv.append("TOTP Accounts\n")
        csv.append("id,accountName,secretKey,issuer,username,password,notes,createdAt,lastModified\n")
        totpAccounts.forEach { account ->
            csv.append("${account.id},${account.accountName},${account.secretKey},${account.issuer},")
            csv.append("${account.username},${account.password},${account.notes},${account.createdAt},${account.lastModified}\n")
        }
        
        csv.append("\nPasswords\n")
        csv.append("id,title,username,password,url,notes,category,createdAt,lastModified\n")
        passwords.forEach { password ->
            csv.append("${password.id},${password.title},${password.username},${password.password},")
            csv.append("${password.url},${password.notes},${password.category},${password.createdAt},${password.lastModified}\n")
        }
        
        return csv.toString()
    }
    
    fun saveBackupToFile(
        totpAccounts: List<TotpAccount>,
        passwords: List<PasswordEntry>,
        filename: String
    ): Boolean {
        return try {
            val backupData = exportToJson(totpAccounts, passwords)
            val file = File(context.filesDir, filename)
            FileWriter(file).use { writer ->
                writer.write(backupData)
            }
            true
        } catch (e: Exception) {
            false
        }
    }
    
    fun loadBackupFromFile(filename: String): BackupData? {
        return try {
            val file = File(context.filesDir, filename)
            if (!file.exists()) return null
            
            FileReader(file).use { reader ->
                val jsonData = reader.readText()
                importFromJson(jsonData)
            }
        } catch (e: Exception) {
            null
        }
    }
    
    fun createEncryptedBackup(
        totpAccounts: List<TotpAccount>,
        passwords: List<PasswordEntry>,
        password: String
    ): ByteArray? {
        return try {
            val jsonData = exportToJson(totpAccounts, passwords)
            val encrypted = encryptData(jsonData, password)
            
            val baos = ByteArrayOutputStream()
            ZipOutputStream(baos).use { zos ->
                val entry = ZipEntry("backup.json")
                zos.putNextEntry(entry)
                zos.write(encrypted)
                zos.closeEntry()
            }
            baos.toByteArray()
        } catch (e: Exception) {
            null
        }
    }
    
    fun restoreFromEncryptedBackup(
        backupData: ByteArray,
        password: String
    ): BackupData? {
        return try {
            val bais = ByteArrayInputStream(backupData)
            ZipInputStream(bais).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (entry.name == "backup.json") {
                        val encrypted = zis.readBytes()
                        val decrypted = decryptData(encrypted, password)
                        return importFromJson(decrypted)
                    }
                    entry = zis.nextEntry
                }
            }
            null
        } catch (e: Exception) {
            null
        }
    }
    
    private fun encryptData(data: String, password: String): ByteArray {
        // Simple XOR encryption for demo purposes
        // In production, use proper encryption like AES
        val key = password.toByteArray()
        val dataBytes = data.toByteArray()
        val encrypted = ByteArray(dataBytes.size)
        
        for (i in dataBytes.indices) {
            encrypted[i] = (dataBytes[i].toInt() xor key[i % key.size].toInt()).toByte()
        }
        
        return encrypted
    }
    
    private fun decryptData(encrypted: ByteArray, password: String): String {
        // Simple XOR decryption for demo purposes
        val key = password.toByteArray()
        val decrypted = ByteArray(encrypted.size)
        
        for (i in encrypted.indices) {
            decrypted[i] = (encrypted[i].toInt() xor key[i % key.size].toInt()).toByte()
        }
        
        return String(decrypted)
    }
} 