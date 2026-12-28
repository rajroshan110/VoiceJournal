package dev.voicejournal.domain.usecase

import dev.voicejournal.domain.model.AudioTrack
import dev.voicejournal.domain.model.InsightDateRangeMode
import dev.voicejournal.domain.model.JournalEntry
import dev.voicejournal.domain.model.StartOfWeek
import dev.voicejournal.domain.model.Tag
import dev.voicejournal.domain.model.TagType
import dev.voicejournal.domain.repository.JournalRepository
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

class GetInsightsSummaryUseCaseTest {

    private fun entryForDate(
        id: Long,
        date: LocalDate,
        hour: Int = 10,
        durationMs: Long = 60_000L,
        moodEmoji: String? = "😊"
    ): JournalEntry {
        val millis = date.atTime(hour, 0)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        return JournalEntry(
            id = id,
            createdAt = millis,
            updatedAt = millis,
            duration = durationMs,
            moodEmoji = moodEmoji
        )
    }

    @Test
    fun `calculates totalDurationMs, averageDurationMs, daily duration, and dateRangeLabel`() = runTest {
        val today = LocalDate.now()
        val yesterday = today.minusDays(1)
        val entries = listOf(
            entryForDate(1L, today, hour = 9, durationMs = 120_000L, moodEmoji = "😊"),
            entryForDate(2L, today, hour = 19, durationMs = 60_000L, moodEmoji = "😌"),
            entryForDate(3L, yesterday, hour = 21, durationMs = 90_000L, moodEmoji = "😌")
        )

        val repo = mockk<JournalRepository>()
        every { repo.getAllEntries() } returns flowOf(entries)

        val useCase = GetInsightsSummaryUseCase(repo)
        val summary = useCase(TimePeriod.WEEK, InsightDateRangeMode.LAST_DAYS).first()

        assertEquals(3, summary.totalEntries)
        assertEquals(270_000L, summary.totalDurationMs)
        assertEquals(90_000L, summary.averageDurationMs)
        assertEquals(2, summary.activeStreak)
        assertTrue(summary.dateRangeLabel.isNotBlank())

        val todayBucket = summary.dailyCounts.last()
        assertEquals(today, todayBucket.date)
        assertEquals(2, todayBucket.count)
        assertEquals(180_000L, todayBucket.totalDurationMs)
    }

    @Test
    fun `empty period returns zero durations and non-blank dateRangeLabel`() = runTest {
        val repo = mockk<JournalRepository>()
        every { repo.getAllEntries() } returns flowOf(emptyList())

        val useCase = GetInsightsSummaryUseCase(repo)
        val summary = useCase(TimePeriod.MONTH, InsightDateRangeMode.CURRENT_CALENDAR).first()

        assertEquals(0, summary.totalEntries)
        assertEquals(0L, summary.totalDurationMs)
        assertEquals(0L, summary.averageDurationMs)
        assertEquals(0, summary.activeStreak)
        assertTrue(summary.dateRangeLabel.isNotBlank())
    }

    @Test
    fun `topTags excludes PERSON and FOLDER tags, ignores HTML hex colors, and deduplicates case-insensitively`() = runTest {
        val today = LocalDate.now()
        val millis = today.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val entries = listOf(
            JournalEntry(
                id = 1L,
                createdAt = millis,
                updatedAt = millis,
                userText = "<p><span style=\"color:#FF0000\">Talked about #work with @Alex</span></p>",
                tags = listOf(
                    Tag(id = 1L, name = "#Work", type = TagType.TOPIC),
                    Tag(id = 2L, name = "Alex", type = TagType.PERSON),
                    Tag(id = 3L, name = "PersonalFolder", type = TagType.FOLDER)
                )
            )
        )

        val repo = mockk<JournalRepository>()
        every { repo.getAllEntries() } returns flowOf(entries)

        val useCase = GetInsightsSummaryUseCase(repo)
        val summary = useCase(TimePeriod.WEEK, InsightDateRangeMode.LAST_DAYS).first()

        assertEquals(1, summary.topTags.size)
        assertEquals("Work", summary.topTags.first().name)
        assertEquals(1, summary.topTags.first().count)

        assertEquals(1, summary.topPeople.size)
        assertEquals("Alex", summary.topPeople.first().name)
        assertEquals(1, summary.topPeople.first().count)
    }

    @Test
    fun `includes archived entries in topTags and topPeople`() = runTest {
        val today = LocalDate.now()
        val millis = today.atTime(11, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val entries = listOf(
            JournalEntry(
                id = 1L,
                createdAt = millis,
                updatedAt = millis,
                isArchived = true,
                userText = "<p>Casual #metoo and @someone text should be ignored</p>",
                tags = listOf(
                    Tag(id = 1L, name = "#archivedTopic", type = TagType.TOPIC),
                    Tag(id = 2L, name = "@Sam", type = TagType.PERSON)
                )
            )
        )

        val repo = mockk<JournalRepository>()
        every { repo.getAllEntries() } returns flowOf(entries)

        val summary = GetInsightsSummaryUseCase(repo)(TimePeriod.WEEK, InsightDateRangeMode.LAST_DAYS).first()

        assertEquals(listOf("archivedTopic"), summary.topTags.map { it.name })
        assertEquals(listOf("Sam"), summary.topPeople.map { it.name })
    }

    @Test
    fun `excludes unset moods from moodDistribution and dailyMoodPoints`() = runTest {
        val today = LocalDate.now()
        val entries = listOf(
            entryForDate(1L, today, hour = 9, moodEmoji = null),
            entryForDate(2L, today, hour = 10, moodEmoji = "😌")
        )

        val repo = mockk<JournalRepository>()
        every { repo.getAllEntries() } returns flowOf(entries)

        val summary = GetInsightsSummaryUseCase(repo)(TimePeriod.WEEK, InsightDateRangeMode.LAST_DAYS).first()

        assertEquals(2, summary.totalEntries)
        assertEquals(1, summary.moodDistribution.size)
        assertEquals("😌", summary.moodDistribution.first().emoji)
        assertEquals(100f, summary.moodDistribution.first().percentage, 0.01f)
        assertEquals(listOf("😌"), summary.dailyMoodPoints.last().entryEmojis)
    }

    @Test
    fun `sums all audio tracks for total and daily spoken duration`() = runTest {
        val today = LocalDate.now()
        val millis = today.atTime(14, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val entry = JournalEntry(
            id = 1L,
            createdAt = millis,
            updatedAt = millis,
            duration = 10_000L,
            audioTracks = listOf(
                AudioTrack(id = "t1", path = "/a.wav", durationMs = 10_000L),
                AudioTrack(id = "t2", path = "/b.wav", durationMs = 25_000L),
                AudioTrack(id = "t3", path = "/c.wav", durationMs = 15_000L)
            )
        )

        val repo = mockk<JournalRepository>()
        every { repo.getAllEntries() } returns flowOf(listOf(entry))

        val summary = GetInsightsSummaryUseCase(repo)(TimePeriod.WEEK, InsightDateRangeMode.LAST_DAYS).first()

        assertEquals(50_000L, summary.totalDurationMs)
        assertEquals(50_000L, summary.dailyCounts.last().totalDurationMs)
    }

    @Test
    fun `honors startOfWeek in CURRENT_CALENDAR week mode`() = runTest {
        val today = LocalDate.now()
        val repo = mockk<JournalRepository>()
        every { repo.getAllEntries() } returns flowOf(emptyList())

        val useCase = GetInsightsSummaryUseCase(repo)
        val sundaySummary = useCase(
            period = TimePeriod.WEEK,
            dateRangeMode = InsightDateRangeMode.CURRENT_CALENDAR,
            startOfWeek = StartOfWeek.SUNDAY
        ).first()
        val mondaySummary = useCase(
            period = TimePeriod.WEEK,
            dateRangeMode = InsightDateRangeMode.CURRENT_CALENDAR,
            startOfWeek = StartOfWeek.MONDAY
        ).first()

        assertEquals(today.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY)), sundaySummary.dailyCounts.first().date)
        assertEquals(today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)), mondaySummary.dailyCounts.first().date)
    }

    @Test
    fun `skips disabled topics, people, and mood computations`() = runTest {
        val today = LocalDate.now()
        val millis = today.atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val entry = JournalEntry(
            id = 1L,
            createdAt = millis,
            updatedAt = millis,
            moodEmoji = "😊",
            tags = listOf(
                Tag(id = 1L, name = "#focus", type = TagType.TOPIC),
                Tag(id = 2L, name = "@Maya", type = TagType.PERSON)
            )
        )

        val repo = mockk<JournalRepository>()
        every { repo.getAllEntries() } returns flowOf(listOf(entry))

        val summary = GetInsightsSummaryUseCase(repo)(
            period = TimePeriod.WEEK,
            dateRangeMode = InsightDateRangeMode.LAST_DAYS,
            isTopicsEnabled = false,
            isPeopleEnabled = false,
            isMoodEnabled = false
        ).first()

        assertTrue(summary.topTags.isEmpty())
        assertTrue(summary.topPeople.isEmpty())
        assertTrue(summary.moodDistribution.isEmpty())
        assertTrue(summary.dailyMoodPoints.isEmpty())
        assertNull(summary.dominantMood)
    }

    @Test
    fun `returns more than 3 tags and breaks ties by most recent createdAt`() = runTest {
        val today = LocalDate.now()
        val older = today.minusDays(2).atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val newer = today.atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val entries = listOf(
            JournalEntry(
                id = 1L,
                createdAt = older,
                updatedAt = older,
                tags = listOf(
                    Tag(id = 1L, name = "#alpha", type = TagType.TOPIC),
                    Tag(id = 2L, name = "#beta", type = TagType.TOPIC),
                    Tag(id = 3L, name = "#gamma", type = TagType.TOPIC)
                )
            ),
            JournalEntry(
                id = 2L,
                createdAt = newer,
                updatedAt = newer,
                tags = listOf(
                    Tag(id = 4L, name = "#delta", type = TagType.TOPIC),
                    Tag(id = 5L, name = "#epsilon", type = TagType.TOPIC),
                    Tag(id = 6L, name = "#zeta", type = TagType.TOPIC)
                )
            )
        )

        val repo = mockk<JournalRepository>()
        every { repo.getAllEntries() } returns flowOf(entries)

        val summary = GetInsightsSummaryUseCase(repo)(TimePeriod.WEEK, InsightDateRangeMode.LAST_DAYS).first()

        assertEquals(6, summary.topTags.size)
        assertEquals(listOf("delta", "epsilon", "zeta", "alpha", "beta", "gamma"), summary.topTags.map { it.name })
    }

    @Test
    fun `ignores inline hashtags and mentions in title body and transcript`() = runTest {
        val today = LocalDate.now()
        val millis = today.atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val entry = JournalEntry(
            id = 1L,
            createdAt = millis,
            updatedAt = millis,
            title = "#TitleTag with @TitlePerson",
            userText = "<p>Wrote #metoo and #voice-note with @handle</p>",
            transcript = "Mentioned #spoken and @caller"
        )

        val repo = mockk<JournalRepository>()
        every { repo.getAllEntries() } returns flowOf(listOf(entry))

        val summary = GetInsightsSummaryUseCase(repo)(TimePeriod.WEEK, InsightDateRangeMode.LAST_DAYS).first()

        assertTrue(summary.topTags.isEmpty())
        assertTrue(summary.topPeople.isEmpty())
    }
}
