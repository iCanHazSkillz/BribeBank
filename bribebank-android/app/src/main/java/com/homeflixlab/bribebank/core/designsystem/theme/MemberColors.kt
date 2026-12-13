package com.homeflixlab.bribebank.core.designsystem.theme

import com.homeflixlab.bribebank.core.model.PrizeType
import com.homeflixlab.bribebank.core.model.User
import kotlin.math.abs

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
        // A card style a parent picked is the kid's colour everywhere.
        CardStyle.byId(user.cardStyle)?.let { return it.accent }
        val kids = members.filter { !it.isParent }.sortedWith(compareBy({ it.createdAt }, { it.id }))
        val index = kids.indexOfFirst { it.id == user.id }
        return colors.kidAccent(if (index >= 0) index else user.id.hashCode())
    }

    /** The pattern on a kid's card: their card style's, or none. */
    fun patternFor(user: User): CardPattern = CardStyle.byId(user.cardStyle)?.pattern ?: CardPattern.PLAIN

    /** Accent for a template's stored Tailwind theme string, or null for "no color". */
    fun accentForTemplate(themeColor: String?, colors: BrandColors): Accent? {
        val family = colorFamily(themeColor) ?: return null
        return when (family) {
            "red", "orange", "amber", "yellow", "rose" -> colors.streak
            "green", "emerald", "teal", "lime" -> colors.hero
            "pink", "fuchsia" -> colors.recap
            "blue", "sky", "indigo", "purple", "violet", "cyan" -> colors.win
            else -> null
        }
    }

    /**
     * A reward's color: the one its parent picked (mapped onto the reward pastels), else one
     * picked from [seed] (its title), so a list of rewards comes out in different colors.
     */
    fun accentForReward(themeColor: String?, seed: String): Accent =
        colorFamily(themeColor)?.let(RewardPalette.byFamily::get)
            ?: RewardPalette.all[abs(seed.hashCode()) % RewardPalette.all.size]

    private fun colorFamily(themeColor: String?): String? =
        themeColor.orEmpty().split(Regex("\\s+"))
            .firstNotNullOfOrNull { Regex("^bg-([a-z]+)-\\d{2,3}$").matchEntire(it)?.groupValues?.get(1) }

    /** The kind of reward, for the coupon's label. Wheel prizes carry a marker color. */
    fun rewardLabel(type: PrizeType, themeColor: String? = null): String = if (themeColor == WHEEL_PRIZE) "Wheel win" else when (type) {
        PrizeType.FOOD -> "Treat"
        PrizeType.ACTIVITY -> "Outing"
        PrizeType.PRIVILEGE -> "Privilege"
        PrizeType.UNKNOWN -> "Reward"
    }

    /** The `themeColor` the API gives prizes won on the wheel. */
    private const val WHEEL_PRIZE = "prize-wheel-gradient"
}
