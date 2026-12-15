package dev.voicejournal.domain.usecase

import dev.voicejournal.domain.model.InsightDateRangeMode
import dev.voicejournal.domain.model.JournalEntry
import dev.voicejournal.domain.model.Tag
import dev.voicejournal.domain.model.TagType
import dev.voicejournal.domain.repository.JournalRepository
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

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
}
