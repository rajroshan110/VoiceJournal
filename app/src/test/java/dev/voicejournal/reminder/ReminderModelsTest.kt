package dev.voicejournal.reminder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ReminderModelsTest {

    @Test
    fun `disabled config returns null delay`() {
        val config = ReminderConfig(enabled = false, hour = 10, minute = 0)
        assertNull(computeNextReminderDelayMs(config))
    }

    @Test
    fun `future time on same enabled day schedules today`() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 25, 8, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val config = ReminderConfig(enabled = true, hour = 10, minute = 0)
        val delay = computeNextReminderDelayMs(config, now.timeInMillis)
        assertNotNull(delay)
        assertEquals(2L * 60L * 60L * 1000L, delay)
    }

    @Test
    fun `past time advances to next enabled day of week`() {
        // 2026-12-25 is a Friday
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 25, 11, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val config = ReminderConfig(
            enabled = true,
            hour = 10,
            minute = 0,
            daysOfWeek = ReminderConfig.WEEKDAYS
        )
        val delay = computeNextReminderDelayMs(config, now.timeInMillis)!!
        // Should skip Sat & Sun and land on Monday Dec 28 at 10:00 AM (71 hours later)
        assertEquals(71L * 60L * 60L * 1000L, delay)
    }

    @Test
    fun `days CSV round trip and summary labels`() {
        val csv = ReminderConfig.formatDaysCsv(ReminderConfig.WEEKDAYS)
        assertEquals(ReminderConfig.WEEKDAYS, ReminderConfig.parseDaysCsv(csv))
        assertEquals("Weekdays", ReminderConfig(daysOfWeek = ReminderConfig.WEEKDAYS).formatDaysSummary())
        assertEquals("Weekends", ReminderConfig(daysOfWeek = ReminderConfig.WEEKENDS).formatDaysSummary())
        assertEquals("Every day", ReminderConfig(daysOfWeek = ReminderConfig.ALL_DAYS).formatDaysSummary())
    }

    @Test
    fun `formatReminderTime handles 12h and 24h`() {
        assertEquals("10:00 AM", formatReminderTime(10, 0, use24Hour = false))
        assertEquals("10:00", formatReminderTime(10, 0, use24Hour = true))
        assertEquals("12:05 AM", formatReminderTime(0, 5, use24Hour = false))
        assertEquals("7:30 PM", formatReminderTime(19, 30, use24Hour = false))
    }

    @Test
    fun `prompt picker returns non-empty creative prompts for every hour`() {
        for (h in 0..23) {
            val (title, body) = ReminderPromptPicker.pick(h, seed = h)
            assertTrue(title.isNotBlank())
            assertTrue(body.isNotBlank())
        }
    }

    @Test
    fun `computeTodayBoundsMillis returns local midnight to next local midnight`() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 26, 10, 1, 15)
            set(Calendar.MILLISECOND, 500)
        }
        val (startMs, endMs) = computeTodayBoundsMillis(now.timeInMillis)
        val start = Calendar.getInstance().apply { timeInMillis = startMs }
        val end = Calendar.getInstance().apply { timeInMillis = endMs }

        assertEquals(2026, start.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, start.get(Calendar.MONTH))
        assertEquals(26, start.get(Calendar.DAY_OF_MONTH))
        assertEquals(0, start.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, start.get(Calendar.MINUTE))
        assertEquals(0, start.get(Calendar.SECOND))

        assertEquals(2026, end.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, end.get(Calendar.MONTH))
        assertEquals(27, end.get(Calendar.DAY_OF_MONTH))
        assertEquals(0, end.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, end.get(Calendar.MINUTE))
        assertEquals(0, end.get(Calendar.SECOND))
        assertTrue(now.timeInMillis in startMs until endMs)
    }
}
