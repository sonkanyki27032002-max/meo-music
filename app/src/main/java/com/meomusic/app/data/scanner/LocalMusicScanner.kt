package com.meomusic.app.data.scanner

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.meomusic.app.data.local.AppDatabase
import com.meomusic.app.data.local.entity.AlbumEntity
import com.meomusic.app.data.local.entity.ArtistEntity
import com.meomusic.app.data.local.entity.PlaylistEntity
import com.meomusic.app.data.local.entity.SongEntity
import com.meomusic.app.data.model.AudioFormatType
import com.meomusic.app.data.preferences.UserPreferencesRepository
import com.meomusic.app.playback.audiophile.AudioMetadataParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

class LocalMusicScanner private constructor(context: Context) {

    private val appContext: Context = context.applicationContext
    private val db = AppDatabase.getDatabase(appContext)
    private val prefsRepo = UserPreferencesRepository.getInstance(appContext)
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val scanMutex = Mutex()
    private var observerDebounceJob: Job? = null
    private var contentObserver: ContentObserver? = null

    init {
        registerMediaObserver()
    }

    private fun registerMediaObserver() {
        if (contentObserver == null) {
            contentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean, uri: Uri?) {
                    super.onChange(selfChange, uri)
                    observerDebounceJob?.cancel()
                    observerDebounceJob = scope.launch {
                        delay(1500L)
                        scanStorage()
                    }
                }
            }
            runCatching {
                appContext.contentResolver.registerContentObserver(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    true,
                    contentObserver!!
                )
            }
        }
    }

    fun hasAudioPermission(): Boolean {
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(appContext, permission) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun scanStorage(): Int = withContext(Dispatchers.IO) {
        if (!hasAudioPermission()) {
            return@withContext 0
        }

        scanMutex.withLock {
            val settings = prefsRepo.getCurrentSettings()
            val excludedFolders = settings.excludedFolders.map { normalizeFolder(it) }.filter { it.isNotBlank() }
            val includedFolders = settings.includedFolders.map { normalizeFolder(it) }.filter { it.isNotBlank() }

            val existingSongsMap = db.songDao().getAllSongsList().associateBy { it.id }

            val songEntities = mutableListOf<SongEntity>()
            val scannedIds = HashSet<Long>()
            val albumsMap = LinkedHashMap<String, AlbumAccumulator>()
            val usedAlbumIds = HashSet<Long>()
            val artistsMap = LinkedHashMap<String, ArtistAccumulator>()

            val projection = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.DATA,
                MediaStore.Audio.Media.ALBUM_ID,
                MediaStore.Audio.Media.DATE_ADDED,
                MediaStore.Audio.Media.YEAR
            )

            val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} > 10000"
            var scanSucceeded = false

            runCatching {
                appContext.contentResolver.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    selection,
                    null,
                    "${MediaStore.Audio.Media.DATE_ADDED} DESC"
                )?.use { cursor ->
                    scanSucceeded = true

                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                    val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                    val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                    val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                    val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                    val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                    val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                    val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                    val yearCol = cursor.getColumnIndex(MediaStore.Audio.Media.YEAR)

                    val artBaseUri = Uri.parse("content://media/external/audio/albumart")

                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idCol)
                        val rawTitle = cursor.getString(titleCol)
                        val rawArtist = cursor.getString(artistCol)
                        val rawAlbum = cursor.getString(albumCol)
                        val duration = cursor.getLong(durationCol)
                        val path = cursor.getString(dataCol) ?: ""
                        val albumId = cursor.getLong(albumIdCol)
                        val dateAdded = cursor.getLong(dateCol) * 1000L
                        val mediaStoreYear = if (yearCol >= 0) cursor.getInt(yearCol) else 0

                        if (path.isBlank()) continue
                        val file = File(path)
                        if (!file.exists()) continue

                        val parentFolder = normalizeFolder(file.parent ?: "")
                        if (!isFolderAllowed(parentFolder, includedFolders, excludedFolders)) {
                            continue
                        }

                        val cleanedTitle = VietnameseMetadataCleaner.cleanMetadata(rawTitle, path, isArtist = false)
                        val cleanedArtist = VietnameseMetadataCleaner.cleanMetadata(rawArtist, path, isArtist = true)
                        val cleanedAlbum = VietnameseMetadataCleaner.cleanMetadata(rawAlbum, path, isArtist = false)

                        val artworkUri = ContentUris.withAppendedId(artBaseUri, albumId).toString()
                        val extension = path.substringAfterLast('.', "").lowercase()
                        val parsed = AudioMetadataParser.parse(path, extension)

                        val existingSong = existingSongsMap[id]
                        val sameFile = existingSong != null && existingSong.path == path

                        // Preserve user edits (favorites, play stats, pins, custom tags & lyrics)
                        val title = if (sameFile && existingSong!!.title.isNotBlank() &&
                            !VietnameseMetadataCleaner.hasCjkOrMojibake(existingSong.title)
                        ) existingSong.title else cleanedTitle

                        val artist = if (sameFile && existingSong!!.artist.isNotBlank() &&
                            !VietnameseMetadataCleaner.hasCjkOrMojibake(existingSong.artist)
                        ) existingSong.artist else cleanedArtist

                        val album = if (sameFile && existingSong!!.album.isNotBlank() &&
                            !VietnameseMetadataCleaner.hasCjkOrMojibake(existingSong.album)
                        ) existingSong.album else cleanedAlbum

                        val year = when {
                            sameFile && existingSong!!.year > 0 -> existingSong.year
                            mediaStoreYear > 0 -> mediaStoreYear
                            else -> 0
                        }

                        val genre = when {
                            sameFile && existingSong!!.genre.isNotBlank() && existingSong.genre != "Audiophile" ->
                                existingSong.genre
                            parsed.genre.isNotBlank() -> parsed.genre
                            else -> ""
                        }

                        val lyricsText = when {
                            sameFile && !existingSong!!.lyricsText.isNullOrBlank() -> existingSong.lyricsText
                            !parsed.embeddedLyrics.isNullOrBlank() -> parsed.embeddedLyrics
                            else -> null
                        }

                        val albumArtist = if (parsed.albumArtist.isNotBlank()) {
                            VietnameseMetadataCleaner.cleanMetadata(parsed.albumArtist, path, isArtist = true)
                        } else if (sameFile && existingSong!!.albumArtist.isNotBlank()) {
                            existingSong.albumArtist
                        } else {
                            ""
                        }

                        val isFavorite = existingSong?.isFavorite ?: false
                        val playCount = existingSong?.playCount ?: 0
                        val isPinned = existingSong?.isPinned ?: false
                        val favoriteCategory = existingSong?.favoriteCategory ?: "LOVE"

                        val entity = SongEntity(
                            id = id,
                            title = title,
                            artist = artist,
                            album = album,
                            durationMs = duration,
                            path = path,
                            artworkUri = artworkUri,
                            format = parsed.format.name,
                            sampleRateHz = parsed.sampleRateHz,
                            bitDepth = parsed.bitDepth,
                            bitrateKbps = parsed.bitrateKbps,
                            isFavorite = isFavorite,
                            playCount = playCount,
                            dateAdded = dateAdded,
                            year = year,
                            genre = genre,
                            isPinned = isPinned,
                            favoriteCategory = favoriteCategory,
                            albumArtist = albumArtist,
                            replayGainTrackDb = parsed.replayGainTrackDb,
                            replayGainAlbumDb = parsed.replayGainAlbumDb,
                            lyricsText = lyricsText
                        )

                        songEntities.add(entity)
                        scannedIds.add(id)

                        val trackIsHiRes = (parsed.bitDepth >= 24 && parsed.sampleRateHz >= 44100) ||
                            parsed.sampleRateHz >= 88200 ||
                            parsed.format == AudioFormatType.DSD

                        // Group albums accurately
                        val effectiveAlbumArtist = albumArtist.ifBlank { artist }
                        val albumKey = "$album|$effectiveAlbumArtist"
                        val existingAlbum = albumsMap[albumKey]
                        if (existingAlbum == null) {
                            val resolvedAlbumId = if (albumId > 0 && usedAlbumIds.add(albumId)) {
                                albumId
                            } else {
                                var candidate = albumKey.hashCode().toLong()
                                while (!usedAlbumIds.add(candidate)) {
                                    candidate++
                                }
                                candidate
                            }
                            albumsMap[albumKey] = AlbumAccumulator(
                                id = resolvedAlbumId,
                                title = album,
                                artist = effectiveAlbumArtist,
                                artworkUri = artworkUri,
                                songCount = 1,
                                year = year,
                                isHiRes = trackIsHiRes
                            )
                        } else {
                            existingAlbum.songCount++
                            if (year > existingAlbum.year) {
                                existingAlbum.year = year
                            }
                            if (trackIsHiRes) {
                                existingAlbum.isHiRes = true
                            }
                        }

                        // Group artists accurately with real unique albumCount
                        val existingArtist = artistsMap[artist]
                        if (existingArtist == null) {
                            artistsMap[artist] = ArtistAccumulator(
                                id = artist.hashCode().toLong(),
                                name = artist,
                                artworkUri = artworkUri,
                                songCount = 1,
                                albums = mutableSetOf(album)
                            )
                        } else {
                            existingArtist.songCount++
                            existingArtist.albums.add(album)
                        }
                    }
                }
            }.onFailure {
                scanSucceeded = false
                it.printStackTrace()
            }

            if (scanSucceeded) {
                if (songEntities.isNotEmpty()) {
                    songEntities.chunked(500).forEach { chunk ->
                        db.songDao().insertSongs(chunk)
                    }
                }

                // Remove stale songs whose files no longer exist or are excluded
                val staleIds = existingSongsMap.keys.filter { it !in scannedIds }
                if (staleIds.isNotEmpty()) {
                    staleIds.chunked(500).forEach { chunk ->
                        db.playlistDao().removeSongsFromAllPlaylists(chunk)
                        db.songDao().deleteSongsByIds(chunk)
                    }
                    // Refresh song counts on all playlists after pruning stale songs
                    db.playlistDao().getAllPlaylistsList().forEach { playlist ->
                        db.playlistDao().updatePlaylistSongCount(playlist.id)
                    }
                }

                // Rebuild albums and artists tables accurately
                db.albumDao().clearAllAlbums()
                if (albumsMap.isNotEmpty()) {
                    db.albumDao().insertAlbums(
                        albumsMap.values.map { acc ->
                            AlbumEntity(
                                id = acc.id,
                                title = acc.title,
                                artist = acc.artist,
                                artworkUri = acc.artworkUri,
                                songCount = acc.songCount,
                                year = acc.year,
                                isHiRes = acc.isHiRes
                            )
                        }
                    )
                }

                db.artistDao().clearAllArtists()
                if (artistsMap.isNotEmpty()) {
                    db.artistDao().insertArtists(
                        artistsMap.values.map { acc ->
                            ArtistEntity(
                                id = acc.id,
                                name = acc.name,
                                artworkUri = acc.artworkUri,
                                songCount = acc.songCount,
                                albumCount = acc.albums.size
                            )
                        }
                    )
                }
            }

            ensureSmartPlaylists()

            songEntities.size
        }
    }

    private suspend fun ensureSmartPlaylists() {
        db.playlistDao().insertPlaylistIgnore(
            PlaylistEntity(
                id = 1L,
                name = "❤️ Yêu thích",
                description = "Danh sách bài hát yêu thích của bạn",
                artworkUri = null,
                songCount = 0,
                isAiGenerated = false,
                isFavoritePlaylist = true
            )
        )
    }

    private fun normalizeFolder(path: String): String {
        return path.replace('\\', '/').trimEnd('/')
    }

    private fun isFolderAllowed(
        parentFolder: String,
        includedFolders: List<String>,
        excludedFolders: List<String>
    ): Boolean {
        if (excludedFolders.any { ex -> parentFolder == ex || parentFolder.startsWith("$ex/") }) {
            return false
        }
        if (includedFolders.isNotEmpty()) {
            return includedFolders.any { inc -> parentFolder == inc || parentFolder.startsWith("$inc/") }
        }
        return true
    }

    private class AlbumAccumulator(
        val id: Long,
        val title: String,
        val artist: String,
        val artworkUri: String?,
        var songCount: Int,
        var year: Int,
        var isHiRes: Boolean
    )

    private class ArtistAccumulator(
        val id: Long,
        val name: String,
        val artworkUri: String?,
        var songCount: Int,
        val albums: MutableSet<String>
    )

    companion object {
        @Volatile
        private var INSTANCE: LocalMusicScanner? = null

        fun getInstance(context: Context): LocalMusicScanner {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: LocalMusicScanner(context.applicationContext).also {
                    INSTANCE = it
                }
            }
        }

        operator fun invoke(context: Context): LocalMusicScanner = getInstance(context)
    }
}
