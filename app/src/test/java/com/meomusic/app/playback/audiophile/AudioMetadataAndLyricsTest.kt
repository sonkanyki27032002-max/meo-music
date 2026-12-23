package com.meomusic.app.playback.audiophile

import com.meomusic.app.data.model.AudioFormatType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets

class AudioMetadataAndLyricsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `parse real minimal FLAC extracts exact 96kHz 24-bit ReplayGain albumArtist and embedded lyrics`() {
        val flacFile = tempFolder.newFile("walkman_hires.flac")
        val flacBytes = buildMinimalFlac(
            sampleRateHz = 96_000,
            bitsPerSample = 24,
            channels = 2,
            totalSamples = 96_000L, // 1 second
            comments = listOf(
                "REPLAYGAIN_TRACK_GAIN=-6.50 dB",
                "REPLAYGAIN_ALBUM_GAIN=-4.20 dB",
                "ALBUMARTIST=Walkman Orchestra",
                "GENRE=Acoustic",
                "LYRICS=[00:05.00]Hello Hi-Res"
            ),
            audioPayloadBytes = ByteArray(128_000) { 0x55 }
        )
        flacFile.writeBytes(flacBytes)

        val parsed = AudioMetadataParser.parse(flacFile.absolutePath, "flac")

        assertEquals(AudioFormatType.FLAC, parsed.format)
        assertEquals(96_000, parsed.sampleRateHz)
        assertEquals(24, parsed.bitDepth)
        assertEquals(1024, parsed.bitrateKbps)
        assertEquals("Walkman Orchestra", parsed.albumArtist)
        assertEquals("Acoustic", parsed.genre)
        assertNotNull(parsed.replayGainTrackDb)
        assertEquals(-6.50f, parsed.replayGainTrackDb!!, 0.001f)
        assertNotNull(parsed.replayGainAlbumDb)
        assertEquals(-4.20f, parsed.replayGainAlbumDb!!, 0.001f)
        assertEquals("[00:05.00]Hello Hi-Res", parsed.embeddedLyrics)

        // LyricsLoader should also fall back to embedded FLAC lyrics when no stored/sidecar lyrics exist
        val loadedLyrics = LyricsLoader.loadLyrics(flacFile.absolutePath, storedLyrics = null)
        assertEquals(1, loadedLyrics.size)
        assertEquals(5_000L, loadedLyrics[0].timeMs)
        assertEquals("Hello Hi-Res", loadedLyrics[0].text)
    }

    @Test
    fun `parse real minimal WAV extracts exact 48kHz 24-bit and bitrate`() {
        val wavFile = tempFolder.newFile("studio_master.wav")
        val wavBytes = buildMinimalWav(
            sampleRateHz = 48_000,
            bitsPerSample = 24,
            channels = 2
        )
        wavFile.writeBytes(wavBytes)

        val parsed = AudioMetadataParser.parse(wavFile.absolutePath, "wav")

        assertEquals(AudioFormatType.WAV, parsed.format)
        assertEquals(48_000, parsed.sampleRateHz)
        assertEquals(24, parsed.bitDepth)
        assertEquals(2304, parsed.bitrateKbps)
    }

    @Test
    fun `parseReplayGainDb and calculateReplayGainVolumeMultiplier handle attenuation and clipping prevention`() {
        assertEquals(-6.0f, AudioMetadataParser.parseReplayGainDb("-6.0 dB")!!, 0.001f)
        assertEquals(2.5f, AudioMetadataParser.parseReplayGainDb("+2.50 dB")!!, 0.001f)
        assertEquals(-3.25f, AudioMetadataParser.parseReplayGainDb("-3,25 db")!!, 0.001f)
        assertNull(AudioMetadataParser.parseReplayGainDb(null))
        assertNull(AudioMetadataParser.parseReplayGainDb("invalid"))
        assertNull(AudioMetadataParser.parseReplayGainDb("-99.0 dB")) // out of [-60, 60]

        val multMinus6 = AudioMetadataParser.calculateReplayGainVolumeMultiplier(-6.0f)
        assertEquals(0.5011872f, multMinus6, 0.002f)

        // Positive gain must be clamped to <= 1.0f to prevent digital clipping
        val multPlus12 = AudioMetadataParser.calculateReplayGainVolumeMultiplier(12.0f)
        assertTrue("Positive ReplayGain must be clamped <= 1.0f, got $multPlus12", multPlus12 <= 1.0f)
        assertEquals(1.0f, multPlus12, 0.0001f)

        // Null gain returns unity gain 1.0f
        assertEquals(1.0f, AudioMetadataParser.calculateReplayGainVolumeMultiplier(null), 0.0001f)
    }

    @Test
    fun `LyricsLoader parseLrc handles standard timestamps multi-timestamp offset and plain unsynced lyrics`() {
        val lrc = """
            [ti:Test Song]
            [ar:Test Artist]
            [offset:500]
            [00:12.50]Line 1
            [00:10.00][01:00.00]Chorus
        """.trimIndent()

        val lines = LyricsLoader.parseLrc(lrc)
        assertEquals(3, lines.size)

        // Sorted chronologically with +500ms offset applied
        assertEquals(10_500L, lines[0].timeMs)
        assertEquals("Chorus", lines[0].text)

        assertEquals(13_000L, lines[1].timeMs)
        assertEquals("Line 1", lines[1].text)

        assertEquals(60_500L, lines[2].timeMs)
        assertEquals("Chorus", lines[2].text)

        // Plain unsynchronized lyrics return timeMs == -1L
        val plain = LyricsLoader.parseLrc("First plain line\n\nSecond plain line")
        assertEquals(2, plain.size)
        assertEquals(-1L, plain[0].timeMs)
        assertEquals("First plain line", plain[0].text)
        assertEquals(-1L, plain[1].timeMs)
        assertEquals("Second plain line", plain[1].text)
    }

    @Test
    fun `LyricsLoader loads sidecar lrc file and returns empty when no lyrics exist`() {
        val dir = tempFolder.newFolder("album_dir")
        val songFile = File(dir, "track01.mp3").apply { writeBytes(ByteArray(32)) }
        val sidecarLrc = File(dir, "track01.lrc").apply {
            writeText("[00:01.00]Xin chào Việt Nam\n[00:04.25]Âm nhạc Hi-Res", StandardCharsets.UTF_8)
        }
        assertTrue(sidecarLrc.exists())

        val loaded = LyricsLoader.loadLyrics(songFile.absolutePath, storedLyrics = null)
        assertEquals(2, loaded.size)
        assertEquals(1_000L, loaded[0].timeMs)
        assertEquals("Xin chào Việt Nam", loaded[0].text)
        assertEquals(4_250L, loaded[1].timeMs)
        assertEquals("Âm nhạc Hi-Res", loaded[1].text)

        // File with no stored lyrics, no sidecar, and no embedded lyrics returns empty list
        val emptySongFile = File(dir, "instrumental.mp3").apply { writeBytes(ByteArray(32)) }
        val emptyResult = LyricsLoader.loadLyrics(emptySongFile.absolutePath, storedLyrics = null)
        assertTrue("Expected empty lyrics list when none exist", emptyResult.isEmpty())
    }

    // --- Binary test fixture builders ---

    private fun buildMinimalFlac(
        sampleRateHz: Int,
        bitsPerSample: Int,
        channels: Int,
        totalSamples: Long,
        comments: List<String>,
        audioPayloadBytes: ByteArray
    ): ByteArray {
        val out = ByteArrayOutputStream()
        // Magic "fLaC"
        out.write("fLaC".toByteArray(StandardCharsets.US_ASCII))

        // Block 0: STREAMINFO (isLast = false -> 0x00, length = 34)
        out.write(0x00)
        out.write(0x00)
        out.write(0x00)
        out.write(34)

        val streamInfo = ByteArray(34)
        val channelsMinus1 = (channels - 1) and 0x07
        val bpsMinus1 = (bitsPerSample - 1) and 0x1F

        streamInfo[10] = ((sampleRateHz ushr 12) and 0xFF).toByte()
        streamInfo[11] = ((sampleRateHz ushr 4) and 0xFF).toByte()
        streamInfo[12] = (
            ((sampleRateHz and 0x0F) shl 4) or
                (channelsMinus1 shl 1) or
                ((bpsMinus1 ushr 4) and 0x01)
            ).toByte()
        streamInfo[13] = (
            ((bpsMinus1 and 0x0F) shl 4) or
                ((totalSamples ushr 32) and 0x0FL).toInt()
            ).toByte()
        streamInfo[14] = ((totalSamples ushr 24) and 0xFFL).toInt().toByte()
        streamInfo[15] = ((totalSamples ushr 16) and 0xFFL).toInt().toByte()
        streamInfo[16] = ((totalSamples ushr 8) and 0xFFL).toInt().toByte()
        streamInfo[17] = (totalSamples and 0xFFL).toInt().toByte()
        out.write(streamInfo)

        // Block 4: VORBIS_COMMENT (isLast = true -> 0x80 | 4 = 0x84)
        val vcOut = ByteArrayOutputStream()
        val vendor = "MeoTestEncoder".toByteArray(StandardCharsets.UTF_8)
        writeInt32LE(vcOut, vendor.size)
        vcOut.write(vendor)
        writeInt32LE(vcOut, comments.size)
        for (comment in comments) {
            val cBytes = comment.toByteArray(StandardCharsets.UTF_8)
            writeInt32LE(vcOut, cBytes.size)
            vcOut.write(cBytes)
        }
        val vcBytes = vcOut.toByteArray()
        out.write(0x84)
        out.write((vcBytes.size ushr 16) and 0xFF)
        out.write((vcBytes.size ushr 8) and 0xFF)
        out.write(vcBytes.size and 0xFF)
        out.write(vcBytes)

        // Audio payload bytes so average bitrate is computed accurately
        out.write(audioPayloadBytes)
        return out.toByteArray()
    }

    private fun buildMinimalWav(
        sampleRateHz: Int,
        bitsPerSample: Int,
        channels: Int
    ): ByteArray {
        val out = ByteArrayOutputStream()
        val blockAlign = channels * (bitsPerSample / 8)
        val byteRate = sampleRateHz * blockAlign
        val dataSize = 0
        val riffChunkSize = 4 + (8 + 16) + (8 + dataSize)

        out.write("RIFF".toByteArray(StandardCharsets.US_ASCII))
        writeInt32LE(out, riffChunkSize)
        out.write("WAVE".toByteArray(StandardCharsets.US_ASCII))

        // fmt chunk
        out.write("fmt ".toByteArray(StandardCharsets.US_ASCII))
        writeInt32LE(out, 16) // PCM fmt chunk size
        writeInt16LE(out, 1) // AudioFormat = 1 (PCM)
        writeInt16LE(out, channels)
        writeInt32LE(out, sampleRateHz)
        writeInt32LE(out, byteRate)
        writeInt16LE(out, blockAlign)
        writeInt16LE(out, bitsPerSample)

        // data chunk
        out.write("data".toByteArray(StandardCharsets.US_ASCII))
        writeInt32LE(out, dataSize)
        return out.toByteArray()
    }

    private fun writeInt16LE(out: ByteArrayOutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value ushr 8) and 0xFF)
    }

    private fun writeInt32LE(out: ByteArrayOutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value ushr 8) and 0xFF)
        out.write((value ushr 16) and 0xFF)
        out.write((value ushr 24) and 0xFF)
    }
}
