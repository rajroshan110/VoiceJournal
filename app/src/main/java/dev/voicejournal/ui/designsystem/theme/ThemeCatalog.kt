package dev.voicejournal.ui.designsystem.theme

import androidx.compose.runtime.Immutable
import dev.voicejournal.ui.theme.AppThemeMode

/**
 * Single source of truth for VoiceJournal theme metadata and palette resolution.
 */
@Immutable
data class ThemeDescriptor(
    val mode: AppThemeMode,
    val label: String,
    val shortDescription: String,
    val colors: AppColors
)

object AppThemeCatalog {
    val lightThemes: List<ThemeDescriptor> = listOf(
        ThemeDescriptor(
            mode = AppThemeMode.LIGHT_PREMIUM,
            label = "Light Paper",
            shortDescription = "Warm cream & oxblood",
            colors = LightPremiumColors
        ),
        ThemeDescriptor(
            mode = AppThemeMode.MORNING_ALABASTER,
            label = "Morning Alabaster",
            shortDescription = "Crisp alabaster & terracotta",
            colors = MorningAlabasterColors
        ),
        ThemeDescriptor(
            mode = AppThemeMode.SAGE_BOTANICA,
            label = "Botanical Sage",
            shortDescription = "Eucalyptus linen & forest moss",
            colors = SageBotanicaColors
        ),
        ThemeDescriptor(
            mode = AppThemeMode.COASTAL_MIST,
            label = "Coastal Mist",
            shortDescription = "Sea-glass porcelain & slate indigo",
            colors = CoastalMistColors
        ),
        ThemeDescriptor(
            mode = AppThemeMode.BLUSH_VELLUM,
            label = "Blush Vellum",
            shortDescription = "Dusty-rose cotton & plum wine",
            colors = BlushVellumColors
        ),
        ThemeDescriptor(
            mode = AppThemeMode.AMBER_LINEN,
            label = "Amber Linen",
            shortDescription = "Sunlit oatmeal & burnished sienna",
            colors = AmberLinenColors
        )
    )

    val darkThemes: List<ThemeDescriptor> = listOf(
        ThemeDescriptor(
            mode = AppThemeMode.DARK,
            label = "Dark Charcoal",
            shortDescription = "Classic charcoal & olive",
            colors = DarkColors
        ),
        ThemeDescriptor(
            mode = AppThemeMode.NOCTURNE_STUDIO,
            label = "Nocturne Studio",
            shortDescription = "Deep slate & acoustic sage",
            colors = NocturneStudioColors
        ),
        ThemeDescriptor(
            mode = AppThemeMode.MIDNIGHT_INK,
            label = "Midnight Ink",
            shortDescription = "Deep sapphire & moonlit blue",
            colors = MidnightInkColors
        ),
        ThemeDescriptor(
            mode = AppThemeMode.AMETHYST_DUSK,
            label = "Amethyst Dusk",
            shortDescription = "Velvet plum & soft lavender",
            colors = AmethystDuskColors
        ),
        ThemeDescriptor(
            mode = AppThemeMode.ESPRESSO_STUDY,
            label = "Espresso Study",
            shortDescription = "Roasted cocoa & caramel amber",
            colors = EspressoStudyColors
        ),
        ThemeDescriptor(
            mode = AppThemeMode.OBSIDIAN_OLED,
            label = "Obsidian OLED",
            shortDescription = "True black & champagne gold",
            colors = ObsidianOledColors
        )
    )

    val allThemes: List<ThemeDescriptor> = lightThemes + darkThemes

    fun descriptorFor(mode: AppThemeMode): ThemeDescriptor? =
        allThemes.firstOrNull { it.mode == mode }

    fun normalizeLightMode(mode: AppThemeMode): AppThemeMode =
        if (lightThemes.any { it.mode == mode }) mode else AppThemeMode.LIGHT_PREMIUM

    fun normalizeDarkMode(mode: AppThemeMode): AppThemeMode =
        if (darkThemes.any { it.mode == mode }) mode else AppThemeMode.DARK

    fun resolveColors(
        mode: AppThemeMode,
        isSystemDark: Boolean,
        preferredLightMode: AppThemeMode = AppThemeMode.LIGHT_PREMIUM,
        preferredDarkMode: AppThemeMode = AppThemeMode.DARK
    ): AppColors {
        val resolvedMode = when (mode) {
            AppThemeMode.SYSTEM -> if (isSystemDark) {
                normalizeDarkMode(preferredDarkMode)
            } else {
                normalizeLightMode(preferredLightMode)
            }
            else -> mode
        }
        return descriptorFor(resolvedMode)?.colors
            ?: if (isSystemDark) DarkColors else LightPremiumColors
    }

    fun labelFor(mode: AppThemeMode): String =
        if (mode == AppThemeMode.SYSTEM) "System Default"
        else descriptorFor(mode)?.label ?: "System Default"

    fun subtitleFor(
        mode: AppThemeMode,
        preferredLightMode: AppThemeMode = AppThemeMode.LIGHT_PREMIUM,
        preferredDarkMode: AppThemeMode = AppThemeMode.DARK
    ): String {
        return if (mode == AppThemeMode.SYSTEM) {
            val lightLabel = labelFor(normalizeLightMode(preferredLightMode))
            val darkLabel = labelFor(normalizeDarkMode(preferredDarkMode))
            "$lightLabel (day) · $darkLabel (night)"
        } else {
            val descriptor = descriptorFor(mode)
            if (descriptor != null) "${descriptor.label} · ${descriptor.shortDescription}"
            else "Follows device appearance"
        }
    }
}
