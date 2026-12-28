package dev.voicejournal.domain.usecase

import dev.voicejournal.domain.model.InsightDateRangeMode
import dev.voicejournal.domain.model.JournalEntry
import dev.voicejournal.domain.model.StartOfWeek
import dev.voicejournal.domain.model.Tag
import dev.voicejournal.domain.model.TagType
import dev.voicejournal.domain.repository.JournalRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale
import javax.inject.Inject

enum class TimePeriod { WEEK, MONTH }

data class DailyActivityCount(
    val date: LocalDate,
    val count: Int,
    val dayLabel: String,
    val totalDurationMs: Long = 0L
)

data class DailyMoodPoint(
    val date: LocalDate,
    val dayLabel: String,
    val entryEmojis: List<String>,
    val dominantEmoji: String?
)

data class MoodMetric(
    val emoji: String,
    val name: String,
    val percentage: Float,
    val count: Int
)

data class TagMetric(
    val name: String,
    val count: Int,
    val percentage: Float
)

data class PersonMetric(
    val name: String,
    val avatarUri: String? = null,
    val count: Int
)

data class TimeOfDayMetric(
    val periodName: String,
    val icon: String,
    val count: Int,
    val percentage: Float
)

data class InsightsSummary(
    val period: TimePeriod = TimePeriod.WEEK,
    val dateRangeMode: InsightDateRangeMode = InsightDateRangeMode.LAST_DAYS,
    val totalEntries: Int = 0,
    val dailyCounts: List<DailyActivityCount> = emptyList(),
    val dailyMoodPoints: List<DailyMoodPoint> = emptyList(),
    val averagePerDay: Float = 0f,
    val activeStreak: Int = 0,
    val moodDistribution: List<MoodMetric> = emptyList(),
    val dominantMood: MoodMetric? = null,
    val topTags: List<TagMetric> = emptyList(),
    val topPeople: List<PersonMetric> = emptyList(),
    val timeOfDayDistribution: List<TimeOfDayMetric> = emptyList(),
    val peakDay: String = "",
    val peakCount: Int = 0,
    val totalDurationMs: Long = 0L,
    val averageDurationMs: Long = 0L,
    val dateRangeLabel: String = ""
)

class GetInsightsSummaryUseCase @Inject constructor(
    private val repository: JournalRepository
) {
    operator fun invoke(
        period: TimePeriod,
        dateRangeMode: InsightDateRangeMode = InsightDateRangeMode.LAST_DAYS,
        startOfWeek: StartOfWeek = StartOfWeek.SYSTEM_DEFAULT,
        isTopicsEnabled: Boolean = true,
        isPeopleEnabled: Boolean = true,
        isMoodEnabled: Boolean = true
    ): Flow<InsightsSummary> {
        return repository.getAllEntries().map { allEntries ->
            calculateSummary(
                allEntries = allEntries,
                period = period,
                dateRangeMode = dateRangeMode,
                startOfWeek = startOfWeek,
                isTopicsEnabled = isTopicsEnabled,
                isPeopleEnabled = isPeopleEnabled,
                isMoodEnabled = isMoodEnabled
            )
        }
    }

    private fun calculateSummary(
        allEntries: List<JournalEntry>,
        period: TimePeriod,
        dateRangeMode: InsightDateRangeMode,
        startOfWeek: StartOfWeek,
        isTopicsEnabled: Boolean,
        isPeopleEnabled: Boolean,
        isMoodEnabled: Boolean
    ): InsightsSummary {
        val today = LocalDate.now()
        val zoneId = ZoneId.systemDefault()
        val firstDayOfWeek = when (startOfWeek) {
            StartOfWeek.SYSTEM_DEFAULT -> WeekFields.of(Locale.getDefault()).firstDayOfWeek
            StartOfWeek.MONDAY -> java.time.DayOfWeek.MONDAY
            StartOfWeek.SUNDAY -> java.time.DayOfWeek.SUNDAY
        }

        val startDate = when (dateRangeMode) {
            InsightDateRangeMode.LAST_DAYS -> when (period) {
                TimePeriod.WEEK -> today.minusDays(6) // Last 7 days including today
                TimePeriod.MONTH -> today.minusDays(29) // Last 30 days including today
            }
            InsightDateRangeMode.CURRENT_CALENDAR -> when (period) {
                TimePeriod.WEEK -> today.with(TemporalAdjusters.previousOrSame(firstDayOfWeek))
                TimePeriod.MONTH -> today.withDayOfMonth(1)
            }
        }

        val periodEntries = allEntries.filter { entry ->
            val entryDate = Instant.ofEpochMilli(entry.createdAt).atZone(zoneId).toLocalDate()
            !entryDate.isBefore(startDate) && !entryDate.isAfter(today)
        }

        val totalEntries = periodEntries.size

        // 1. Daily Activity Breakdown & Daily Mood Points
        val entriesByDate = periodEntries.groupBy { entry ->
            Instant.ofEpochMilli(entry.createdAt).atZone(zoneId).toLocalDate()
        }

        val dailyCounts = mutableListOf<DailyActivityCount>()
        val dailyMoodPoints = mutableListOf<DailyMoodPoint>()
        val dayFormatter = when (period) {
            TimePeriod.WEEK -> DateTimeFormatter.ofPattern("EEE")
            TimePeriod.MONTH -> DateTimeFormatter.ofPattern("dd MMM")
        }

        var currentDate = startDate
        while (!currentDate.isAfter(today)) {
            val dateEntries = entriesByDate[currentDate] ?: emptyList()
            val count = dateEntries.size
            val dayDurationMs = dateEntries.sumOf(::entryDurationMs)
            val label = currentDate.format(dayFormatter)
            dailyCounts.add(DailyActivityCount(currentDate, count, label, dayDurationMs))

            if (isMoodEnabled) {
                val emojis = dateEntries.mapNotNull { it.moodEmoji }
                val dominantEmoji = if (emojis.isNotEmpty()) {
                    emojis.groupBy { it }.maxByOrNull { it.value.size }?.key
                } else null

                dailyMoodPoints.add(
                    DailyMoodPoint(
                        date = currentDate,
                        dayLabel = label,
                        entryEmojis = emojis,
                        dominantEmoji = dominantEmoji
                    )
                )
            }

            currentDate = currentDate.plusDays(1)
        }

        // Peak day
        val peak = dailyCounts.maxByOrNull { it.count }
        val peakDay = peak?.dayLabel ?: ""
        val peakCount = peak?.count ?: 0

        // Daily average calculation based on active days span
        val totalDaysCalculated = (java.time.temporal.ChronoUnit.DAYS.between(startDate, today) + 1).coerceAtLeast(1).toFloat()
        val averagePerDay = (totalEntries.toFloat() / totalDaysCalculated)

        // 2. Active Streak (all-time streak leading to today)
        val allEntryDates = allEntries.map { entry ->
            Instant.ofEpochMilli(entry.createdAt).atZone(zoneId).toLocalDate()
        }.toSet()

        var streak = 0
        var streakCheckDate = today
        if (allEntryDates.contains(today) || allEntryDates.contains(today.minusDays(1))) {
            if (!allEntryDates.contains(today)) {
                streakCheckDate = today.minusDays(1)
            }
            while (allEntryDates.contains(streakCheckDate)) {
                streak++
                streakCheckDate = streakCheckDate.minusDays(1)
            }
        }

        // 3. Mood Distribution (explicitly logged moods only)
        val moodDistribution: List<MoodMetric>
        val dominantMood: MoodMetric?
        if (isMoodEnabled) {
            val canonicalMoodNames = mapOf(
                "😊" to "Happy",
                "😌" to "Peaceful",
                "😔" to "Sad",
                "😤" to "Frustrated",
                "😡" to "Angry"
            )

            val loggedMoods = periodEntries.mapNotNull { it.moodEmoji }
            val totalLoggedMoods = loggedMoods.size
            val moodCounts = loggedMoods.groupingBy { it }.eachCount()

            moodDistribution = moodCounts.map { (emoji, count) ->
                val percentage = if (totalLoggedMoods > 0) (count.toFloat() / totalLoggedMoods.toFloat()) * 100f else 0f
                val name = canonicalMoodNames[emoji] ?: "Good"
                MoodMetric(emoji, name, percentage, count)
            }.sortedByDescending { it.count }

            dominantMood = moodDistribution.firstOrNull()
        } else {
            moodDistribution = emptyList()
            dominantMood = null
        }

        // 4. Top Tags (explicit DB TOPIC tags only, across all period entries including archived)
        val topTags: List<TagMetric> = if (isTopicsEnabled) {
            data class MarkerAccum(val displayName: String, val count: Int, val latestCreatedAt: Long)
            val tagStats = mutableMapOf<String, MarkerAccum>()
            periodEntries.forEach { entry ->
                entry.tags
                    .filter { it.type == TagType.TOPIC }
                    .map { Tag.sanitizeName(it.name) }
                    .filter { it.isNotBlank() }
                    .distinctBy { it.lowercase() }
                    .forEach { name ->
                        val key = name.lowercase()
                        val existing = tagStats[key]
                        if (existing == null) {
                            tagStats[key] = MarkerAccum(name, 1, entry.createdAt)
                        } else {
                            tagStats[key] = MarkerAccum(
                                displayName = existing.displayName,
                                count = existing.count + 1,
                                latestCreatedAt = maxOf(existing.latestCreatedAt, entry.createdAt)
                            )
                        }
                    }
            }

            val totalTagOccurrences = tagStats.values.sumOf { it.count }.coerceAtLeast(1)
            tagStats.values
                .sortedWith(
                    compareByDescending<MarkerAccum> { it.count }
                        .thenByDescending { it.latestCreatedAt }
                        .thenBy { it.displayName.lowercase() }
                )
                .map { acc ->
                    TagMetric(
                        name = acc.displayName,
                        count = acc.count,
                        percentage = (acc.count.toFloat() / totalTagOccurrences.toFloat()) * 100f
                    )
                }
        } else {
            emptyList()
        }

        // 5. Top People Mentioned (explicit DB PERSON tags only, across all period entries including archived, up to 20)
        val topPeople: List<PersonMetric> = if (isPeopleEnabled) {
            data class PersonAccum(val displayName: String, val count: Int, val latestCreatedAt: Long)
            val peopleStats = mutableMapOf<String, PersonAccum>()
            periodEntries.forEach { entry ->
                entry.tags
                    .filter { it.type == TagType.PERSON }
                    .map { Tag.sanitizeName(it.name) }
                    .filter { it.isNotBlank() }
                    .distinctBy { it.lowercase() }
                    .forEach { name ->
                        val key = name.lowercase()
                        val existing = peopleStats[key]
                        if (existing == null) {
                            peopleStats[key] = PersonAccum(name, 1, entry.createdAt)
                        } else {
                            peopleStats[key] = PersonAccum(
                                displayName = existing.displayName,
                                count = existing.count + 1,
                                latestCreatedAt = maxOf(existing.latestCreatedAt, entry.createdAt)
                            )
                        }
                    }
            }

            peopleStats.values
                .sortedWith(
                    compareByDescending<PersonAccum> { it.count }
                        .thenByDescending { it.latestCreatedAt }
                        .thenBy { it.displayName.lowercase() }
                )
                .take(20)
                .map { acc -> PersonMetric(name = acc.displayName, count = acc.count) }
        } else {
            emptyList()
        }

        // 6. Time of Day Recording Distribution (Peak Reflection Hours)
        var morningCount = 0
        var afternoonCount = 0
        var eveningCount = 0
        var nightCount = 0

        periodEntries.forEach { entry ->
            val time = Instant.ofEpochMilli(entry.createdAt).atZone(zoneId).toLocalTime()
            val hour = time.hour
            when (hour) {
                in 5..11 -> morningCount++
                in 12..16 -> afternoonCount++
                in 17..20 -> eveningCount++
                else -> nightCount++
            }
        }

        val totalTimeEntries = totalEntries.coerceAtLeast(1).toFloat()
        val timeOfDayDistribution = listOf(
            TimeOfDayMetric("Morning", "🌅", morningCount, (morningCount / totalTimeEntries) * 100f),
            TimeOfDayMetric("Afternoon", "☀️", afternoonCount, (afternoonCount / totalTimeEntries) * 100f),
            TimeOfDayMetric("Evening", "🌆", eveningCount, (eveningCount / totalTimeEntries) * 100f),
            TimeOfDayMetric("Night", "🌙", nightCount, (nightCount / totalTimeEntries) * 100f)
        )

        val totalDurationMs = periodEntries.sumOf(::entryDurationMs)
        val averageDurationMs = if (totalEntries > 0) totalDurationMs / totalEntries else 0L
        val rangeFormatter = DateTimeFormatter.ofPattern("MMM d")
        val dateRangeLabel = if (startDate == today) {
            today.format(rangeFormatter)
        } else {
            "${startDate.format(rangeFormatter)} – ${today.format(rangeFormatter)}"
        }

        return InsightsSummary(
            period = period,
            dateRangeMode = dateRangeMode,
            totalEntries = totalEntries,
            dailyCounts = dailyCounts,
            dailyMoodPoints = dailyMoodPoints,
            averagePerDay = averagePerDay,
            activeStreak = streak,
            moodDistribution = moodDistribution,
            dominantMood = dominantMood,
            topTags = topTags,
            topPeople = topPeople,
            timeOfDayDistribution = timeOfDayDistribution,
            peakDay = peakDay,
            peakCount = peakCount,
            totalDurationMs = totalDurationMs,
            averageDurationMs = averageDurationMs,
            dateRangeLabel = dateRangeLabel
        )
    }

    private fun entryDurationMs(entry: JournalEntry): Long {
        val tracks = entry.allAudioTracks
        return if (tracks.isNotEmpty()) {
            tracks.sumOf { it.durationMs.coerceAtLeast(0L) }
        } else {
            entry.duration.coerceAtLeast(0L)
        }
    }
}
