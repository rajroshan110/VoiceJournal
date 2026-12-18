package dev.voicejournal.ui.designsystem.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * VoiceJournal Semantic Color Scheme Data Model
 */
data class AppColors(
    val background: Color,
    val secondaryBackground: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val primary: Color,
    val primaryContainer: Color,
    val onPrimary: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val divider: Color,
    val sectionDivider: Color = divider,
    val border: Color,
    val error: Color = Color(0xFFCF6679),
    val isLight: Boolean
)

/**
 * Dark Charcoal Theme Color Palette (Default)
 */
val DarkColors = AppColors(
    background = Color(0xFF121212),
    secondaryBackground = Color(0xFF181818),
    surface = Color(0xFF1E1E1E),
    surfaceVariant = Color(0xFF242424),
    primary = Color(0xFF8B9A46),
    primaryContainer = Color(0xFF262C18),
    onPrimary = Color(0xFF121212),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFA0A0A0),
    divider = Color(0xFF343434),
    sectionDivider = Color(0xFF3F3F3F),
    border = Color(0xFF333333),
    error = Color(0xFFCF6679),
    isLight = false
)

/**
 * Light Premium Paper Theme Color Palette
 */
val LightPremiumColors = AppColors(
    background = Color(0xFFF9F2E9),
    secondaryBackground = Color(0xFFFFF8F1),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFFDFBF8),
    primary = Color(0xFF6B1100),
    primaryContainer = Color(0xFFF5E6E3),
    onPrimary = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF1C1B1F),
    textSecondary = Color(0xFF796E65),
    divider = Color(0xFFD5CDBC),
    sectionDivider = Color(0xFFC8BCAE),
    border = Color(0xFFEFE7DD),
    error = Color(0xFFD32F2F),
    isLight = true
)

/**
 * Nocturne Studio Dark Theme Color Palette
 */
val NocturneStudioColors = AppColors(
    background = Color(0xFF0E1114),
    secondaryBackground = Color(0xFF14181D),
    surface = Color(0xFF191E24),
    surfaceVariant = Color(0xFF21272F),
    primary = Color(0xFF78C291),
    primaryContainer = Color(0xFF1A3226),
    onPrimary = Color(0xFF09160E),
    textPrimary = Color(0xFFF1F4F8),
    textSecondary = Color(0xFF96A1B0),
    divider = Color(0xFF242B33),
    sectionDivider = Color(0xFF303944),
    border = Color(0xFF2B333D),
    error = Color(0xFFF28B82),
    isLight = false
)

/**
 * Morning Alabaster Light Theme Color Palette
 */
val MorningAlabasterColors = AppColors(
    background = Color(0xFFFAF8F5),
    secondaryBackground = Color(0xFFF3EFE8),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFEFECE5),
    primary = Color(0xFFBE4F3A),
    primaryContainer = Color(0xFFF8E5E0),
    onPrimary = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF1A1B1E),
    textSecondary = Color(0xFF6E6A64),
    divider = Color(0xFFE3DDD3),
    sectionDivider = Color(0xFFD4CCC0),
    border = Color(0xFFE8E2D8),
    error = Color(0xFFC62828),
    isLight = true
)

val LocalAppColors = staticCompositionLocalOf { DarkColors }
