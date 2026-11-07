package com.example.athu.util

import kotlin.random.Random

class PasswordGenerator {
    companion object {
        private const val LOWERCASE = "abcdefghijklmnopqrstuvwxyz"
        private const val UPPERCASE = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
        private const val NUMBERS = "0123456789"
        private const val SYMBOLS = "!@#$%^&*()_+-=[]{}|;:,.<>?"
        
        fun generatePassword(
            length: Int = 16,
            includeUppercase: Boolean = true,
            includeLowercase: Boolean = true,
            includeNumbers: Boolean = true,
            includeSymbols: Boolean = true
        ): String {
            val chars = StringBuilder()
            
            if (includeLowercase) chars.append(LOWERCASE)
            if (includeUppercase) chars.append(UPPERCASE)
            if (includeNumbers) chars.append(NUMBERS)
            if (includeSymbols) chars.append(SYMBOLS)
            
            if (chars.isEmpty()) {
                chars.append(LOWERCASE + UPPERCASE + NUMBERS)
            }
            
            return (1..length)
                .map { chars.random() }
                .joinToString("")
        }
        
        fun generatePassphrase(
            wordCount: Int = 4,
            separator: String = "-"
        ): String {
            val words = listOf(
                "apple", "banana", "cherry", "dragon", "eagle", "forest", "garden", "house",
                "island", "jungle", "knight", "lemon", "mountain", "ocean", "planet", "queen",
                "river", "sunset", "tiger", "umbrella", "village", "window", "xylophone", "yellow",
                "zebra", "adventure", "beautiful", "creative", "delicious", "excellent", "fantastic"
            )
            
            return (1..wordCount)
                .map { words.random() }
                .joinToString(separator)
        }
        
        fun generatePin(length: Int = 6): String {
            return (1..length)
                .map { Random.nextInt(0, 10) }
                .joinToString("")
        }
    }
} 