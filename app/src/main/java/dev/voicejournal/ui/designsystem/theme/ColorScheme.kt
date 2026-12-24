package dev.voicejournal.ui.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * VoiceJournal Semantic Color Scheme Data Model
 */
@Immutable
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
    textSecondary = Color(0xFF6E635A),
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
    primary = Color(0xFFA6402D),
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

/**
 * Botanical Sage Light Theme Color Palette
 */
val SageBotanicaColors = AppColors(
    background = Color(0xFFF2F5F0),
    secondaryBackground = Color(0xFFE8EEE4),
    surface = Color(0xFFFCFDFB),
    surfaceVariant = Color(0xFFEDF2EA),
    primary = Color(0xFF2E5D46),
    primaryContainer = Color(0xFFDCE9E0),
    onPrimary = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF17231C),
    textSecondary = Color(0xFF4F6156),
    divider = Color(0xFFD1DDD2),
    sectionDivider = Color(0xFFC1D0C2),
    border = Color(0xFFDCE6DD),
    error = Color(0xFFB33A3A),
    isLight = true
)

/**
 * Coastal Mist Light Theme Color Palette
 */
val CoastalMistColors = AppColors(
    background = Color(0xFFF1F4F8),
    secondaryBackground = Color(0xFFE6ECF3),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFEBF0F6),
    primary = Color(0xFF234B7A),
    primaryContainer = Color(0xFFDCE6F3),
    onPrimary = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF141D28),
    textSecondary = Color(0xFF4D5C6E),
    divider = Color(0xFFCFD8E4),
    sectionDivider = Color(0xFFBCC8D8),
    border = Color(0xFFDDE4ED),
    error = Color(0xFFB4343C),
    isLight = true
)

/**
 * Blush Vellum Light Theme Color Palette
 */
val BlushVellumColors = AppColors(
    background = Color(0xFFF8F1F2),
    secondaryBackground = Color(0xFFF0E6E8),
    surface = Color(0xFFFFFDFE),
    surfaceVariant = Color(0xFFF3EAEC),
    primary = Color(0xFF7A2E4D),
    primaryContainer = Color(0xFFF1DDE5),
    onPrimary = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF24171D),
    textSecondary = Color(0xFF67505A),
    divider = Color(0xFFDFCFD3),
    sectionDivider = Color(0xFFCFC0C4),
    border = Color(0xFFE9DCE0),
    error = Color(0xFFB32B3A),
    isLight = true
)

/**
 * Amber Linen Light Theme Color Palette
 */
val AmberLinenColors = AppColors(
    background = Color(0xFFF7F2E7),
    secondaryBackground = Color(0xFFEFE7D6),
    surface = Color(0xFFFFFDF9),
    surfaceVariant = Color(0xFFF3EBDC),
    primary = Color(0xFF8A4B08),
    primaryContainer = Color(0xFFF3E4CC),
    onPrimary = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF221A10),
    textSecondary = Color(0xFF625442),
    divider = Color(0xFFDDD2BE),
    sectionDivider = Color(0xFFCEC1AA),
    border = Color(0xFFE7DEC9),
    error = Color(0xFFB33128),
    isLight = true
)

/**
 * Midnight Ink Dark Theme Color Palette
 */
val MidnightInkColors = AppColors(
    background = Color(0xFF0B111E),
    secondaryBackground = Color(0xFF101829),
    surface = Color(0xFF152035),
    surfaceVariant = Color(0xFF1D2A44),
    primary = Color(0xFF7EB6FF),
    primaryContainer = Color(0xFF1A2F4D),
    onPrimary = Color(0xFF081426),
    textPrimary = Color(0xFFECF1FA),
    textSecondary = Color(0xFF8FA1BD),
    divider = Color(0xFF23314A),
    sectionDivider = Color(0xFF2F405F),
    border = Color(0xFF2A3A57),
    error = Color(0xFFF28B82),
    isLight = false
)

/**
 * Amethyst Dusk Dark Theme Color Palette
 */
val AmethystDuskColors = AppColors(
    background = Color(0xFF120E17),
    secondaryBackground = Color(0xFF181320),
    surface = Color(0xFF20192A),
    surfaceVariant = Color(0xFF2A2136),
    primary = Color(0xFFC6A0F6),
    primaryContainer = Color(0xFF302242),
    onPrimary = Color(0xFF180D26),
    textPrimary = Color(0xFFF3EEF8),
    textSecondary = Color(0xFFA395B5),
    divider = Color(0xFF2E253B),
    sectionDivider = Color(0xFF3B304A),
    border = Color(0xFF382E47),
    error = Color(0xFFF28B9C),
    isLight = false
)

/**
 * Espresso Study Dark Theme Color Palette
 */
val EspressoStudyColors = AppColors(
    background = Color(0xFF14100D),
    secondaryBackground = Color(0xFF1B1511),
    surface = Color(0xFF231B16),
    surfaceVariant = Color(0xFF2D231C),
    primary = Color(0xFFD99B52),
    primaryContainer = Color(0xFF362614),
    onPrimary = Color(0xFF1C1104),
    textPrimary = Color(0xFFF4ECE4),
    textSecondary = Color(0xFFA89685),
    divider = Color(0xFF332820),
    sectionDivider = Color(0xFF42342A),
    border = Color(0xFF3D3027),
    error = Color(0xFFF08A78),
    isLight = false
)

/**
 * Obsidian OLED Dark Theme Color Palette (True Black)
 */
val ObsidianOledColors = AppColors(
    background = Color(0xFF000000),
    secondaryBackground = Color(0xFF0A0A0C),
    surface = Color(0xFF111114),
    surfaceVariant = Color(0xFF1A1A1F),
    primary = Color(0xFFD8B878),
    primaryContainer = Color(0xFF2B2414),
    onPrimary = Color(0xFF151005),
    textPrimary = Color(0xFFF5F3EF),
    textSecondary = Color(0xFF99968F),
    divider = Color(0xFF242429),
    sectionDivider = Color(0xFF323239),
    border = Color(0xFF2E2E35),
    error = Color(0xFFF28B82),
    isLight = false
)

val LocalAppColors = staticCompositionLocalOf { DarkColors }
