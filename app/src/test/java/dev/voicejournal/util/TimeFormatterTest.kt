package dev.voicejournal.util

import org.junit.Assert.assertEquals
import org.junit.Test

class TimeFormatterTest {

    @Test
    fun `formatCompactRelativeAge covers all relative age buckets`() {
        val now = 1_700_000_000_000L
        assertEquals("now", TimeFormatter.formatCompactRelativeAge(now - 30_000L, now))
        assertEquals("5m", TimeFormatter.formatCompactRelativeAge(now - 5 * 60_000L, now))
        assertEquals("2h", TimeFormatter.formatCompactRelativeAge(now - 2 * 3_600_000L, now))
        assertEquals("3d", TimeFormatter.formatCompactRelativeAge(now - 3 * 86_400_000L, now))
        assertEquals("2w", TimeFormatter.formatCompactRelativeAge(now - 14 * 86_400_000L, now))
        assertEquals("3mo", TimeFormatter.formatCompactRelativeAge(now - 95 * 86_400_000L, now))
        assertEquals("1yr", TimeFormatter.formatCompactRelativeAge(now - 400 * 86_400_000L, now))
    }
}
