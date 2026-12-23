package com.meomusic.app.data.model

import java.util.Locale

enum class AudioFormatType(
    val label: String,
    val isHiRes: Boolean,
    val isLossless: Boolean = false
) {
    FLAC("FLAC", isHiRes = false, isLossless = true),
    DSD("DSD", isHiRes = true, isLossless = true),
    WAV("WAV", isHiRes = false, isLossless = true),
    ALAC("ALAC", isHiRes = false, isLossless = true),
    M4A("M4A", isHiRes = false, isLossless = false),
    AAC("AAC", isHiRes = false, isLossless = false),
    OGG("OGG", isHiRes = false, isLossless = false),
    MP3("MP3", isHiRes = false, isLossless = false)
}

enum class SongSortOrder(val label: String) {
    RECENTLY_ADDED("Mới thêm gần đây"),
    TITLE_A_Z("Tên bài hát (A-Z)"),
    ARTIST_A_Z("Nghệ sĩ (A-Z)"),
    ALBUM_A_Z("Album (A-Z)"),
    MOST_PLAYED("Nghe nhiều nhất"),
    DURATION_DESC("Thời lượng giảm dần")
}

enum class FavoriteSortOrder {
    RECENTLY_ADDED,
    MOST_PLAYED,
    TITLE_A_Z
}

enum class SmartFavoriteCategory(val emoji: String, val label: String) {
    LOVE("❤️", "Yêu thích"),
    VERY_GOOD("💛", "Rất thích"),
    WORKOUT("🔥", "Tập luyện"),
    SLEEP("🌙", "Ngủ sâu"),
    RELAX("💙", "Thư giãn")
}

data class LyricsLine(
    val timeMs: Long,
    val text: String,
    val translation: String = ""
)

fun formatSampleRate(sampleRateHz: Int): String {
    if (sampleRateHz <= 0) return ""
    if (sampleRateHz < 1000) return "$sampleRateHz Hz"
    val khz = sampleRateHz / 1000.0
    return when {
        sampleRateHz % 1000 == 0 -> "${sampleRateHz / 1000} kHz"
        sampleRateHz % 100 == 0 -> String.format(Locale.US, "%.1f kHz", khz)
        else -> String.format(Locale.US, "%.2f kHz", khz)
    }
}

data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val path: String,
    val artworkUri: String? = null,
    val format: AudioFormatType = AudioFormatType.MP3,
    val sampleRateHz: Int = 0,
    val bitDepth: Int = 0,
    val bitrateKbps: Int = 0,
    val isFavorite: Boolean = false,
    val playCount: Int = 0,
    val dateAdded: Long = System.currentTimeMillis(),
    val year: Int = 0,
    val genre: String = "",
    val isPinned: Boolean = false,
    val favoriteCategory: String = "LOVE",
    val albumArtist: String = "",
    val replayGainTrackDb: Float? = null,
    val replayGainAlbumDb: Float? = null,
    val lyricsText: String? = null
) {
    val qualityBadgeText: String
        get() = when {
            bitDepth > 0 && sampleRateHz > 0 ->
                "${format.label} • ${bitDepth}-bit / ${formatSampleRate(sampleRateHz)}"
            sampleRateHz > 0 ->
                "${format.label} • ${formatSampleRate(sampleRateHz)}"
            bitrateKbps > 0 ->
                "${format.label} • $bitrateKbps kbps"
            else -> format.label
        }

    val isHiRes: Boolean
        get() = (bitDepth >= 24 && sampleRateHz >= 44100) ||
            sampleRateHz >= 88200 ||
            format == AudioFormatType.DSD
}

data class Album(
    val id: Long,
    val title: String,
    val artist: String,
    val artworkUri: String? = null,
    val songCount: Int = 0,
    val year: Int = 0,
    val isHiRes: Boolean = false
)

data class Artist(
    val id: Long,
    val name: String,
    val artworkUri: String? = null,
    val songCount: Int = 0,
    val albumCount: Int = 0
)

data class GenreInfo(
    val name: String,
    val songCount: Int
)

data class Playlist(
    val id: Long,
    val name: String,
    val description: String = "",
    val artworkUri: String? = null,
    val songCount: Int = 0,
    val isAiGenerated: Boolean = false,
    val isFavoritePlaylist: Boolean = false,
    val songs: List<Song> = emptyList()
)

data class DashboardStats(
    val totalSongs: Int = 0,
    val totalFavorites: Int = 0,
    val totalPlaylists: Int = 0,
    val totalListeningHours: Float = 0.0f,
    val totalPlays: Int = 0
)

data class ArtistStat(
    val artist: String,
    val playCount: Int
)

data class WeeklyDayStat(
    val dayName: String,
    val hours: Float
)

data class DeviceAudioInfo(
    val connectedDeviceName: String = "Loa ngoài thiết bị",
    val deviceTypeLabel: String = "Internal Speaker",
    val isBluetooth: Boolean = false,
    val isUsbAudio: Boolean = false,
    val isWiredHeadset: Boolean = false,
    val supportedSampleRates: String = "Chưa xác định",
    val supportedEncodings: String = "PCM",
    val activeTrackCodec: String = "—",
    val activeSampleRateHz: Int = 0,
    val activeBitDepth: Int = 0,
    val activeBitrateKbps: Int = 0,
    val isTrackHiRes: Boolean = false
)

data class EqPreset(
    val id: String,
    val name: String,
    val bands: List<Float>,
    val isCustom: Boolean = false
) {
    companion object {
        val SONY_SIGNATURE = EqPreset(
            id = "sony_signature",
            name = "Sony Signature (WM1ZM2)",
            bands = listOf(3.5f, 2.5f, 1.0f, 0.0f, -0.5f, 0.5f, 1.5f, 2.0f, 3.0f, 2.5f)
        )
        val CLEAR_AUDIO = EqPreset(
            id = "clear_audio",
            name = "ClearAudio+ Dynamic",
            bands = listOf(4.0f, 3.0f, 1.5f, 0.0f, 0.0f, 1.0f, 2.5f, 3.0f, 3.5f, 4.0f)
        )
        val BASS_BOOST = EqPreset(
            id = "bass_boost",
            name = "Bass Boost Punch",
            bands = listOf(6.5f, 5.5f, 4.0f, 2.0f, 0.5f, 0.0f, 0.0f, 0.5f, 1.0f, 1.5f)
        )
        val VOCAL_BOOST = EqPreset(
            id = "vocal_boost",
            name = "Vocal Clarity",
            bands = listOf(-1.0f, -0.5f, 0.0f, 1.5f, 3.0f, 3.5f, 2.5f, 1.0f, 0.5f, 0.0f)
        )
        val FLAT = EqPreset(
            id = "flat",
            name = "Audiophile Pure Flat",
            bands = listOf(0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f)
        )
        val CLASSICAL = EqPreset(
            id = "classical",
            name = "Classical Concert Hall",
            bands = listOf(2.0f, 1.5f, 0.5f, 0.0f, -0.5f, 0.5f, 1.5f, 2.5f, 3.0f, 3.0f)
        )
        val JAZZ = EqPreset(
            id = "jazz",
            name = "Jazz Club Warmth",
            bands = listOf(3.0f, 2.0f, 1.0f, 1.5f, 0.0f, 0.5f, 1.0f, 2.0f, 2.5f, 2.0f)
        )
        val POP = EqPreset(
            id = "pop",
            name = "Modern Pop Dynamic",
            bands = listOf(2.5f, 3.5f, 2.0f, 0.5f, 0.0f, 1.0f, 2.0f, 3.0f, 3.5f, 3.0f)
        )
        val ROCK = EqPreset(
            id = "rock",
            name = "Rock Energy Drive",
            bands = listOf(5.0f, 4.0f, 2.5f, 0.5f, -0.5f, 1.0f, 3.0f, 4.0f, 4.5f, 4.0f)
        )

        val DEFAULT_PRESETS = listOf(
            SONY_SIGNATURE,
            CLEAR_AUDIO,
            BASS_BOOST,
            VOCAL_BOOST,
            CLASSICAL,
            JAZZ,
            POP,
            ROCK,
            FLAT
        )
    }
}

data class MusicWrappedData(
    val topArtist: String = "Chưa có dữ liệu",
    val topSong: String = "Chưa có dữ liệu",
    val topAlbum: String = "Chưa có dữ liệu",
    val topGenre: String = "Chưa có dữ liệu",
    val totalListeningHours: Float = 0f,
    val totalSongsPlayed: Int = 0,
    val topSongs: List<Song> = emptyList()
)

data class OutputDeviceProfile(
    val id: String,
    val name: String,
    val type: String,
    val dacChip: String,
    val maxSampleRate: String,
    val isRecommended: Boolean = false
) {
    companion object {
        val PROFILES = listOf(
            OutputDeviceProfile(
                id = "system_default",
                name = "Thiết bị phát hệ thống",
                type = "Android Audio Output",
                dacChip = "Theo phần cứng thiết bị",
                maxSampleRate = "Phát hiện tự động",
                isRecommended = false
            )
        )
    }
}

data class FolderItem(
    val name: String,
    val path: String,
    val songCount: Int,
    val isDirectory: Boolean = true
)
