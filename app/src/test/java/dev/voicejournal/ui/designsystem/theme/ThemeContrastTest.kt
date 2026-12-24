package dev.voicejournal.ui.designsystem.theme

import androidx.compose.ui.graphics.Color
import dev.voicejournal.ui.theme.AppThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class ThemeContrastTest {

    private fun linearize(channel: Float): Double =
        if (channel <= 0.03928f) channel / 12.92 else ((channel + 0.055) / 1.055).pow(2.4)

    private fun relativeLuminance(color: Color): Double =
        0.2126 * linearize(color.red) +
            0.7152 * linearize(color.green) +
            0.0722 * linearize(color.blue)

    private fun contrastRatio(a: Color, b: Color): Double {
        val la = relativeLuminance(a)
        val lb = relativeLuminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    @Test
    fun catalog_coversEveryConcreteThemeModeExactlyOnce() {
        val expectedModes = AppThemeMode.entries.filter { it != AppThemeMode.SYSTEM }.toSet()
        val catalogModes = AppThemeCatalog.allThemes.map { it.mode }
        assertEquals(catalogModes.size, catalogModes.toSet().size)
        assertEquals(expectedModes, catalogModes.toSet())
    }

    @Test
    fun catalog_lightAndDarkGroupsMatchIsLightFlag() {
        assertTrue(AppThemeCatalog.lightThemes.all { it.colors.isLight })
        assertTrue(AppThemeCatalog.darkThemes.all { !it.colors.isLight })
        assertEquals(6, AppThemeCatalog.lightThemes.size)
        assertEquals(6, AppThemeCatalog.darkThemes.size)
    }

    @Test
    fun allThemes_passWcagAaContrastOnCriticalPairs() {
        val minAa = 4.5
        for (descriptor in AppThemeCatalog.allThemes) {
            val c = descriptor.colors
            val checks = listOf(
                "textPrimary/background" to contrastRatio(c.textPrimary, c.background),
                "textPrimary/surface" to contrastRatio(c.textPrimary, c.surface),
                "textSecondary/background" to contrastRatio(c.textSecondary, c.background),
                "textSecondary/surface" to contrastRatio(c.textSecondary, c.surface),
                "onPrimary/primary" to contrastRatio(c.onPrimary, c.primary),
                "primary/surface" to contrastRatio(c.primary, c.surface),
                "primary/primaryContainer" to contrastRatio(c.primary, c.primaryContainer),
                "error/surface" to contrastRatio(c.error, c.surface)
            )
            for ((pair, ratio) in checks) {
                assertTrue(
                    "${descriptor.label} failed $pair contrast: %.2f < %.2f".format(ratio, minAa),
                    ratio >= minAa
                )
            }
        }
    }

    @Test
    fun resolveColors_respectsSystemPairingAndNormalizesMismatchedModes() {
        val dayResolved = AppThemeCatalog.resolveColors(
            mode = AppThemeMode.SYSTEM,
            isSystemDark = false,
            preferredLightMode = AppThemeMode.COASTAL_MIST,
            preferredDarkMode = AppThemeMode.MIDNIGHT_INK
        )
        assertEquals(CoastalMistColors, dayResolved)

        val nightResolved = AppThemeCatalog.resolveColors(
            mode = AppThemeMode.SYSTEM,
            isSystemDark = true,
            preferredLightMode = AppThemeMode.COASTAL_MIST,
            preferredDarkMode = AppThemeMode.MIDNIGHT_INK
        )
        assertEquals(MidnightInkColors, nightResolved)

        val fallbackLight = AppThemeCatalog.normalizeLightMode(AppThemeMode.OBSIDIAN_OLED)
        assertEquals(AppThemeMode.LIGHT_PREMIUM, fallbackLight)

        val fallbackDark = AppThemeCatalog.normalizeDarkMode(AppThemeMode.SAGE_BOTANICA)
        assertEquals(AppThemeMode.DARK, fallbackDark)
        assertFalse(AppThemeCatalog.descriptorFor(fallbackDark)!!.colors.isLight)
    }
}
