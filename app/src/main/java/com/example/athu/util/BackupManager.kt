package com.example.athu.util

import android.content.Context
import com.example.athu.data.BackupData
import com.example.athu.data.PasswordEntry
import com.example.athu.data.TotpAccount
import java.io.File
import java.io.FileWriter
import java.io.FileReader
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class BackupManager(private val context: Context) {

    fun exportToJson(
        totpAccounts: List<TotpAccount>,
        passwords: List<PasswordEntry>
    ): String {
        return UniversalBackupHandler.exportToJson(totpAccounts, passwords)
    }

    fun exportToCsv(
        totpAccounts: List<TotpAccount>,
        passwords: List<PasswordEntry>
    ): String {
        return UniversalBackupHandler.exportToUniversalCsv(totpAccounts, passwords)
    }

    fun exportToBitwardenCsv(
        totpAccounts: List<TotpAccount>,
        passwords: List<PasswordEntry>
    ): String {
        return UniversalBackupHandler.exportToBitwardenCsv(totpAccounts, passwords)
    }

    fun importFromJson(jsonData: String): BackupData? {
        return UniversalBackupHandler.importFromJson(jsonData)
    }

    fun importFromCsv(csvData: String): BackupData? {
        return UniversalBackupHandler.importFromCsv(csvData)
    }

    fun importAny(content: String): BackupData? {
        return UniversalBackupHandler.importAny(content)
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
                val content = reader.readText()
                UniversalBackupHandler.importAny(content)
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
                        return UniversalBackupHandler.importAny(decrypted)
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
        val key = password.toByteArray()
        val dataBytes = data.toByteArray()
        val encrypted = ByteArray(dataBytes.size)

        for (i in dataBytes.indices) {
            encrypted[i] = (dataBytes[i].toInt() xor key[i % key.size].toInt()).toByte()
        }

        return encrypted
    }

    private fun decryptData(encrypted: ByteArray, password: String): String {
        val key = password.toByteArray()
        val decrypted = ByteArray(encrypted.size)

        for (i in encrypted.indices) {
            decrypted[i] = (encrypted[i].toInt() xor key[i % key.size].toInt()).toByte()
        }

        return String(decrypted)
    }
}