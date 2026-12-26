package dev.voicejournal.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import dev.voicejournal.data.local.db.entity.EntryTagCrossRef
import dev.voicejournal.data.local.db.entity.JournalEntryEntity
import dev.voicejournal.data.local.db.relation.EntryWithTagsAndImages
import kotlinx.coroutines.flow.Flow

@Dao
interface JournalEntryDao {
    @Transaction
    @Query("SELECT * FROM journal_entries WHERE deletedAt IS NULL AND isDraft = 0 ORDER BY createdAt DESC")
    fun getAllEntriesWithTagsAndImages(): Flow<List<EntryWithTagsAndImages>>

    @Transaction
    @Query("SELECT * FROM journal_entries WHERE deletedAt IS NULL AND isArchived = 0 AND isDraft = 0 ORDER BY createdAt DESC")
    fun getActiveEntriesWithTagsAndImages(): Flow<List<EntryWithTagsAndImages>>

    @Transaction
    @Query("SELECT * FROM journal_entries WHERE deletedAt IS NULL AND isArchived = 1 AND isDraft = 0 ORDER BY createdAt DESC")
    fun getArchiveEntriesWithTagsAndImages(): Flow<List<EntryWithTagsAndImages>>

    @Transaction
    @Query("SELECT * FROM journal_entries WHERE deletedAt IS NULL AND isDraft = 1 ORDER BY updatedAt DESC")
    fun getDraftEntriesWithTagsAndImages(): Flow<List<EntryWithTagsAndImages>>

    @Transaction
    @Query("SELECT * FROM journal_entries WHERE deletedAt IS NULL AND isDraft = 0 ORDER BY createdAt DESC")
    suspend fun getAllEntriesWithTagsAndImagesList(): List<EntryWithTagsAndImages>

    @Transaction
    @Query("SELECT * FROM journal_entries ORDER BY createdAt DESC")
    suspend fun getAllEntriesForBackup(): List<EntryWithTagsAndImages>

    @Query("SELECT * FROM journal_entries ORDER BY createdAt DESC")
    suspend fun getAllRawEntriesSync(): List<JournalEntryEntity>

    @Transaction
    @Query("SELECT * FROM journal_entries WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun getTrashEntriesWithTagsAndImages(): Flow<List<EntryWithTagsAndImages>>

    @Transaction
    @Query("SELECT * FROM journal_entries WHERE id = :id")
    fun getEntryById(id: Long): Flow<EntryWithTagsAndImages?>

    @Transaction
    @Query("SELECT * FROM journal_entries WHERE id = :id")
    suspend fun getEntryByIdSync(id: Long): EntryWithTagsAndImages?

    @Transaction
    @Query("SELECT * FROM journal_entries WHERE uuid = :uuid LIMIT 1")
    suspend fun getEntryByUuidSync(uuid: String): EntryWithTagsAndImages?

    @Query("SELECT COUNT(*) FROM journal_entries WHERE deletedAt IS NULL AND isDraft = 0 AND createdAt >= :startMs AND createdAt < :endMs")
    suspend fun countEntriesCreatedBetween(startMs: Long, endMs: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntry(entry: JournalEntryEntity): Long

    @Update
    suspend fun updateEntry(entry: JournalEntryEntity)

    @Query("UPDATE journal_entries SET isArchived = :isArchived, isPinned = CASE WHEN :isArchived = 1 THEN 0 ELSE isPinned END, manualOrder = CASE WHEN :isArchived = 0 THEN NULL ELSE manualOrder END WHERE id = :id")
    suspend fun setArchived(id: Long, isArchived: Boolean)

    @Query("UPDATE journal_entries SET isArchived = :isArchived, isPinned = CASE WHEN :isArchived = 1 THEN 0 ELSE isPinned END, manualOrder = CASE WHEN :isArchived = 0 THEN NULL ELSE manualOrder END WHERE id IN (:ids)")
    suspend fun setArchivedEntries(ids: List<Long>, isArchived: Boolean)

    @Query("UPDATE journal_entries SET isPinned = :isPinned WHERE id IN (:ids)")
    suspend fun setPinnedEntries(ids: List<Long>, isPinned: Boolean)

    @Query("UPDATE journal_entries SET isPinned = :isPinned, manualOrder = :manualOrder WHERE id = :id")
    suspend fun setPinnedWithOrder(id: Long, isPinned: Boolean, manualOrder: Long?)

    @Query("SELECT isPinned FROM journal_entries WHERE id = :id")
    suspend fun isEntryPinned(id: Long): Boolean?

    @Query("SELECT isDraft FROM journal_entries WHERE id = :id")
    suspend fun isEntryDraft(id: Long): Boolean?

    @Query("SELECT MIN(manualOrder) FROM journal_entries WHERE deletedAt IS NULL AND isArchived = 0 AND isDraft = 0 AND isPinned = :isPinned AND manualOrder IS NOT NULL")
    suspend fun getMinManualOrder(isPinned: Boolean): Long?

    @Query("SELECT EXISTS(SELECT 1 FROM journal_entries WHERE deletedAt IS NULL AND isArchived = 0 AND isDraft = 0 AND manualOrder IS NOT NULL)")
    suspend fun hasAnyManualOrder(): Boolean

    @Query("UPDATE journal_entries SET manualOrder = :manualOrder WHERE id = :id")
    suspend fun updateManualOrder(id: Long, manualOrder: Long)

    @Query("UPDATE journal_entries SET deletedAt = :deletedAt, isPinned = 0 WHERE id = :id")
    suspend fun softDeleteEntry(id: Long, deletedAt: Long = System.currentTimeMillis())

    @Query("UPDATE journal_entries SET deletedAt = :deletedAt, isPinned = 0 WHERE id IN (:ids)")
    suspend fun softDeleteEntries(ids: List<Long>, deletedAt: Long = System.currentTimeMillis())

    @Query("UPDATE journal_entries SET deletedAt = NULL, manualOrder = NULL WHERE id = :id")
    suspend fun restoreEntry(id: Long)

    @Query("UPDATE journal_entries SET deletedAt = NULL, manualOrder = NULL WHERE id IN (:ids)")
    suspend fun restoreEntries(ids: List<Long>)

    @Query("DELETE FROM journal_entries WHERE id = :id")
    suspend fun deleteEntry(id: Long)

    @Query("DELETE FROM journal_entries WHERE id IN (:ids)")
    suspend fun deleteEntries(ids: List<Long>)

    @Query("DELETE FROM journal_entries WHERE deletedAt IS NOT NULL")
    suspend fun deleteAllTrashEntries()

    @Query("SELECT id FROM journal_entries WHERE deletedAt IS NOT NULL")
    suspend fun getAllTrashEntryIds(): List<Long>

    @Query("DELETE FROM journal_entries WHERE deletedAt IS NOT NULL AND deletedAt < :thresholdTime")
    suspend fun deleteExpiredTrashEntries(thresholdTime: Long)

    @Query("SELECT id FROM journal_entries WHERE deletedAt IS NOT NULL AND deletedAt < :thresholdTime")
    suspend fun getExpiredTrashEntryIds(thresholdTime: Long): List<Long>

    @Query("DELETE FROM journal_entries")
    suspend fun deleteAllJournalEntries()

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEntryTagCrossRef(crossRef: EntryTagCrossRef)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEntryTagCrossRefs(crossRefs: List<EntryTagCrossRef>)

    @Query("SELECT * FROM entry_tag_cross_ref")
    suspend fun getAllEntryTagCrossRefsSync(): List<EntryTagCrossRef>

    @Query("DELETE FROM entry_tag_cross_ref WHERE entryId = :entryId")
    suspend fun deleteEntryTagCrossRefs(entryId: Long)

    @Query("DELETE FROM entry_tag_cross_ref WHERE entryId IN (:entryIds) AND tagId = :tagId")
    suspend fun deleteSpecificTagCrossRefs(entryIds: List<Long>, tagId: Long)

    @Query("DELETE FROM entry_tag_cross_ref WHERE entryId IN (:entryIds) AND tagId IN (SELECT id FROM tags WHERE name = :folderName AND type = 'FOLDER')")
    suspend fun removeFolderCrossRefs(entryIds: List<Long>, folderName: String)

    @Query("DELETE FROM entry_tag_cross_ref")
    suspend fun deleteAllCrossRefs()

    @Query("""
        SELECT DISTINCT e.id FROM journal_entries e
        INNER JOIN entry_tag_cross_ref ref ON e.id = ref.entryId
        WHERE ref.tagId IN (:tagIds) AND e.deletedAt IS NULL
    """)
    suspend fun getNonTrashedEntryIdsForTagIds(tagIds: List<Long>): List<Long>
}
