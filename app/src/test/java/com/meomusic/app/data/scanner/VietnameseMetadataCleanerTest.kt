package com.meomusic.app.data.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset

class VietnameseMetadataCleanerTest {

    @Test
    fun `clean UTF-8 Vietnamese metadata remains unchanged`() {
        val title = "Hãy Trao Cho Anh (feat. Snoop Dogg)"
        val artist = "Sơn Tùng M-TP"

        assertFalse(VietnameseMetadataCleaner.hasCjkOrMojibake(title))
        assertFalse(VietnameseMetadataCleaner.hasCjkOrMojibake(artist))

        assertEquals(title, VietnameseMetadataCleaner.cleanMetadata(title, isArtist = false))
        assertEquals(artist, VietnameseMetadataCleaner.cleanMetadata(artist, isArtist = true))
    }

    @Test
    fun `unknown and null tags fall back cleanly to filename parsing`() {
        val dottedPath = "/storage/emulated/0/Music/01. Sơn Tùng M-TP - Lạc Trôi [Official MV].flac"
        assertEquals(
            "Sơn Tùng M-TP",
            VietnameseMetadataCleaner.cleanMetadata("<unknown>", filePath = dottedPath, isArtist = true)
        )
        assertEquals(
            "Lạc Trôi",
            VietnameseMetadataCleaner.cleanMetadata(null, filePath = dottedPath, isArtist = false)
        )

        val dashPath = "/storage/emulated/0/Music/01 - Sơn Tùng M-TP - Lạc Trôi [Official MV].flac"
        val dashTitle = VietnameseMetadataCleaner.cleanMetadata("<unknown>", filePath = dashPath, isArtist = false)
        val dashArtist = VietnameseMetadataCleaner.cleanMetadata(null, filePath = dashPath, isArtist = true)
        assertEquals("Lạc Trôi", dashTitle)
        assertTrue("Artist fallback should extract Sơn Tùng M-TP, got: $dashArtist", dashArtist.contains("Sơn Tùng M-TP"))

        val simplePath = "/storage/emulated/0/Music/Mỹ Tâm - Đừng Hỏi Em (Official Video).mp3"
        assertEquals(
            "Mỹ Tâm",
            VietnameseMetadataCleaner.cleanMetadata("  ", filePath = simplePath, isArtist = true)
        )
        assertEquals(
            "Đừng Hỏi Em",
            VietnameseMetadataCleaner.cleanMetadata("", filePath = simplePath, isArtist = false)
        )
    }

    @Test
    fun `missing both metadata and filePath returns default Vietnamese placeholders`() {
        assertEquals("Nghệ sĩ chưa rõ", VietnameseMetadataCleaner.cleanMetadata(null, null, isArtist = true))
        assertEquals("Bài hát không tên", VietnameseMetadataCleaner.cleanMetadata("<unknown>", "", isArtist = false))
    }

    @Test
    fun `mojibake detection and recovery repairs UTF-8 misdecoded as ISO-8859-1 or Windows-1252`() {
        val original = "Lạc Trôi"
        val utf8Bytes = original.toByteArray(Charsets.UTF_8)
        val cp1252Mojibake = String(utf8Bytes, Charset.forName("windows-1252"))

        assertTrue("Mojibake should be detected: $cp1252Mojibake", VietnameseMetadataCleaner.hasCjkOrMojibake(cp1252Mojibake))
        val recovered = VietnameseMetadataCleaner.cleanMetadata(cp1252Mojibake, isArtist = false)
        assertEquals(original, recovered)
    }

    @Test
    fun `CJK mojibake from UTF-8 decoded as GBK is detected and recovered`() {
        val original = "Sơn Tùng"
        val utf8Bytes = original.toByteArray(Charsets.UTF_8)
        val gbkMojibake = String(utf8Bytes, Charset.forName("GBK"))

        assertTrue("GBK mojibake should be detected: $gbkMojibake", VietnameseMetadataCleaner.hasCjkOrMojibake(gbkMojibake))
        val recovered = VietnameseMetadataCleaner.cleanMetadata(
            gbkMojibake,
            filePath = "/storage/Music/Sơn Tùng - Nơi Này Có Anh.flac",
            isArtist = true
        )
        assertFalse("Recovered text should not contain mojibake: $recovered", VietnameseMetadataCleaner.hasCjkOrMojibake(recovered))
        assertEquals("Sơn Tùng", recovered)
    }
}
