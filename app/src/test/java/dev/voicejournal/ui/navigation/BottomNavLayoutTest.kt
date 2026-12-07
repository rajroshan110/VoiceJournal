package dev.voicejournal.ui.navigation

import dev.voicejournal.ui.journal.components.clampFilterOffset
import dev.voicejournal.ui.journal.components.computeFilterSnapTarget
import org.junit.Assert.assertEquals
import org.junit.Test

class BottomNavLayoutTest {

    @Test
    fun `interdependent width and spacing equal 280dp at 20dp spacing and 100 percent`() {
        val widthAt20dp = calculateGlassTargetWidthDp(
            availableWidthDp = 411f,
            maxWidthPercent = 100,
            buttonSpacingDp = 20,
            totalButtons = 3
        )
        assertEquals(280f, widthAt20dp, 0.01f)

        val widthAt95Pct = calculateGlassTargetWidthDp(
            availableWidthDp = 411f,
            maxWidthPercent = 95,
            buttonSpacingDp = 20,
            totalButtons = 3
        )
        assertEquals(266f, widthAt95Pct, 0.01f)

        val widthAt40dp = calculateGlassTargetWidthDp(
            availableWidthDp = 411f,
            maxWidthPercent = 100,
            buttonSpacingDp = 40,
            totalButtons = 3
        )
        assertEquals(320f, widthAt40dp, 0.01f)
    }

    @Test
    fun `calculateVisibleNavButtonCount returns all buttons on normal phone width`() {
        val count = calculateVisibleNavButtonCount(
            availableWidthDp = 411f,
            maxWidthPercent = 100,
            buttonSpacingDp = 20,
            totalButtons = 3
        )
        assertEquals(3, count)
    }

    @Test
    fun `calculateVisibleNavButtonCount hides overflowing buttons when drawn below 100 percent or narrow width`() {
        val reducedMaxWidth = calculateVisibleNavButtonCount(
            availableWidthDp = 411f,
            maxWidthPercent = 80,
            buttonSpacingDp = 20,
            totalButtons = 3
        )
        assertEquals(2, reducedMaxWidth)

        val oneFits = calculateVisibleNavButtonCount(
            availableWidthDp = 120f,
            maxWidthPercent = 100,
            buttonSpacingDp = 8,
            totalButtons = 3
        )
        assertEquals(1, oneFits)
    }

    @Test
    fun `calculateVisibleNavButtonCount respects high buttonSpacingDp when clamped by screen width`() {
        val twoFit = calculateVisibleNavButtonCount(
            availableWidthDp = 360f,
            maxWidthPercent = 100,
            buttonSpacingDp = 80,
            totalButtons = 3
        )
        assertEquals(2, twoFit)

        val oneFits = calculateVisibleNavButtonCount(
            availableWidthDp = 360f,
            maxWidthPercent = 92,
            buttonSpacingDp = 260,
            totalButtons = 3
        )
        assertEquals(1, oneFits)
    }

    @Test
    fun `calculateVisibleNavButtonCount respects low maxWidthPercent`() {
        val oneFits = calculateVisibleNavButtonCount(
            availableWidthDp = 360f,
            maxWidthPercent = 40,
            buttonSpacingDp = 20,
            totalButtons = 3
        )
        assertEquals(1, oneFits)

        val noneFit = calculateVisibleNavButtonCount(
            availableWidthDp = 360f,
            maxWidthPercent = 10,
            buttonSpacingDp = 8,
            totalButtons = 3
        )
        assertEquals(0, noneFit)
    }

    @Test
    fun `calculateVisibleNavButtonCount handles edge cases safely`() {
        assertEquals(0, calculateVisibleNavButtonCount(360f, 92, 8, 0))
        assertEquals(0, calculateVisibleNavButtonCount(360f, 92, 8, -2))
        assertEquals(0, calculateVisibleNavButtonCount(0f, 92, 8, 3))
        assertEquals(0, calculateVisibleNavButtonCount(-100f, 92, 8, 3))
        assertEquals(0, calculateVisibleNavButtonCount(360f, 0, 8, 3))
        assertEquals(3, calculateVisibleNavButtonCount(360f, 92, -10, 3))
    }

    @Test
    fun `clampFilterOffset clamps between negative maxHeightPx and zero`() {
        assertEquals(0f, clampFilterOffset(25f, 120f), 0.01f)
        assertEquals(-60f, clampFilterOffset(-60f, 120f), 0.01f)
        assertEquals(-120f, clampFilterOffset(-200f, 120f), 0.01f)
        assertEquals(0f, clampFilterOffset(-50f, 0f), 0.01f)
        assertEquals(0f, clampFilterOffset(-50f, -10f), 0.01f)
    }

    @Test
    fun `computeFilterSnapTarget snaps based on velocity and halfway threshold`() {
        // Velocity-driven snaps
        assertEquals(0f, computeFilterSnapTarget(-100f, 120f, velocityY = 500f), 0.01f)
        assertEquals(-120f, computeFilterSnapTarget(-20f, 120f, velocityY = -500f), 0.01f)

        // Position-driven snaps when velocity is small
        assertEquals(0f, computeFilterSnapTarget(-50f, 120f, velocityY = 0f), 0.01f)
        assertEquals(-120f, computeFilterSnapTarget(-70f, 120f, velocityY = 0f), 0.01f)
        assertEquals(-120f, computeFilterSnapTarget(-60f, 120f, velocityY = 0f), 0.01f)

        // Zero height returns 0f
        assertEquals(0f, computeFilterSnapTarget(-40f, 0f, velocityY = -500f), 0.01f)
    }
}
