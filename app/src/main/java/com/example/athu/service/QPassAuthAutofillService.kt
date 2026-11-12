package com.example.athu.service

import android.app.PendingIntent
import android.app.assist.AssistStructure
import android.content.Context
import android.content.Intent
import android.os.CancellationSignal
import android.service.autofill.AutofillService
import android.service.autofill.Dataset
import android.service.autofill.FillCallback
import android.service.autofill.FillContext
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.SaveCallback
import android.service.autofill.SaveInfo
import android.service.autofill.SaveRequest
import android.text.InputType
import android.view.View
import android.view.autofill.AutofillId
import android.view.autofill.AutofillValue
import android.widget.RemoteViews
import com.example.athu.R
import com.example.athu.data.PasswordEntry
import com.example.athu.util.CsvStorage

class QPassAuthAutofillService : AutofillService() {

    override fun onFillRequest(
        request: FillRequest,
        cancellationSignal: CancellationSignal,
        callback: FillCallback
    ) {
        if (cancellationSignal.isCanceled) return

        val latestContext: FillContext = request.fillContexts.lastOrNull() ?: run {
            callback.onSuccess(null)
            return
        }

        val structure: AssistStructure = latestContext.structure
        val targetPackageName = structure.activityComponent?.packageName ?: ""

        // Do not autofill within Offline Password Manager itself
        if (targetPackageName == packageName) {
            callback.onSuccess(null)
            return
        }

        val parsedContext = ParsedAutofillContext()
        val windowNodesCount = structure.windowNodeCount
        for (i in 0 until windowNodesCount) {
            val rootNode = structure.getWindowNodeAt(i).rootViewNode
            traverseNode(rootNode, parsedContext)
        }

        // Positional fallback: if password is found but username wasn't explicitly tagged,
        // use an editable field preceding the password
        if (parsedContext.passwordId != null && parsedContext.usernameId == null) {
            parsedContext.usernameId = parsedContext.editableFieldIds
                .firstOrNull { it != parsedContext.passwordId }
        }

        val usernameId = parsedContext.usernameId
        val passwordId = parsedContext.passwordId

        // If no credentials input fields detected at all, decline fill
        if (usernameId == null && passwordId == null) {
            callback.onSuccess(null)
            return
        }

        val targetIds = listOfNotNull(usernameId, passwordId).toTypedArray()

        // Configure SaveInfo for capturing submitted credentials
        // Password is the required anchor; username is optional
        val requiredIds = if (passwordId != null) arrayOf(passwordId) else arrayOf(usernameId!!)
        val saveInfoBuilder = SaveInfo.Builder(
            SaveInfo.SAVE_DATA_TYPE_PASSWORD or SaveInfo.SAVE_DATA_TYPE_USERNAME,
            requiredIds
        ).apply {
            if (passwordId != null && usernameId != null) {
                setOptionalIds(arrayOf(usernameId))
            }
            setFlags(SaveInfo.FLAG_SAVE_ON_ALL_VIEWS_INVISIBLE)
        }
        val saveInfo = saveInfoBuilder.build()

        val csvStorage = CsvStorage(applicationContext)
        val allPasswords = csvStorage.loadPasswords()
        val matchingPasswords = filterMatchingPasswords(
            allPasswords, parsedContext.webDomain, targetPackageName
        )

        // CRITICAL FIX: If no matching passwords exist yet (e.g. new website or empty vault),
        // we MUST still return a FillResponse with SaveInfo attached!
        // This ensures Android prompts the user to SAVE credentials when logging in!
        if (matchingPasswords.isEmpty()) {
            val emptyResponse = FillResponse.Builder()
                .setSaveInfo(saveInfo)
                .build()
            callback.onSuccess(emptyResponse)
            return
        }

        val prefs = getSharedPreferences("q_passauth_prefs", Context.MODE_PRIVATE)
        val isLockScreenEnabled = prefs.getBoolean("lock_screen_enabled", false)
        val lockPin = prefs.getString("lock_pin", "") ?: ""

        val responseBuilder = FillResponse.Builder()
            .setSaveInfo(saveInfo)

        // 1. Vault Lock Enforcement: Prompt for PIN / Biometrics if lock screen is enabled
        if (isLockScreenEnabled && lockPin.isNotEmpty()) {
            val authIntent = Intent(this, AutofillAuthActivity::class.java).apply {
                putExtra(AutofillAuthActivity.EXTRA_USERNAME_ID, usernameId)
                putExtra(AutofillAuthActivity.EXTRA_PASSWORD_ID, passwordId)
                putExtra(AutofillAuthActivity.EXTRA_TARGET_DOMAIN, parsedContext.webDomain ?: "")
                putExtra(AutofillAuthActivity.EXTRA_TARGET_PACKAGE, targetPackageName)
            }

            val pendingIntent = PendingIntent.getActivity(
                this,
                1001,
                authIntent,
                PendingIntent.FLAG_CANCEL_CURRENT or PendingIntent.FLAG_MUTABLE
            )

            val authPresentation = RemoteViews(packageName, R.layout.autofill_auth_item)
            responseBuilder.setAuthentication(targetIds, pendingIntent.intentSender, authPresentation)
        } else {
            // 2. Unlocked Vault: Add datasets with individual field presentations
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
                responseBuilder.addDataset(datasetBuilder.build())
            }
        }

        callback.onSuccess(responseBuilder.build())
    }

    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) {
        val latestContext: FillContext = request.fillContexts.lastOrNull() ?: run {
            callback.onSuccess()
            return
        }

        val structure: AssistStructure = latestContext.structure
        val targetPackageName = structure.activityComponent?.packageName ?: ""

        val parsedContext = ParsedAutofillContext()
        val windowNodesCount = structure.windowNodeCount
        for (i in 0 until windowNodesCount) {
            val rootNode = structure.getWindowNodeAt(i).rootViewNode
            traverseNode(rootNode, parsedContext)
        }

        var capturedUsername = parsedContext.capturedUsername.trim()
        var capturedPassword = parsedContext.capturedPassword.trim()

        // Fallback for capturing values from node values
        if (capturedPassword.isEmpty() && parsedContext.candidatePasswords.isNotEmpty()) {
            capturedPassword = parsedContext.candidatePasswords.first()
        }
        if (capturedUsername.isEmpty() && parsedContext.candidateUsernames.isNotEmpty()) {
            capturedUsername = parsedContext.candidateUsernames.first()
        }

        // Only save if a non-empty password was captured
        if (capturedPassword.isNotEmpty()) {
            val domainOrTitle = cleanDomainOrApp(parsedContext.webDomain, targetPackageName)
            val csvStorage = CsvStorage(applicationContext)
            val existingPasswords = csvStorage.loadPasswords().toMutableList()

            val existingIndex = existingPasswords.indexOfFirst {
                it.username.equals(capturedUsername, ignoreCase = true) &&
                    (it.title.contains(domainOrTitle, ignoreCase = true) || domainOrTitle.contains(it.title, ignoreCase = true))
            }

            if (existingIndex >= 0) {
                // Update existing password
                val existing = existingPasswords[existingIndex]
                existingPasswords[existingIndex] = existing.copy(
                    password = capturedPassword,
                    lastModified = System.currentTimeMillis()
                )
            } else {
                // Add newly captured credentials
                val newEntry = PasswordEntry(
                    title = domainOrTitle,
                    username = capturedUsername,
                    password = capturedPassword,
                    url = if (!parsedContext.webDomain.isNullOrBlank()) "https://${parsedContext.webDomain}" else ""
                )
                existingPasswords.add(0, newEntry)
            }

            csvStorage.savePasswords(existingPasswords)
        }

        callback.onSuccess()
    }

    private fun traverseNode(node: AssistStructure.ViewNode, context: ParsedAutofillContext) {
        val autofillId = node.autofillId
        val hints = node.autofillHints ?: emptyArray()
        val idEntry = (node.idEntry ?: "").lowercase()
        val hintText = (node.hint ?: "").lowercase()
        val contentDesc = (node.contentDescription ?: "").toString().lowercase()
        val inputType = node.inputType
        val textValue = node.text?.toString() ?: node.autofillValue?.textValue?.toString() ?: ""

        // HTML Info for WebViews, Chrome, Firefox, etc.
        val htmlInfo = node.htmlInfo
        var htmlType = ""
        var htmlName = ""
        var htmlId = ""
        var htmlAutocomplete = ""
        if (htmlInfo != null) {
            htmlInfo.attributes?.forEach { pair ->
                when (pair.first.lowercase()) {
                    "type" -> htmlType = pair.second.lowercase()
                    "name" -> htmlName = pair.second.lowercase()
                    "id" -> htmlId = pair.second.lowercase()
                    "autocomplete" -> htmlAutocomplete = pair.second.lowercase()
                }
            }
        }

        val isPassword = hints.any { it.contains("password", ignoreCase = true) || it.contains("pass", ignoreCase = true) } ||
            htmlType == "password" ||
            htmlAutocomplete.contains("password") ||
            htmlName.contains("pass") || htmlName.contains("pwd") ||
            htmlId.contains("pass") || htmlId.contains("pwd") ||
            idEntry.contains("password") || idEntry.contains("pwd") || idEntry.contains("pass") ||
            hintText.contains("password") || hintText.contains("passcode") || hintText.contains("pin") ||
            contentDesc.contains("password") ||
            ((inputType and InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_TEXT && (
                (inputType and InputType.TYPE_MASK_VARIATION) == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                (inputType and InputType.TYPE_MASK_VARIATION) == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                (inputType and InputType.TYPE_MASK_VARIATION) == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            )) ||
            ((inputType and InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_NUMBER && (
                (inputType and InputType.TYPE_MASK_VARIATION) == InputType.TYPE_NUMBER_VARIATION_PASSWORD
            ))

        val isUsername = hints.any {
            it.contains("username", ignoreCase = true) ||
            it.contains("email", ignoreCase = true) ||
            it.contains("phone", ignoreCase = true)
        } || htmlType == "email" ||
            (htmlType == "text" && (htmlName.contains("user") || htmlName.contains("email") || htmlName.contains("login") || htmlName.contains("account"))) ||
            htmlAutocomplete.contains("username") || htmlAutocomplete.contains("email") ||
            idEntry.contains("user") || idEntry.contains("email") || idEntry.contains("login") || idEntry.contains("account") || idEntry.contains("identifier") ||
            hintText.contains("user") || hintText.contains("email") || hintText.contains("login") || hintText.contains("account") || hintText.contains("phone") ||
            contentDesc.contains("user") || contentDesc.contains("email") ||
            ((inputType and InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_TEXT && (
                (inputType and InputType.TYPE_MASK_VARIATION) == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                (inputType and InputType.TYPE_MASK_VARIATION) == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
            ))

        if (autofillId != null) {
            val isEditable = (node.autofillType == View.AUTOFILL_TYPE_TEXT) ||
                (node.className?.contains("EditText", ignoreCase = true) == true) ||
                (htmlInfo != null && htmlInfo.tag.equals("input", ignoreCase = true))

            if (isEditable) {
                context.editableFieldIds.add(autofillId)
            }

            if (isPassword && context.passwordId == null) {
                context.passwordId = autofillId
            } else if (isUsername && context.usernameId == null) {
                context.usernameId = autofillId
            }
        }

        // Capture value if present (during onSaveRequest)
        if (textValue.isNotBlank()) {
            if (isPassword) {
                if (context.capturedPassword.isEmpty()) context.capturedPassword = textValue
                context.candidatePasswords.add(textValue)
            } else if (isUsername) {
                if (context.capturedUsername.isEmpty()) context.capturedUsername = textValue
                context.candidateUsernames.add(textValue)
            }
        }

        // Web Domain Extraction
        if (context.webDomain == null) {
            if (!node.webDomain.isNullOrBlank()) {
                context.webDomain = sanitizeDomain(node.webDomain)
            } else if (idEntry.contains("url") || idEntry.contains("omnibox") || idEntry.contains("address")) {
                val candidate = sanitizeDomain(textValue)
                if (candidate.isNotEmpty()) context.webDomain = candidate
            } else if (textValue.contains("://") || (textValue.contains(".") && !textValue.contains(" ") && textValue.length < 100)) {
                val candidate = sanitizeDomain(textValue)
                if (candidate.isNotEmpty()) context.webDomain = candidate
            }
        }

        for (i in 0 until node.childCount) {
            traverseNode(node.getChildAt(i), context)
        }
    }

    private fun cleanDomainOrApp(webDomain: String?, packageName: String): String {
        if (!webDomain.isNullOrBlank()) {
            return webDomain
        }
        val parts = packageName.split(".")
        return parts.lastOrNull()?.replaceFirstChar { it.uppercase() } ?: packageName
    }

    private class ParsedAutofillContext {
        var usernameId: AutofillId? = null
        var passwordId: AutofillId? = null
        var webDomain: String? = null
        var capturedUsername: String = ""
        var capturedPassword: String = ""
        val editableFieldIds = mutableListOf<AutofillId>()
        val candidatePasswords = mutableListOf<String>()
        val candidateUsernames = mutableListOf<String>()
    }

    companion object {
        fun sanitizeDomain(raw: String?): String {
            if (raw.isNullOrBlank()) return ""
            var cleaned = raw.trim().lowercase()
            if (cleaned.startsWith("http://")) cleaned = cleaned.removePrefix("http://")
            if (cleaned.startsWith("https://")) cleaned = cleaned.removePrefix("https://")
            if (cleaned.startsWith("www.")) cleaned = cleaned.removePrefix("www.")
            cleaned = cleaned.substringBefore('/').substringBefore(':').substringBefore('?').trim()
            return if (cleaned.contains(".")) cleaned else ""
        }

        fun filterMatchingPasswords(
            allPasswords: List<PasswordEntry>,
            webDomain: String?,
            targetPackageName: String
        ): List<PasswordEntry> {
            if (allPasswords.isEmpty()) return emptyList()

            val cleanDomain = sanitizeDomain(webDomain)
            val cleanPkg = targetPackageName.lowercase()
            val simplePkgName = cleanPkg.split(".").lastOrNull() ?: cleanPkg

            val isBrowser = cleanPkg.contains("chrome") ||
                cleanPkg.contains("firefox") ||
                cleanPkg.contains("browser") ||
                cleanPkg.contains("webview") ||
                cleanPkg.contains("opera") ||
                cleanPkg.contains("brave")

            // 1. Domain-based matching for websites
            val domainMatches = if (cleanDomain.isNotEmpty()) {
                allPasswords.filter { entry ->
                    val entryDomain = sanitizeDomain(entry.url)
                    val entryTitle = entry.title.lowercase().trim()

                    if (entryDomain.isNotEmpty()) {
                        cleanDomain == entryDomain ||
                            cleanDomain.endsWith(".$entryDomain") ||
                            entryDomain.endsWith(".$cleanDomain")
                    } else {
                        val simpleDomain = cleanDomain.substringBefore('.')
                        entryTitle.contains(simpleDomain) || simpleDomain.contains(entryTitle)
                    }
                }
            } else emptyList()

            // 2. Package-based matching for native Android apps
            val packageMatches = if (!isBrowser) {
                allPasswords.filter { entry ->
                    val entryTitle = entry.title.lowercase().trim()
                    if (entryTitle.length >= 3) {
                        cleanPkg.contains(entryTitle) || entryTitle.contains(simplePkgName)
                    } else false
                }
            } else emptyList()

            val prioritized = (domainMatches + packageMatches).distinctBy { it.id }

            // If specific matches found, return them.
            // If in a browser (or private web) without a detected domain, or no match, return all passwords!
            return if (prioritized.isNotEmpty()) prioritized else allPasswords
        }
    }
}
