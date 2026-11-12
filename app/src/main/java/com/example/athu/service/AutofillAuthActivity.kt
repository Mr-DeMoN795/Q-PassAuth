package com.example.athu.service

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.service.autofill.Dataset
import android.service.autofill.FillResponse
import android.view.autofill.AutofillId
import android.view.autofill.AutofillManager
import android.view.autofill.AutofillValue
import android.widget.RemoteViews
import androidx.activity.compose.setContent
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.athu.R
import com.example.athu.data.PasswordEntry
import com.example.athu.ui.components.LockScreenView
import com.example.athu.ui.theme.AthuTheme
import com.example.athu.util.CsvStorage

class AutofillAuthActivity : FragmentActivity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var csvStorage: CsvStorage

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("q_passauth_prefs", Context.MODE_PRIVATE)
        csvStorage = CsvStorage(applicationContext)

        val lockPin = prefs.getString("lock_pin", "") ?: ""
        val isFingerprintEnabled = prefs.getBoolean("fingerprint_enabled", false)

        setContent {
            AthuTheme {
                LockScreenView(
                    isFingerprintEnabled = isFingerprintEnabled,
                    onVerifyPin = { enteredPin ->
                        if (enteredPin == lockPin) {
                            onUnlockSuccess()
                            true
                        } else {
                            false
                        }
                    },
                    onUnlock = {
                        onUnlockSuccess()
                    },
                    onRequestBiometric = {
                        showBiometricPrompt()
                    }
                )
            }
        }

        if (isFingerprintEnabled) {
            showBiometricPrompt()
        }
    }

    private fun showBiometricPrompt() {
        val biometricManager = BiometricManager.from(this)
        if (biometricManager.canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK
            ) != BiometricManager.BIOMETRIC_SUCCESS
        ) {
            return
        }

        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(this, executor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onUnlockSuccess()
            }
        })

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Offline Password Manager")
            .setSubtitle("Confirm authentication to autofill credentials")
            .setNegativeButtonText("Use PIN")
            .build()

        prompt.authenticate(promptInfo)
    }

    private fun onUnlockSuccess() {
        try {
            val usernameId = if (android.os.Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(EXTRA_USERNAME_ID, AutofillId::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(EXTRA_USERNAME_ID)
            }

            val passwordId = if (android.os.Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(EXTRA_PASSWORD_ID, AutofillId::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(EXTRA_PASSWORD_ID)
            }

            val targetDomain = intent.getStringExtra(EXTRA_TARGET_DOMAIN) ?: ""
            val targetPackage = intent.getStringExtra(EXTRA_TARGET_PACKAGE) ?: ""

            val allPasswords = csvStorage.loadPasswords()
            val matchingPasswords = QPassAuthAutofillService.filterMatchingPasswords(
                allPasswords, targetDomain, targetPackage
            )

            if (matchingPasswords.size == 1) {
                // Instantly fill single matching account!
                val entry = matchingPasswords.first()
                val presentation = RemoteViews(packageName, R.layout.autofill_suggestion_item).apply {
                    setTextViewText(R.id.autofill_item_title, entry.title.ifBlank { "Password" })
                    setTextViewText(R.id.autofill_item_username, entry.username)
                }

                val datasetBuilder = Dataset.Builder()
                if (usernameId != null && entry.username.isNotEmpty()) {
                    datasetBuilder.setValue(usernameId, AutofillValue.forText(entry.username), presentation)
                }
                if (passwordId != null && entry.password.isNotEmpty()) {
                    datasetBuilder.setValue(passwordId, AutofillValue.forText(entry.password), presentation)
                }

                val replyIntent = Intent().apply {
                    putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, datasetBuilder.build())
                }
                setResult(Activity.RESULT_OK, replyIntent)
            } else {
                // Multiple matching accounts: return FillResponse so user can pick
                val fillResponseBuilder = FillResponse.Builder()
                matchingPasswords.forEach { entry ->
                    val presentation = RemoteViews(packageName, R.layout.autofill_suggestion_item).apply {
                        setTextViewText(R.id.autofill_item_title, entry.title.ifBlank { "Password" })
                        setTextViewText(R.id.autofill_item_username, entry.username)
                    }

                    val datasetBuilder = Dataset.Builder()
                    if (usernameId != null && entry.username.isNotEmpty()) {
                        datasetBuilder.setValue(usernameId, AutofillValue.forText(entry.username), presentation)
                    }
                    if (passwordId != null && entry.password.isNotEmpty()) {
                        datasetBuilder.setValue(passwordId, AutofillValue.forText(entry.password), presentation)
                    }
                    fillResponseBuilder.addDataset(datasetBuilder.build())
                }

                val replyIntent = Intent().apply {
                    putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, fillResponseBuilder.build())
                }
                setResult(Activity.RESULT_OK, replyIntent)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            setResult(Activity.RESULT_CANCELED)
        }
        finish()
    }

    override fun onBackPressed() {
        setResult(Activity.RESULT_CANCELED)
        super.onBackPressed()
    }

    companion object {
        const val EXTRA_USERNAME_ID = "extra_username_id"
        const val EXTRA_PASSWORD_ID = "extra_password_id"
        const val EXTRA_TARGET_DOMAIN = "extra_target_domain"
        const val EXTRA_TARGET_PACKAGE = "extra_target_package"
    }
}
