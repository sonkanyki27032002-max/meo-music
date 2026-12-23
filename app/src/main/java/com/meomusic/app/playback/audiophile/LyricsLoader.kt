package com.meomusic.app.playback.audiophile

import com.meomusic.app.data.model.LyricsLine
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

/**
 * Loads real lyrics from stored text, sidecar `.lrc` files, or embedded audio tags
 * (ID3v2 USLT / Vorbis LYRICS). Never returns fake or placeholder lyrics.
 */
object LyricsLoader {

    private val TIMESTAMP_REGEX = Regex("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?]")
    private val OFFSET_REGEX = Regex("^\\[offset:([+-]?\\d+)]$", RegexOption.IGNORE_CASE)
    private val METADATA_TAG_REGEX = Regex("^\\[(?:ti|ar|al|au|by|re|ve|length|tool|id):[^]]*]$", RegexOption.IGNORE_CASE)
    private const val MAX_LRC_FILE_BYTES = 2 * 1024 * 1024L // 2 MB

    /**
     * Resolves lyrics with strict priority:
     * 1) Non-blank [storedLyrics]
     * 2) Sidecar `.lrc` file matching [songPath] basename
     * 3) Embedded lyrics inside the audio file via [AudioMetadataParser]
     * 4) Empty list if none found
     */
    fun loadLyrics(songPath: String, storedLyrics: String? = null): List<LyricsLine> {
        if (!storedLyrics.isNullOrBlank()) {
            val parsed = parseLrc(storedLyrics)
            if (parsed.isNotEmpty()) return parsed
        }

        if (songPath.isNotBlank() && !songPath.startsWith("content://")) {
            val sidecarText = readSidecarLrc(songPath)
            if (!sidecarText.isNullOrBlank()) {
                val parsed = parseLrc(sidecarText)
                if (parsed.isNotEmpty()) return parsed
            }

            val ext = songPath.substringAfterLast('.', "")
            val embedded = runCatching {
                AudioMetadataParser.parse(songPath, ext).embeddedLyrics
            }.getOrNull()
            if (!embedded.isNullOrBlank()) {
                val parsed = parseLrc(embedded)
                if (parsed.isNotEmpty()) return parsed
            }
        }

        return emptyList()
    }

    /**
     * Parses LRC synchronized lyrics (`[mm:ss.xx]`, `[mm:ss.xxx]`, `[mm:ss]`, multiple timestamps
     * per line, optional `[offset:ms]` tag) sorted chronologically by `timeMs`.
     * If no LRC timestamps are present, returns plain unsynchronized lines with `timeMs = -1L`.
     */
    fun parseLrc(rawText: String): List<LyricsLine> {
        val cleaned = rawText.removePrefix("\uFEFF")
        if (cleaned.isBlank()) return emptyList()

        val rawLines = cleaned.lineSequence().map { it.trim() }.toList()
        var offsetMs = 0L
        val syncedLines = mutableListOf<LyricsLine>()
        var hasAnyTimestamp = false

        for (line in rawLines) {
            if (line.isEmpty()) continue

            val offsetMatch = OFFSET_REGEX.matchEntire(line)
            if (offsetMatch != null) {
                offsetMs = offsetMatch.groupValues[1].toLongOrNull() ?: 0L
                continue
            }

            if (METADATA_TAG_REGEX.matches(line)) continue

            val matches = TIMESTAMP_REGEX.findAll(line).toList()
            if (matches.isNotEmpty()) {
                hasAnyTimestamp = true
                val lyricText = TIMESTAMP_REGEX.replace(line, "").trim()
                if (lyricText.isEmpty()) continue

                for (match in matches) {
                    val minutes = match.groupValues[1].toLongOrNull() ?: continue
                    val seconds = match.groupValues[2].toLongOrNull() ?: continue
                    val fracStr = match.groupValues[3]
                    val millis = parseFractionMillis(fracStr)
                    val totalMs = ((minutes * 60_000L) + (seconds * 1_000L) + millis + offsetMs)
                        .coerceAtLeast(0L)
                    syncedLines.add(LyricsLine(timeMs = totalMs, text = lyricText))
                }
            }
        }

        if (hasAnyTimestamp) {
            return syncedLines.sortedBy { it.timeMs }
        }

        // Plain unsynchronized lyrics fallback (timeMs = -1L signals unsynced lyrics to UI)
        return rawLines
            .filter { it.isNotEmpty() && !METADATA_TAG_REGEX.matches(it) && !OFFSET_REGEX.matches(it) }
            .map { LyricsLine(timeMs = -1L, text = it) }
    }

    private fun parseFractionMillis(frac: String): Long = when (frac.length) {
        0 -> 0L
        1 -> (frac.toLongOrNull() ?: 0L) * 100L
        2 -> (frac.toLongOrNull() ?: 0L) * 10L
        else -> frac.substring(0, 3).toLongOrNull() ?: 0L
    }

    private fun readSidecarLrc(songPath: String): String? {
        val audioFile = File(songPath)
        val parent = audioFile.parentFile ?: return null
        val baseName = audioFile.nameWithoutExtension
        if (baseName.isBlank()) return null

        val candidates = listOf(
            File(parent, "$baseName.lrc"),
            File(parent, "$baseName.LRC")
        )
        val lrcFile = candidates.firstOrNull {
            it.exists() && it.isFile && it.canRead() && it.length() in 1L..MAX_LRC_FILE_BYTES
        } ?: return null

        return runCatching {
            decodeTextBytes(lrcFile.readBytes())
        }.getOrNull()
    }

    private fun decodeTextBytes(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""

        // UTF-8 BOM
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            return String(bytes, 3, bytes.size - 3, StandardCharsets.UTF_8)
        }
        // UTF-16LE BOM
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16LE)
        }
        // UTF-16BE BOM
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16BE)
        }

        // Attempt strict UTF-8 first; fallback to Windows-1252 / ISO-8859-1 if non-UTF-8
        return try {
            val decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: Exception) {
            val fallbackCharset = runCatching { Charset.forName("Windows-1252") }
                .getOrDefault(StandardCharsets.ISO_8859_1)
            String(bytes, fallbackCharset)
        }
    }
}
