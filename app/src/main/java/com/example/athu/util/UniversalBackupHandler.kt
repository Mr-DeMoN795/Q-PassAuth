package com.example.athu.util

import com.example.athu.data.BackupData
import com.example.athu.data.PasswordEntry
import com.example.athu.data.TotpAccount
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.net.URLDecoder
import java.util.UUID

object UniversalBackupHandler {

    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()

    // ==========================================
    // EXPORT IMPLEMENTATIONS
    // ==========================================

    /**
     * Exports a comprehensive JSON backup that includes native Offline Password Manager
     * vault data AND standard Bitwarden / KeePassXC compatible "items" so any major
     * password manager can import it directly.
     */
    fun exportToJson(
        totpAccounts: List<TotpAccount>,
        passwords: List<PasswordEntry>
    ): String {
        val root = JsonObject().apply {
            addProperty("version", "1.0")
            addProperty("generator", "Offline Password Manager")
            addProperty("timestamp", System.currentTimeMillis())

            // Native collections
            add("totpAccounts", gson.toJsonTree(totpAccounts))
            add("passwords", gson.toJsonTree(passwords))

            // Bitwarden / KeePassXC compatible "items" array
            val itemsArray = JsonArray()

            passwords.forEach { p ->
                val item = JsonObject().apply {
                    addProperty("id", p.id)
                    addProperty("type", 1) // 1 = Login
                    addProperty("name", p.title)
                    addProperty("notes", p.notes)
                    addProperty("favorite", false)
                    addProperty("folderId", null as String?)

                    val login = JsonObject().apply {
                        addProperty("username", p.username)
                        addProperty("password", p.password)
                        if (p.url.isNotBlank()) {
                            val urisArray = JsonArray().apply {
                                val uriObj = JsonObject().apply {
                                    addProperty("uri", p.url)
                                    addProperty("match", null as String?)
                                }
                                add(uriObj)
                            }
                            add("uris", urisArray)
                        }

                        // Check if there is an associated TOTP secret in vault
                        val matchingTotp = totpAccounts.find {
                            it.accountName.equals(p.title, ignoreCase = true) ||
                            (it.username.isNotBlank() && it.username == p.username)
                        }
                        if (matchingTotp != null && matchingTotp.secretKey.isNotBlank()) {
                            addProperty("totp", "otpauth://totp/${matchingTotp.accountName}?secret=${matchingTotp.secretKey}&issuer=${matchingTotp.issuer.ifBlank { matchingTotp.accountName }}")
                        }
                    }
                    add("login", login)
                }
                itemsArray.add(item)
            }

            // Standalone TOTP accounts (not already bound to a password entry)
            totpAccounts.forEach { t ->
                val alreadyIncluded = passwords.any {
                    it.title.equals(t.accountName, ignoreCase = true) ||
                    (it.username.isNotBlank() && it.username == t.username)
                }
                if (!alreadyIncluded) {
                    val item = JsonObject().apply {
                        addProperty("id", t.id)
                        addProperty("type", 1)
                        addProperty("name", t.accountName)
                        addProperty("notes", t.notes)
                        val login = JsonObject().apply {
                            addProperty("username", t.username)
                            addProperty("password", t.password)
                            addProperty("totp", "otpauth://totp/${t.accountName}?secret=${t.secretKey}&issuer=${t.issuer.ifBlank { t.accountName }}")
                        }
                        add("login", login)
                    }
                    itemsArray.add(item)
                }
            }

            add("items", itemsArray)
        }

        return gson.toJson(root)
    }

    /**
     * Universal Standard CSV export accepted by Bitwarden, KeePass, 1Password, Chrome, Proton Pass, Dashlane.
     * Header: title,url,username,password,notes,totp,category
     */
    fun exportToUniversalCsv(
        totpAccounts: List<TotpAccount>,
        passwords: List<PasswordEntry>
    ): String {
        val sb = StringBuilder()
        sb.append(CsvUtils.joinRow(listOf("title", "url", "username", "password", "notes", "totp", "category"))).append("\n")

        val processedTotpIds = mutableSetOf<String>()

        passwords.forEach { p ->
            val matchingTotp = totpAccounts.find {
                it.accountName.equals(p.title, ignoreCase = true) ||
                (it.username.isNotBlank() && it.username == p.username)
            }
            val totpVal = if (matchingTotp != null) {
                processedTotpIds.add(matchingTotp.id)
                matchingTotp.secretKey
            } else ""

            sb.append(
                CsvUtils.joinRow(
                    listOf(
                        p.title,
                        p.url,
                        p.username,
                        p.password,
                        p.notes,
                        totpVal,
                        p.category.ifBlank { "Passwords" }
                    )
                )
            ).append("\n")
        }

        // Add remaining standalone TOTP accounts
        totpAccounts.filterNot { it.id in processedTotpIds }.forEach { t ->
            sb.append(
                CsvUtils.joinRow(
                    listOf(
                        t.accountName,
                        "",
                        t.username,
                        t.password,
                        t.notes,
                        t.secretKey,
                        "2FA Authenticator"
                    )
                )
            ).append("\n")
        }

        return sb.toString()
    }

    /**
     * Official Bitwarden Standard CSV format.
     * Header: folder,favorite,type,name,notes,fields,reprompt,login_uri,login_username,login_password,login_totp
     */
    fun exportToBitwardenCsv(
        totpAccounts: List<TotpAccount>,
        passwords: List<PasswordEntry>
    ): String {
        val sb = StringBuilder()
        sb.append("folder,favorite,type,name,notes,fields,reprompt,login_uri,login_username,login_password,login_totp\n")

        val processedTotpIds = mutableSetOf<String>()

        passwords.forEach { p ->
            val matchingTotp = totpAccounts.find {
                it.accountName.equals(p.title, ignoreCase = true) ||
                (it.username.isNotBlank() && it.username == p.username)
            }
            val totpVal = if (matchingTotp != null) {
                processedTotpIds.add(matchingTotp.id)
                "otpauth://totp/${matchingTotp.accountName}?secret=${matchingTotp.secretKey}&issuer=${matchingTotp.issuer.ifBlank { matchingTotp.accountName }}"
            } else ""

            sb.append(
                CsvUtils.joinRow(
                    listOf(
                        p.category.ifBlank { "Passwords" },
                        "", // favorite
                        "login",
                        p.title,
                        p.notes,
                        "", // fields
                        "0", // reprompt
                        p.url,
                        p.username,
                        p.password,
                        totpVal
                    )
                )
            ).append("\n")
        }

        totpAccounts.filterNot { it.id in processedTotpIds }.forEach { t ->
            sb.append(
                CsvUtils.joinRow(
                    listOf(
                        "2FA Authenticator",
                        "",
                        "login",
                        t.accountName,
                        t.notes,
                        "",
                        "0",
                        "",
                        t.username,
                        t.password,
                        "otpauth://totp/${t.accountName}?secret=${t.secretKey}&issuer=${t.issuer.ifBlank { t.accountName }}"
                    )
                )
            ).append("\n")
        }

        return sb.toString()
    }

    // ==========================================
    // IMPORT / RESTORE IMPLEMENTATIONS
    // ==========================================

    /**
     * Universal restore entry point. Automatically inspects the raw file text
     * and routes to JSON or CSV parser.
     */
    fun importAny(rawContent: String): BackupData? {
        val trimmed = rawContent.trim()
        if (trimmed.isEmpty()) return null

        return if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            importFromJson(trimmed)
        } else {
            importFromCsv(trimmed)
        }
    }

    /**
     * Universal JSON importer supporting:
     * - Native Offline Password Manager JSON
     * - Bitwarden JSON (both encrypted=false and items arrays)
     * - Aegis Authenticator JSON
     * - 2FAS Authenticator JSON
     * - andOTP Authenticator JSON
     * - Proton Pass JSON
     * - Generic JSON arrays of accounts/passwords
     */
    fun importFromJson(jsonString: String): BackupData? {
        return try {
            val element = JsonParser.parseString(jsonString)
            val totpList = mutableListOf<TotpAccount>()
            val passList = mutableListOf<PasswordEntry>()

            if (element.isJsonObject) {
                val root = element.asJsonObject

                // 1. Native format check (contains totpAccounts or passwords)
                if (root.has("totpAccounts") && root.get("totpAccounts").isJsonArray) {
                    val arr = root.getAsJsonArray("totpAccounts")
                    arr.forEach { elem ->
                        try {
                            if (elem.isJsonObject) {
                                val obj = elem.asJsonObject
                                val name = obj.get("accountName")?.asString
                                    ?: obj.get("name")?.asString ?: ""
                                val secret = obj.get("secretKey")?.asString
                                    ?: obj.get("secret")?.asString ?: ""
                                val issuer = obj.get("issuer")?.asString ?: ""
                                val id = obj.get("id")?.asString ?: UUID.randomUUID().toString()
                                val user = obj.get("username")?.asString ?: ""
                                val pass = obj.get("password")?.asString ?: ""
                                val notes = obj.get("notes")?.asString ?: ""
                                val createdAt = obj.get("createdAt")?.asLong ?: System.currentTimeMillis()
                                val lastModified = obj.get("lastModified")?.asLong ?: System.currentTimeMillis()

                                if (name.isNotBlank() || secret.isNotBlank()) {
                                    totpList.add(
                                        TotpAccount(
                                            id = id,
                                            accountName = name,
                                            secretKey = sanitizeSecretKey(secret),
                                            issuer = issuer,
                                            username = user,
                                            password = pass,
                                            notes = notes,
                                            createdAt = createdAt,
                                            lastModified = lastModified
                                        )
                                    )
                                }
                            }
                        } catch (e: Exception) {
                            // ignore single corrupt element
                        }
                    }
                }

                if (root.has("passwords") && root.get("passwords").isJsonArray) {
                    val arr = root.getAsJsonArray("passwords")
                    arr.forEach { elem ->
                        try {
                            if (elem.isJsonObject) {
                                val obj = elem.asJsonObject
                                val title = obj.get("title")?.asString
                                    ?: obj.get("name")?.asString ?: ""
                                val user = obj.get("username")?.asString
                                    ?: obj.get("login")?.asString ?: ""
                                val pass = obj.get("password")?.asString ?: ""
                                val url = obj.get("url")?.asString ?: ""
                                val notes = obj.get("notes")?.asString ?: ""
                                val cat = obj.get("category")?.asString ?: ""
                                val id = obj.get("id")?.asString ?: UUID.randomUUID().toString()
                                val createdAt = obj.get("createdAt")?.asLong ?: System.currentTimeMillis()
                                val lastModified = obj.get("lastModified")?.asLong ?: System.currentTimeMillis()

                                if (title.isNotBlank() || pass.isNotBlank() || user.isNotBlank()) {
                                    passList.add(
                                        PasswordEntry(
                                            id = id,
                                            title = title,
                                            username = user,
                                            password = pass,
                                            url = url,
                                            notes = notes,
                                            category = cat,
                                            createdAt = createdAt,
                                            lastModified = lastModified
                                        )
                                    )
                                }
                            }
                        } catch (e: Exception) {
                            // ignore single corrupt element
                        }
                    }
                }

                if (totpList.isEmpty() && passList.isEmpty() && root.has("items") && root.get("items").isJsonArray) {
                    // 2. Bitwarden JSON format (contains "items" array)
                    val items = root.getAsJsonArray("items")
                    parseBitwardenItems(items, totpList, passList)
                } else if (root.has("db") && root.getAsJsonObject("db").has("entries")) {
                    // 3. Aegis Authenticator format (contains "db" -> "entries")
                    val entries = root.getAsJsonObject("db").getAsJsonArray("entries")
                    parseAegisEntries(entries, totpList)
                } else if (root.has("services") && root.get("services").isJsonArray) {
                    // 4. 2FAS Authenticator format (contains "services" array)
                    val services = root.getAsJsonArray("services")
                    parse2FasServices(services, totpList)
                } else if (root.has("vaults") && root.get("vaults").isJsonArray) {
                    // 5. Proton Pass format (contains "vaults")
                    val vaults = root.getAsJsonArray("vaults")
                    vaults.forEach { vaultElem ->
                        if (vaultElem.isJsonObject && vaultElem.asJsonObject.has("items")) {
                            val items = vaultElem.asJsonObject.getAsJsonArray("items")
                            parseProtonItems(items, totpList, passList)
                        }
                    }
                }
            } else if (element.isJsonArray) {
                // Array format: could be andOTP or generic list
                val array = element.asJsonArray
                array.forEach { itemElem ->
                    if (itemElem.isJsonObject) {
                        val item = itemElem.asJsonObject
                        // Check for andOTP
                        if (item.has("secret") && (item.has("label") || item.has("issuer"))) {
                            val label = item.get("label")?.asString ?: "Account"
                            val issuer = item.get("issuer")?.asString ?: ""
                            val secret = item.get("secret")?.asString ?: ""
                            if (secret.isNotBlank()) {
                                totpList.add(
                                    TotpAccount(
                                        accountName = label,
                                        secretKey = sanitizeSecretKey(secret),
                                        issuer = issuer
                                    )
                                )
                            }
                        } else {
                            // Generic password item
                            val title = item.get("title")?.asString
                                ?: item.get("name")?.asString ?: "Account"
                            val user = item.get("username")?.asString
                                ?: item.get("login")?.asString ?: item.get("email")?.asString ?: ""
                            val pass = item.get("password")?.asString ?: ""
                            val url = item.get("url")?.asString ?: item.get("uri")?.asString ?: ""
                            val notes = item.get("notes")?.asString ?: ""
                            val totp = item.get("totp")?.asString ?: ""

                            if (pass.isNotBlank() || user.isNotBlank()) {
                                passList.add(
                                    PasswordEntry(
                                        title = title,
                                        username = user,
                                        password = pass,
                                        url = url,
                                        notes = notes
                                    )
                                )
                            }
                            if (totp.isNotBlank()) {
                                val parsedTotp = parseOtpAuthOrSecret(totp, title, user)
                                if (parsedTotp != null) totpList.add(parsedTotp)
                            }
                        }
                    }
                }
            }

            if (totpList.isNotEmpty() || passList.isNotEmpty()) {
                BackupData(
                    totpAccounts = totpList.distinctBy { "${it.accountName.lowercase()}_${it.secretKey}" },
                    passwords = passList.distinctBy { "${it.title.lowercase()}_${it.username.lowercase()}" }
                )
            } else {
                null
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Universal CSV importer supporting:
     * - Bitwarden CSV
     * - Google Chrome CSV
     * - 1Password CSV
     * - KeePass / KeePassXC CSV
     * - LastPass CSV
     * - Dashlane CSV
     * - Proton Pass CSV
     * - Firefox CSV
     * - Apple Safari CSV
     * - Offline Password Manager Sectioned CSV
     * - Generic header-matched CSV
     */
    fun importFromCsv(csvContent: String): BackupData? {
        val rows = CsvUtils.parse(csvContent)
        if (rows.isEmpty()) return null

        val totpList = mutableListOf<TotpAccount>()
        val passList = mutableListOf<PasswordEntry>()

        // Check if legacy sectioned CSV (standalone section header lines: "TOTP Accounts" or "Passwords")
        val hasSectionMarkers = rows.any { r ->
            r.size <= 2 && r.isNotEmpty() && (
                r[0].equals("TOTP Accounts", ignoreCase = true) ||
                r[0].equals("Passwords", ignoreCase = true)
            )
        }

        if (hasSectionMarkers) {
            parseLegacySectionedCsv(rows, totpList, passList)
        } else {
            // Header-driven generic & vendor CSV parsing
            parseHeaderMappedCsv(rows, totpList, passList)
        }

        return if (totpList.isNotEmpty() || passList.isNotEmpty()) {
            BackupData(
                totpAccounts = totpList.distinctBy { "${it.accountName.lowercase()}_${it.secretKey}" },
                passwords = passList.distinctBy { "${it.title.lowercase()}_${it.username.lowercase()}" }
            )
        } else {
            null
        }
    }

    // ==========================================
    // PARSER HELPERS
    // ==========================================

    private fun parseBitwardenItems(
        items: JsonArray,
        totpList: MutableList<TotpAccount>,
        passList: MutableList<PasswordEntry>
    ) {
        items.forEach { elem ->
            if (elem.isJsonObject) {
                val obj = elem.asJsonObject
                val name = obj.get("name")?.asString ?: "Login"
                val notes = obj.get("notes")?.asString ?: ""

                if (obj.has("login") && obj.get("login").isJsonObject) {
                    val login = obj.getAsJsonObject("login")
                    val username = login.get("username")?.asString ?: ""
                    val password = login.get("password")?.asString ?: ""
                    var url = ""

                    if (login.has("uris") && login.get("uris").isJsonArray) {
                        val uris = login.getAsJsonArray("uris")
                        if (uris.size() > 0 && uris.get(0).isJsonObject) {
                            url = uris.get(0).asJsonObject.get("uri")?.asString ?: ""
                        }
                    }

                    if (password.isNotBlank() || username.isNotBlank()) {
                        passList.add(
                            PasswordEntry(
                                title = name,
                                username = username,
                                password = password,
                                url = url,
                                notes = notes
                            )
                        )
                    }

                    // Extract TOTP if present
                    val totpVal = login.get("totp")?.asString
                    if (!totpVal.isNullOrBlank()) {
                        val parsedTotp = parseOtpAuthOrSecret(totpVal, name, username)
                        if (parsedTotp != null) totpList.add(parsedTotp)
                    }
                }
            }
        }
    }

    private fun parseAegisEntries(entries: JsonArray, totpList: MutableList<TotpAccount>) {
        entries.forEach { elem ->
            if (elem.isJsonObject) {
                val obj = elem.asJsonObject
                val name = obj.get("name")?.asString ?: "Account"
                val issuer = obj.get("issuer")?.asString ?: ""
                var secret = ""

                if (obj.has("info") && obj.get("info").isJsonObject) {
                    secret = obj.getAsJsonObject("info").get("secret")?.asString ?: ""
                }

                if (secret.isNotBlank()) {
                    totpList.add(
                        TotpAccount(
                            accountName = name,
                            secretKey = sanitizeSecretKey(secret),
                            issuer = issuer
                        )
                    )
                }
            }
        }
    }

    private fun parse2FasServices(services: JsonArray, totpList: MutableList<TotpAccount>) {
        services.forEach { elem ->
            if (elem.isJsonObject) {
                val obj = elem.asJsonObject
                val name = obj.get("name")?.asString ?: "Account"
                val secret = obj.get("secret")?.asString ?: ""
                var issuer = ""

                if (obj.has("otp") && obj.get("otp").isJsonObject) {
                    val otp = obj.getAsJsonObject("otp")
                    issuer = otp.get("issuer")?.asString ?: otp.get("account")?.asString ?: ""
                }

                if (secret.isNotBlank()) {
                    totpList.add(
                        TotpAccount(
                            accountName = name,
                            secretKey = sanitizeSecretKey(secret),
                            issuer = issuer
                        )
                    )
                }
            }
        }
    }

    private fun parseProtonItems(
        items: JsonArray,
        totpList: MutableList<TotpAccount>,
        passList: MutableList<PasswordEntry>
    ) {
        items.forEach { elem ->
            if (elem.isJsonObject) {
                val obj = elem.asJsonObject
                val data = if (obj.has("data") && obj.get("data").isJsonObject) obj.getAsJsonObject("data") else obj
                val title = data.get("title")?.asString ?: data.get("name")?.asString ?: "Account"
                val username = data.get("username")?.asString ?: data.get("email")?.asString ?: ""
                val password = data.get("password")?.asString ?: ""
                val notes = data.get("notes")?.asString ?: data.get("note")?.asString ?: ""
                val url = data.get("url")?.asString ?: ""
                val totp = data.get("totp")?.asString ?: ""

                if (password.isNotBlank() || username.isNotBlank()) {
                    passList.add(
                        PasswordEntry(
                            title = title,
                            username = username,
                            password = password,
                            url = url,
                            notes = notes
                        )
                    )
                }
                if (totp.isNotBlank()) {
                    val parsedTotp = parseOtpAuthOrSecret(totp, title, username)
                    if (parsedTotp != null) totpList.add(parsedTotp)
                }
            }
        }
    }

    private fun parseHeaderMappedCsv(
        rows: List<List<String>>,
        totpList: MutableList<TotpAccount>,
        passList: MutableList<PasswordEntry>
    ) {
        if (rows.isEmpty()) return
        val header = rows[0].map { it.lowercase().trim().replace("\"", "").replace(" ", "_") }

        // Find column indices dynamically
        val colTitle = header.indexOfFirst {
            it in listOf("title", "name", "account", "login_name", "item_name", "label", "site")
        }
        val colUser = header.indexOfFirst {
            it in listOf("username", "login_username", "login", "user", "email", "user_name", "login_name")
        }
        val colPass = header.indexOfFirst {
            it in listOf("password", "login_password", "pwd", "pass", "secret")
        }
        val colUrl = header.indexOfFirst {
            it in listOf("url", "login_uri", "uri", "website", "web_site", "address", "link", "urls")
        }
        val colNotes = header.indexOfFirst {
            it in listOf("notes", "note", "comments", "comment", "extra", "description")
        }
        val colTotp = header.indexOfFirst {
            it in listOf("totp", "login_totp", "otp", "otpauth", "one-time_password", "2fa", "secret_key")
        }
        val colCategory = header.indexOfFirst {
            it in listOf("category", "folder", "group", "grouping")
        }

        // Process data rows
        for (i in 1 until rows.size) {
            val row = rows[i]
            if (row.isEmpty() || row.all { it.isBlank() }) continue

            val title = if (colTitle >= 0) row.getOrElse(colTitle) { "" } else ""
            val user = if (colUser >= 0) row.getOrElse(colUser) { "" } else ""
            val pass = if (colPass >= 0) row.getOrElse(colPass) { "" } else ""
            val url = if (colUrl >= 0) row.getOrElse(colUrl) { "" } else ""
            val notes = if (colNotes >= 0) row.getOrElse(colNotes) { "" } else ""
            val totp = if (colTotp >= 0) row.getOrElse(colTotp) { "" } else ""
            val category = if (colCategory >= 0) row.getOrElse(colCategory) { "" } else "Imported"

            val effectiveTitle = when {
                title.isNotBlank() -> title
                url.isNotBlank() -> sanitizeUrlToTitle(url)
                user.isNotBlank() -> user
                else -> "Account"
            }

            if (pass.isNotBlank() || user.isNotBlank()) {
                passList.add(
                    PasswordEntry(
                        title = effectiveTitle,
                        username = user,
                        password = pass,
                        url = url,
                        notes = notes,
                        category = category
                    )
                )
            }

            if (totp.isNotBlank()) {
                val parsedTotp = parseOtpAuthOrSecret(totp, effectiveTitle, user)
                if (parsedTotp != null) {
                    totpList.add(parsedTotp)
                }
            } else if (pass.isBlank() && user.isNotBlank() && row.size >= 3) {
                // Check if this row is actually a TOTP row (e.g. secret in password column)
                val possibleSecret = sanitizeSecretKey(pass.ifBlank { row.getOrElse(2) { "" } })
                if (isValidBase32(possibleSecret)) {
                    totpList.add(
                        TotpAccount(
                            accountName = effectiveTitle,
                            secretKey = possibleSecret,
                            username = user,
                            notes = notes
                        )
                    )
                }
            }
        }
    }

    private fun parseLegacySectionedCsv(
        rows: List<List<String>>,
        totpList: MutableList<TotpAccount>,
        passList: MutableList<PasswordEntry>
    ) {
        var currentSection = ""

        for (row in rows) {
            if (row.isEmpty() || row.all { it.isBlank() }) continue
            val firstCol = row[0].trim()

            if (firstCol.contains("TOTP Accounts", ignoreCase = true)) {
                currentSection = "TOTP"
                continue
            } else if (firstCol.contains("Passwords", ignoreCase = true)) {
                currentSection = "PASSWORDS"
                continue
            }

            // Skip headers
            if (firstCol.equals("id", ignoreCase = true) || firstCol.equals("title", ignoreCase = true)) {
                continue
            }

            if (currentSection == "TOTP" && row.size >= 3) {
                val name = row.getOrElse(1) { "" }
                val secret = row.getOrElse(2) { "" }
                val issuer = row.getOrElse(3) { "" }
                val user = row.getOrElse(4) { "" }
                val pass = row.getOrElse(5) { "" }
                val notes = row.getOrElse(6) { "" }

                if (name.isNotBlank() || secret.isNotBlank()) {
                    totpList.add(
                        TotpAccount(
                            accountName = name.ifBlank { "Account" },
                            secretKey = sanitizeSecretKey(secret),
                            issuer = issuer,
                            username = user,
                            password = pass,
                            notes = notes
                        )
                    )
                }
            } else if (currentSection == "PASSWORDS" && row.size >= 4) {
                val title = row.getOrElse(1) { "" }
                val user = row.getOrElse(2) { "" }
                val pass = row.getOrElse(3) { "" }
                val url = row.getOrElse(4) { "" }
                val notes = row.getOrElse(5) { "" }
                val category = row.getOrElse(6) { "" }

                if (title.isNotBlank() || pass.isNotBlank() || user.isNotBlank()) {
                    passList.add(
                        PasswordEntry(
                            title = title.ifBlank { "Password" },
                            username = user,
                            password = pass,
                            url = url,
                            notes = notes,
                            category = category.ifBlank { "Passwords" }
                        )
                    )
                }
            }
        }
    }

    fun parseOtpAuthOrSecret(raw: String, fallbackTitle: String, fallbackUser: String): TotpAccount? {
        val trimmed = raw.trim()
        if (trimmed.startsWith("otpauth://", ignoreCase = true)) {
            return try {
                val queryIndex = trimmed.indexOf('?')
                val pathPart = if (queryIndex >= 0) trimmed.substring(0, queryIndex) else trimmed
                val queryPart = if (queryIndex >= 0) trimmed.substring(queryIndex + 1) else ""

                var secret = ""
                var issuer = ""

                if (queryPart.isNotEmpty()) {
                    val params = queryPart.split("&")
                    for (param in params) {
                        val kv = param.split("=", limit = 2)
                        if (kv.size == 2) {
                            val key = kv[0].lowercase().trim()
                            val value = URLDecoder.decode(kv[1], "UTF-8").trim()
                            when (key) {
                                "secret" -> secret = value
                                "issuer" -> issuer = value
                            }
                        }
                    }
                }

                if (secret.isBlank()) return null

                val afterScheme = pathPart.substringAfter("://")
                val labelRaw = afterScheme.substringAfter("/").trim()
                val labelDecoded = URLDecoder.decode(labelRaw, "UTF-8")

                var accountName = labelDecoded
                if (labelDecoded.contains(":")) {
                    val parts = labelDecoded.split(":", limit = 2)
                    if (issuer.isBlank()) issuer = parts[0].trim()
                    accountName = parts[1].trim()
                }

                TotpAccount(
                    accountName = accountName.ifBlank { fallbackTitle.ifBlank { issuer.ifBlank { "Account" } } },
                    secretKey = sanitizeSecretKey(secret),
                    issuer = issuer.ifBlank { fallbackTitle },
                    username = fallbackUser
                )
            } catch (_: Exception) {
                null
            }
        }

        val cleanSecret = sanitizeSecretKey(trimmed)
        return if (isValidBase32(cleanSecret)) {
            TotpAccount(
                accountName = fallbackTitle,
                secretKey = cleanSecret,
                issuer = fallbackTitle,
                username = fallbackUser
            )
        } else null
    }

    fun sanitizeSecretKey(secret: String): String {
        return secret.trim().replace(" ", "").replace("-", "").uppercase()
    }

    fun isValidBase32(str: String): Boolean {
        if (str.length < 8) return false
        val base32Chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567="
        return str.all { it in base32Chars }
    }

    private fun sanitizeUrlToTitle(url: String): String {
        return try {
            val clean = url.removePrefix("https://").removePrefix("http://").removePrefix("www.")
            clean.substringBefore("/").substringBefore(":").replaceFirstChar { it.uppercase() }
        } catch (_: Exception) {
            "Website"
        }
    }
}
