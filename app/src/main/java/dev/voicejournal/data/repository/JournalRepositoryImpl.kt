package dev.voicejournal.data.repository

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.voicejournal.data.local.datastore.UserPreferencesManager
import dev.voicejournal.data.local.db.dao.EntryImageDao
import dev.voicejournal.data.local.db.dao.JournalEntryDao
import dev.voicejournal.data.local.db.dao.TagDao
import dev.voicejournal.data.local.db.entity.EntryTagCrossRef
import dev.voicejournal.data.local.db.entity.TagEntity
import dev.voicejournal.data.mapper.toDomain
import dev.voicejournal.data.mapper.toEntity
import dev.voicejournal.domain.model.AudioFormat
import dev.voicejournal.domain.model.JournalEntry
import dev.voicejournal.domain.model.Tag
import dev.voicejournal.domain.model.TagType
import dev.voicejournal.domain.repository.JournalRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import androidx.room.withTransaction
import dev.voicejournal.data.local.db.AppDatabase
import dev.voicejournal.data.storage.MediaStorageManager
import dev.voicejournal.audio.ActiveRecordingTracker
import dev.voicejournal.audio.AudioFileRepair
import dev.voicejournal.audio.AudioWaveformExtractor
import dev.voicejournal.data.mapper.toAudioTracks
import dev.voicejournal.data.mapper.toTracksJson
import dev.voicejournal.domain.model.AudioTrack
import java.io.File
import javax.inject.Inject

class JournalRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val journalEntryDao: JournalEntryDao,
    private val tagDao: TagDao,
    private val entryImageDao: EntryImageDao,
    private val prefs: UserPreferencesManager,
    private val appDatabase: AppDatabase
) : JournalRepository {

    override fun getAllEntries(): Flow<List<JournalEntry>> {
        return journalEntryDao.getAllEntriesWithTagsAndImages().map { list ->
            list.map { it.toDomain() }.filter { !it.isEmpty }
        }
    }

    override fun getActiveEntries(): Flow<List<JournalEntry>> {
        return journalEntryDao.getActiveEntriesWithTagsAndImages().map { list ->
            list.map { it.toDomain() }.filter { !it.isEmpty }
        }
    }

    override fun getArchiveEntries(): Flow<List<JournalEntry>> {
        return journalEntryDao.getArchiveEntriesWithTagsAndImages().map { list ->
            list.map { it.toDomain() }.filter { !it.isEmpty }
        }
    }

    override fun getDraftEntries(): Flow<List<JournalEntry>> {
        return journalEntryDao.getDraftEntriesWithTagsAndImages().map { list ->
            list.map { it.toDomain() }.filter { !it.isEmpty }
        }
    }

    override fun getEntryById(id: Long): Flow<JournalEntry?> {
        return journalEntryDao.getEntryById(id).map { it?.toDomain() }
    }

    override suspend fun batchCategorizeEntries(
        ids: List<Long>,
        targetFolder: String?,
        tagsToAssign: List<Tag>,
        tagsToRemove: List<Tag>,
        folderToRemove: String?
    ) {
        if (ids.isEmpty()) return

        appDatabase.withTransaction {
            // 1. Process Folder Removal
            if (!folderToRemove.isNullOrBlank()) {
                journalEntryDao.removeFolderCrossRefs(ids, folderToRemove)
            }

            // 2. Process Tag Removals
            if (tagsToRemove.isNotEmpty()) {
                tagsToRemove.forEach { tag ->
                    val cleanName = Tag.sanitizeName(tag.name)
                    val normalizedName = Tag.canonicalName(tag.name, tag.type)
                    val existingTags = tagDao.getTagsByNameAndType(normalizedName, cleanName, tag.type.name)
                    existingTags.forEach { existingTag ->
                        journalEntryDao.deleteSpecificTagCrossRefs(ids, existingTag.id)
                    }
                }
            }

            // 3. Process Tag & Folder Additions
            val allTagsToApply = mutableListOf<Tag>()
            if (!targetFolder.isNullOrBlank() && targetFolder != folderToRemove) {
                allTagsToApply.add(Tag(name = targetFolder, type = TagType.FOLDER))
            }
            allTagsToApply.addAll(tagsToAssign)

            if (allTagsToApply.isNotEmpty()) {
                val existingCrossRefs = journalEntryDao.getAllEntryTagCrossRefsSync().toSet()
                val newCrossRefs = mutableListOf<EntryTagCrossRef>()

                allTagsToApply.forEach { tag ->
                    val tagId = getOrCreateTag(tag.name, tag.type).id
                    ids.forEach { entryId ->
                        val ref = EntryTagCrossRef(entryId, tagId)
                        if (!existingCrossRefs.contains(ref)) {
                            newCrossRefs.add(ref)
                        }
                    }
                }

                if (newCrossRefs.isNotEmpty()) {
                    journalEntryDao.insertEntryTagCrossRefs(newCrossRefs)
                }
            }
        }
    }

    override suspend fun saveEntry(entry: JournalEntry): Long {
        return appDatabase.withTransaction {
            val isNewNonDraft = entry.id == 0L && !entry.isDraft
            val wasDraft = if (entry.id != 0L && !entry.isDraft) {
                journalEntryDao.isEntryDraft(entry.id) == true
            } else {
                false
            }
            val effectiveEntry = if (entry.manualOrder == null && (isNewNonDraft || wasDraft) && journalEntryDao.hasAnyManualOrder()) {
                val minOrder = journalEntryDao.getMinManualOrder(entry.isPinned)
                entry.copy(manualOrder = (minOrder ?: 0L) - 1L)
            } else {
                entry
            }

            val entryId = if (effectiveEntry.id == 0L) {
                journalEntryDao.insertEntry(effectiveEntry.toEntity())
            } else {
                journalEntryDao.updateEntry(effectiveEntry.toEntity())
                journalEntryDao.deleteEntryTagCrossRefs(effectiveEntry.id)
                entryImageDao.deleteEntryImages(effectiveEntry.id)
                effectiveEntry.id
            }

            entry.tags.forEach { tag ->
                val tagId = getOrCreateTag(tag.name, tag.type).id
                journalEntryDao.insertEntryTagCrossRef(EntryTagCrossRef(entryId, tagId))
            }

            val images = entry.images.map { it.toEntity(entryId) }
            if (images.isNotEmpty()) {
                entryImageDao.insertEntryImages(images)
            }

            entryId
        }
    }

    override fun getTrashEntries(): Flow<List<JournalEntry>> {
        return journalEntryDao.getTrashEntriesWithTagsAndImages().map { list ->
            list.map { it.toDomain() }
        }
    }

    override suspend fun deleteEntry(id: Long) {
        moveToTrash(id)
    }

    override suspend fun archiveEntry(id: Long) {
        journalEntryDao.setArchived(id, true)
    }

    override suspend fun unarchiveEntries(ids: List<Long>) {
        if (ids.isNotEmpty()) {
            journalEntryDao.setArchivedEntries(ids, false)
        }
    }

    override suspend fun setPinnedEntries(ids: List<Long>, isPinned: Boolean) {
        if (ids.isEmpty()) return
        appDatabase.withTransaction {
            val changedIds = ids.distinct().filter { id ->
                val currentlyPinned = journalEntryDao.isEntryPinned(id)
                currentlyPinned != null && currentlyPinned != isPinned
            }
            if (changedIds.isEmpty()) return@withTransaction

            val hasManualOrder = journalEntryDao.hasAnyManualOrder()
            var nextOrder = if (hasManualOrder) {
                (journalEntryDao.getMinManualOrder(isPinned) ?: 0L) - changedIds.size
            } else {
                null
            }
            changedIds.forEach { id ->
                val assignedOrder = nextOrder
                if (nextOrder != null) nextOrder += 1L
                journalEntryDao.setPinnedWithOrder(id, isPinned, assignedOrder)
            }
        }
    }

    override suspend fun updateManualOrders(orderByEntryId: Map<Long, Long>) {
        if (orderByEntryId.isEmpty()) return
        appDatabase.withTransaction {
            orderByEntryId.forEach { (id, order) ->
                journalEntryDao.updateManualOrder(id, order)
            }
        }
    }

    override suspend fun moveToTrash(id: Long) {
        journalEntryDao.softDeleteEntry(id, System.currentTimeMillis())
    }

    override suspend fun moveAllToTrash(ids: List<Long>) {
        if (ids.isNotEmpty()) {
            journalEntryDao.softDeleteEntries(ids, System.currentTimeMillis())
        }
    }

    override suspend fun restoreFromTrash(id: Long) {
        journalEntryDao.restoreEntry(id)
    }

    override suspend fun restoreAllFromTrash(ids: List<Long>) {
        if (ids.isNotEmpty()) {
            journalEntryDao.restoreEntries(ids)
        }
    }

    override suspend fun permanentlyDeleteEntry(id: Long) {
        permanentlyDeleteEntries(listOf(id))
    }

    override suspend fun permanentlyDeleteEntries(ids: List<Long>) {
        if (ids.isEmpty()) return
        
        val pathsToDelete = mutableListOf<String>()
        
        appDatabase.withTransaction {
            ids.forEach { id ->
                // Collect media paths before deletion
                val entryWithDetails = journalEntryDao.getEntryByIdSync(id)
                if (entryWithDetails != null) {
                    val entry = entryWithDetails.entry
                    if (entry.audioPath.isNotBlank()) pathsToDelete.add(entry.audioPath)
                    
                    val tracksJson = entry.audioTracksJson
                    if (!tracksJson.isNullOrBlank()) {
                        try {
                            val array = org.json.JSONArray(tracksJson)
                            for (i in 0 until array.length()) {
                                val path = array.optJSONObject(i)?.optString("path")
                                if (!path.isNullOrBlank()) pathsToDelete.add(path)
                            }
                        } catch (e: Exception) {}
                    }
                    
                    entryWithDetails.images.forEach { image ->
                        if (image.imagePath.isNotBlank()) pathsToDelete.add(image.imagePath)
                        if (!image.thumbnailPath.isNullOrBlank()) pathsToDelete.add(image.thumbnailPath)
                    }
                }
                
                journalEntryDao.deleteEntryTagCrossRefs(id)
                entryImageDao.deleteEntryImages(id)
                journalEntryDao.deleteEntry(id)
            }
        }
        
        // Safely delete collected files
        withContext(Dispatchers.IO) {
            pathsToDelete.forEach { path ->
                if (MediaStorageManager.isInternalMedia(context, path)) {
                    try {
                        val file = File(path)
                        if (file.exists()) file.delete()
                    } catch (e: Exception) {}
                }
            }
        }
    }

    override suspend fun emptyTrash() {
        // Fetch all trash entry IDs first so their media is deleted
        val trashIds = journalEntryDao.getAllTrashEntryIds()
        permanentlyDeleteEntries(trashIds)
    }

    override suspend fun purgeExpiredTrashEntries(retentionDays: Int) {
        val threshold = System.currentTimeMillis() - (retentionDays * 24 * 60 * 60 * 1000L)
        val expiredIds = journalEntryDao.getExpiredTrashEntryIds(threshold)
        permanentlyDeleteEntries(expiredIds)
    }

    override suspend fun wipeAllData() {
        withContext(Dispatchers.IO) {
            appDatabase.withTransaction {
                journalEntryDao.deleteAllJournalEntries()
                journalEntryDao.deleteAllCrossRefs()
                tagDao.deleteAllTags()
                entryImageDao.deleteAllEntryImages()
            }

            try {
                MediaStorageManager.clearAllMedia(context)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to clear media during wipeAllData: ${e.javaClass.simpleName}")
            }
        }
    }

    override fun getAllTags(): Flow<List<Tag>> {
        return tagDao.getAllTags().map { list -> list.map { it.toDomain() } }
    }

    override suspend fun getOrCreateTag(name: String, type: TagType): Tag {
        return appDatabase.withTransaction {
            val cleanName = Tag.sanitizeName(name)
            val normalizedName = Tag.canonicalName(name, type)
            val existing = tagDao.getTagByNameAndType(normalizedName, type.name)
                ?: tagDao.getTagByNameAndType(cleanName, type.name)
            if (existing != null) {
                return@withTransaction existing.toDomain()
            }
            val newTag = TagEntity(name = normalizedName, type = type.name)
            val id = tagDao.insertTag(newTag)
            
            if (id == -1L) {
                val racedTag = tagDao.getTagByNameAndType(normalizedName, type.name)
                    ?: tagDao.getTagByNameAndType(cleanName, type.name)
                if (racedTag != null) return@withTransaction racedTag.toDomain()
            }
            
            newTag.copy(id = id).toDomain()
        }
    }

    override suspend fun renameTag(tagId: Long, newName: String, type: TagType) {
        val cleanName = Tag.sanitizeName(newName)
        if (cleanName.isBlank()) return
        val normalizedName = Tag.canonicalName(newName, type)

        appDatabase.withTransaction {
            val existing = tagDao.getTagByNameAndType(normalizedName, type.name)
                ?: tagDao.getTagByNameAndType(cleanName, type.name)

            if (existing != null && existing.id != tagId) {
                // Target tag already exists: merge into existing target tag
                tagDao.mergeTags(tagId, existing.id)
            } else {
                // Rename tag
                tagDao.updateTagName(tagId, normalizedName)
            }
        }
    }

    override suspend fun mergeTags(sourceTagId: Long, targetTagId: Long) {
        if (sourceTagId == targetTagId) return
        tagDao.mergeTags(sourceTagId, targetTagId)
    }

    override suspend fun deleteTag(id: Long) {
        appDatabase.withTransaction {
            tagDao.deleteTagCrossRefsByTagId(id)
            tagDao.deleteTagInternal(id)
        }
    }

    private suspend fun resolveMatchingTagIds(tag: Tag): List<Long> {
        val cleanTarget = Tag.sanitizeName(tag.name)
        val matchingIds = if (cleanTarget.isNotEmpty()) {
            tagDao.getTagsByTypesSync(listOf(tag.type.name))
                .filter { Tag.sanitizeName(it.name).equals(cleanTarget, ignoreCase = true) }
                .map { it.id }
        } else {
            emptyList()
        }
        return (matchingIds + tag.id).filter { it > 0L }.distinct()
    }

    override suspend fun deleteTagEverywhere(tag: Tag) {
        appDatabase.withTransaction {
            val tagIds = resolveMatchingTagIds(tag)
            if (tagIds.isNotEmpty()) {
                tagDao.deleteTagCrossRefsByTagIds(tagIds)
                tagDao.deleteTagsByIds(tagIds)
            }
        }
    }

    override suspend fun deleteTagAndNotes(tag: Tag) {
        appDatabase.withTransaction {
            val tagIds = resolveMatchingTagIds(tag)
            if (tagIds.isNotEmpty()) {
                val entryIds = journalEntryDao.getNonTrashedEntryIdsForTagIds(tagIds)
                if (entryIds.isNotEmpty()) {
                    journalEntryDao.softDeleteEntries(entryIds, System.currentTimeMillis())
                }
                tagDao.deleteTagCrossRefsByTagIds(tagIds)
                tagDao.deleteTagsByIds(tagIds)
            }
        }
    }

    override val audioFormat: Flow<AudioFormat> = prefs.audioFormat
    override val sttModel: Flow<String> = prefs.sttModel

    override suspend fun setAudioFormat(format: AudioFormat) {
        prefs.setAudioFormat(format)
    }

    override suspend fun setSttModel(model: String) {
        prefs.setSttModel(model)
    }

    private fun extractAudioDuration(file: File): Long {
        if (!file.exists() || file.length() < 44) return 0L
        val retriever = android.media.MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val timeStr = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
            val parsed = timeStr?.toLongOrNull() ?: 0L
            if (parsed > 0L) {
                parsed
            } else if (file.extension.equals("wav", ignoreCase = true)) {
                // Fallback for standard 16kHz 16-bit mono WAV: 32000 bytes/sec
                val dataSize = (file.length() - 44).coerceAtLeast(0)
                (dataSize * 1000L) / 32000L
            } else {
                0L
            }
        } catch (_: Exception) {
            if (file.extension.equals("wav", ignoreCase = true)) {
                val dataSize = (file.length() - 44).coerceAtLeast(0)
                (dataSize * 1000L) / 32000L
            } else {
                0L
            }
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {}
        }
    }

    @SuppressLint("RestrictedApi")
    override suspend fun refreshAndHealData() = withContext(Dispatchers.IO) {
        // 1. Repair WAV file headers with corrupt/zero sizes
        AudioFileRepair.forceRepair(context)

        // 1b. Recover any voice recording interrupted by a crash, RAM kill, or power-off
        recoverInterruptedRecording()

        val oneHourAgo = System.currentTimeMillis() - 3600_000L

        // 2. Clean up stale transcribe cache files (> 1 hour old)
        try {
            val cacheDir = MediaStorageManager.getTranscribeCacheDir(context)
            if (cacheDir.exists()) {
                cacheDir.listFiles()?.forEach { file ->
                    if (file.lastModified() < oneHourAgo) {
                        file.delete()
                    }
                }
            }
        } catch (_: Exception) {}

        // 2b. Sweep orphaned backup/restore staging & backup directories (> 1 hour old)
        cleanupOrphanedBackupDirs(oneHourAgo)

        // 3. Purge expired trash entries (> 7 days retention), including disk media
        try {
            purgeExpiredTrashEntries(7)
        } catch (_: Exception) {}

        // 4. Database & Media reconciliation
        try {
            // Verify SQLite integrity
            val db = appDatabase.openHelper.writableDatabase
            db.query("PRAGMA quick_check").use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(0)
                }
            }

            // Scan all raw entries to reconcile audio paths, durations, tracks, and UUIDs
            val allEntries = journalEntryDao.getAllRawEntriesSync()
            for (entity in allEntries) {
                var needsUpdate = false
                var updatedEntity = entity

                // Ensure UUID is present
                if (updatedEntity.uuid.isBlank()) {
                    updatedEntity = updatedEntity.copy(uuid = java.util.UUID.randomUUID().toString())
                    needsUpdate = true
                }

                // Reconcile primary audio
                if (entity.audioPath.isNotBlank()) {
                    val audioFile = MediaStorageManager.getAudioFile(context, entity.audioPath)
                    if (audioFile.exists() && audioFile.length() > 0) {
                        if (audioFile.extension.equals("wav", ignoreCase = true)) {
                            AudioFileRepair.repairWavFile(audioFile)
                        }
                        if (entity.audioPath != audioFile.absolutePath) {
                            updatedEntity = updatedEntity.copy(audioPath = audioFile.absolutePath)
                            needsUpdate = true
                        }
                        if (updatedEntity.duration <= 0L) {
                            val duration = extractAudioDuration(audioFile)
                            if (duration > 0L) {
                                updatedEntity = updatedEntity.copy(duration = duration)
                                needsUpdate = true
                            }
                        }
                    }
                }

                // Reconcile audio tracks
                if (entity.audioTracksJson.isNotBlank()) {
                    try {
                        val tracks = entity.audioTracksJson.toAudioTracks()
                        var tracksChanged = false
                        val reconciledTracks = tracks.map { track ->
                            var modTrack = track
                            if (track.path.isNotBlank()) {
                                val trackFile = MediaStorageManager.getAudioFile(context, track.path)
                                if (trackFile.exists()) {
                                    if (trackFile.extension.equals("wav", ignoreCase = true)) {
                                        AudioFileRepair.repairWavFile(trackFile)
                                    }
                                    if (track.path != trackFile.absolutePath) {
                                        modTrack = modTrack.copy(path = trackFile.absolutePath)
                                        tracksChanged = true
                                    }
                                    if (modTrack.durationMs <= 0L) {
                                        val dur = extractAudioDuration(trackFile)
                                        if (dur > 0L) {
                                            modTrack = modTrack.copy(durationMs = dur)
                                            tracksChanged = true
                                        }
                                    }
                                }
                            }
                            modTrack
                        }
                        if (tracksChanged) {
                            updatedEntity = updatedEntity.copy(
                                audioTracksJson = reconciledTracks.toTracksJson()
                            )
                            needsUpdate = true
                        }
                    } catch (_: Exception) {}
                }

                // If primary audio is blank but tracks exist, heal primary audio path and duration
                if (updatedEntity.audioPath.isBlank() && updatedEntity.audioTracksJson.isNotBlank()) {
                    try {
                        val tracks = updatedEntity.audioTracksJson.toAudioTracks()
                        val firstValid = tracks.firstOrNull { it.path.isNotBlank() }
                        if (firstValid != null) {
                            updatedEntity = updatedEntity.copy(
                                audioPath = firstValid.path,
                                duration = if (updatedEntity.duration <= 0L) firstValid.durationMs else updatedEntity.duration
                            )
                            needsUpdate = true
                        }
                    } catch (_: Exception) {}
                }

                if (needsUpdate) {
                    journalEntryDao.updateEntry(updatedEntity)
                }
            }
        } finally {
            // 5. Refresh Room invalidation tracker to re-query and re-emit latest data to all active flows
            try {
                appDatabase.invalidationTracker.refreshVersionsSync()
            } catch (_: Exception) {
                try {
                    appDatabase.invalidationTracker.refreshVersionsAsync()
                } catch (_: Exception) {}
            }
        }
    }

    override suspend fun updateTrackWaveforms(entryId: Long, waveformsByTrackId: Map<String, List<Byte>>) {
        if (waveformsByTrackId.isEmpty()) return
        val row = journalEntryDao.getEntryByIdSync(entryId) ?: return
        val entity = row.entry
        val existingTracks = entity.audioTracksJson.toAudioTracks()
        val tracksToUpdate = if (existingTracks.isNotEmpty()) {
            existingTracks
        } else if (entity.audioPath.isNotEmpty()) {
            listOf(
                dev.voicejournal.domain.model.AudioTrack(
                    id = "legacy_${entity.id}",
                    path = entity.audioPath,
                    durationMs = entity.duration,
                    transcript = entity.transcript,
                    transcriptCreatedAt = entity.transcriptCreatedAt,
                    transcriptModel = entity.transcriptModel,
                    transcriptLanguage = entity.transcriptLanguage,
                    transcriptVersion = entity.transcriptVersion
                )
            )
        } else {
            return
        }

        var changed = false
        val updatedTracks = tracksToUpdate.map { track ->
            val extracted = waveformsByTrackId[track.id]
            if (extracted != null && extracted.isNotEmpty() && track.rawWaveformAmplitudes != extracted) {
                changed = true
                track.copy(rawWaveformAmplitudes = extracted)
            } else {
                track
            }
        }

        if (changed) {
            journalEntryDao.updateEntry(entity.copy(audioTracksJson = updatedTracks.toTracksJson()))
        }
    }

    private suspend fun recoverInterruptedRecording() {
        val marker = ActiveRecordingTracker.read(context) ?: return
        if (ActiveRecordingTracker.isCurrentlyRecordingInProcess(marker.wavFilePath)) {
            return
        }
        try {
            val wavFile = File(marker.wavFilePath)
            if (!wavFile.exists() || wavFile.length() <= 44L) {
                return
            }

            if (wavFile.extension.equals("wav", ignoreCase = true)) {
                AudioFileRepair.repairWavFile(wavFile)
            }

            val existingRow = (if (marker.entryId > 0L) journalEntryDao.getEntryByIdSync(marker.entryId) else null)
                ?: marker.entryUuid.takeIf { it.isNotBlank() }?.let { journalEntryDao.getEntryByUuidSync(it) }

            val alreadyAttached = existingRow?.let { row ->
                val tracks = row.entry.audioTracksJson.toAudioTracks()
                row.entry.audioPath == wavFile.absolutePath ||
                    tracks.any { it.path == wavFile.absolutePath || (it.path.isNotBlank() && File(it.path).name == wavFile.name) }
            } ?: false

            if (alreadyAttached) {
                return
            }

            val durationMs = extractAudioDuration(wavFile).coerceAtLeast(1000L)
            val amps = try {
                AudioWaveformExtractor.extract(wavFile.absolutePath)
            } catch (_: Exception) {
                emptyList()
            }
            val recoveredTrack = AudioTrack(
                path = wavFile.absolutePath,
                durationMs = durationMs,
                rawWaveformAmplitudes = amps
            )

            val recoveredFormat = if (wavFile.extension.equals("m4a", ignoreCase = true)) {
                AudioFormat.M4A_AAC_128KBPS
            } else {
                AudioFormat.WAV_16KHZ
            }

            if (existingRow != null) {
                val entry = existingRow.entry
                val currentTracks = entry.audioTracksJson.toAudioTracks().ifEmpty {
                    if (entry.audioPath.isNotBlank()) {
                        listOf(
                            AudioTrack(
                                id = "legacy_${entry.id}",
                                path = entry.audioPath,
                                durationMs = entry.duration,
                                transcript = entry.transcript,
                                transcriptCreatedAt = entry.transcriptCreatedAt,
                                transcriptModel = entry.transcriptModel,
                                transcriptLanguage = entry.transcriptLanguage,
                                transcriptVersion = entry.transcriptVersion
                            )
                        )
                    } else emptyList()
                }
                if (currentTracks.size < 3) {
                    val updatedTracks = (currentTracks + recoveredTrack).take(3)
                    val primary = updatedTracks.first()
                    journalEntryDao.updateEntry(
                        entry.copy(
                            audioPath = primary.path,
                            audioFormat = recoveredFormat.name,
                            duration = primary.durationMs,
                            audioTracksJson = updatedTracks.toTracksJson(),
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
            } else {
                // Parent note vanished or wasn't persisted yet: save recovered audio as a Draft
                val newEntry = JournalEntry(
                    uuid = marker.entryUuid.ifBlank { java.util.UUID.randomUUID().toString() },
                    createdAt = marker.startedAtMs,
                    updatedAt = System.currentTimeMillis(),
                    title = null,
                    audioPath = recoveredTrack.path,
                    audioFormat = recoveredFormat,
                    duration = recoveredTrack.durationMs,
                    audioTracks = listOf(recoveredTrack),
                    isDraft = true
                )
                saveEntry(newEntry)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to recover interrupted recording: ${e.javaClass.simpleName}")
        } finally {
            ActiveRecordingTracker.clear(context)
        }
    }

    private fun cleanupOrphanedBackupDirs(olderThanMs: Long) {
        try {
            listOf(context.filesDir, context.cacheDir).forEach { rootDir ->
                rootDir.listFiles()?.forEach { child ->
                    if (child.isDirectory &&
                        ORPHAN_BACKUP_DIR_PREFIXES.any { prefix -> child.name.startsWith(prefix) } &&
                        child.lastModified() < olderThanMs
                    ) {
                        child.deleteRecursively()
                    }
                }
            }
        } catch (_: Exception) {}
    }

    companion object {
        private const val TAG = "JournalRepository"
        private val ORPHAN_BACKUP_DIR_PREFIXES = listOf(
            "recordings_staging_",
            "images_staging_",
            "recordings_backup_",
            "images_backup_"
        )
    }
}
