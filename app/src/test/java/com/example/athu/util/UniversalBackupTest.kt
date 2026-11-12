package com.example.athu.util

import com.example.athu.data.PasswordEntry
import com.example.athu.data.TotpAccount
import org.junit.Assert.*
import org.junit.Test

class UniversalBackupTest {

    @Test
    fun testCsvUtilsEscapingAndParsing() {
        val original = listOf("Google, Inc.", "user@gmail.com", "pass\"word", "Note with\nnewline")
        val joined = CsvUtils.joinRow(original)
        val parsed = CsvUtils.parse(joined)

        assertEquals(1, parsed.size)
        assertEquals(4, parsed[0].size)
        assertEquals("Google, Inc.", parsed[0][0])
        assertEquals("user@gmail.com", parsed[0][1])
        assertEquals("pass\"word", parsed[0][2])
        assertEquals("Note with\nnewline", parsed[0][3])
    }

    @Test
    fun testUniversalJsonExportAndImport() {
        val totpAccounts = listOf(
            TotpAccount(accountName = "GitHub", secretKey = "JBSWY3DPEHPK3PXP", issuer = "GitHub", username = "octocat"),
            TotpAccount(accountName = "Instagram", secretKey = "HXDMVJECJJWSRB3HWIZR4IFUGFTMXBOZ", issuer = "Instagram")
        )
        val passwords = listOf(
            PasswordEntry(title = "Amazon", username = "buyer@amazon.com", password = "secretPassword123!", url = "https://amazon.com"),
            PasswordEntry(title = "Discord", username = "gamer#1234", password = "discordPass!", url = "https://discord.com")
        )

        val json = UniversalBackupHandler.exportToJson(totpAccounts, passwords)
        assertTrue(json.contains("GitHub"))
        assertTrue(json.contains("Instagram"))
        assertTrue(json.contains("Amazon"))
        assertTrue(json.contains("Discord"))
        assertTrue(json.contains("\"items\"")) // Bitwarden compatible schema

        val imported = UniversalBackupHandler.importFromJson(json)
        assertNotNull(imported)
        assertEquals(2, imported!!.totpAccounts.size)
        assertEquals(2, imported.passwords.size)

        // Ensure "Instagram", "Discord", "Amazon" are all retained!
        assertTrue(imported.totpAccounts.any { it.accountName == "Instagram" })
        assertTrue(imported.totpAccounts.any { it.accountName == "GitHub" })
        assertTrue(imported.passwords.any { it.title == "Amazon" })
        assertTrue(imported.passwords.any { it.title == "Discord" })
    }

    @Test
    fun testBitwardenCsvExportAndImport() {
        val totpAccounts = listOf(
            TotpAccount(accountName = "Google", secretKey = "JBSWY3DPEHPK3PXP", issuer = "Google", username = "user@gmail.com")
        )
        val passwords = listOf(
            PasswordEntry(title = "Google", username = "user@gmail.com", password = "mypassword", url = "https://google.com")
        )

        val csv = UniversalBackupHandler.exportToBitwardenCsv(totpAccounts, passwords)
        assertTrue(csv.contains("login_username"))
        assertTrue(csv.contains("login_password"))
        assertTrue(csv.contains("login_totp"))

        val imported = UniversalBackupHandler.importFromCsv(csv)
        assertNotNull(imported)
        assertEquals(1, imported!!.passwords.size)
        assertEquals("Google", imported.passwords[0].title)
        assertEquals("user@gmail.com", imported.passwords[0].username)
        assertEquals("mypassword", imported.passwords[0].password)
        assertEquals(1, imported.totpAccounts.size)
        assertEquals("JBSWY3DPEHPK3PXP", imported.totpAccounts[0].secretKey)
    }

    @Test
    fun testGoogleChromeCsvImport() {
        val chromeCsv = """
            name,url,username,password,note
            Netflix,https://www.netflix.com/login,moviebuff@gmail.com,strangerThings2024!,My streaming account
            Spotify,https://accounts.spotify.com,musiclover@spotify.com,rockandroll99,
        """.trimIndent()

        val imported = UniversalBackupHandler.importFromCsv(chromeCsv)
        assertNotNull(imported)
        assertEquals(2, imported!!.passwords.size)

        val netflix = imported.passwords.find { it.title == "Netflix" }
        assertNotNull(netflix)
        assertEquals("moviebuff@gmail.com", netflix!!.username)
        assertEquals("strangerThings2024!", netflix.password)
        assertEquals("https://www.netflix.com/login", netflix.url)
        assertEquals("My streaming account", netflix.notes)
    }

    @Test
    fun test1PasswordCsvImport() {
        val onePassCsv = """
            Title,Url,Username,Password,Notes,OTP
            GitHub,https://github.com/login,octocat,gitpass123,Developer account,JBSWY3DPEHPK3PXP
            Slack,https://slack.com,work@company.com,slackpass,Work workspace,
        """.trimIndent()

        val imported = UniversalBackupHandler.importFromCsv(onePassCsv)
        assertNotNull(imported)
        assertEquals(2, imported!!.passwords.size)
        assertEquals(1, imported.totpAccounts.size)

        val githubTotp = imported.totpAccounts[0]
        assertEquals("GitHub", githubTotp.accountName)
        assertEquals("JBSWY3DPEHPK3PXP", githubTotp.secretKey)
    }

    @Test
    fun testKeePassCsvImport() {
        val keepassCsv = """
            "Group","Title","Username","Password","URL","Notes","TOTP"
            "Finance","visa","visa_user","cardSecurePass","https://visa.com","Credit card",""
            "Gaming","account.riotgames.com","summoner","riotPass123","https://riotgames.com","League","HXDMVJECJJWSRB3HWIZR4IFUGFTMXBOZ"
        """.trimIndent()

        val imported = UniversalBackupHandler.importFromCsv(keepassCsv)
        assertNotNull(imported)
        assertEquals(2, imported!!.passwords.size)
        assertEquals(1, imported.totpAccounts.size)

        // Verify Visa & Riot games are preserved
        assertTrue(imported.passwords.any { it.title.equals("visa", ignoreCase = true) })
        assertTrue(imported.passwords.any { it.title.contains("riotgames") })
    }

    @Test
    fun testAegisAuthenticatorJsonImport() {
        val aegisJson = """
            {
              "version": 1,
              "db": {
                "entries": [
                  {
                    "type": "totp",
                    "name": "Discord",
                    "issuer": "Discord",
                    "info": {
                      "secret": "JBSWY3DPEHPK3PXP",
                      "algo": "SHA1",
                      "digits": 6,
                      "period": 30
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val imported = UniversalBackupHandler.importFromJson(aegisJson)
        assertNotNull(imported)
        assertEquals(1, imported!!.totpAccounts.size)
        assertEquals("Discord", imported.totpAccounts[0].accountName)
        assertEquals("JBSWY3DPEHPK3PXP", imported.totpAccounts[0].secretKey)
    }

    @Test
    fun testOtpAuthUriParsing() {
        val uri = "otpauth://totp/Amazon:shopper@amazon.com?secret=HXDMVJECJJWSRB3HWIZR4IFUGFTMXBOZ&issuer=Amazon"
        val parsed = UniversalBackupHandler.parseOtpAuthOrSecret(uri, "Amazon", "shopper@amazon.com")
        assertNotNull(parsed)
        assertEquals("shopper@amazon.com", parsed!!.accountName)
        assertEquals("Amazon", parsed.issuer)
        assertEquals("HXDMVJECJJWSRB3HWIZR4IFUGFTMXBOZ", parsed.secretKey)
    }

    @Test
    fun testLastPassCsvImport() {
        val lastpassCsv = """
            url,username,password,totp,extra,name,grouping,fav
            https://twitter.com,tweetuser,twittersecret,JBSWY3DPEHPK3PXP,social notes,Twitter,Social,0
        """.trimIndent()

        val imported = UniversalBackupHandler.importFromCsv(lastpassCsv)
        assertNotNull(imported)
        assertEquals(1, imported!!.passwords.size)
        assertEquals("Twitter", imported.passwords[0].title)
        assertEquals("tweetuser", imported.passwords[0].username)
        assertEquals("twittersecret", imported.passwords[0].password)
        assertEquals(1, imported.totpAccounts.size)
        assertEquals("JBSWY3DPEHPK3PXP", imported.totpAccounts[0].secretKey)
    }

    @Test
    fun testProtonPassCsvImport() {
        val protonCsv = """
            name,email,password,note,urls,totp
            ProtonMail,user@proton.me,passProton123,Encrypted mail,https://mail.proton.me,HXDMVJECJJWSRB3HWIZR4IFUGFTMXBOZ
        """.trimIndent()

        val imported = UniversalBackupHandler.importFromCsv(protonCsv)
        assertNotNull(imported)
        assertEquals(1, imported!!.passwords.size)
        assertEquals("ProtonMail", imported.passwords[0].title)
        assertEquals("user@proton.me", imported.passwords[0].username)
        assertEquals(1, imported.totpAccounts.size)
    }

    @Test
    fun testTwoFasAuthenticatorJsonImport() {
        val twoFasJson = """
            {
              "services": [
                {
                  "name": "Cloudflare",
                  "secret": "JBSWY3DPEHPK3PXP",
                  "otp": {
                    "account": "admin@domain.com",
                    "issuer": "Cloudflare"
                  }
                }
              ]
            }
        """.trimIndent()

        val imported = UniversalBackupHandler.importFromJson(twoFasJson)
        assertNotNull(imported)
        assertEquals(1, imported!!.totpAccounts.size)
        assertEquals("Cloudflare", imported.totpAccounts[0].accountName)
        assertEquals("JBSWY3DPEHPK3PXP", imported.totpAccounts[0].secretKey)
    }

    @Test
    fun testPasswordsOnlyExportAndImport() {
        val passwords = listOf(
            PasswordEntry(title = "Spotify", username = "music@gmail.com", password = "secretPass123!", url = "https://spotify.com")
        )
        val json = UniversalBackupHandler.exportToJson(emptyList(), passwords)
        val imported = UniversalBackupHandler.importFromJson(json)
        assertNotNull(imported)
        assertEquals(1, imported!!.passwords.size)
        assertEquals(0, imported.totpAccounts.size)
        assertEquals("Spotify", imported.passwords[0].title)
    }

    @Test
    fun testTotpOnlyExportAndImport() {
        val accounts = listOf(
            TotpAccount(accountName = "GitHub", secretKey = "JBSWY3DPEHPK3PXP", issuer = "GitHub")
        )
        val json = UniversalBackupHandler.exportToJson(accounts, emptyList())
        val imported = UniversalBackupHandler.importFromJson(json)
        assertNotNull(imported)
        assertEquals(1, imported!!.totpAccounts.size)
        assertEquals(0, imported.passwords.size)
        assertEquals("GitHub", imported.totpAccounts[0].accountName)
    }
}
