package com.example.athu.util

import org.junit.Assert.*
import org.junit.Test

class DriveCryptoTest {

    @Test
    fun testSuccessfulEncryptionAndDecryption() {
        val payload = """{"accounts":[{"id":"1","accountName":"Google"}],"passwords":[{"id":"1","title":"Github"}]}"""
        val accountId = "1067506889018"
        val masterPin = "1234"

        val encryptedBytes = DriveCryptoManager.encryptPayload(payload, accountId, masterPin)
        assertNotNull(encryptedBytes)
        assertTrue(encryptedBytes.size > 50)

        val decryptResult = DriveCryptoManager.decryptPayload(encryptedBytes, accountId, masterPin)
        assertTrue(decryptResult.isSuccess)
        assertEquals(payload, decryptResult.getOrNull())
    }

    @Test
    fun testDecryptionFailsWithDifferentGoogleAccount() {
        val payload = """Secret vault data"""
        val originalAccountId = "1067506889018"
        val hackerAccountId = "9999999999999"
        val masterPin = "1234"

        val encryptedBytes = DriveCryptoManager.encryptPayload(payload, originalAccountId, masterPin)

        val decryptResult = DriveCryptoManager.decryptPayload(encryptedBytes, hackerAccountId, masterPin)
        assertTrue("Decryption must fail when account ID differs", decryptResult.isFailure)
        val errorMsg = decryptResult.exceptionOrNull()?.message.orEmpty()
        assertTrue(errorMsg.contains("different Google Account") || errorMsg.contains("Decryption"))
    }

    @Test
    fun testDecryptionFailsWithWrongPin() {
        val payload = """Secret vault data"""
        val accountId = "1067506889018"
        val correctPin = "1234"
        val wrongPin = "0000"

        val encryptedBytes = DriveCryptoManager.encryptPayload(payload, accountId, correctPin)

        val decryptResult = DriveCryptoManager.decryptPayload(encryptedBytes, accountId, wrongPin)
        assertTrue("Decryption must fail with wrong PIN", decryptResult.isFailure)
    }

    @Test
    fun testDecryptionFailsWithCorruptedData() {
        val corruptedBytes = byteArrayOf(0, 1, 2, 3, 4, 5)
        val decryptResult = DriveCryptoManager.decryptPayload(corruptedBytes, "123", "1234")
        assertTrue(decryptResult.isFailure)
    }

    @Test
    fun testDecryptPayloadMultiRecovery() {
        val payload = """Secret vault data"""
        val email = "user@gmail.com"
        val numericId = "1067506889018"
        val customPin = "5678"

        // Encrypted with email
        val enc = DriveCryptoManager.encryptPayload(payload, email, customPin)

        // Restoring after reinstall when candidate list has both numeric and email
        val res = DriveCryptoManager.decryptPayloadMulti(
            enc,
            candidateAccountIds = listOf(numericId, email),
            candidatePins = listOf(customPin)
        )
        assertTrue(res.isSuccess)
        assertEquals(payload, res.getOrNull())
    }

    @Test
    fun testCaseInsensitiveEmailRecovery() {
        val payload = """{"items":[{"name":"My Bank","pass":"secret"}]}"""
        val uppercaseEmail = "User.Account@GMAIL.COM"
        val lowercaseEmail = "user.account@gmail.com"
        val pin = "9988"

        val encrypted = DriveCryptoManager.encryptPayload(payload, uppercaseEmail, pin)
        val decryptRes = DriveCryptoManager.decryptPayload(encrypted, lowercaseEmail, pin)

        assertTrue("Must succeed despite email casing differences", decryptRes.isSuccess)
        assertEquals(payload, decryptRes.getOrNull())
    }

    @Test
    fun testCleanReinstallCustomPinRestore() {
        val payload = """{"vault":"saved passwords"}"""
        val email = "john@example.com"
        val previousInstallPin = "7412"

        // Backup saved on device 1 with PIN 7412
        val encrypted = DriveCryptoManager.encryptPayload(payload, email, previousInstallPin)

        // Device 2 clean install: app starts with default PIN "0000"
        val initialAttempt = DriveCryptoManager.decryptPayloadMulti(
            encrypted,
            candidateAccountIds = listOf(email),
            candidatePins = listOf("0000")
        )
        assertTrue("Initial restore without previous PIN must fail", initialAttempt.isFailure)

        // User enters their previous PIN in the Restore PIN prompt dialog
        val promptRestoreAttempt = DriveCryptoManager.decryptPayloadMulti(
            encrypted,
            candidateAccountIds = listOf(email),
            candidatePins = listOf(previousInstallPin)
        )
        assertTrue("Restore must succeed when previous PIN is entered", promptRestoreAttempt.isSuccess)
        assertEquals(payload, promptRestoreAttempt.getOrNull())
    }
}

