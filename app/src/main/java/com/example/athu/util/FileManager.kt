package com.example.athu.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException

class FileManager(private val context: Context) {
    
    fun exportToFile(data: String, filename: String, mimeType: String): Uri? {
        return try {
            val file = File(context.cacheDir, filename)
            FileOutputStream(file).use { output ->
                output.write(data.toByteArray())
            }
            
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
        } catch (e: IOException) {
            e.printStackTrace()
            null
        }
    }
    
    fun readFileContent(uri: Uri): String? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader().readText()
            }
        } catch (e: IOException) {
            e.printStackTrace()
            null
        }
    }
    
    fun createFileIntent(filename: String, mimeType: String): Intent {
        return Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = mimeType
            putExtra(Intent.EXTRA_TITLE, filename)
        }
    }
    
    fun openFileIntent(mimeType: String): Intent {
        return Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            // Support multiple MIME types for better file selection
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf(
                "application/json",
                "text/json",
                "text/csv",
                "text/plain",
                "*/*"
            ))
            type = "*/*" // Allow all file types
        }
    }
    
    fun openAllFilesIntent(): Intent {
        return Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "*/*"
            addCategory(Intent.CATEGORY_OPENABLE)
        }
    }
    
    fun openFilePickerIntent(): Intent {
        return Intent(Intent.ACTION_PICK).apply {
            type = "*/*"
        }
    }
} 