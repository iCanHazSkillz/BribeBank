package com.homeflixlab.bribebank.core.designsystem.theme

import androidx.compose.ui.graphics.Color

/**
 * Tailwind CSS (v3) colour palette.
 *
 * The BribeBank API stores colours as Tailwind class strings (for example
 * `User.avatarColor = "bg-blue-500"` and template `themeColor = "bg-red-100 text-red-800 border-red-200"`),
 * so the native app needs to resolve those class names to real colours.
 */
object TailwindPalette {

    private val SHADES = intArrayOf(50, 100, 200, 300, 400, 500, 600, 700, 800, 900)

    private val families: Map<String, LongArray> = mapOf(
        "slate" to longArrayOf(0xFFF8FAFC, 0xFFF1F5F9, 0xFFE2E8F0, 0xFFCBD5E1, 0xFF94A3B8, 0xFF64748B, 0xFF475569, 0xFF334155, 0xFF1E293B, 0xFF0F172A),
        "gray" to longArrayOf(0xFFF9FAFB, 0xFFF3F4F6, 0xFFE5E7EB, 0xFFD1D5DB, 0xFF9CA3AF, 0xFF6B7280, 0xFF4B5563, 0xFF374151, 0xFF1F2937, 0xFF111827),
        "red" to longArrayOf(0xFFFEF2F2, 0xFFFEE2E2, 0xFFFECACA, 0xFFFCA5A5, 0xFFF87171, 0xFFEF4444, 0xFFDC2626, 0xFFB91C1C, 0xFF991B1B, 0xFF7F1D1D),
        "orange" to longArrayOf(0xFFFFF7ED, 0xFFFFEDD5, 0xFFFED7AA, 0xFFFDBA74, 0xFFFB923C, 0xFFF97316, 0xFFEA580C, 0xFFC2410C, 0xFF9A3412, 0xFF7C2D12),
        "amber" to longArrayOf(0xFFFFFBEB, 0xFFFEF3C7, 0xFFFDE68A, 0xFFFCD34D, 0xFFFBBF24, 0xFFF59E0B, 0xFFD97706, 0xFFB45309, 0xFF92400E, 0xFF78350F),
        "yellow" to longArrayOf(0xFFFEFCE8, 0xFFFEF9C3, 0xFFFEF08A, 0xFFFDE047, 0xFFFACC15, 0xFFEAB308, 0xFFCA8A04, 0xFFA16207, 0xFF854D0E, 0xFF713F12),
        "green" to longArrayOf(0xFFF0FDF4, 0xFFDCFCE7, 0xFFBBF7D0, 0xFF86EFAC, 0xFF4ADE80, 0xFF22C55E, 0xFF16A34A, 0xFF15803D, 0xFF166534, 0xFF14532D),
        "emerald" to longArrayOf(0xFFECFDF5, 0xFFD1FAE5, 0xFFA7F3D0, 0xFF6EE7B7, 0xFF34D399, 0xFF10B981, 0xFF059669, 0xFF047857, 0xFF065F46, 0xFF064E3B),
        "teal" to longArrayOf(0xFFF0FDFA, 0xFFCCFBF1, 0xFF99F6E4, 0xFF5EEAD4, 0xFF2DD4BF, 0xFF14B8A6, 0xFF0D9488, 0xFF0F766E, 0xFF115E59, 0xFF134E4A),
        "sky" to longArrayOf(0xFFF0F9FF, 0xFFE0F2FE, 0xFFBAE6FD, 0xFF7DD3FC, 0xFF38BDF8, 0xFF0EA5E9, 0xFF0284C7, 0xFF0369A1, 0xFF075985, 0xFF0C4A6E),
        "blue" to longArrayOf(0xFFEFF6FF, 0xFFDBEAFE, 0xFFBFDBFE, 0xFF93C5FD, 0xFF60A5FA, 0xFF3B82F6, 0xFF2563EB, 0xFF1D4ED8, 0xFF1E40AF, 0xFF1E3A8A),
        "indigo" to longArrayOf(0xFFEEF2FF, 0xFFE0E7FF, 0xFFC7D2FE, 0xFFA5B4FC, 0xFF818CF8, 0xFF6366F1, 0xFF4F46E5, 0xFF4338CA, 0xFF3730A3, 0xFF312E81),
        "purple" to longArrayOf(0xFFFAF5FF, 0xFFF3E8FF, 0xFFE9D5FF, 0xFFD8B4FE, 0xFFC084FC, 0xFFA855F7, 0xFF9333EA, 0xFF7E22CE, 0xFF6B21A8, 0xFF581C87),
        "pink" to longArrayOf(0xFFFDF2F8, 0xFFFCE7F3, 0xFFFBCFE8, 0xFFF9A8D4, 0xFFF472B6, 0xFFEC4899, 0xFFDB2777, 0xFFBE185D, 0xFF9D174D, 0xFF831843),
    )

    /** Returns the colour for e.g. `color("blue", 500)`, or null if the family/shade is unknown. */
    fun color(family: String, shade: Int): Color? {
        val values = families[family] ?: return null
        val index = SHADES.indexOf(shade)
        if (index < 0) return null
        return Color(values[index])
    }

    private val CLASS_REGEX = Regex("""^(bg|text|border|from|via|to|ring)-([a-z]+)-(\d{2,3})$""")

    /** Resolves a single utility class such as `bg-blue-500` (any prefix) to a colour. */
    fun fromClass(utilityClass: String): Color? {
        val match = CLASS_REGEX.matchEntire(utilityClass.trim()) ?: return null
        val (_, family, shade) = match.destructured
        return color(family, shade.toInt())
    }
}

/**
 * A parsed Tailwind theme string, e.g. `"bg-red-100 text-red-800 border-red-200"`.
 * Any part that is missing or unrecognised is null; callers fall back to Material colours.
 */
data class TailwindThemeColors(
    val background: Color?,
    val content: Color?,
    val border: Color?,
) {
    companion object {
        fun parse(classes: String?): TailwindThemeColors {
            var bg: Color? = null
            var text: Color? = null
            var border: Color? = null
            classes.orEmpty().split(Regex("\\s+")).forEach { token ->
                when {
                    token == "text-white" -> text = Color.White
                    token == "text-black" -> text = Color.Black
                    token.startsWith("bg-") -> bg = TailwindPalette.fromClass(token) ?: bg
                    token.startsWith("text-") -> text = TailwindPalette.fromClass(token) ?: text
                    token.startsWith("border-") -> border = TailwindPalette.fromClass(token) ?: border
                }
            }
            return TailwindThemeColors(bg, text, border)
        }
    }
}
