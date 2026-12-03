package com.homeflixlab.bribebank.core.model

import kotlinx.serialization.Serializable

/**
 * The four BribeBank looks ("pick your vibe"). Kids default to [MIDNIGHT], parents to [SORBET]
 * (see the v2 design canvas linked from ROADMAP.md).
 */
@Serializable
enum class AppTheme(val label: String, val isDark: Boolean) {
    MIDNIGHT("Midnight", isDark = true),
    SORBET("Sorbet", isDark = false),
    MATCHA("Matcha", isDark = true),
    CLOUD("Cloud", isDark = false),
    ;

    companion object {
        fun defaultFor(isParent: Boolean): AppTheme = if (isParent) SORBET else MIDNIGHT
    }
}
