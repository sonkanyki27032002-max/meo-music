package com.meomusic.app.data.scanner

import java.io.File
import java.nio.charset.Charset

object VietnameseMetadataCleaner {

    private val CANDIDATE_CHARSETS = listOf(
        "GB18030",
        "GBK",
        "GB2312",
        "windows-1252",
        "ISO-8859-1",
        "Big5"
    )

    /**
     * Checks if a string contains CJK ideographs (Chinese characters) or mojibake symbols.
     */
    fun hasCjkOrMojibake(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        return text.any { ch ->
            // CJK Unified Ideographs & Extension A
            ch in '\u4E00'..'\u9FFF' ||
            ch in '\u3400'..'\u4DBF' ||
            // Halfwidth and Fullwidth forms / Katakana mojibake (like ﾆ, ｡)
            ch in '\uFF61'..'\uFF9F' ||
            // Common Windows-1252 / UTF-8 double-encoding artifacts
            ch == 'Ã' || ch == 'Â' || ch == 'á' && text.contains("áº")
        }
    }

    /**
     * Automatically repairs Chinese / mojibake characters caused by decoding UTF-8 bytes as GBK/GB18030/CP1252.
     * Falls back to a clean filename if available.
     */
    fun cleanMetadata(rawText: String?, filePath: String? = null, isArtist: Boolean = false): String {
        if (rawText.isNullOrBlank() || rawText == "<unknown>") {
            return fallbackFromFileName(filePath, isArtist)
        }

        val trimmed = rawText.trim()
        if (!hasCjkOrMojibake(trimmed)) {
            return formatClean(trimmed)
        }

        // 1. Try reversing UTF-8 decoded as GBK / GB18030 / CP1252 / ISO-8859-1
        for (charsetStr in CANDIDATE_CHARSETS) {
            try {
                val cs = Charset.forName(charsetStr)
                val bytes = trimmed.toByteArray(cs)
                val recovered = String(bytes, Charsets.UTF_8).trim()

                // If recovered text has no CJK and no replacement character (\uFFFD), and is not empty
                val stillHasCjk = recovered.any { it in '\u4E00'..'\u9FFF' || it in '\u3400'..'\u4DBF' || it in '\uFF61'..'\uFF9F' }
                val hasReplacement = recovered.contains('\uFFFD')

                if (!stillHasCjk && !hasReplacement && recovered.length >= 2) {
                    return formatClean(recovered)
                }
            } catch (_: Exception) {}
        }

        // 2. Try character-by-character or token recovery if partial
        val partialClean = tryPartialClean(trimmed)
        if (!hasCjkOrMojibake(partialClean) && partialClean.isNotBlank()) {
            return formatClean(partialClean)
        }

        // 3. Fallback to file name if rawText still contains Chinese / mojibake
        val fromFile = fallbackFromFileName(filePath, isArtist)
        if (fromFile.isNotBlank() && !hasCjkOrMojibake(fromFile)) {
            return fromFile
        }

        // If all else fails, strip unprintable/corrupt symbols
        return formatClean(trimmed)
    }

    private fun tryPartialClean(input: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            if (ch in '\u4E00'..'\u9FFF' || ch in '\u3400'..'\u4DBF') {
                // Try converting this specific 1 or 2 character sequence via GBK -> UTF-8
                var converted = false
                for (len in listOf(2, 1)) {
                    if (i + len <= input.length) {
                        val sub = input.substring(i, i + len)
                        for (csName in listOf("GB18030", "GBK")) {
                            try {
                                val b = sub.toByteArray(Charset.forName(csName))
                                val s = String(b, Charsets.UTF_8)
                                if (!s.any { it in '\u4E00'..'\u9FFF' } && !s.contains('\uFFFD') && s.isNotBlank()) {
                                    sb.append(s)
                                    i += len
                                    converted = true
                                    break
                                }
                            } catch (_: Exception) {}
                        }
                        if (converted) break
                    }
                }
                if (!converted) {
                    i++
                }
            } else {
                sb.append(ch)
                i++
            }
        }
        return sb.toString()
    }

    private fun fallbackFromFileName(filePath: String?, isArtist: Boolean): String {
        if (filePath.isNullOrBlank()) return if (isArtist) "Nghệ sĩ chưa rõ" else "Bài hát không tên"
        return try {
            val fileName = File(filePath).nameWithoutExtension
            val cleaned = fileName
                .replace(Regex("\\[.*?\\]"), "") // Remove [Official MV], [Lyric Video], etc.
                .replace(Regex("\\(.*?Official.*?\\)", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\(.*?Video.*?\\)", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\(.*?Audio.*?\\)", RegexOption.IGNORE_CASE), "")
                .replace(Regex("^(?:\\d{1,3}\\.?\\s*|-+\\s*)"), "") // Remove leading "01. " or "01 - "
                .replace('_', ' ')
                .trim()

            if (cleaned.contains(" - ")) {
                val parts = cleaned.split(" - ", limit = 2)
                if (isArtist) parts[0].trim() else parts[1].trim()
            } else if (cleaned.contains(" | ")) {
                val parts = cleaned.split(" | ", limit = 2)
                if (isArtist) parts[0].trim() else parts[1].trim()
            } else {
                if (isArtist) "Nghệ sĩ chưa rõ" else cleaned
            }
        } catch (_: Exception) {
            if (isArtist) "Nghệ sĩ chưa rõ" else "Bài hát không tên"
        }
    }

    private fun formatClean(text: String): String {
        return text
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
