package dev.voicejournal.data.repository

import android.content.Context
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import dev.voicejournal.data.backup.v1.BackupSerializer
import dev.voicejournal.data.local.datastore.UserPreferencesManager
import dev.voicejournal.data.local.db.AppDatabase
import dev.voicejournal.data.local.db.dao.EntryImageDao
import dev.voicejournal.data.local.db.dao.JournalEntryDao
import dev.voicejournal.data.local.db.dao.TagDao
import dev.voicejournal.data.local.db.entity.TagEntity
import dev.voicejournal.domain.model.Tag
import dev.voicejournal.domain.model.TagType
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.unmockkAll
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class TagDeletionAndCanonicalBackupTest {

    private lateinit var context: Context
    private lateinit var journalEntryDao: JournalEntryDao
    private lateinit var tagDao: TagDao
    private lateinit var entryImageDao: EntryImageDao
    private lateinit var prefs: UserPreferencesManager
    private lateinit var database: AppDatabase
    private lateinit var repository: JournalRepositoryImpl

    @Before
    fun setUp() {
        context = mockk(relaxed = true)
        journalEntryDao = mockk(relaxed = true)
        tagDao = mockk(relaxed = true)
        entryImageDao = mockk(relaxed = true)
        prefs = mockk(relaxed = true)
        database = mockk(relaxed = true)

        mockkStatic("androidx.room.RoomDatabaseKt")
        val blockSlot = slot<suspend () -> Any?>()
        coEvery { (database as RoomDatabase).withTransaction(capture(blockSlot)) } coAnswers {
            blockSlot.captured.invoke()
        }

        repository = JournalRepositoryImpl(
            context = context,
            journalEntryDao = journalEntryDao,
            tagDao = tagDao,
            entryImageDao = entryImageDao,
            prefs = prefs,
            appDatabase = database
        )
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun deleteTagEverywhereRemovesAllCaseAndPrefixVariants() = runBlocking {
        coEvery { tagDao.getTagsByTypesSync(listOf("TOPIC")) } returns listOf(
            TagEntity(id = 1L, name = "#Work", type = "TOPIC"),
            TagEntity(id = 2L, name = "work", type = "TOPIC"),
            TagEntity(id = 3L, name = "#Personal", type = "TOPIC")
        )

        repository.deleteTagEverywhere(Tag(id = 1L, name = "Work", type = TagType.TOPIC))

        coVerify(exactly = 1) { tagDao.deleteTagCrossRefsByTagIds(listOf(1L, 2L)) }
        coVerify(exactly = 1) { tagDao.deleteTagsByIds(listOf(1L, 2L)) }
        coVerify(exactly = 0) { journalEntryDao.softDeleteEntries(any(), any()) }
    }

    @Test
    fun deleteTagAndNotesMovesMatchingEntriesToTrashAndDeletesTags() = runBlocking {
        coEvery { tagDao.getTagsByTypesSync(listOf("FOLDER")) } returns listOf(
            TagEntity(id = 10L, name = "Travel", type = "FOLDER")
        )
        coEvery { journalEntryDao.getNonTrashedEntryIdsForTagIds(listOf(10L)) } returns listOf(100L, 101L)

        repository.deleteTagAndNotes(Tag(id = 10L, name = "Travel", type = TagType.FOLDER))

        coVerify(exactly = 1) { journalEntryDao.softDeleteEntries(listOf(100L, 101L), any()) }
        coVerify(exactly = 1) { tagDao.deleteTagCrossRefsByTagIds(listOf(10L)) }
        coVerify(exactly = 1) { tagDao.deleteTagsByIds(listOf(10L)) }
    }

    @Test
    fun backupSerializerCanonicalizesTagNames() {
        val serializer = BackupSerializer()
        val json = serializer.serializeTags(
            listOf(
                TagEntity(id = 1L, name = "Ideas", type = "TOPIC", uuid = "u1"),
                TagEntity(id = 2L, name = "Alice", type = "PERSON", uuid = "u2"),
                TagEntity(id = 3L, name = "#Work", type = "FOLDER", uuid = "u3")
            )
        )
        val array = JSONArray(json)
        assertEquals("#Ideas", array.getJSONObject(0).getString("name"))
        assertEquals("topic", array.getJSONObject(0).getString("type"))
        assertEquals("@Alice", array.getJSONObject(1).getString("name"))
        assertEquals("person", array.getJSONObject(1).getString("type"))
        assertEquals("Work", array.getJSONObject(2).getString("name"))
        assertEquals("folder", array.getJSONObject(2).getString("type"))
    }
}
