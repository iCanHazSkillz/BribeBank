package com.homeflixlab.bribebank.core.designsystem.theme

import androidx.compose.ui.graphics.Color

// Brand colours, taken from the web app's Tailwind usage (indigo primary,
// purple/pink gradient accents, gray surfaces).

internal val Indigo300 = Color(0xFFA5B4FC)
internal val Indigo400 = Color(0xFF818CF8)
internal val Indigo500 = Color(0xFF6366F1)
internal val Indigo600 = Color(0xFF4F46E5)
internal val Indigo100 = Color(0xFFE0E7FF)
internal val Indigo900 = Color(0xFF312E81)

internal val Purple400 = Color(0xFFC084FC)
internal val Purple600 = Color(0xFF9333EA)
internal val Purple100 = Color(0xFFF3E8FF)
internal val Purple900 = Color(0xFF581C87)

internal val Pink400 = Color(0xFFF472B6)
internal val Pink600 = Color(0xFFDB2777)

internal val Gray50 = Color(0xFFF9FAFB)
internal val Gray100 = Color(0xFFF3F4F6)
internal val Gray200 = Color(0xFFE5E7EB)
internal val Gray300 = Color(0xFFD1D5DB)
internal val Gray400 = Color(0xFF9CA3AF)
internal val Gray500 = Color(0xFF6B7280)
internal val Gray600 = Color(0xFF4B5563)
internal val Gray700 = Color(0xFF374151)
internal val Gray800 = Color(0xFF1F2937)
internal val Gray900 = Color(0xFF111827)
internal val Gray950 = Color(0xFF030712)

internal val Red400 = Color(0xFFF87171)
internal val Red600 = Color(0xFFDC2626)
internal val Red100 = Color(0xFFFEE2E2)
internal val Red900 = Color(0xFF7F1D1D)

/** Colours outside the Material scheme that BribeBank uses for meaning (success, warning, tickets). */
data class BribeBankExtendedColors(
    val success: Color,
    val onSuccess: Color,
    val warning: Color,
    val onWarning: Color,
    val ticket: Color,
    /** Login / hero gradient: indigo → purple → pink, as on the web login screen. */
    val brandGradient: List<Color>,
)

internal val DarkExtendedColors = BribeBankExtendedColors(
    success = Color(0xFF34D399),   // emerald-400
    onSuccess = Color(0xFF064E3B), // emerald-900
    warning = Color(0xFFFCD34D),   // amber-300
    onWarning = Color(0xFF78350F), // amber-900
    ticket = Color(0xFFFBBF24),    // amber-400
    brandGradient = listOf(Indigo600, Purple600, Pink600),
)

internal val LightExtendedColors = BribeBankExtendedColors(
    success = Color(0xFF059669),   // emerald-600
    onSuccess = Color.White,
    warning = Color(0xFFD97706),   // amber-600
    onWarning = Color.White,
    ticket = Color(0xFFD97706),    // amber-600
    brandGradient = listOf(Indigo600, Purple600, Pink600),
)
