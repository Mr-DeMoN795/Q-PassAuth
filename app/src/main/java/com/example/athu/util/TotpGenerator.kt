package com.example.athu.util

import java.security.InvalidKeyException
import java.security.NoSuchAlgorithmException
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import java.util.*
import kotlin.math.pow

class TotpGenerator {
    companion object {
        private const val DIGITS = 6
        private const val PERIOD = 30L
        private const val ALGORITHM = "HmacSHA1"
        
        fun generateCode(secretKey: String): String {
            return try {
                val key = Base32().decode(secretKey.uppercase())
                var time = System.currentTimeMillis() / 1000 / PERIOD
                val timeBytes = ByteArray(8)
                
                for (i in 7 downTo 0) {
                    timeBytes[i] = (time and 0xFF).toByte()
                    time = time shr 8
                }
                
                val mac = Mac.getInstance(ALGORITHM)
                val keySpec = SecretKeySpec(key, ALGORITHM)
                mac.init(keySpec)
                val hash = mac.doFinal(timeBytes)
                
                val offset = hash[hash.size - 1].toInt() and 0x0F
                val binary = ((hash[offset].toInt() and 0x7F) shl 24) or
                           ((hash[offset + 1].toInt() and 0xFF) shl 16) or
                           ((hash[offset + 2].toInt() and 0xFF) shl 8) or
                           (hash[offset + 3].toInt() and 0xFF)
                
                val code = binary % (10.0.pow(DIGITS.toDouble())).toInt()
                String.format("%0${DIGITS}d", code)
            } catch (e: Exception) {
                "000000"
            }
        }
        
        fun getTimeRemaining(): Long {
            return PERIOD - (System.currentTimeMillis() / 1000) % PERIOD
        }
    }
}

// Simple Base32 decoder
class Base32 {
    private val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
    
    fun decode(input: String): ByteArray {
        val cleanInput = input.replace("=", "").uppercase()
        val output = ByteArray(cleanInput.length * 5 / 8)
        var outputIndex = 0
        var buffer = 0
        var bitsLeft = 0
        
        for (char in cleanInput) {
            val value = alphabet.indexOf(char)
            if (value == -1) continue
            
            buffer = buffer shl 5
            buffer = buffer or value
            bitsLeft += 5
            
            if (bitsLeft >= 8) {
                output[outputIndex++] = (buffer shr (bitsLeft - 8)).toByte()
                bitsLeft -= 8
            }
        }
        
        return output.copyOf(outputIndex)
    }
} 