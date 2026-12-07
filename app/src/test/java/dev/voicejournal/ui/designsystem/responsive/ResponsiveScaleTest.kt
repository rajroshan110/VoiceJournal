package dev.voicejournal.ui.designsystem.responsive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResponsiveScaleTest {

    @Test
    fun `reference 360dp phone produces unit scale factor`() {
        val info = computeAppWindowInfo(
            screenWidthDp = 360,
            screenHeightDp = 800,
            isLandscape = false,
            rawFontScale = 1.0f
        )

        assertEquals(1.0f, info.uiScaleFactor, 0.001f)
        assertEquals(1.0f, info.effectiveFontScale, 0.001f)
        assertEquals(360.0f, info.normalizedWidthDp, 0.5f)
        assertEquals(AppWidthSizeClass.COMPACT, info.widthSizeClass)
        assertFalse(info.isWideLayout)
        assertFalse(info.isNarrowPhone)
        assertFalse(info.isCompactLandscape)
    }

    @Test
    fun `412dp phone scales up proportionally to preserve 360dp visual baseline`() {
        val info = computeAppWindowInfo(
            screenWidthDp = 412,
            screenHeightDp = 915,
            isLandscape = false,
            rawFontScale = 1.0f
        )

        assertEquals(412f / 360f, info.uiScaleFactor, 0.001f)
        assertEquals(360.0f, info.normalizedWidthDp, 0.5f)
        assertFalse(info.isNarrowPhone)
        assertEquals(AppWidthSizeClass.COMPACT, info.widthSizeClass)
    }

    @Test
    fun `wide 443dp phone clamps scale factor at 1_22`() {
        val info = computeAppWindowInfo(
            screenWidthDp = 443,
            screenHeightDp = 984,
            isLandscape = false,
            rawFontScale = 1.0f
        )

        assertEquals(1.22f, info.uiScaleFactor, 0.001f)
        assertEquals(443f / 1.22f, info.normalizedWidthDp, 0.5f)
        assertFalse(info.isNarrowPhone)
        assertEquals(AppWidthSizeClass.COMPACT, info.widthSizeClass)
    }

    @Test
    fun `narrow phone under 340dp marks isNarrowPhone and clamps at 0_95`() {
        val info = computeAppWindowInfo(
            screenWidthDp = 320,
            screenHeightDp = 640,
            isLandscape = false,
            rawFontScale = 1.0f
        )

        assertEquals(0.95f, info.uiScaleFactor, 0.001f)
        assertTrue(info.isNarrowPhone)
        assertEquals(AppWidthSizeClass.COMPACT, info.widthSizeClass)
    }

    @Test
    fun `extreme phone widths clamp scale factor within safe bounds`() {
        assertEquals(0.95f, calculateUiScaleFactor(280), 0.001f)
        assertEquals(1.22f, calculateUiScaleFactor(520), 0.001f)
    }

    @Test
    fun `tablets and foldables keep native 1f density scale and enable wide layout`() {
        val info = computeAppWindowInfo(
            screenWidthDp = 800,
            screenHeightDp = 1280,
            isLandscape = false,
            rawFontScale = 1.25f
        )

        assertEquals(1.0f, info.uiScaleFactor, 0.001f)
        assertEquals(1.25f, info.effectiveFontScale, 0.001f)
        assertEquals(AppWidthSizeClass.MEDIUM, info.widthSizeClass)
        assertTrue(info.isWideLayout)
    }

    @Test
    fun `phone font scale is clamped within 0_95 to 1_18`() {
        assertEquals(0.95f, normalizeFontScale(0.80f, 360), 0.001f)
        assertEquals(1.05f, normalizeFontScale(1.05f, 412), 0.001f)
        assertEquals(1.18f, normalizeFontScale(1.40f, 443), 0.001f)
    }

    @Test
    fun `compact landscape uses shortest width so orientation keeps scale stable`() {
        val portrait = computeAppWindowInfo(
            screenWidthDp = 390,
            screenHeightDp = 860,
            isLandscape = false,
            rawFontScale = 1.0f
        )
        val landscape = computeAppWindowInfo(
            screenWidthDp = 860,
            screenHeightDp = 390,
            isLandscape = true,
            rawFontScale = 1.0f
        )

        assertEquals(portrait.uiScaleFactor, landscape.uiScaleFactor, 0.001f)
        assertTrue(landscape.isCompactLandscape)
        assertTrue(landscape.isWideLayout)
    }

    @Test
    fun `zero or negative dimensions do not throw or produce NaN`() {
        val info = computeAppWindowInfo(
            screenWidthDp = 0,
            screenHeightDp = 0,
            isLandscape = false,
            rawFontScale = 1.0f
        )

        assertTrue(info.uiScaleFactor.isFinite())
        assertTrue(info.normalizedWidthDp.isFinite())
        assertTrue(info.normalizedHeightDp.isFinite())
        assertTrue(info.aspectRatio.isFinite())
    }
}
