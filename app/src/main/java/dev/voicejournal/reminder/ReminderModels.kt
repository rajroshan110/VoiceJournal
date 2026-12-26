package dev.voicejournal.reminder

import java.util.Calendar
import java.util.Locale

data class ReminderConfig(
    val enabled: Boolean = false,
    val hour: Int = DEFAULT_HOUR,
    val minute: Int = DEFAULT_MINUTE,
    val daysOfWeek: Set<Int> = ALL_DAYS,
    val smartSkipIfJournaledToday: Boolean = true
) {
    val activeDays: Set<Int>
        get() = daysOfWeek.filter { it in Calendar.SUNDAY..Calendar.SATURDAY }.toSet().ifEmpty { ALL_DAYS }

    fun formatDaysSummary(): String {
        val days = activeDays
        return when {
            days.size == 7 -> "Every day"
            days == WEEKDAYS -> "Weekdays"
            days == WEEKENDS -> "Weekends"
            else -> orderedDayLabels(days).joinToString(", ")
        }
    }

    companion object {
        const val DEFAULT_HOUR = 10
        const val DEFAULT_MINUTE = 0
        const val CHANNEL_ID = "voice_journal_reminders"
        const val NOTIFICATION_ID = 3001

        val ALL_DAYS: Set<Int> = setOf(
            Calendar.SUNDAY,
            Calendar.MONDAY,
            Calendar.TUESDAY,
            Calendar.WEDNESDAY,
            Calendar.THURSDAY,
            Calendar.FRIDAY,
            Calendar.SATURDAY
        )

        val WEEKDAYS: Set<Int> = setOf(
            Calendar.MONDAY,
            Calendar.TUESDAY,
            Calendar.WEDNESDAY,
            Calendar.THURSDAY,
            Calendar.FRIDAY
        )

        val WEEKENDS: Set<Int> = setOf(
            Calendar.SATURDAY,
            Calendar.SUNDAY
        )

        val ORDERED_DAYS: List<Pair<Int, String>> = listOf(
            Calendar.MONDAY to "M",
            Calendar.TUESDAY to "T",
            Calendar.WEDNESDAY to "W",
            Calendar.THURSDAY to "T",
            Calendar.FRIDAY to "F",
            Calendar.SATURDAY to "S",
            Calendar.SUNDAY to "S"
        )

        private val SHORT_DAY_NAMES = mapOf(
            Calendar.MONDAY to "Mon",
            Calendar.TUESDAY to "Tue",
            Calendar.WEDNESDAY to "Wed",
            Calendar.THURSDAY to "Thu",
            Calendar.FRIDAY to "Fri",
            Calendar.SATURDAY to "Sat",
            Calendar.SUNDAY to "Sun"
        )

        fun orderedDayLabels(days: Set<Int>): List<String> =
            ORDERED_DAYS.mapNotNull { (day, _) -> if (day in days) SHORT_DAY_NAMES[day] else null }

        fun parseDaysCsv(csv: String?): Set<Int> {
            if (csv.isNullOrBlank()) return ALL_DAYS
            val parsed = csv.split(",")
                .mapNotNull { it.trim().toIntOrNull() }
                .filter { it in Calendar.SUNDAY..Calendar.SATURDAY }
                .toSet()
            return parsed.ifEmpty { ALL_DAYS }
        }

        fun formatDaysCsv(days: Set<Int>): String =
            days.filter { it in Calendar.SUNDAY..Calendar.SATURDAY }
                .sorted()
                .joinToString(",")
    }
}

object ReminderPromptPicker {
    private val morningPrompts = listOf(
        "Good morning — what's on your mind today?" to "Take 30 seconds to capture a thought before the day gets busy.",
        "Start your day with a quick voice note" to "One honest sentence is enough to remember how today felt.",
        "Fresh page, fresh morning" to "Got an idea, intention, or mood worth keeping?"
    )

    private val afternoonPrompts = listOf(
        "Quick midday check-in" to "How is your day going so far? Record a quick thought.",
        "Don't let a good idea slip away" to "Drop a fast voice note and let Voice Journal keep it safe."
    )

    private val eveningPrompts = listOf(
        "Time to capture your day" to "What was the standout moment, win, or lesson from today?",
        "Wind down with a voice note" to "Unload your thoughts before tomorrow begins.",
        "A minute for yourself" to "How are you feeling right now? Record a quick reflection."
    )

    private val lateNightPrompts = listOf(
        "Late-night thoughts fade fast" to "Say it out loud before you sleep — it'll be waiting tomorrow."
    )

    fun pick(hourOfDay: Int, seed: Int): Pair<String, String> {
        val pool = when (hourOfDay) {
            in 5..11 -> morningPrompts
            in 12..16 -> afternoonPrompts
            in 17..23 -> eveningPrompts
            else -> lateNightPrompts
        }
        val idx = kotlin.math.abs(seed) % pool.size
        return pool[idx]
    }
}

/**
 * Calculates the delay in milliseconds from [nowMillis] to the next enabled day/time
 * occurrence matching [config]. Returns null if disabled.
 */
fun computeNextReminderDelayMs(
    config: ReminderConfig,
    nowMillis: Long = System.currentTimeMillis()
): Long? {
    if (!config.enabled) return null
    val allowedDays = config.activeDays
    val hour = config.hour.coerceIn(0, 23)
    val minute = config.minute.coerceIn(0, 59)

    val candidate = Calendar.getInstance().apply {
        timeInMillis = nowMillis
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    // Search today + next 7 days (guaranteed match since allowedDays is non-empty)
    for (offset in 0..7) {
        val day = candidate.get(Calendar.DAY_OF_WEEK)
        if (day in allowedDays && candidate.timeInMillis > nowMillis + 5_000L) {
            return candidate.timeInMillis - nowMillis
        }
        candidate.add(Calendar.DAY_OF_YEAR, 1)
    }
    return 24 * 60 * 60 * 1000L
}

/**
 * Returns `[startOfDayMs, startOfNextDayMs)` in the device's local timezone using calendar
 * arithmetic so DST transitions are handled accurately.
 */
fun computeTodayBoundsMillis(nowMillis: Long = System.currentTimeMillis()): Pair<Long, Long> {
    val start = Calendar.getInstance().apply {
        timeInMillis = nowMillis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val startMs = start.timeInMillis
    start.add(Calendar.DAY_OF_YEAR, 1)
    return startMs to start.timeInMillis
}

fun formatReminderTime(hour: Int, minute: Int, use24Hour: Boolean): String {
    val h = hour.coerceIn(0, 23)
    val m = minute.coerceIn(0, 59)
    return if (use24Hour) {
        String.format(Locale.getDefault(), "%02d:%02d", h, m)
    } else {
        val suffix = if (h < 12) "AM" else "PM"
        val displayHour = when {
            h == 0 -> 12
            h > 12 -> h - 12
            else -> h
        }
        String.format(Locale.getDefault(), "%d:%02d %s", displayHour, m, suffix)
    }
}
