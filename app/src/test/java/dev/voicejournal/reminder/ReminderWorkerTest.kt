package dev.voicejournal.reminder

import android.content.Context
import android.util.Log
import androidx.work.ListenableWorker
import androidx.work.WorkerParameters
import dev.voicejournal.data.local.datastore.UserPreferencesManager
import dev.voicejournal.data.local.db.dao.JournalEntryDao
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.util.Calendar

class ReminderWorkerTest {

    private lateinit var context: Context
    private lateinit var workerParams: WorkerParameters
    private lateinit var prefs: UserPreferencesManager
    private lateinit var dao: JournalEntryDao
    private lateinit var notifier: ReminderNotifier
    private lateinit var scheduler: ReminderScheduler
    private lateinit var worker: ReminderWorker

    @Before
    fun setUp() {
        mockkStatic(Log::class)
        every { Log.d(any(), any()) } returns 0
        every { Log.w(any(), any<String>()) } returns 0

        context = mockk(relaxed = true)
        workerParams = mockk(relaxed = true)
        prefs = mockk(relaxed = true)
        dao = mockk(relaxed = true)
        notifier = mockk(relaxed = true)
        scheduler = mockk(relaxed = true)

        worker = ReminderWorker(context, workerParams, prefs, dao, notifier, scheduler)
    }

    @After
    fun tearDown() {
        unmockkStatic(Log::class)
    }

    @Test
    fun `disabled reminder does not notify or reschedule`() = runTest {
        every { prefs.reminderConfig } returns flowOf(ReminderConfig(enabled = false))

        val result = worker.doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        verify(exactly = 0) { notifier.showReminder(any()) }
        verify(exactly = 0) { scheduler.scheduleNext(any(), any()) }
    }

    @Test
    fun `notifies and reschedules when no published entry exists today`() = runTest {
        val config = ReminderConfig(enabled = true, hour = 10, minute = 0, smartSkipIfJournaledToday = true)
        every { prefs.reminderConfig } returns flowOf(config)
        coEvery { dao.countEntriesCreatedBetween(any(), any()) } returns 0

        val result = worker.doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        verify(exactly = 1) { notifier.showReminder(10) }
        verify(exactly = 1) { scheduler.scheduleNext(config, true) }
    }

    @Test
    fun `skips notification when published entry exists today and smart skip is on`() = runTest {
        val config = ReminderConfig(enabled = true, hour = 10, minute = 0, smartSkipIfJournaledToday = true)
        every { prefs.reminderConfig } returns flowOf(config)
        coEvery { dao.countEntriesCreatedBetween(any(), any()) } returns 1

        val result = worker.doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        verify(exactly = 0) { notifier.showReminder(any()) }
        verify(exactly = 1) { scheduler.scheduleNext(config, true) }
    }

    @Test
    fun `notifies when smart skip is off even if entry exists today`() = runTest {
        val config = ReminderConfig(enabled = true, hour = 10, minute = 0, smartSkipIfJournaledToday = false)
        every { prefs.reminderConfig } returns flowOf(config)
        coEvery { dao.countEntriesCreatedBetween(any(), any()) } returns 2

        val result = worker.doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        coVerify(exactly = 0) { dao.countEntriesCreatedBetween(any(), any()) }
        verify(exactly = 1) { notifier.showReminder(10) }
        verify(exactly = 1) { scheduler.scheduleNext(config, true) }
    }

    @Test
    fun `skips notification on inactive day of week and still reschedules`() = runTest {
        val today = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
        val otherDay = if (today == Calendar.MONDAY) Calendar.TUESDAY else Calendar.MONDAY
        val config = ReminderConfig(
            enabled = true,
            hour = 10,
            minute = 0,
            daysOfWeek = setOf(otherDay),
            smartSkipIfJournaledToday = true
        )
        every { prefs.reminderConfig } returns flowOf(config)

        val result = worker.doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        coVerify(exactly = 0) { dao.countEntriesCreatedBetween(any(), any()) }
        verify(exactly = 0) { notifier.showReminder(any()) }
        verify(exactly = 1) { scheduler.scheduleNext(config, true) }
    }
}
