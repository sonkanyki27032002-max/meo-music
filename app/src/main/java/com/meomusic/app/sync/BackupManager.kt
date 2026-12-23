package com.meomusic.app.sync

import android.content.Context
import com.meomusic.app.BuildConfig
import com.meomusic.app.data.local.AppDatabase
import com.meomusic.app.data.local.entity.EqPresetEntity
import com.meomusic.app.data.local.entity.PlaybackHistoryEntity
import com.meomusic.app.data.local.entity.PlaylistEntity
import com.meomusic.app.data.local.entity.PlaylistSongCrossRef
import com.meomusic.app.data.local.entity.SongEntity
import com.meomusic.app.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class RestoreResult(
    val playlistsRestored: Int,
    val favoritesRestored: Int,
    val historyRestored: Int,
    val eqPresetsRestored: Int,
    val settingsRestored: Boolean
)

class BackupManager(private val context: Context) {

    private val appContext: Context = context.applicationContext
    private val db: AppDatabase = AppDatabase.getDatabase(appContext)
    private val prefsRepo: UserPreferencesRepository = UserPreferencesRepository.getInstance(appContext)

    suspend fun exportBackupJson(): String = withContext(Dispatchers.IO) {
        val allSongs = db.songDao().getAllSongsList()
        val songsById = allSongs.associateBy { it.id }

        val root = JSONObject()
        root.put("version", 3)
        root.put("exportedAt", System.currentTimeMillis())
        root.put("appVersion", BuildConfig.VERSION_NAME)

        // Favorites
        val favoritesArray = JSONArray()
        val favoriteSongs = db.songDao().getAllFavoriteSongsList()
        for (song in favoriteSongs) {
            val favObj = JSONObject().apply {
                put("songId", song.id)
                put("path", song.path)
                put("title", song.title)
                put("artist", song.artist)
                put("favoriteCategory", song.favoriteCategory)
                put("isPinned", song.isPinned)
                put("playCount", song.playCount)
            }
            favoritesArray.put(favObj)
        }
        root.put("favorites", favoritesArray)

        // Playlists
        val playlistsArray = JSONArray()
        val playlists = db.playlistDao().getAllPlaylistsList()
        for (playlist in playlists) {
            val crossRefs = db.playlistDao().getCrossRefsForPlaylist(playlist.id)
            val songsArray = JSONArray()
            for (ref in crossRefs) {
                val song = songsById[ref.songId]
                val refObj = JSONObject().apply {
                    put("songId", ref.songId)
                    put("path", song?.path ?: "")
                    put("orderIndex", ref.orderIndex)
                }
                songsArray.put(refObj)
            }
            val playlistObj = JSONObject().apply {
                put("name", playlist.name)
                put("description", playlist.description)
                put("isFavoritePlaylist", playlist.isFavoritePlaylist)
                put("songs", songsArray)
            }
            playlistsArray.put(playlistObj)
        }
        root.put("playlists", playlistsArray)

        // Recent playback history (up to 500 entries)
        val historyArray = JSONArray()
        val historyList = db.playbackHistoryDao().getAllHistoryList(limit = 500)
        for (item in historyList) {
            val song = songsById[item.songId]
            val histObj = JSONObject().apply {
                put("songId", item.songId)
                put("path", song?.path ?: "")
                put("title", item.title)
                put("artist", item.artist)
                put("album", item.album)
                put("durationMs", item.durationMs)
                put("artworkUri", item.artworkUri ?: JSONObject.NULL)
                put("playedAt", item.playedAt)
            }
            historyArray.put(histObj)
        }
        root.put("history", historyArray)

        // Custom EQ presets
        val eqPresetsArray = JSONArray()
        val eqPresets = db.eqPresetDao().getAllPresetsList()
        for (preset in eqPresets) {
            val presetObj = JSONObject().apply {
                put("id", preset.id)
                put("name", preset.name)
                put("bandsJson", preset.bandsJson)
                put("isCustom", preset.isCustom)
            }
            eqPresetsArray.put(presetObj)
        }
        root.put("eqPresets", eqPresetsArray)

        // User settings
        val settings = prefsRepo.getCurrentSettings()
        val settingsObj = JSONObject().apply {
            put("themeMode", settings.themeMode)
            put("isShuffle", settings.isShuffle)
            put("repeatMode", settings.repeatMode)
            put("playbackSpeed", settings.playbackSpeed.toDouble())
            put("crossfadeSeconds", settings.crossfadeSeconds)
            put("replayGainMode", settings.replayGainMode)
            put("isGapless", settings.isGapless)
            put("isSmartShuffle", settings.isSmartShuffle)
            put("isSleepFadeEnabled", settings.isSleepFadeEnabled)
            put("isPureAudioMode", settings.isPureAudioMode)
            put("isEqEnabled", settings.isEqEnabled)
            put("eqPresetId", settings.eqPresetId)
            put("eqBandsCsv", settings.eqBandsCsv)
            put("bassBoostStrength", settings.bassBoostStrength)
            put("excludedFolders", JSONArray(settings.excludedFolders.toList()))
            put("includedFolders", JSONArray(settings.includedFolders.toList()))
            put("songSortOrder", settings.songSortOrder)
            put("favoriteSortOrder", settings.favoriteSortOrder)
            put("autoCheckUpdates", settings.autoCheckUpdates)
            put("customManifestUrl", settings.customManifestUrl)
            put("showLockScreenArtwork", settings.showLockScreenArtwork)
        }
        root.put("settings", settingsObj)

        root.toString(2)
    }

    suspend fun importBackupJson(jsonString: String): Result<RestoreResult> = withContext(Dispatchers.IO) {
        runCatching {
            val root = JSONObject(jsonString)

            val allSongs = db.songDao().getAllSongsList()
            val songsByPath = allSongs.associateBy { normalizePath(it.path) }
            val songsById = allSongs.associateBy { it.id }

            fun resolveSong(path: String?, songId: Long): SongEntity? {
                if (!path.isNullOrBlank()) {
                    songsByPath[normalizePath(path)]?.let { return it }
                }
                return songsById[songId]
            }

            // 1. Restore favorites non-destructively
            var favoritesRestored = 0
            val favoritesArray = root.optJSONArray("favorites")
            if (favoritesArray != null) {
                for (i in 0 until favoritesArray.length()) {
                    val favObj = favoritesArray.optJSONObject(i) ?: continue
                    val songId = favObj.optLong("songId", -1L)
                    val path = favObj.optString("path", "")
                    val existing = resolveSong(path, songId) ?: continue

                    val category = favObj.optString("favoriteCategory", existing.favoriteCategory)
                        .ifBlank { "LOVE" }
                    val isPinned = favObj.optBoolean("isPinned", existing.isPinned)
                    val backedUpPlays = favObj.optInt("playCount", 0)
                    val mergedPlays = maxOf(existing.playCount, backedUpPlays)

                    db.songDao().updateSong(
                        existing.copy(
                            isFavorite = true,
                            favoriteCategory = category,
                            isPinned = isPinned,
                            playCount = mergedPlays
                        )
                    )
                    favoritesRestored++
                }
            }

            // 2. Restore playlists non-destructively (merge by name / favorite flag)
            var playlistsRestored = 0
            val playlistsArray = root.optJSONArray("playlists")
            if (playlistsArray != null) {
                val existingPlaylists = db.playlistDao().getAllPlaylistsList().toMutableList()
                for (i in 0 until playlistsArray.length()) {
                    val plObj = playlistsArray.optJSONObject(i) ?: continue
                    val name = plObj.optString("name", "").trim()
                    if (name.isBlank()) continue
                    val description = plObj.optString("description", "")
                    val isFavoritePlaylist = plObj.optBoolean("isFavoritePlaylist", false)

                    val matchedPlaylist = if (isFavoritePlaylist) {
                        existingPlaylists.firstOrNull { it.isFavoritePlaylist }
                    } else {
                        existingPlaylists.firstOrNull {
                            !it.isFavoritePlaylist && it.name.equals(name, ignoreCase = true)
                        }
                    }

                    val playlistId = if (matchedPlaylist != null) {
                        matchedPlaylist.id
                    } else {
                        val newEntity = PlaylistEntity(
                            name = name,
                            description = description,
                            isFavoritePlaylist = isFavoritePlaylist
                        )
                        val insertedId = db.playlistDao().insertPlaylist(newEntity)
                        existingPlaylists.add(newEntity.copy(id = insertedId))
                        insertedId
                    }

                    val songsArray = plObj.optJSONArray("songs")
                    if (songsArray != null) {
                        var nextOrder = (db.playlistDao().getMaxOrderIndex(playlistId) ?: -1) + 1
                        val crossRefsToInsert = mutableListOf<PlaylistSongCrossRef>()
                        val seenInBatch = HashSet<Long>()

                        for (j in 0 until songsArray.length()) {
                            val songRefObj = songsArray.optJSONObject(j) ?: continue
                            val songId = songRefObj.optLong("songId", -1L)
                            val path = songRefObj.optString("path", "")
                            val matchedSong = resolveSong(path, songId) ?: continue

                            if (seenInBatch.add(matchedSong.id) &&
                                db.playlistDao().existsInPlaylist(playlistId, matchedSong.id) == 0
                            ) {
                                crossRefsToInsert.add(
                                    PlaylistSongCrossRef(
                                        playlistId = playlistId,
                                        songId = matchedSong.id,
                                        orderIndex = nextOrder++
                                    )
                                )
                            }
                        }

                        if (crossRefsToInsert.isNotEmpty()) {
                            db.playlistDao().insertPlaylistSongCrossRefs(crossRefsToInsert)
                        }
                    }
                    db.playlistDao().updatePlaylistSongCount(playlistId)
                    playlistsRestored++
                }
            }

            // 3. Restore playback history non-destructively (avoid exact duplicate entries)
            var historyRestored = 0
            val historyArray = root.optJSONArray("history")
            if (historyArray != null) {
                val existingHistoryKeys = db.playbackHistoryDao().getAllHistoryList(limit = 1000)
                    .map { "${it.songId}|${it.playedAt}" }
                    .toHashSet()
                val newHistory = mutableListOf<PlaybackHistoryEntity>()

                for (i in 0 until historyArray.length()) {
                    val histObj = historyArray.optJSONObject(i) ?: continue
                    val origSongId = histObj.optLong("songId", -1L)
                    val path = histObj.optString("path", "")
                    val resolvedSong = resolveSong(path, origSongId)
                    val effectiveSongId = resolvedSong?.id ?: origSongId
                    val playedAt = histObj.optLong("playedAt", 0L)
                    if (effectiveSongId < 0L || playedAt <= 0L) continue

                    val dedupKey = "$effectiveSongId|$playedAt"
                    if (!existingHistoryKeys.add(dedupKey)) continue

                    val artworkRaw = histObj.opt("artworkUri")
                    val artworkUri = if (artworkRaw == null || artworkRaw == JSONObject.NULL) {
                        resolvedSong?.artworkUri
                    } else {
                        artworkRaw.toString()
                    }

                    newHistory.add(
                        PlaybackHistoryEntity(
                            songId = effectiveSongId,
                            title = histObj.optString("title", resolvedSong?.title ?: ""),
                            artist = histObj.optString("artist", resolvedSong?.artist ?: ""),
                            album = histObj.optString("album", resolvedSong?.album ?: ""),
                            durationMs = histObj.optLong("durationMs", resolvedSong?.durationMs ?: 0L),
                            artworkUri = artworkUri,
                            playedAt = playedAt
                        )
                    )
                }

                if (newHistory.isNotEmpty()) {
                    db.playbackHistoryDao().insertHistoryBatch(newHistory)
                    historyRestored = newHistory.size
                }
            }

            // 4. Restore EQ presets
            var eqPresetsRestored = 0
            val eqPresetsArray = root.optJSONArray("eqPresets")
            if (eqPresetsArray != null) {
                for (i in 0 until eqPresetsArray.length()) {
                    val presetObj = eqPresetsArray.optJSONObject(i) ?: continue
                    val id = presetObj.optString("id", "").trim()
                    val name = presetObj.optString("name", "").trim()
                    val bandsJson = presetObj.optString("bandsJson", "").trim()
                    if (id.isBlank() || name.isBlank() || bandsJson.isBlank()) continue

                    db.eqPresetDao().savePreset(
                        EqPresetEntity(
                            id = id,
                            name = name,
                            bandsJson = bandsJson,
                            isCustom = presetObj.optBoolean("isCustom", true)
                        )
                    )
                    eqPresetsRestored++
                }
            }

            // 5. Restore settings
            var settingsRestored = false
            val settingsObj = root.optJSONObject("settings")
            if (settingsObj != null) {
                val current = prefsRepo.getCurrentSettings()
                val restored = current.copy(
                    themeMode = settingsObj.optString("themeMode", current.themeMode),
                    isShuffle = settingsObj.optBoolean("isShuffle", current.isShuffle),
                    repeatMode = settingsObj.optString("repeatMode", current.repeatMode),
                    playbackSpeed = settingsObj.optDouble("playbackSpeed", current.playbackSpeed.toDouble()).toFloat(),
                    crossfadeSeconds = settingsObj.optInt("crossfadeSeconds", current.crossfadeSeconds),
                    replayGainMode = settingsObj.optString("replayGainMode", current.replayGainMode),
                    isGapless = settingsObj.optBoolean("isGapless", current.isGapless),
                    isSmartShuffle = settingsObj.optBoolean("isSmartShuffle", current.isSmartShuffle),
                    isSleepFadeEnabled = settingsObj.optBoolean("isSleepFadeEnabled", current.isSleepFadeEnabled),
                    isPureAudioMode = settingsObj.optBoolean("isPureAudioMode", current.isPureAudioMode),
                    isEqEnabled = settingsObj.optBoolean("isEqEnabled", current.isEqEnabled),
                    eqPresetId = settingsObj.optString("eqPresetId", current.eqPresetId),
                    eqBandsCsv = settingsObj.optString("eqBandsCsv", current.eqBandsCsv),
                    bassBoostStrength = settingsObj.optInt("bassBoostStrength", current.bassBoostStrength),
                    excludedFolders = settingsObj.optJSONArray("excludedFolders")?.toStringSet()
                        ?: current.excludedFolders,
                    includedFolders = settingsObj.optJSONArray("includedFolders")?.toStringSet()
                        ?: current.includedFolders,
                    songSortOrder = settingsObj.optString("songSortOrder", current.songSortOrder),
                    favoriteSortOrder = settingsObj.optString("favoriteSortOrder", current.favoriteSortOrder),
                    autoCheckUpdates = settingsObj.optBoolean("autoCheckUpdates", current.autoCheckUpdates),
                    customManifestUrl = settingsObj.optString("customManifestUrl", current.customManifestUrl),
                    showLockScreenArtwork = settingsObj.optBoolean("showLockScreenArtwork", current.showLockScreenArtwork)
                )
                prefsRepo.restoreSettings(restored)
                settingsRestored = true
            }

            RestoreResult(
                playlistsRestored = playlistsRestored,
                favoritesRestored = favoritesRestored,
                historyRestored = historyRestored,
                eqPresetsRestored = eqPresetsRestored,
                settingsRestored = settingsRestored
            )
        }
    }

    suspend fun exportPlaylistToM3u(playlistId: Long): String = withContext(Dispatchers.IO) {
        val crossRefs = db.playlistDao().getCrossRefsForPlaylist(playlistId)
        val songIds = crossRefs.map { it.songId }
        val songsById = if (songIds.isEmpty()) {
            emptyMap()
        } else {
            songIds.chunked(500).flatMap { db.songDao().getSongsByIds(it) }.associateBy { it.id }
        }

        val sb = StringBuilder()
        sb.appendLine("#EXTM3U")
        for (ref in crossRefs) {
            val song = songsById[ref.songId] ?: continue
            val durationSec = (song.durationMs / 1000L).coerceAtLeast(0L)
            sb.appendLine("#EXTINF:$durationSec,${song.artist} - ${song.title}")
            sb.appendLine(song.path)
        }
        sb.toString()
    }

    suspend fun importPlaylistFromM3u(name: String, m3uContent: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val allSongs = db.songDao().getAllSongsList()
            val byExactPath = HashMap<String, SongEntity>(allSongs.size)
            val byLowerPath = HashMap<String, SongEntity>(allSongs.size)
            val byFileName = HashMap<String, SongEntity>(allSongs.size)
            val byBaseName = HashMap<String, SongEntity>(allSongs.size)

            for (song in allSongs) {
                val norm = normalizePath(song.path)
                byExactPath[norm] = song
                byLowerPath[norm.lowercase()] = song
                val file = File(song.path)
                byFileName.putIfAbsent(file.name.lowercase(), song)
                byBaseName.putIfAbsent(file.nameWithoutExtension.lowercase(), song)
            }

            val matchedSongs = mutableListOf<SongEntity>()
            val seenIds = HashSet<Long>()

            m3uContent.lineSequence().forEach { rawLine ->
                val line = rawLine.trim()
                if (line.isEmpty() || line.startsWith("#")) return@forEach

                val cleaned = line.removePrefix("file://").trim()
                val norm = normalizePath(cleaned)
                val entryFile = File(norm)
                val fileNameLower = entryFile.name.lowercase()
                val baseNameLower = entryFile.nameWithoutExtension.lowercase()

                val matched = byExactPath[norm]
                    ?: byLowerPath[norm.lowercase()]
                    ?: byFileName[fileNameLower]
                    ?: byBaseName[baseNameLower]

                if (matched != null && seenIds.add(matched.id)) {
                    matchedSongs.add(matched)
                }
            }

            if (matchedSongs.isEmpty()) {
                return@runCatching 0
            }

            val playlistName = name.trim().ifBlank { "Playlist M3U" }
            val playlistId = db.playlistDao().insertPlaylist(
                PlaylistEntity(
                    name = playlistName,
                    description = "Nhập từ tệp M3U (${matchedSongs.size} bài hát)",
                    songCount = matchedSongs.size,
                    isFavoritePlaylist = false
                )
            )

            val crossRefs = matchedSongs.mapIndexed { index, song ->
                PlaylistSongCrossRef(
                    playlistId = playlistId,
                    songId = song.id,
                    orderIndex = index
                )
            }
            db.playlistDao().insertPlaylistSongCrossRefs(crossRefs)
            db.playlistDao().updatePlaylistSongCount(playlistId)

            matchedSongs.size
        }
    }

    private fun normalizePath(path: String): String {
        return path.trim().replace('\\', '/')
    }

    private fun JSONArray.toStringSet(): Set<String> {
        val result = LinkedHashSet<String>()
        for (i in 0 until length()) {
            val value = optString(i, "").trim()
            if (value.isNotBlank()) {
                result.add(value)
            }
        }
        return result
    }
}
