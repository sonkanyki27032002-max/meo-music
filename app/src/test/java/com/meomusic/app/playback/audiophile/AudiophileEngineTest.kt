package com.meomusic.app.playback.audiophile

import com.meomusic.app.data.model.AudioFormatType
import com.meomusic.app.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudiophileEngineTest {

    @Test
    fun `map10BandsToTargetFreqs accurately maps 10 bands onto 5-band hardware EQ including upper bands`() {
        // 10 bands at [31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000] Hz
        val bands10 = listOf(4.0f, 3.0f, 1.0f, 0.0f, -1.0f, 0.5f, 2.0f, 4.0f, 6.0f, 8.0f)
        val hardware5BandFreqs = listOf(60f, 230f, 910f, 3600f, 14000f)

        val mapped = AudiophileEngine.map10BandsToTargetFreqs(bands10, hardware5BandFreqs)

        assertEquals(5, mapped.size)
        // 60Hz is very close to 62Hz (gain 3.0) between 31Hz (4.0) and 62Hz (3.0)
        assertTrue("60Hz should be between 3.0 and 4.0, got ${mapped[0]}", mapped[0] in 3.0f..3.2f)
        // 230Hz is between 125Hz (1.0) and 250Hz (0.0)
        assertTrue("230Hz should be near 0.0..0.3, got ${mapped[1]}", mapped[1] in 0.0f..0.3f)
        // 910Hz is between 500Hz (-1.0) and 1000Hz (0.5), closer to 1000Hz
        assertTrue("910Hz should be near 0.2..0.5, got ${mapped[2]}", mapped[2] in 0.2f..0.5f)
        // 3600Hz is between 2000Hz (2.0) and 4000Hz (4.0), closer to 4000Hz
        assertTrue("3600Hz should be between 3.5 and 4.0, got ${mapped[3]}", mapped[3] in 3.5f..4.0f)
        // 14000Hz is between 8000Hz (6.0) and 16000Hz (8.0) -> upper bands MUST NOT be ignored!
        assertTrue("14000Hz must reflect 8k-16k boost (>7.4dB), got ${mapped[4]}", mapped[4] in 7.4f..8.0f)
    }

    @Test
    fun `map10BandsToTargetFreqs handles exact center frequencies and edge cases`() {
        val bands10 = listOf(1f, 2f, 3f, 4f, 5f, 6f, 7f, 8f, 9f, 10f)
        val exact = AudiophileEngine.map10BandsToTargetFreqs(bands10, AudiophileEngine.BAND_FREQUENCIES_HZ)
        assertEquals(10, exact.size)
        for (i in 0 until 10) {
            assertEquals(bands10[i], exact[i], 0.001f)
        }

        // Frequencies below 31Hz clamp to band 0; above 16000Hz clamp to band 9
        val clamped = AudiophileEngine.map10BandsToTargetFreqs(bands10, listOf(20f, 20000f))
        assertEquals(1f, clamped[0], 0.001f)
        assertEquals(10f, clamped[1], 0.001f)

        assertTrue(AudiophileEngine.map10BandsToTargetFreqs(bands10, emptyList()).isEmpty())
        assertEquals(listOf(0f, 0f), AudiophileEngine.map10BandsToTargetFreqs(emptyList(), listOf(60f, 1000f)))
    }

    @Test
    fun `Song qualityBadgeText and isHiRes strictly enforce honest audiophile metrics`() {
        // 1. Unknown metadata song must NEVER show "0-bit" or "0 kHz"
        val unknownMp3 = Song(
            id = 1L,
            title = "Unknown MP3",
            artist = "Artist",
            album = "Album",
            durationMs = 180_000L,
            path = "/music/unknown.mp3",
            format = AudioFormatType.MP3,
            sampleRateHz = 0,
            bitDepth = 0,
            bitrateKbps = 0
        )
        assertEquals("MP3", unknownMp3.qualityBadgeText)
        assertFalse(unknownMp3.qualityBadgeText.contains("0-bit"))
        assertFalse(unknownMp3.qualityBadgeText.contains("0 kHz"))
        assertFalse(unknownMp3.isHiRes)

        // 2. CD-quality 16-bit / 44.1 kHz FLAC is lossless but NOT Hi-Res
        val cdFlac = Song(
            id = 2L,
            title = "CD Quality FLAC",
            artist = "Artist",
            album = "Album",
            durationMs = 200_000L,
            path = "/music/cd.flac",
            format = AudioFormatType.FLAC,
            sampleRateHz = 44_100,
            bitDepth = 16,
            bitrateKbps = 920
        )
        assertEquals("FLAC • 16-bit / 44.1 kHz", cdFlac.qualityBadgeText)
        assertFalse("16-bit/44.1kHz FLAC must NOT be flagged Hi-Res", cdFlac.isHiRes)

        // 3. 24-bit / 96 kHz FLAC IS Hi-Res
        val hiResFlac = Song(
            id = 3L,
            title = "Studio Master FLAC",
            artist = "Artist",
            album = "Album",
            durationMs = 240_000L,
            path = "/music/hires.flac",
            format = AudioFormatType.FLAC,
            sampleRateHz = 96_000,
            bitDepth = 24,
            bitrateKbps = 3100
        )
        assertEquals("FLAC • 24-bit / 96 kHz", hiResFlac.qualityBadgeText)
        assertTrue("24-bit/96kHz FLAC must be flagged Hi-Res", hiResFlac.isHiRes)

        // 4. Lossy MP3 with sample rate only (bitDepth = 0) never fabricates bit depth
        val mp3WithSr = Song(
            id = 4L,
            title = "320k MP3",
            artist = "Artist",
            album = "Album",
            durationMs = 190_000L,
            path = "/music/track.mp3",
            format = AudioFormatType.MP3,
            sampleRateHz = 44_100,
            bitDepth = 0,
            bitrateKbps = 320
        )
        assertEquals("MP3 • 44.1 kHz", mp3WithSr.qualityBadgeText)
        assertFalse(mp3WithSr.qualityBadgeText.contains("bit"))
        assertFalse(mp3WithSr.isHiRes)

        // 5. DSD is always Hi-Res
        val dsd = Song(
            id = 5L,
            title = "DSD64 Track",
            artist = "Artist",
            album = "Album",
            durationMs = 300_000L,
            path = "/music/track.dsf",
            format = AudioFormatType.DSD,
            sampleRateHz = 2_822_400,
            bitDepth = 1,
            bitrateKbps = 5644
        )
        assertTrue(dsd.isHiRes)
    }
}
