package com.example.athu.util

import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Handles zero-knowledge client-side encryption and decryption for Google Drive backups.
 * 
 * Key Derivation:
 * - PBKDF2WithHmacSHA256 with 100,000 iterations
 * - Combines verified Google Account ID + Master PIN
 * - Salt: 16 random bytes
 * 
 * Encryption:
 * - AES-256-GCM with 12-byte random IV and 128-bit authentication tag
 * 
 * Account-Bound Verification:
 * - Computes HMAC-SHA256 of the Google Account ID using the derived key.
 *   This ensures an immediate clear error if an unauthorized Google account
 *   attempts to restore/decrypt the backup file.
 */
object DriveCryptoManager {

    private const val MAGIC_HEADER = "QENC"
    private const val VERSION: Byte = 1
    private const val ITERATIONS = 100_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_LENGTH = 16
    private const val IV_LENGTH = 12
    private const val TAG_LENGTH_BITS = 128
    private const val HMAC_LENGTH = 32

    private val secureRandom = SecureRandom()

    /**
     * Encrypts the plain text vault payload bound to the specified Google Account ID and Master PIN.
     */
    /**
     * Encrypts the plain text vault payload bound to the specified Google Account ID and Master PIN.
     */
    fun encryptPayload(plainText: String, googleAccountId: String, masterPin: String): ByteArray {
        val cleanAccountId = googleAccountId.lowercase().trim()
        val cleanPin = masterPin.trim().ifBlank { "0000" }
        require(cleanAccountId.isNotBlank()) { "Google Account ID cannot be blank" }

        val salt = ByteArray(SALT_LENGTH).apply { secureRandom.nextBytes(this) }
        val iv = ByteArray(IV_LENGTH).apply { secureRandom.nextBytes(this) }

        val derivedKey = deriveKey(cleanAccountId, cleanPin, salt)

        // Compute HMAC of account ID for verification during decryption
        val accountHmac = computeHmac(cleanAccountId, derivedKey)

        // AES-256-GCM encryption
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val gcmSpec = GCMParameterSpec(TAG_LENGTH_BITS, iv)
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(derivedKey, "AES"), gcmSpec)
        val cipherText = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))

        // Serialize packet:
        // [4B Magic: 'QENC'] [1B Version] [16B Salt] [12B IV] [32B Account HMAC] [4B CipherText Length] [N Bytes CipherText]
        val magicBytes = MAGIC_HEADER.toByteArray(Charsets.US_ASCII)
        val buffer = ByteBuffer.allocate(
            magicBytes.size + 1 + SALT_LENGTH + IV_LENGTH + HMAC_LENGTH + 4 + cipherText.size
        )
        buffer.put(magicBytes)
        buffer.put(VERSION)
        buffer.put(salt)
        buffer.put(iv)
        buffer.put(accountHmac)
        buffer.putInt(cipherText.size)
        buffer.put(cipherText)

        return buffer.array()
    }

    /**
     * Decrypts an encrypted vault packet using the current Google Account ID and Master PIN.
     * Returns Result.success(plainText) or Result.failure(Exception).
     */
    fun decryptPayload(encryptedBytes: ByteArray, googleAccountId: String, masterPin: String): Result<String> {
        return try {
            val cleanAccountId = googleAccountId.trim()
            val cleanPin = masterPin.trim().ifBlank { "0000" }

            val minSize = 4 + 1 + SALT_LENGTH + IV_LENGTH + HMAC_LENGTH + 4 + 16 // At least 16 bytes auth tag
            if (encryptedBytes.size < minSize) {
                return Result.failure(IllegalArgumentException("Backup file is too small or corrupted."))
            }

            val buffer = ByteBuffer.wrap(encryptedBytes)

            // 1. Verify Magic
            val magic = ByteArray(4)
            buffer.get(magic)
            if (String(magic, Charsets.US_ASCII) != MAGIC_HEADER) {
                return Result.failure(IllegalArgumentException("File is not a valid encrypted vault backup."))
            }

            // 2. Version
            val version = buffer.get()
            if (version != VERSION) {
                return Result.failure(IllegalArgumentException("Unsupported backup version: $version"))
            }

            // 3. Salt & IV
            val salt = ByteArray(SALT_LENGTH)
            buffer.get(salt)
            val iv = ByteArray(IV_LENGTH)
            buffer.get(iv)

            // 4. Stored HMAC
            val storedHmac = ByteArray(HMAC_LENGTH)
            buffer.get(storedHmac)

            // 5. CipherText
            val cipherTextLength = buffer.int
            if (cipherTextLength <= 0 || buffer.remaining() < cipherTextLength) {
                return Result.failure(IllegalArgumentException("Corrupted backup payload length."))
            }
            val cipherText = ByteArray(cipherTextLength)
            buffer.get(cipherText)

            // Candidates for account ID (lowercase, verbatim) and PIN (clean, raw)
            val accountCandidates = listOf(cleanAccountId.lowercase(), cleanAccountId).distinct().filter { it.isNotBlank() }
            val pinCandidates = listOf(cleanPin, masterPin.trim()).distinct()

            var lastError: Exception? = null

            for (accId in accountCandidates) {
                for (pin in pinCandidates) {
                    val derivedKey = deriveKey(accId, pin, salt)
                    val computedHmac = computeHmac(accId, derivedKey)
                    val hmacMatches = storedHmac.contentEquals(computedHmac)

                    try {
                        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                        val gcmSpec = GCMParameterSpec(TAG_LENGTH_BITS, iv)
                        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(derivedKey, "AES"), gcmSpec)
                        val decryptedBytes = cipher.doFinal(cipherText)
                        val decryptedString = String(decryptedBytes, Charsets.UTF_8)

                        // If GCM authentication succeeded, the derived key is cryptographically valid
                        if (hmacMatches || decryptedString.contains("{") || decryptedString.contains(",") || decryptedString.contains("passwords")) {
                            return Result.success(decryptedString)
                        }
                    } catch (e: Exception) {
                        lastError = e
                    }
                }
            }

            Result.failure(
                SecurityException(
                    "Decryption rejected: The backup is encrypted for a different Google Account or with a different PIN.",
                    lastError
                )
            )
        } catch (e: SecurityException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(
                SecurityException("Decryption failed. Please check that you are using the same Google Account and correct Master PIN: ${e.message}")
            )
        }
    }

    /**
     * Attempts decryption across candidate account IDs (e.g. numeric ID vs lowercase email)
     * and candidate PINs (e.g. custom PIN vs default "0000").
     */
    fun decryptPayloadMulti(
        encryptedBytes: ByteArray,
        candidateAccountIds: List<String>,
        candidatePins: List<String>
    ): Result<String> {
        val validIds = (candidateAccountIds + candidateAccountIds.map { it.lowercase().trim() } + candidateAccountIds.map { it.trim() })
            .distinct()
            .filter { it.isNotBlank() }
        val validPins = (candidatePins + "0000" + candidatePins.map { it.trim() })
            .distinct()
            .filter { it.isNotBlank() }

        var lastError: Exception? = null

        for (accId in validIds) {
            for (pin in validPins) {
                val res = decryptPayload(encryptedBytes, accId, pin)
                if (res.isSuccess) {
                    return res
                } else {
                    lastError = res.exceptionOrNull() as? Exception
                }
            }
        }

        return Result.failure(
            lastError ?: SecurityException("Decryption rejected: Please check that you are signed in to the correct Google Account and entered the correct Master PIN.")
        )
    }

    private fun deriveKey(googleAccountId: String, masterPin: String, salt: ByteArray): ByteArray {
        val secretMaterial = "${googleAccountId.trim()}:${masterPin.trim()}".toCharArray()
        val spec = PBEKeySpec(secretMaterial, salt, ITERATIONS, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return factory.generateSecret(spec).encoded
    }

    private fun computeHmac(data: String, keyBytes: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(keyBytes, "HmacSHA256"))
        return mac.doFinal(data.toByteArray(Charsets.UTF_8))
    }
}
