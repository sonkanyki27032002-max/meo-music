package com.meomusic.app.playback.audiophile

import android.media.AudioFormat
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.os.Build
import com.meomusic.app.data.model.AudioFormatType
import java.io.File
import java.io.RandomAccessFile
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import kotlin.math.pow

/**
 * Real binary header and Android media metadata parser for local audio files.
 * Parses FLAC (STREAMINFO + VORBIS_COMMENT), WAV (RIFF/WAVE fmt), DSF (DSD fmt), and ID3v2
 * (TXXX ReplayGain, TPE2 AlbumArtist, TCON Genre, USLT Embedded Lyrics) directly from disk,
 * falling back to [MediaExtractor] and [MediaMetadataRetriever] where available.
 *
 * Never fabricates bit depth or sample rate: if a lossy codec (MP3/AAC/OGG/M4A) has no fixed
 * bit depth or metadata cannot be verified, leaves bitDepth = 0.
 */
object AudioMetadataParser {

    data class ParsedAudioMetadata(
        val format: AudioFormatType,
        val sampleRateHz: Int,
        val bitDepth: Int,
        val bitrateKbps: Int,
        val genre: String,
        val albumArtist: String,
        val replayGainTrackDb: Float?,
        val replayGainAlbumDb: Float?,
        val embeddedLyrics: String?
    )

    private class MutableMetadata(
        var format: AudioFormatType,
        var sampleRateHz: Int = 0,
        var bitDepth: Int = 0,
        var bitrateKbps: Int = 0,
        var genre: String = "",
        var albumArtist: String = "",
        var replayGainTrackDb: Float? = null,
        var replayGainAlbumDb: Float? = null,
        var embeddedLyrics: String? = null
    ) {
        fun toParsed(): ParsedAudioMetadata = ParsedAudioMetadata(
            format = format,
            sampleRateHz = sampleRateHz.coerceAtLeast(0),
            bitDepth = bitDepth.coerceAtLeast(0),
            bitrateKbps = bitrateKbps.coerceAtLeast(0),
            genre = genre.trim(),
            albumArtist = albumArtist.trim(),
            replayGainTrackDb = replayGainTrackDb,
            replayGainAlbumDb = replayGainAlbumDb,
            embeddedLyrics = embeddedLyrics?.takeIf { it.isNotBlank() }
        )
    }

    fun parse(path: String, extension: String): ParsedAudioMetadata {
        val extLower = extension.lowercase().trimStart('.')
        val meta = MutableMetadata(format = formatFromExtension(extLower))

        val file = if (path.isNotBlank() && !path.startsWith("content://")) File(path) else null
        if (file != null && file.exists() && file.isFile && file.canRead() && file.length() > 12L) {
            runCatching {
                RandomAccessFile(file, "r").use { raf ->
                    parseBinaryHeaders(raf, file.length(), meta)
                }
            }
        }

        // Fallbacks via Android MediaExtractor & MediaMetadataRetriever for missing fields
        if (path.isNotBlank() && (meta.sampleRateHz == 0 || meta.bitrateKbps == 0 ||
                (isLosslessFormat(meta.format) && meta.bitDepth == 0) ||
                meta.format == AudioFormatType.M4A)
        ) {
            fillFromMediaExtractor(path, meta)
        }

        if (path.isNotBlank() && (meta.sampleRateHz == 0 || meta.bitrateKbps == 0 ||
                meta.genre.isBlank() || meta.albumArtist.isBlank() ||
                (isLosslessFormat(meta.format) && meta.bitDepth == 0))
        ) {
            fillFromMediaMetadataRetriever(path, meta)
        }

        // Lossy codecs (MP3/AAC/OGG/M4A-AAC) have no fixed source bit depth; never fake 16/24-bit
        if (!isLosslessFormat(meta.format)) {
            meta.bitDepth = 0
        }

        return meta.toParsed()
    }

    fun parseReplayGainDb(raw: String?): Float? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim()
            .replace("dB", "", ignoreCase = true)
            .replace("db", "", ignoreCase = true)
            .replace(',', '.')
            .trim()
        val match = REPLAYGAIN_NUMBER_REGEX.find(cleaned) ?: return null
        val value = match.value.toFloatOrNull() ?: return null
        if (!value.isFinite() || value < -60f || value > 60f) return null
        return value
    }

    fun calculateReplayGainVolumeMultiplier(gainDb: Float?): Float {
        if (gainDb == null || !gainDb.isFinite()) return 1.0f
        return 10f.pow(gainDb / 20f).coerceIn(0.1f, 1.0f)
    }

    private fun formatFromExtension(ext: String): AudioFormatType = when (ext) {
        "flac" -> AudioFormatType.FLAC
        "dsf", "dff", "dsd" -> AudioFormatType.DSD
        "wav", "wave" -> AudioFormatType.WAV
        "alac" -> AudioFormatType.ALAC
        "m4a" -> AudioFormatType.M4A
        "aac" -> AudioFormatType.AAC
        "ogg", "opus" -> AudioFormatType.OGG
        "mp3" -> AudioFormatType.MP3
        else -> AudioFormatType.MP3
    }

    private fun isLosslessFormat(format: AudioFormatType): Boolean = when (format) {
        AudioFormatType.FLAC, AudioFormatType.WAV, AudioFormatType.ALAC, AudioFormatType.DSD -> true
        else -> false
    }

    private fun parseBinaryHeaders(raf: RandomAccessFile, fileLength: Long, meta: MutableMetadata) {
        val header = ByteArray(12)
        if (raf.read(header) < 12) return

        // Check for leading ID3v2 tag (common on MP3, AIFF, and some tagged FLAC files)
        var offsetAfterId3 = 0L
        if (header[0] == 'I'.code.toByte() && header[1] == 'D'.code.toByte() && header[2] == '3'.code.toByte()) {
            offsetAfterId3 = parseId3v2(raf, fileLength, meta)
        }

        // Check magic at start (or immediately after ID3v2 tag)
        val magicOffset = if (offsetAfterId3 > 0L && offsetAfterId3 + 4L <= fileLength) offsetAfterId3 else 0L
        val magic = ByteArray(12)
        raf.seek(magicOffset)
        val magicRead = raf.read(magic)
        if (magicRead < 4) return

        when {
            magic[0] == 'f'.code.toByte() && magic[1] == 'L'.code.toByte() &&
                magic[2] == 'a'.code.toByte() && magic[3] == 'C'.code.toByte() -> {
                meta.format = AudioFormatType.FLAC
                parseFlacBlocks(raf, magicOffset + 4L, fileLength, meta)
            }
            magicRead >= 12 &&
                magic[0] == 'R'.code.toByte() && magic[1] == 'I'.code.toByte() &&
                magic[2] == 'F'.code.toByte() && magic[3] == 'F'.code.toByte() &&
                magic[8] == 'W'.code.toByte() && magic[9] == 'A'.code.toByte() &&
                magic[10] == 'V'.code.toByte() && magic[11] == 'E'.code.toByte() -> {
                meta.format = AudioFormatType.WAV
                parseWavChunks(raf, magicOffset + 12L, fileLength, meta)
            }
            magic[0] == 'D'.code.toByte() && magic[1] == 'S'.code.toByte() &&
                magic[2] == 'D'.code.toByte() && magic[3] == ' '.code.toByte() -> {
                meta.format = AudioFormatType.DSD
                parseDsfHeader(raf, magicOffset, fileLength, meta)
            }
        }
    }

    /**
     * Parses FLAC metadata blocks starting right after the 4-byte "fLaC" marker:
     * - Type 0 (STREAMINFO): exact 20-bit sampleRateHz, 5-bit bitsPerSample, 36-bit totalSamples.
     * - Type 4 (VORBIS_COMMENT): REPLAYGAIN_TRACK_GAIN, REPLAYGAIN_ALBUM_GAIN, ALBUMARTIST, GENRE, LYRICS.
     */
    private fun parseFlacBlocks(
        raf: RandomAccessFile,
        startPos: Long,
        fileLength: Long,
        meta: MutableMetadata
    ) {
        var pos = startPos
        val blockHeader = ByteArray(4)
        var totalSamples = 0L
        var audioDataStartPos = startPos
        var blockGuard = 0

        while (pos + 4L <= fileLength && blockGuard < 128) {
            blockGuard++
            raf.seek(pos)
            if (raf.read(blockHeader) < 4) break

            val isLast = (blockHeader[0].toInt() and 0x80) != 0
            val blockType = blockHeader[0].toInt() and 0x7F
            val blockLength = ((blockHeader[1].toInt() and 0xFF) shl 16) or
                ((blockHeader[2].toInt() and 0xFF) shl 8) or
                (blockHeader[3].toInt() and 0xFF)

            val dataStart = pos + 4L
            val nextPos = dataStart + blockLength
            if (nextPos > fileLength || blockLength < 0) break

            when (blockType) {
                0 -> { // STREAMINFO (34 bytes)
                    if (blockLength >= 34) {
                        val info = ByteArray(34)
                        raf.seek(dataStart)
                        if (raf.read(info) == 34) {
                            val b10 = info[10].toInt() and 0xFF
                            val b11 = info[11].toInt() and 0xFF
                            val b12 = info[12].toInt() and 0xFF
                            val b13 = info[13].toInt() and 0xFF
                            val b14 = info[14].toInt() and 0xFF
                            val b15 = info[15].toInt() and 0xFF
                            val b16 = info[16].toInt() and 0xFF
                            val b17 = info[17].toInt() and 0xFF

                            val sr = (b10 shl 12) or (b11 shl 4) or (b12 ushr 4)
                            val bps = (((b12 and 0x01) shl 4) or (b13 ushr 4)) + 1
                            totalSamples = ((b13.toLong() and 0x0F) shl 32) or
                                (b14.toLong() shl 24) or
                                (b15.toLong() shl 16) or
                                (b16.toLong() shl 8) or
                                b17.toLong()

                            if (sr > 0) meta.sampleRateHz = sr
                            if (bps in 4..32) meta.bitDepth = bps
                        }
                    }
                }
                4 -> { // VORBIS_COMMENT
                    if (blockLength in 8..MAX_COMMENT_BLOCK_BYTES) {
                        val commentBytes = ByteArray(blockLength)
                        raf.seek(dataStart)
                        if (raf.read(commentBytes) == blockLength) {
                            parseVorbisCommentBlock(commentBytes, meta)
                        }
                    }
                }
            }

            pos = nextPos
            audioDataStartPos = nextPos
            if (isLast) break
        }

        // Compute exact average FLAC bitrate from STREAMINFO totalSamples & audio payload size
        if (meta.bitrateKbps == 0 && meta.sampleRateHz > 0 && totalSamples > 0L) {
            val audioBytes = (fileLength - audioDataStartPos).coerceAtLeast(0L)
            val durationSec = totalSamples.toDouble() / meta.sampleRateHz.toDouble()
            if (durationSec > 0.0 && audioBytes > 0L) {
                meta.bitrateKbps = ((audioBytes * 8.0) / durationSec / 1000.0).toInt()
            }
        }
    }

    private fun parseVorbisCommentBlock(data: ByteArray, meta: MutableMetadata) {
        if (data.size < 8) return
        var offset = 0
        val vendorLen = readInt32LE(data, offset)
        offset += 4
        if (vendorLen < 0 || offset + vendorLen + 4 > data.size) return
        offset += vendorLen

        val commentCount = readInt32LE(data, offset)
        offset += 4
        if (commentCount <= 0) return

        val safeCount = commentCount.coerceAtMost(4096)
        for (i in 0 until safeCount) {
            if (offset + 4 > data.size) break
            val len = readInt32LE(data, offset)
            offset += 4
            if (len < 0 || offset + len > data.size) break

            val entry = String(data, offset, len, StandardCharsets.UTF_8)
            offset += len

            val eqIdx = entry.indexOf('=')
            if (eqIdx <= 0 || eqIdx >= entry.length - 1) continue

            val key = entry.substring(0, eqIdx).trim().uppercase()
            val value = entry.substring(eqIdx + 1).trim()
            if (value.isEmpty()) continue

            when (key) {
                "REPLAYGAIN_TRACK_GAIN" -> {
                    if (meta.replayGainTrackDb == null) {
                        meta.replayGainTrackDb = parseReplayGainDb(value)
                    }
                }
                "REPLAYGAIN_ALBUM_GAIN" -> {
                    if (meta.replayGainAlbumDb == null) {
                        meta.replayGainAlbumDb = parseReplayGainDb(value)
                    }
                }
                "ALBUMARTIST", "ALBUM ARTIST" -> {
                    if (meta.albumArtist.isBlank()) meta.albumArtist = value
                }
                "GENRE" -> {
                    if (meta.genre.isBlank()) meta.genre = value
                }
                "LYRICS", "UNSYNCEDLYRICS", "SYNCEDLYRICS" -> {
                    if (meta.embeddedLyrics.isNullOrBlank()) meta.embeddedLyrics = value
                }
            }
        }
    }

    /**
     * Parses RIFF/WAVE chunks looking for the "fmt " chunk for exact sampleRateHz,
     * bitsPerSample, and byteRate-derived bitrateKbps.
     */
    private fun parseWavChunks(
        raf: RandomAccessFile,
        startPos: Long,
        fileLength: Long,
        meta: MutableMetadata
    ) {
        var pos = startPos
        val chunkHeader = ByteArray(8)
        var chunkGuard = 0

        while (pos + 8L <= fileLength && chunkGuard < 64) {
            chunkGuard++
            raf.seek(pos)
            if (raf.read(chunkHeader) < 8) break

            val chunkId = String(chunkHeader, 0, 4, StandardCharsets.US_ASCII)
            val chunkSize = readUInt32LE(chunkHeader, 4)
            val dataStart = pos + 8L

            if (chunkId == "fmt " && chunkSize >= 16L && dataStart + 16L <= fileLength) {
                val readLen = chunkSize.coerceAtMost(40L).toInt()
                val fmt = ByteArray(readLen)
                raf.seek(dataStart)
                if (raf.read(fmt) >= 16) {
                    val audioFormat = readUInt16LE(fmt, 0)
                    val sampleRate = readInt32LE(fmt, 4)
                    val byteRate = readInt32LE(fmt, 8)
                    val bitsPerSample = readUInt16LE(fmt, 14)

                    if (sampleRate > 0) meta.sampleRateHz = sampleRate
                    if (byteRate > 0) meta.bitrateKbps = ((byteRate.toLong() * 8L) / 1000L).toInt()

                    var resolvedBits = bitsPerSample
                    if (audioFormat == 0xFFFE && readLen >= 20) {
                        val validBits = readUInt16LE(fmt, 18)
                        if (validBits in 8..32) resolvedBits = validBits
                    }
                    if (resolvedBits in 8..64) meta.bitDepth = resolvedBits
                }
                break
            }

            // RIFF chunks are word-aligned (padded by 1 byte if chunkSize is odd)
            val paddedSize = chunkSize + (chunkSize and 1L)
            if (paddedSize <= 0L) break
            pos = dataStart + paddedSize
        }
    }

    /**
     * Parses Sony DSF (DSD Stream File) header: "DSD " chunk (28 bytes) followed by "fmt " chunk.
     */
    private fun parseDsfHeader(
        raf: RandomAccessFile,
        startPos: Long,
        fileLength: Long,
        meta: MutableMetadata
    ) {
        if (startPos + 80L > fileLength) return
        val fmtChunk = ByteArray(52)
        raf.seek(startPos + 28L)
        if (raf.read(fmtChunk) < 40) return
        if (String(fmtChunk, 0, 4, StandardCharsets.US_ASCII) != "fmt ") return

        val channels = readInt32LE(fmtChunk, 24)
        val sampleRate = readInt32LE(fmtChunk, 28)
        val bitsPerSample = readInt32LE(fmtChunk, 32)

        if (sampleRate > 0) meta.sampleRateHz = sampleRate
        if (bitsPerSample in 1..32) meta.bitDepth = bitsPerSample
        if (sampleRate > 0 && channels > 0 && bitsPerSample > 0) {
            meta.bitrateKbps = ((sampleRate.toLong() * channels * bitsPerSample) / 1000L).toInt()
        }
    }

    /**
     * Parses ID3v2.3 / ID3v2.4 frames (TXXX ReplayGain, TPE2 AlbumArtist, TCON Genre, USLT Lyrics)
     * while skipping large binary frames like APIC without loading them into memory.
     * Returns the byte offset immediately after the ID3v2 tag.
     */
    private fun parseId3v2(
        raf: RandomAccessFile,
        fileLength: Long,
        meta: MutableMetadata
    ): Long {
        val header = ByteArray(10)
        raf.seek(0L)
        if (raf.read(header) < 10) return 0L

        val majorVersion = header[3].toInt() and 0xFF
        val flags = header[5].toInt() and 0xFF
        val tagSize = readSynchsafeInt(header, 6)
        val tagEnd = (10L + tagSize).coerceAtMost(fileLength)

        if (majorVersion !in 3..4 || tagSize <= 0) return tagEnd

        var pos = 10L
        // Skip extended header if present (bit 6)
        if ((flags and 0x40) != 0 && pos + 4L <= tagEnd) {
            val extBuf = ByteArray(4)
            raf.seek(pos)
            if (raf.read(extBuf) == 4) {
                val extSize = if (majorVersion == 4) readSynchsafeInt(extBuf, 0) else readInt32BE(extBuf, 0)
                pos += if (majorVersion == 4) extSize.toLong() else (extSize.toLong() + 4L)
            }
        }

        val frameHeader = ByteArray(10)
        var frameGuard = 0
        while (pos + 10L <= tagEnd && frameGuard < 256) {
            frameGuard++
            raf.seek(pos)
            if (raf.read(frameHeader) < 10) break

            // Padding reached
            if (frameHeader[0].toInt() == 0 && frameHeader[1].toInt() == 0 &&
                frameHeader[2].toInt() == 0 && frameHeader[3].toInt() == 0
            ) {
                break
            }

            val frameId = String(frameHeader, 0, 4, StandardCharsets.US_ASCII)
            val frameSize = if (majorVersion == 4) {
                readSynchsafeInt(frameHeader, 4)
            } else {
                readInt32BE(frameHeader, 4)
            }

            val payloadStart = pos + 10L
            if (frameSize <= 0 || payloadStart + frameSize > tagEnd) break

            val isInteresting = frameId == "TXXX" || frameId == "TPE2" || frameId == "TCON" || frameId == "USLT"
            if (isInteresting && frameSize <= MAX_ID3_FRAME_BYTES) {
                val payload = ByteArray(frameSize)
                raf.seek(payloadStart)
                if (raf.read(payload) == frameSize) {
                    handleId3Frame(frameId, payload, meta)
                }
            }

            pos = payloadStart + frameSize
        }

        return tagEnd
    }

    private fun handleId3Frame(frameId: String, payload: ByteArray, meta: MutableMetadata) {
        if (payload.size < 2) return
        val encoding = payload[0].toInt() and 0xFF

        when (frameId) {
            "TXXX" -> {
                val (description, valueStart) = readId3NullTerminatedString(payload, 1, encoding)
                if (valueStart < payload.size) {
                    val value = decodeId3String(payload, valueStart, payload.size - valueStart, encoding)
                    when (description.trim().uppercase()) {
                        "REPLAYGAIN_TRACK_GAIN" -> {
                            if (meta.replayGainTrackDb == null) {
                                meta.replayGainTrackDb = parseReplayGainDb(value)
                            }
                        }
                        "REPLAYGAIN_ALBUM_GAIN" -> {
                            if (meta.replayGainAlbumDb == null) {
                                meta.replayGainAlbumDb = parseReplayGainDb(value)
                            }
                        }
                    }
                }
            }
            "TPE2" -> {
                if (meta.albumArtist.isBlank()) {
                    val text = decodeId3String(payload, 1, payload.size - 1, encoding).trim()
                    if (text.isNotEmpty()) meta.albumArtist = text
                }
            }
            "TCON" -> {
                if (meta.genre.isBlank()) {
                    val raw = decodeId3String(payload, 1, payload.size - 1, encoding).trim()
                    val cleaned = raw.replace(Regex("^\\(\\d+\\)\\s*"), "").trim()
                    if (cleaned.isNotEmpty()) meta.genre = cleaned
                }
            }
            "USLT" -> {
                if (meta.embeddedLyrics.isNullOrBlank() && payload.size > 4) {
                    // payload[0] = encoding, payload[1..3] = 3-char language, then descriptor\0lyrics
                    val (_, lyricsStart) = readId3NullTerminatedString(payload, 4, encoding)
                    if (lyricsStart < payload.size) {
                        val lyrics = decodeId3String(payload, lyricsStart, payload.size - lyricsStart, encoding).trim()
                        if (lyrics.isNotEmpty()) meta.embeddedLyrics = lyrics
                    }
                }
            }
        }
    }

    private fun readId3NullTerminatedString(
        data: ByteArray,
        start: Int,
        encoding: Int
    ): Pair<String, Int> {
        val isUtf16 = encoding == 1 || encoding == 2
        if (isUtf16) {
            var i = start
            while (i + 1 < data.size) {
                if (data[i].toInt() == 0 && data[i + 1].toInt() == 0) {
                    val str = decodeId3String(data, start, i - start, encoding)
                    return str to (i + 2)
                }
                i += 2
            }
            return decodeId3String(data, start, data.size - start, encoding) to data.size
        } else {
            var i = start
            while (i < data.size) {
                if (data[i].toInt() == 0) {
                    val str = decodeId3String(data, start, i - start, encoding)
                    return str to (i + 1)
                }
                i++
            }
            return decodeId3String(data, start, data.size - start, encoding) to data.size
        }
    }

    private fun decodeId3String(data: ByteArray, offset: Int, length: Int, encoding: Int): String {
        if (length <= 0 || offset >= data.size) return ""
        val safeLen = length.coerceAtMost(data.size - offset)
        val charset: Charset = when (encoding) {
            0 -> StandardCharsets.ISO_8859_1
            1 -> StandardCharsets.UTF_16
            2 -> StandardCharsets.UTF_16BE
            3 -> StandardCharsets.UTF_8
            else -> StandardCharsets.UTF_8
        }
        return String(data, offset, safeLen, charset)
            .trimEnd('\u0000')
            .removePrefix("\uFEFF")
    }

    private fun fillFromMediaExtractor(path: String, meta: MutableMetadata) {
        val extractor = runCatching { MediaExtractor() }.getOrNull() ?: return
        try {
            extractor.setDataSource(path)
            for (i in 0 until extractor.trackCount) {
                val trackFormat = extractor.getTrackFormat(i)
                val mime = trackFormat.getString(MediaFormat.KEY_MIME) ?: continue
                if (!mime.startsWith("audio/")) continue

                if (mime.equals("audio/alac", ignoreCase = true)) {
                    meta.format = AudioFormatType.ALAC
                } else if (mime.equals("audio/flac", ignoreCase = true)) {
                    meta.format = AudioFormatType.FLAC
                }

                if (meta.sampleRateHz == 0 && trackFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                    val sr = trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    if (sr > 0) meta.sampleRateHz = sr
                }
                if (meta.bitrateKbps == 0 && trackFormat.containsKey(MediaFormat.KEY_BIT_RATE)) {
                    val br = trackFormat.getInteger(MediaFormat.KEY_BIT_RATE)
                    if (br > 0) meta.bitrateKbps = br / 1000
                }
                if (isLosslessFormat(meta.format) && meta.bitDepth == 0 &&
                    trackFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)
                ) {
                    val pcmEnc = trackFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                    val bits = pcmEncodingToBitDepth(pcmEnc)
                    if (bits > 0) meta.bitDepth = bits
                }
                break
            }
        } catch (_: Throwable) {
            // Gracefully ignore in unsupported environments or corrupt files
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun fillFromMediaMetadataRetriever(path: String, meta: MutableMetadata) {
        val retriever = runCatching { MediaMetadataRetriever() }.getOrNull() ?: return
        try {
            retriever.setDataSource(path)
            if (meta.sampleRateHz == 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val sr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull()
                if (sr != null && sr > 0) meta.sampleRateHz = sr
            }
            if (meta.bitrateKbps == 0) {
                val br = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull()
                if (br != null && br > 0) meta.bitrateKbps = br / 1000
            }
            if (isLosslessFormat(meta.format) && meta.bitDepth == 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val bps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITS_PER_SAMPLE)?.toIntOrNull()
                if (bps != null && bps in 1..64) meta.bitDepth = bps
            }
            if (meta.genre.isBlank()) {
                val genre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)?.trim()
                if (!genre.isNullOrBlank()) meta.genre = genre
            }
            if (meta.albumArtist.isBlank()) {
                val albumArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)?.trim()
                if (!albumArtist.isNullOrBlank()) meta.albumArtist = albumArtist
            }
        } catch (_: Throwable) {
            // Gracefully ignore
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun pcmEncodingToBitDepth(encoding: Int): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (encoding == AudioFormat.ENCODING_PCM_24BIT_PACKED) return 24
            if (encoding == AudioFormat.ENCODING_PCM_32BIT) return 32
        }
        return when (encoding) {
            AudioFormat.ENCODING_PCM_8BIT -> 8
            AudioFormat.ENCODING_PCM_16BIT -> 16
            AudioFormat.ENCODING_PCM_FLOAT -> 32
            else -> 0
        }
    }

    private fun readUInt16LE(buf: ByteArray, offset: Int): Int =
        (buf[offset].toInt() and 0xFF) or ((buf[offset + 1].toInt() and 0xFF) shl 8)

    private fun readInt32LE(buf: ByteArray, offset: Int): Int =
        (buf[offset].toInt() and 0xFF) or
            ((buf[offset + 1].toInt() and 0xFF) shl 8) or
            ((buf[offset + 2].toInt() and 0xFF) shl 16) or
            ((buf[offset + 3].toInt() and 0xFF) shl 24)

    private fun readUInt32LE(buf: ByteArray, offset: Int): Long =
        readInt32LE(buf, offset).toLong() and 0xFFFFFFFFL

    private fun readInt32BE(buf: ByteArray, offset: Int): Int =
        ((buf[offset].toInt() and 0xFF) shl 24) or
            ((buf[offset + 1].toInt() and 0xFF) shl 16) or
            ((buf[offset + 2].toInt() and 0xFF) shl 8) or
            (buf[offset + 3].toInt() and 0xFF)

    private fun readSynchsafeInt(buf: ByteArray, offset: Int): Int =
        ((buf[offset].toInt() and 0x7F) shl 21) or
            ((buf[offset + 1].toInt() and 0x7F) shl 14) or
            ((buf[offset + 2].toInt() and 0x7F) shl 7) or
            (buf[offset + 3].toInt() and 0x7F)

    private const val MAX_COMMENT_BLOCK_BYTES = 1_048_576 // 1 MB
    private const val MAX_ID3_FRAME_BYTES = 524_288 // 512 KB
    private val REPLAYGAIN_NUMBER_REGEX = Regex("[+-]?\\d+(?:\\.\\d+)?")
}
