package com.homeflixlab.bribebank.core.designsystem.theme

import com.homeflixlab.bribebank.core.model.User

/**
 * Brand colors for people and templates. The API still stores web-era Tailwind classes
 * (`bg-pink-400`, `bg-red-100 text-red-800`); v2 maps them onto the theme's accent set so every
 * color comes from the design system.
 */
object MemberColors {

    /**
     * A kid's color: kids are ordered by join time (then id) and take the kid palette in turn,
     * so siblings never share a color and keep theirs across screens. Parents get the action color.
     */
    fun accentFor(user: User, members: List<User>, colors: BrandColors): Accent {
        if (user.isParent) return colors.action
        val kids = members.filter { !it.isParent }.sortedWith(compareBy({ it.createdAt }, { it.id }))
        val index = kids.indexOfFirst { it.id == user.id }
        return colors.kidAccent(if (index >= 0) index else user.id.hashCode())
    }

    /** Accent for a template's stored Tailwind theme string, or null for "no color". */
    fun accentForTemplate(themeColor: String?, colors: BrandColors): Accent? {
        val family = themeColor.orEmpty().split(Regex("\\s+"))
            .firstNotNullOfOrNull { Regex("^bg-([a-z]+)-\\d{2,3}$").matchEntire(it)?.groupValues?.get(1) }
            ?: return null
        return when (family) {
            "red", "orange", "amber", "yellow", "rose" -> colors.streak
            "green", "emerald", "teal", "lime" -> colors.hero
            "pink", "fuchsia" -> colors.recap
            "blue", "sky", "indigo", "purple", "violet", "cyan" -> colors.win
            else -> null
        }
    }
}
