package com.example.athu.util

import org.junit.Test
import org.junit.Assert.*

class TotpGeneratorTest {
    
    @Test
    fun testGenerateCode() {
        // Test with a known secret key
        val secretKey = "JBSWY3DPEHPK3PXP"
        val code = TotpGenerator.generateCode(secretKey)
        
        // Verify the code is 6 digits
        assertEquals(6, code.length)
        assertTrue(code.matches(Regex("\\d{6}")))
        
        // Verify the code is not all zeros (basic validation)
        assertNotEquals("000000", code)
    }
    
    @Test
    fun testTimeRemaining() {
        val timeRemaining = TotpGenerator.getTimeRemaining()
        
        // Time remaining should be between 0 and 30 seconds
        assertTrue(timeRemaining >= 0)
        assertTrue(timeRemaining <= 30)
    }
    
    @Test
    fun testBase32Decode() {
        val base32 = Base32()
        val testInput = "JBSWY3DPEHPK3PXP"
        val decoded = base32.decode(testInput)
        
        // Verify decoded result is not empty
        assertTrue(decoded.isNotEmpty())
    }
    
    @Test
    fun testInvalidSecretKeyHandling() {
        // Test with invalid secret key - should handle gracefully
        val invalidKey = "INVALID_KEY_123"
        val code = TotpGenerator.generateCode(invalidKey)
        
        // Should return a 6-digit code (may be "000000" or a valid code)
        assertEquals(6, code.length)
        assertTrue(code.matches(Regex("\\d{6}")))
    }
} 