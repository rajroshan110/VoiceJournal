package dev.voicejournal.domain.model

import androidx.compose.runtime.Immutable
import java.util.UUID

@Immutable
data class Tag(
    val id: Long = 0,
    val name: String,
    val type: TagType = TagType.TOPIC,
    val uuid: String = UUID.randomUUID().toString()
) {
    companion object {
        fun sanitizeName(raw: String): String = raw.trim().trimStart('#', '@').trim()

        fun canonicalName(raw: String, type: TagType): String = sanitizeName(raw)

        /** Legacy prefixed form retained solely for lookup/deduplication against older DB rows. */
        fun legacyPrefixedName(raw: String, type: TagType): String {
            val clean = sanitizeName(raw)
            if (clean.isEmpty()) return ""
            return when (type) {
                TagType.TOPIC -> "#$clean"
                TagType.PERSON -> "@$clean"
                TagType.FOLDER, TagType.MOOD -> clean
            }
        }
    }
}
