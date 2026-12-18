package dev.voicejournal.data.mapper

import dev.voicejournal.domain.model.AudioTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EntryMapperWaveformTest {

    @Test
    fun `toTracksJson and toAudioTracks round-trip rawWaveformAmplitudes`() {
        val amplitudes = List(64) { idx -> (10 + (idx % 90)).toByte() }
        val track = AudioTrack(
            id = "track-1",
            path = "/tmp/audio.m4a",
            durationMs = 12_500L,
            rawWaveformAmplitudes = amplitudes
        )

        val json = listOf(track).toTracksJson()
        val parsed = json.toAudioTracks()

        assertEquals(1, parsed.size)
        assertEquals("track-1", parsed[0].id)
        assertEquals(amplitudes, parsed[0].rawWaveformAmplitudes)
    }

    @Test
    fun `toAudioTracks remains backwards compatible when waveformAmplitudes is absent`() {
        val legacyJson = """[{"id":"t1","path":"/tmp/old.wav","durationMs":5000}]"""
        val parsed = legacyJson.toAudioTracks()

        assertEquals(1, parsed.size)
        assertEquals("t1", parsed[0].id)
        assertTrue(parsed[0].rawWaveformAmplitudes.isEmpty())
        assertEquals(64, parsed[0].waveformAmplitudes.size)
    }
}
