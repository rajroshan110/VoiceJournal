package dev.voicejournal.data.backup.auto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class AutoBackupRetentionPolicyTest {

    private val policy = AutoBackupRetentionPolicy()
    private val retentionMs = AutoBackupDefaults.RETENTION_MILLIS // 72h

    private fun file(
        id: String,
        name: String,
        lastModifiedMs: Long = 0L,
        sizeBytes: Long = 1024L,
        mimeType: String = "application/zip"
    ) = RemoteBackupFile(
        documentId = id,
        displayName = name,
        mimeType = mimeType,
        lastModifiedMs = lastModifiedMs,
        sizeBytes = sizeBytes
    )

    @Test
    fun buildFileName_producesExpectedUtcFormat() {
        val ts = Instant.parse("2026-12-24T18:30:45Z").toEpochMilli()
        assertEquals(
            "VoiceJournal_AutoBackup_20261224_183045.vjbackup.zip",
            policy.buildFileName(ts, encrypted = false)
        )
        assertEquals(
            "VoiceJournal_AutoBackup_20261224_183045.vjbackup.enc",
            policy.buildFileName(ts, encrypted = true)
        )
    }

    @Test
    fun isAutoBackupFileName_matchesOnlyAutoBackups() {
        assertTrue(policy.isAutoBackupFileName("VoiceJournal_AutoBackup_20261224_183045.vjbackup.zip"))
        assertTrue(policy.isAutoBackupFileName("VoiceJournal_AutoBackup_20261224_183045.vjbackup.enc"))
        assertTrue(policy.isAutoBackupFileName("VoiceJournal_AutoBackup_20261224_183045 (1).vjbackup.zip"))

        assertFalse(policy.isAutoBackupFileName("VoiceJournal_Backup_1735000000000.vjbackup.zip"))
        assertFalse(policy.isAutoBackupFileName("VoiceJournal_Backup_1735000000000.vjbackup.enc"))
        assertFalse(policy.isAutoBackupFileName("notes.txt"))
        assertFalse(policy.isAutoBackupFileName("VoiceJournal_AutoBackup_bad.vjbackup.zip"))
    }

    @Test
    fun selectForDeletion_deletesOnlyAutoBackupsOlderThan72Hours() {
        val now = Instant.parse("2026-12-25T12:00:00Z").toEpochMilli()
        val files = listOf(
            file("new", "VoiceJournal_AutoBackup_20261225_120000.vjbackup.zip"),
            file("d2", "VoiceJournal_AutoBackup_20261223_120000.vjbackup.zip"), // 48h old - keep
            file("d3_exact", "VoiceJournal_AutoBackup_20261222_120000.vjbackup.zip"), // 72h old - delete
            file("d5", "VoiceJournal_AutoBackup_20261220_120000.vjbackup.enc"), // 5d old - delete
            file("manual", "VoiceJournal_Backup_1700000000000.vjbackup.zip"), // manual - keep
            file("other", "family_photo.jpg"), // unrelated - keep
            file("dir", "VoiceJournal_AutoBackup_20260101_000000.vjbackup.zip", mimeType = RemoteBackupFile.MIME_TYPE_DIR)
        )

        val toDelete = policy.selectForDeletion(
            files = files,
            newlyCreatedDocumentId = "new",
            nowMs = now,
            retentionMs = retentionMs
        )

        assertEquals(setOf("d3_exact", "d5"), toDelete.map { it.documentId }.toSet())
    }

    @Test
    fun selectForDeletion_alwaysKeepsNewestValidBackupEvenIfOlderThanRetention() {
        val now = Instant.parse("2026-12-25T12:00:00Z").toEpochMilli()
        val files = listOf(
            file("empty_newest", "VoiceJournal_AutoBackup_20261224_120000.vjbackup.zip", sizeBytes = 0L),
            file("valid_old", "VoiceJournal_AutoBackup_20261220_120000.vjbackup.zip", sizeBytes = 5000L),
            file("older_old", "VoiceJournal_AutoBackup_20261218_120000.vjbackup.zip", sizeBytes = 5000L)
        )

        val toDelete = policy.selectForDeletion(
            files = files,
            newlyCreatedDocumentId = null,
            nowMs = now,
            retentionMs = retentionMs
        )

        // `valid_old` must survive as the newest non-empty backup; `older_old` can be deleted.
        assertFalse(toDelete.any { it.documentId == "valid_old" })
        assertTrue(toDelete.any { it.documentId == "older_old" })
    }

    @Test
    fun selectForDeletion_neverDeletesNewlyCreatedDocumentId() {
        val now = Instant.parse("2026-12-25T12:00:00Z").toEpochMilli()
        val files = listOf(
            file("fresh_id", "VoiceJournal_AutoBackup_20261220_000000.vjbackup.zip", sizeBytes = 2048L),
            file("other_old", "VoiceJournal_AutoBackup_20261219_000000.vjbackup.zip", sizeBytes = 2048L)
        )

        val toDelete = policy.selectForDeletion(
            files = files,
            newlyCreatedDocumentId = "fresh_id",
            nowMs = now,
            retentionMs = retentionMs
        )

        assertEquals(listOf("other_old"), toDelete.map { it.documentId })
    }

    @Test
    fun selectForDeletion_usesFilenameTimestampEvenWhenProviderLastModifiedIsZero() {
        val now = Instant.parse("2026-12-25T12:00:00Z").toEpochMilli()
        val files = listOf(
            file("new", "VoiceJournal_AutoBackup_20261225_120000.vjbackup.zip", lastModifiedMs = 0L),
            file("old", "VoiceJournal_AutoBackup_20261221_120000.vjbackup.zip", lastModifiedMs = 0L)
        )

        val toDelete = policy.selectForDeletion(
            files = files,
            newlyCreatedDocumentId = "new",
            nowMs = now,
            retentionMs = retentionMs
        )

        assertEquals(listOf("old"), toDelete.map { it.documentId })
    }
}
