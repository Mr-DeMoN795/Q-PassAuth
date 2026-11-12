package com.example.athu.util

object CsvUtils {

    /**
     * Escapes a single CSV field according to RFC 4180.
     * Encloses the field in double quotes if it contains commas, double quotes, or newlines.
     */
    fun escape(field: String?): String {
        if (field == null) return ""
        val needsQuotes = field.contains(',') || field.contains('"') || field.contains('\n') || field.contains('\r')
        return if (needsQuotes) {
            "\"${field.replace("\"", "\"\"")}\""
        } else {
            field
        }
    }

    /**
     * Joins a list of values into a valid RFC 4180 CSV line.
     */
    fun joinRow(fields: List<String>): String {
        return fields.joinToString(",") { escape(it) }
    }

    /**
     * Parses full CSV content into a list of rows, correctly handling quoted values,
     * escaped quotes (""), and embedded commas or newlines within quotes.
     */
    fun parse(csvContent: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        if (csvContent.isBlank()) return rows

        val currentRow = mutableListOf<String>()
        val currentField = StringBuilder()
        var inQuotes = false
        var i = 0
        val len = csvContent.length

        while (i < len) {
            val c = csvContent[i]

            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < len && csvContent[i + 1] == '"') {
                        currentField.append('"')
                        i++ // Skip second escaped quote
                    } else {
                        inQuotes = false
                    }
                } else {
                    currentField.append(c)
                }
            } else {
                when (c) {
                    '"' -> {
                        inQuotes = true
                    }
                    ',' -> {
                        currentRow.add(currentField.toString().trim())
                        currentField.setLength(0)
                    }
                    '\r' -> {
                        // Skip or check for \n
                        if (i + 1 < len && csvContent[i + 1] == '\n') {
                            i++
                        }
                        currentRow.add(currentField.toString().trim())
                        currentField.setLength(0)
                        if (currentRow.isNotEmpty() && currentRow.any { it.isNotEmpty() }) {
                            rows.add(currentRow.toList())
                        }
                        currentRow.clear()
                    }
                    '\n' -> {
                        currentRow.add(currentField.toString().trim())
                        currentField.setLength(0)
                        if (currentRow.isNotEmpty() && currentRow.any { it.isNotEmpty() }) {
                            rows.add(currentRow.toList())
                        }
                        currentRow.clear()
                    }
                    else -> {
                        currentField.append(c)
                    }
                }
            }
            i++
        }

        // Add last field and row if any
        if (currentField.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(currentField.toString().trim())
            if (currentRow.any { it.isNotEmpty() }) {
                rows.add(currentRow.toList())
            }
        }

        return rows
    }
}
