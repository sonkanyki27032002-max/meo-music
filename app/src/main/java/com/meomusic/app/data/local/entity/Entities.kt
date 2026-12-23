package com.meomusic.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.meomusic.app.data.model.AudioFormatType
import com.meomusic.app.data.model.Song

@Entity(
    tableName = "songs",
    indices = [
        Index(value = ["album"], name = "index_songs_album"),
        Index(value = ["artist"], name = "index_songs_artist"),
        Index(value = ["isFavorite"], name = "index_songs_isFavorite"),
        Index(value = ["genre"], name = "index_songs_genre")
    ]
)
data class SongEntity(
    @PrimaryKey val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val path: String,
    val artworkUri: String?,
    val format: String,
    val sampleRateHz: Int,
    val bitDepth: Int,
    val bitrateKbps: Int,
    val isFavorite: Boolean,
    val playCount: Int,
    val dateAdded: Long,
    val year: Int = 0,
    val genre: String = "",
    val isPinned: Boolean = false,
    val favoriteCategory: String = "LOVE",
    @ColumnInfo(defaultValue = "")
    val albumArtist: String = "",
    val replayGainTrackDb: Float? = null,
    val replayGainAlbumDb: Float? = null,
    val lyricsText: String? = null
) {
    fun toSong(): Song {
        val parsedFormat = runCatching { AudioFormatType.valueOf(format) }.getOrDefault(AudioFormatType.MP3)
        return Song(
            id = id,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            path = path,
            artworkUri = artworkUri,
            format = parsedFormat,
            sampleRateHz = sampleRateHz,
            bitDepth = bitDepth,
            bitrateKbps = bitrateKbps,
            isFavorite = isFavorite,
            playCount = playCount,
            dateAdded = dateAdded,
            year = year,
            genre = genre,
            isPinned = isPinned,
            favoriteCategory = favoriteCategory,
            albumArtist = albumArtist,
            replayGainTrackDb = replayGainTrackDb,
            replayGainAlbumDb = replayGainAlbumDb,
            lyricsText = lyricsText
        )
    }

    companion object {
        fun fromSong(song: Song) = SongEntity(
            id = song.id,
            title = song.title,
            artist = song.artist,
            album = song.album,
            durationMs = song.durationMs,
            path = song.path,
            artworkUri = song.artworkUri,
            format = song.format.name,
            sampleRateHz = song.sampleRateHz,
            bitDepth = song.bitDepth,
            bitrateKbps = song.bitrateKbps,
            isFavorite = song.isFavorite,
            playCount = song.playCount,
            dateAdded = song.dateAdded,
            year = song.year,
            genre = song.genre,
            isPinned = song.isPinned,
            favoriteCategory = song.favoriteCategory,
            albumArtist = song.albumArtist,
            replayGainTrackDb = song.replayGainTrackDb,
            replayGainAlbumDb = song.replayGainAlbumDb,
            lyricsText = song.lyricsText
        )
    }
}

@Entity(tableName = "playback_history")
data class PlaybackHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val songId: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val artworkUri: String?,
    val playedAt: Long
)

@Entity(tableName = "albums")
data class AlbumEntity(
    @PrimaryKey val id: Long,
    val title: String,
    val artist: String,
    val artworkUri: String?,
    val songCount: Int,
    val year: Int,
    val isHiRes: Boolean
)

@Entity(tableName = "artists")
data class ArtistEntity(
    @PrimaryKey val id: Long,
    val name: String,
    val artworkUri: String?,
    val songCount: Int,
    val albumCount: Int
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val artworkUri: String? = null,
    val songCount: Int = 0,
    val isAiGenerated: Boolean = false,
    val isFavoritePlaylist: Boolean = false
)

@Entity(
    tableName = "playlist_songs",
    indices = [
        Index(value = ["playlistId"], name = "index_playlist_songs_playlistId"),
        Index(value = ["songId"], name = "index_playlist_songs_songId")
    ]
)
data class PlaylistSongCrossRef(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val playlistId: Long,
    val songId: Long,
    val orderIndex: Int
)

@Entity(tableName = "eq_presets")
data class EqPresetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val bandsJson: String,
    val isCustom: Boolean
)
