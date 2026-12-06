package com.strengthjournal.app.data.remote

import java.util.Locale

object ExerciseNameFormatter {

    private val UPPERCASE_TOKENS = setOf("EZ", "TRX", "DB", "BB", "KB", "RDL", "OHP", "T", "Y", "W", "L")

    fun buildExerciseKey(category: String?, name: String?): String {
        val cleanName = name?.trim()?.takeIf { it.isNotEmpty() && !it.equals("UNKNOWN", ignoreCase = true) }
        val cleanCategory = category?.trim()?.takeIf { it.isNotEmpty() && !it.equals("UNKNOWN", ignoreCase = true) }

        return when {
            cleanCategory != null && cleanName != null ->
                "${cleanCategory.uppercase(Locale.US)}:${cleanName.uppercase(Locale.US)}"
            cleanName != null -> cleanName.uppercase(Locale.US)
            cleanCategory != null -> cleanCategory.uppercase(Locale.US)
            else -> "UNKNOWN"
        }
    }

    fun formatDisplayName(category: String?, name: String?, fallbackName: String): String {
        val raw = name?.trim()?.takeIf { it.isNotEmpty() && !it.equals("UNKNOWN", ignoreCase = true) }
            ?: category?.trim()?.takeIf { it.isNotEmpty() && !it.equals("UNKNOWN", ignoreCase = true) }
            ?: return fallbackName

        // If Garmin returned a custom human-readable string (contains spaces or lowercase), keep it tidy as-is.
        val hasLowercase = raw.any { it.isLowerCase() }
        val hasSpaces = raw.contains(' ')
        if (hasLowercase || (hasSpaces && !raw.contains('_'))) {
            return raw.trim()
        }

        return raw
            .split('_', '-')
            .filter { it.isNotBlank() }
            .joinToString(" ") { token ->
                val upper = token.uppercase(Locale.US)
                if (upper in UPPERCASE_TOKENS) {
                    upper
                } else {
                    upper.lowercase(Locale.US).replaceFirstChar { ch ->
                        ch.titlecase(Locale.US)
                    }
                }
            }
            .ifBlank { fallbackName }
    }
}
