package com.example.athu.service

import com.example.athu.data.PasswordEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutofillServiceTest {

    @Test
    fun testDomainMatching() {
        val passwords = listOf(
            PasswordEntry(id = "1", title = "Google Account", username = "test@gmail.com", password = "pwd", url = "https://accounts.google.com"),
            PasswordEntry(id = "2", title = "Spotify", username = "spotify_user", password = "pwd", url = "https://spotify.com")
        )

        val matched = QPassAuthAutofillService.filterMatchingPasswords(
            allPasswords = passwords,
            webDomain = "accounts.google.com",
            targetPackageName = "com.android.chrome"
        )

        assertEquals(1, matched.size)
        assertEquals("Google Account", matched[0].title)
    }

    @Test
    fun testSubdomainMatching() {
        val passwords = listOf(
            PasswordEntry(id = "1", title = "Google Account", username = "test@gmail.com", password = "pwd", url = "https://google.com"),
            PasswordEntry(id = "2", title = "GitHub", username = "octocat", password = "pwd", url = "https://github.com")
        )

        // Web view at accounts.google.com matches google.com
        val matched = QPassAuthAutofillService.filterMatchingPasswords(
            allPasswords = passwords,
            webDomain = "accounts.google.com",
            targetPackageName = "com.android.chrome"
        )

        assertEquals(1, matched.size)
        assertEquals("Google Account", matched[0].title)
    }

    @Test
    fun testBrowserPrivateWebFallback() {
        val passwords = listOf(
            PasswordEntry(id = "1", title = "Personal GitHub", username = "dev@example.com", password = "pwd", url = "https://github.com"),
            PasswordEntry(id = "2", title = "Work Slack", username = "work@example.com", password = "pwd", url = "https://slack.com")
        )

        // In Chrome Private/Incognito where domain might be stripped or null
        val matched = QPassAuthAutofillService.filterMatchingPasswords(
            allPasswords = passwords,
            webDomain = null,
            targetPackageName = "com.android.chrome"
        )

        // Returns all passwords so user can easily tap and autofill in private mode
        assertEquals(2, matched.size)
    }

    @Test
    fun testPackageMatching() {
        val passwords = listOf(
            PasswordEntry(id = "1", title = "Spotify Music", username = "listener", password = "pwd", url = ""),
            PasswordEntry(id = "2", title = "Instagram", username = "insta_user", password = "pwd", url = "")
        )

        val matched = QPassAuthAutofillService.filterMatchingPasswords(
            allPasswords = passwords,
            webDomain = null,
            targetPackageName = "com.spotify.music"
        )

        assertEquals(1, matched.size)
        assertEquals("Spotify Music", matched[0].title)
    }

    @Test
    fun testFallbackToAllWhenNoSpecificMatch() {
        val passwords = listOf(
            PasswordEntry(id = "1", title = "Custom Service", username = "user1", password = "pwd", url = ""),
            PasswordEntry(id = "2", title = "Another Vault Entry", username = "user2", password = "pwd", url = "")
        )

        val matched = QPassAuthAutofillService.filterMatchingPasswords(
            allPasswords = passwords,
            webDomain = null,
            targetPackageName = "com.unknown.app"
        )

        // Falls back to presenting all entries so user can choose
        assertEquals(2, matched.size)
    }

    @Test
    fun testSanitizeDomain() {
        assertEquals("github.com", QPassAuthAutofillService.sanitizeDomain("https://github.com/login"))
        assertEquals("accounts.google.com", QPassAuthAutofillService.sanitizeDomain("http://accounts.google.com:443/signin/v2"))
        assertEquals("instagram.com", QPassAuthAutofillService.sanitizeDomain("www.instagram.com"))
    }
}
