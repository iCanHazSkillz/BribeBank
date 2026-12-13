package com.homeflixlab.bribebank.core.model

import kotlinx.serialization.Serializable

/**
 * The four BribeBank looks ("pick your vibe"). Kids default to [MIDNIGHT], parents to [SORBET]
 * (see the v2 design canvas linked from ROADMAP.md). Deep Sea and Lemonade replaced Matcha and
 * Cloud after 2.0 testing (M14).
 */
@Serializable
enum class AppTheme(val label: String, val isDark: Boolean) {
    MIDNIGHT("Midnight", isDark = true),
    SORBET("Sorbet", isDark = false),
    DEEP_SEA("Deep Sea", isDark = true),
    LEMONADE("Lemonade", isDark = false),
    ;

    companion object {
        fun defaultFor(isParent: Boolean): AppTheme = if (isParent) SORBET else MIDNIGHT

        /** A stored or received name; the retired Matcha and Cloud read as their replacements, anything else unknown as null. */
        fun fromName(name: String?): AppTheme? = when (name) {
            null -> null
            "MATCHA" -> DEEP_SEA
            "CLOUD" -> LEMONADE
            else -> entries.firstOrNull { it.name == name }
        }
    }
}
