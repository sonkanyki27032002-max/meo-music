package com.meomusic.app.playback

import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import androidx.palette.graphics.Palette
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.meomusic.app.data.local.AppDatabase
import com.meomusic.app.data.local.entity.PlaybackHistoryEntity
import com.meomusic.app.data.local.entity.PlaylistEntity
import com.meomusic.app.data.local.entity.PlaylistSongCrossRef
import com.meomusic.app.data.model.AudioFormatType
import com.meomusic.app.data.model.FavoriteSortOrder
import com.meomusic.app.data.model.LyricsLine
import com.meomusic.app.data.model.MusicWrappedData
import com.meomusic.app.data.model.SmartFavoriteCategory
import com.meomusic.app.data.model.Song
import com.meomusic.app.data.model.SongSortOrder
import com.meomusic.app.data.preferences.UserPreferencesRepository
import com.meomusic.app.data.preferences.UserSettings
import com.meomusic.app.data.scanner.LocalMusicScanner
import com.meomusic.app.data.scanner.VietnameseMetadataCleaner
import com.meomusic.app.playback.audiophile.AudioMetadataParser
import com.meomusic.app.playback.audiophile.AudiophileEngine
import com.meomusic.app.playback.audiophile.CodecDetector
import com.meomusic.app.playback.audiophile.LyricsLoader
import com.meomusic.app.sync.BackupManager
import com.meomusic.app.sync.RestoreResult
import com.meomusic.app.update.AppUpdateManager
import com.meomusic.app.widget.WidgetPreferences
import com.meomusic.app.widget.XperiaMusicWidgetReceiver
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

enum class AppRepeatMode {
    OFF, ALL, ONE
}

enum class AppThemeMode(val displayName: String, val description: String) {
    SIGNATURE_WM1ZM2(
        "Signature Edition",
        "Vàng champagne & Đen nhám audiophile cao cấp, cảm hứng máy nghe nhạc Sony Walkman WM1ZM2"
    ),
    PURPLE_DREAM(
        "Purple Dream",
        "Sony Xperia tím huyền ảo, ánh sáng neon mờ và giao diện sống động"
    ),
    SONIC_MINIMAL(
        "Sonic Minimal",
        "Audiophile tối giản đen bạc, tập trung vào album art và chi tiết âm học"
    ),
    RETRO_PLAYER(
        "Retro Player",
        "Cảm hứng Hi-Fi cổ điển, kim VU meter, màu olive/amber và công tắc analog"
    )
}

class MusicPlayerController private constructor(private val context: Context) {

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val db = AppDatabase.getDatabase(context)

    val preferences = UserPreferencesRepository.getInstance(context)
    val scanner = LocalMusicScanner.getInstance(context)
    val backupManager = BackupManager(context)
    val updateManager = AppUpdateManager.getInstance(context)
    val audiophileEngine = AudiophileEngine.getInstance(context)
    val codecDetector = CodecDetector.getInstance(context)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var isInternalQueueUpdate = false

    private val _themeMode = MutableStateFlow(AppThemeMode.SIGNATURE_WM1ZM2)
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    private val _currentSong = MutableStateFlow<Song?>(null)
    val currentSong: StateFlow<Song?> = _currentSong.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _playbackPositionMs = MutableStateFlow(0L)
    val playbackPositionMs: StateFlow<Long> = _playbackPositionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _isShuffle = MutableStateFlow(false)
    val isShuffle: StateFlow<Boolean> = _isShuffle.asStateFlow()

    private val _repeatMode = MutableStateFlow(AppRepeatMode.OFF)
    val repeatMode: StateFlow<AppRepeatMode> = _repeatMode.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    private val _queue = MutableStateFlow<List<Song>>(emptyList())
    val queue: StateFlow<List<Song>> = _queue.asStateFlow()

    private val _favoriteSortOrder = MutableStateFlow(FavoriteSortOrder.RECENTLY_ADDED)
    val favoriteSortOrder: StateFlow<FavoriteSortOrder> = _favoriteSortOrder.asStateFlow()

    private val _songSortOrder = MutableStateFlow(SongSortOrder.RECENTLY_ADDED)
    val songSortOrder: StateFlow<SongSortOrder> = _songSortOrder.asStateFlow()

    // Playback Settings (persisted in DataStore)
    private val _crossfadeSeconds = MutableStateFlow(0)
    val crossfadeSeconds: StateFlow<Int> = _crossfadeSeconds.asStateFlow()

    private val _replayGainMode = MutableStateFlow("Track")
    val replayGainMode: StateFlow<String> = _replayGainMode.asStateFlow()

    private val _isGapless = MutableStateFlow(true)
    val isGapless: StateFlow<Boolean> = _isGapless.asStateFlow()

    private val _isSmartShuffle = MutableStateFlow(true)
    val isSmartShuffle: StateFlow<Boolean> = _isSmartShuffle.asStateFlow()

    private val _isSleepFadeEnabled = MutableStateFlow(true)
    val isSleepFadeEnabled: StateFlow<Boolean> = _isSleepFadeEnabled.asStateFlow()

    private val _showLockScreenArtwork = MutableStateFlow(true)
    val showLockScreenArtwork: StateFlow<Boolean> = _showLockScreenArtwork.asStateFlow()

    // Sleep Timer
    private val _sleepTimerRemainingSeconds = MutableStateFlow<Long?>(null)
    val sleepTimerRemainingSeconds: StateFlow<Long?> = _sleepTimerRemainingSeconds.asStateFlow()
    private var sleepTimerJob: Job? = null
    private var isSleepAtEndOfSong: Boolean = false

    private var progressJob: Job? = null
    private var lastPersistedPositionMs: Long = 0L
    private var hasRestoredQueue = false
    private var cachedAlbumAccentUri: String? = null
    private var cachedAlbumAccentHex: Long = 0L

    init {
        codecDetector.updateAudioRouting()
        restorePersistedSettingsAndQueue()
        initMediaController()
    }

    private fun restorePersistedSettingsAndQueue() {
        scope.launch(Dispatchers.IO) {
            val settings = preferences.getCurrentSettings()
            applyLoadedSettings(settings)

            // Restore EQ & Pure Audio into AudiophileEngine
            val parsedBands = settings.eqBandsCsv.split(",")
                .mapNotNull { it.trim().toFloatOrNull() }
                .takeIf { it.size == AudiophileEngine.BAND_COUNT }
                ?: audiophileEngine.currentBands.value
            audiophileEngine.restoreState(
                eqEnabled = settings.isEqEnabled,
                presetId = settings.eqPresetId,
                bands = parsedBands,
                bassBoost = settings.bassBoostStrength,
                pureAudio = settings.isPureAudioMode
            )

            // Restore saved Queue & last played track (Queue Recovery)
            restoreSavedQueue(settings)
        }
    }

    private suspend fun applyLoadedSettings(settings: UserSettings) {
        withContext(Dispatchers.Main) {
            _themeMode.value = runCatching { AppThemeMode.valueOf(settings.themeMode) }
                .getOrDefault(AppThemeMode.SIGNATURE_WM1ZM2)
            _isShuffle.value = settings.isShuffle
            _repeatMode.value = runCatching { AppRepeatMode.valueOf(settings.repeatMode) }
                .getOrDefault(AppRepeatMode.OFF)
            _playbackSpeed.value = settings.playbackSpeed.coerceIn(0.5f, 2.0f)
            _crossfadeSeconds.value = settings.crossfadeSeconds.coerceIn(0, 10)
            _replayGainMode.value = settings.replayGainMode
            _isGapless.value = settings.isGapless
            _isSmartShuffle.value = settings.isSmartShuffle
            _isSleepFadeEnabled.value = settings.isSleepFadeEnabled
            _showLockScreenArtwork.value = settings.showLockScreenArtwork
            _favoriteSortOrder.value = runCatching { FavoriteSortOrder.valueOf(settings.favoriteSortOrder) }
                .getOrDefault(FavoriteSortOrder.RECENTLY_ADDED)
            _songSortOrder.value = runCatching { SongSortOrder.valueOf(settings.songSortOrder) }
                .getOrDefault(SongSortOrder.RECENTLY_ADDED)
        }
    }

    private suspend fun restoreSavedQueue(settings: UserSettings) {
        val ids = settings.savedQueueIdsCsv.split(",")
            .mapNotNull { it.trim().toLongOrNull() }
        val loadedSongs: List<Song> = if (ids.isNotEmpty()) {
            val map = db.songDao().getSongsByIds(ids).associateBy { it.id }
            ids.mapNotNull { map[it]?.toSong() }
        } else {
            emptyList()
        }

        val currentSongFromDb: Song? = when {
            loadedSongs.isNotEmpty() -> {
                loadedSongs.firstOrNull { it.id == settings.savedCurrentSongId } ?: loadedSongs.first()
            }
            settings.savedCurrentSongId > 0 -> {
                db.songDao().getSongById(settings.savedCurrentSongId)?.toSong()
            }
            else -> null
        }

        withContext(Dispatchers.Main) {
            if (_currentSong.value == null && currentSongFromDb != null) {
                val restoredQueue = if (loadedSongs.isNotEmpty()) loadedSongs else listOf(currentSongFromDb)
                _queue.value = restoredQueue
                _currentSong.value = currentSongFromDb
                _durationMs.value = currentSongFromDb.durationMs
                val safePos = settings.savedPositionMs.coerceIn(0L, currentSongFromDb.durationMs.coerceAtLeast(0L))
                _playbackPositionMs.value = safePos
                hasRestoredQueue = true

                mediaController?.let { controller ->
                    if (controller.mediaItemCount == 0) {
                        prepareQueueOnController(controller, restoredQueue, currentSongFromDb, safePos, autoPlay = false)
                    }
                }
                updateWidgetSnapshot(currentSongFromDb, false)
            }
        }
    }

    private fun initMediaController() {
        val sessionToken = SessionToken(context, ComponentName(context, AudioPlaybackService::class.java))
        controllerFuture = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture?.addListener({
            try {
                val controller = controllerFuture?.get() ?: return@addListener
                mediaController = controller

                // Sync settings to ExoPlayer
                controller.shuffleModeEnabled = _isShuffle.value
                controller.repeatMode = toExoRepeatMode(_repeatMode.value)
                controller.playbackParameters = PlaybackParameters(_playbackSpeed.value)

                // If service already has active playback (e.g., Activity reopened while music playing)
                if (controller.mediaItemCount > 0) {
                    syncStateFromController(controller)
                } else if (hasRestoredQueue && _queue.value.isNotEmpty() && _currentSong.value != null) {
                    prepareQueueOnController(
                        controller = controller,
                        queueList = _queue.value,
                        targetSong = _currentSong.value!!,
                        startPositionMs = _playbackPositionMs.value,
                        autoPlay = false
                    )
                }

                controller.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        _isPlaying.value = isPlaying
                        if (isPlaying) {
                            startProgressTicker()
                        } else {
                            stopProgressTicker()
                            persistQueueStateNow()
                        }
                        updateWidgetSnapshot(_currentSong.value, isPlaying)
                    }

                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        if (isInternalQueueUpdate) return
                        if (isSleepAtEndOfSong && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                            pause()
                            cancelSleepTimer()
                            return
                        }
                        syncCurrentSongFromMediaItem(mediaItem, recordHistory = true)
                    }

                    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                        if (_isShuffle.value != shuffleModeEnabled) {
                            _isShuffle.value = shuffleModeEnabled
                            scope.launch(Dispatchers.IO) { preferences.setShuffle(shuffleModeEnabled) }
                        }
                    }

                    override fun onRepeatModeChanged(repeatMode: Int) {
                        val mapped = fromExoRepeatMode(repeatMode)
                        if (_repeatMode.value != mapped) {
                            _repeatMode.value = mapped
                            scope.launch(Dispatchers.IO) { preferences.setRepeatMode(mapped.name) }
                        }
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        val dur = controller.duration
                        if (dur > 0) _durationMs.value = dur
                        if (playbackState == Player.STATE_ENDED) {
                            if (isSleepAtEndOfSong) {
                                cancelSleepTimer()
                            }
                            _isPlaying.value = false
                            stopProgressTicker()
                            updateWidgetSnapshot(_currentSong.value, false)
                        }
                    }
                })
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }, MoreExecutors.directExecutor())
    }

    private fun syncStateFromController(controller: MediaController) {
        _isPlaying.value = controller.isPlaying
        _playbackPositionMs.value = controller.currentPosition.coerceAtLeast(0L)
        if (controller.duration > 0) _durationMs.value = controller.duration
        _isShuffle.value = controller.shuffleModeEnabled
        _repeatMode.value = fromExoRepeatMode(controller.repeatMode)
        syncCurrentSongFromMediaItem(controller.currentMediaItem, recordHistory = false)
        if (controller.isPlaying) startProgressTicker()
    }

    private fun syncCurrentSongFromMediaItem(mediaItem: MediaItem?, recordHistory: Boolean) {
        val songId = mediaItem?.mediaId?.toLongOrNull()
            ?: mediaItem?.mediaMetadata?.extras?.getLong("song_id", -1L)?.takeIf { it > 0 }
        if (songId == null || songId <= 0L) return

        val fromQueue = _queue.value.firstOrNull { it.id == songId }
        if (fromQueue != null) {
            onActiveSongChanged(fromQueue, recordHistory)
        } else {
            scope.launch(Dispatchers.IO) {
                val fromDb = db.songDao().getSongById(songId)?.toSong()
                if (fromDb != null) {
                    withContext(Dispatchers.Main) {
                        onActiveSongChanged(fromDb, recordHistory)
                    }
                }
            }
        }
    }

    private fun onActiveSongChanged(song: Song, recordHistory: Boolean) {
        val changed = _currentSong.value?.id != song.id
        _currentSong.value = song
        _durationMs.value = mediaController?.duration?.takeIf { it > 0 } ?: song.durationMs
        _playbackPositionMs.value = mediaController?.currentPosition?.coerceAtLeast(0L) ?: 0L

        applyReplayGainVolume(song)
        codecDetector.updateActiveTrackFormat(
            codec = song.format.label,
            sampleRateHz = song.sampleRateHz,
            bitDepth = song.bitDepth,
            bitrateKbps = song.bitrateKbps,
            isHiRes = song.isHiRes
        )
        updateWidgetSnapshot(song, _isPlaying.value)
        persistQueueStateNow()

        if (recordHistory && changed) {
            recordPlayHistory(song)
        }
    }

    private fun buildMediaItem(song: Song): MediaItem {
        val uri: Uri = when {
            song.path.startsWith("content://") -> Uri.parse(song.path)
            song.id > 0L -> ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, song.id)
            else -> Uri.fromFile(File(song.path))
        }

        val extras = Bundle().apply {
            putLong("song_id", song.id)
            putString(AudioPlaybackService.EXTRA_QUALITY_LABEL, song.qualityBadgeText)
        }

        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(song.title)
            .setArtist(song.artist)
            .setAlbumTitle(song.album)
            .setAlbumArtist(song.albumArtist.ifBlank { song.artist })
            .setExtras(extras)

        if (_showLockScreenArtwork.value && !song.artworkUri.isNullOrBlank()) {
            metadataBuilder.setArtworkUri(Uri.parse(song.artworkUri))
        }

        return MediaItem.Builder()
            .setMediaId(song.id.toString())
            .setUri(uri)
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }

    private fun prepareQueueOnController(
        controller: MediaController,
        queueList: List<Song>,
        targetSong: Song,
        startPositionMs: Long,
        autoPlay: Boolean
    ) {
        val startIndex = queueList.indexOfFirst { it.id == targetSong.id }.coerceAtLeast(0)
        val mediaItems = queueList.map { buildMediaItem(it) }
        isInternalQueueUpdate = true
        try {
            controller.setMediaItems(mediaItems, startIndex, startPositionMs)
            controller.shuffleModeEnabled = _isShuffle.value
            controller.repeatMode = toExoRepeatMode(_repeatMode.value)
            controller.playbackParameters = PlaybackParameters(_playbackSpeed.value)
            applyReplayGainVolume(targetSong)
            controller.prepare()
            if (autoPlay) {
                controller.play()
            }
        } finally {
            isInternalQueueUpdate = false
        }
    }

    private fun applyReplayGainVolume(song: Song?) {
        val controller = mediaController ?: return
        if (audiophileEngine.isPureAudioMode.value || song == null) {
            controller.volume = 1.0f
            return
        }
        val gainDb = when (_replayGainMode.value) {
            "Track" -> song.replayGainTrackDb ?: song.replayGainAlbumDb
            "Album" -> song.replayGainAlbumDb ?: song.replayGainTrackDb
            else -> null
        }
        controller.volume = AudioMetadataParser.calculateReplayGainVolumeMultiplier(gainDb)
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                mediaController?.let { controller ->
                    val pos = controller.currentPosition.coerceAtLeast(0L)
                    val dur = controller.duration
                    _playbackPositionMs.value = pos
                    if (dur > 0) _durationMs.value = dur

                    // Smooth crossfade envelope near track end if configured (> 0s)
                    val cfSec = _crossfadeSeconds.value
                    if (cfSec > 0 && dur > cfSec * 2000L && !audiophileEngine.isPureAudioMode.value) {
                        val remainingMs = dur - pos
                        val fadeWindowMs = cfSec * 1000L
                        val baseVol = computeTargetVolume(_currentSong.value)
                        when {
                            remainingMs in 1..fadeWindowMs -> {
                                val ratio = (remainingMs.toFloat() / fadeWindowMs.toFloat()).coerceIn(0.05f, 1f)
                                controller.volume = baseVol * ratio
                            }
                            pos in 0..fadeWindowMs -> {
                                val ratio = (pos.toFloat() / fadeWindowMs.toFloat()).coerceIn(0.15f, 1f)
                                controller.volume = baseVol * ratio
                            }
                            else -> controller.volume = baseVol
                        }
                    }

                    // Periodically persist playback position & sync widget progress every 5 seconds
                    if (kotlin.math.abs(pos - lastPersistedPositionMs) >= 5000L) {
                        lastPersistedPositionMs = pos
                        val song = _currentSong.value
                        if (song != null) {
                            if (song.id > 0) {
                                launch(Dispatchers.IO) { preferences.setSavedPositionMs(pos) }
                            }
                            updateWidgetSnapshot(song, _isPlaying.value)
                        }
                    }
                }
                delay(500L)
            }
        }
    }

    private fun computeTargetVolume(song: Song?): Float {
        if (audiophileEngine.isPureAudioMode.value || song == null) return 1.0f
        val gainDb = when (_replayGainMode.value) {
            "Track" -> song.replayGainTrackDb ?: song.replayGainAlbumDb
            "Album" -> song.replayGainAlbumDb ?: song.replayGainTrackDb
            else -> null
        }
        return AudioMetadataParser.calculateReplayGainVolumeMultiplier(gainDb)
    }

    private fun stopProgressTicker() {
        progressJob?.cancel()
        progressJob = null
    }

    fun play() {
        val controller = mediaController
        if (controller != null) {
            if (controller.mediaItemCount == 0 && _currentSong.value != null) {
                val q = _queue.value.ifEmpty { listOf(_currentSong.value!!) }
                prepareQueueOnController(controller, q, _currentSong.value!!, _playbackPositionMs.value, autoPlay = true)
            } else if (controller.mediaItemCount == 0) {
                // Load library songs if queue is empty and user hits play
                scope.launch(Dispatchers.IO) {
                    val songs = db.songDao().getAllSongsList().map { it.toSong() }
                    if (songs.isNotEmpty()) {
                        withContext(Dispatchers.Main) {
                            playSong(songs.first(), songs)
                        }
                    }
                }
                return
            } else {
                controller.play()
            }
        }
        _isPlaying.value = true
        startProgressTicker()
        updateWidgetSnapshot(_currentSong.value, true)
    }

    fun pause() {
        mediaController?.pause()
        _isPlaying.value = false
        stopProgressTicker()
        persistQueueStateNow()
        updateWidgetSnapshot(_currentSong.value, false)
    }

    fun togglePlayPause() {
        if (_isPlaying.value) pause() else play()
    }

    fun playSong(song: Song, queueList: List<Song> = emptyList()) {
        val effectiveQueue = when {
            queueList.isNotEmpty() -> {
                if (_isShuffle.value && _isSmartShuffle.value) {
                    applySmartShuffleOrder(song, queueList)
                } else {
                    queueList
                }
            }
            _queue.value.any { it.id == song.id } -> _queue.value
            else -> _queue.value + song
        }

        _queue.value = effectiveQueue
        _currentSong.value = song
        _durationMs.value = song.durationMs
        _playbackPositionMs.value = 0L

        mediaController?.let { controller ->
            prepareQueueOnController(controller, effectiveQueue, song, 0L, autoPlay = true)
        }

        _isPlaying.value = true
        startProgressTicker()

        codecDetector.updateActiveTrackFormat(
            codec = song.format.label,
            sampleRateHz = song.sampleRateHz,
            bitDepth = song.bitDepth,
            bitrateKbps = song.bitrateKbps,
            isHiRes = song.isHiRes
        )
        updateWidgetSnapshot(song, true)
        persistQueueStateNow()
        recordPlayHistory(song)
    }

    // Handles ACTION_VIEW audio intents from external file managers.
    fun playExternalUri(uri: Uri) {
        scope.launch(Dispatchers.IO) {
            var title = uri.lastPathSegment?.substringAfterLast('/') ?: "Tệp âm thanh"
            var artist = "Nghệ sĩ chưa rõ"
            var album = "Mở từ bên ngoài"
            var duration = 0L
            var sampleRate = 0
            var bitrate = 0

            runCatching {
                val mmr = MediaMetadataRetriever()
                mmr.setDataSource(context, uri)
                mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }?.let { title = it }
                mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() }?.let { artist = it }
                mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.takeIf { it.isNotBlank() }?.let { album = it }
                mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let { duration = it }
                mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull()?.let { sampleRate = it }
                mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull()?.let { bitrate = it / 1000 }
                mmr.release()
            }

            val ext = title.substringAfterLast('.', "").lowercase()
            val fmt = when (ext) {
                "flac" -> AudioFormatType.FLAC
                "wav" -> AudioFormatType.WAV
                "dsf", "dff" -> AudioFormatType.DSD
                "alac" -> AudioFormatType.ALAC
                "m4a" -> AudioFormatType.M4A
                "aac" -> AudioFormatType.AAC
                "ogg", "opus" -> AudioFormatType.OGG
                else -> AudioFormatType.MP3
            }

            val externalSong = Song(
                id = -(System.currentTimeMillis() and 0x7FFFFFFF),
                title = title.substringBeforeLast('.').ifBlank { title },
                artist = artist,
                album = album,
                durationMs = duration,
                path = uri.toString(),
                format = fmt,
                sampleRateHz = sampleRate,
                bitrateKbps = bitrate
            )

            withContext(Dispatchers.Main) {
                playSong(externalSong, listOf(externalSong))
            }
        }
    }

    private fun recordPlayHistory(song: Song) {
        if (song.id <= 0L) return
        scope.launch(Dispatchers.IO) {
            runCatching {
                db.songDao().incrementPlayCount(song.id)
                db.playbackHistoryDao().insertHistory(
                    PlaybackHistoryEntity(
                        songId = song.id,
                        title = song.title,
                        artist = song.artist,
                        album = song.album,
                        durationMs = song.durationMs,
                        artworkUri = song.artworkUri,
                        playedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    private fun applySmartShuffleOrder(firstSong: Song, songs: List<Song>): List<Song> {
        val remaining = songs.filter { it.id != firstSong.id }.shuffled().toMutableList()
        val result = mutableListOf(firstSong)
        while (remaining.isNotEmpty()) {
            val prev = result.last()
            val candidateIdx = remaining.indexOfFirst {
                !it.artist.equals(prev.artist, ignoreCase = true) &&
                    !it.album.equals(prev.album, ignoreCase = true)
            }.takeIf { it >= 0 }
                ?: remaining.indexOfFirst { !it.artist.equals(prev.artist, ignoreCase = true) }.takeIf { it >= 0 }
                ?: 0
            result.add(remaining.removeAt(candidateIdx))
        }
        return result
    }

    fun seekTo(positionMs: Long) {
        val maxDur = _durationMs.value.coerceAtLeast(0L)
        val bounded = positionMs.coerceIn(0L, if (maxDur > 0L) maxDur else positionMs.coerceAtLeast(0L))
        _playbackPositionMs.value = bounded
        mediaController?.seekTo(bounded)
        updateWidgetSnapshot(_currentSong.value, _isPlaying.value)
    }

    fun playNext(forceWrap: Boolean = true) {
        val controller = mediaController
        if (controller != null && controller.mediaItemCount > 0) {
            if (controller.hasNextMediaItem()) {
                controller.seekToNextMediaItem()
                controller.play()
                return
            } else if (forceWrap) {
                controller.seekTo(0, 0L)
                controller.play()
                return
            }
        }
        val q = _queue.value
        val cur = _currentSong.value
        if (q.isNotEmpty() && cur != null) {
            val currentIndex = q.indexOfFirst { it.id == cur.id }
            val nextIndex = if (currentIndex >= q.size - 1) {
                if (forceWrap) 0 else -1
            } else currentIndex + 1
            if (nextIndex >= 0) {
                playSong(q[nextIndex], q)
            } else {
                pause()
                seekTo(0L)
            }
        }
    }

    fun playPrevious() {
        if (_playbackPositionMs.value > 3000L) {
            seekTo(0L)
            return
        }
        val controller = mediaController
        if (controller != null && controller.mediaItemCount > 0) {
            if (controller.hasPreviousMediaItem()) {
                controller.seekToPreviousMediaItem()
                controller.play()
                return
            } else if (controller.mediaItemCount > 1) {
                controller.seekTo(controller.mediaItemCount - 1, 0L)
                controller.play()
                return
            }
        }
        val q = _queue.value
        val cur = _currentSong.value
        if (q.isNotEmpty() && cur != null) {
            val currentIndex = q.indexOfFirst { it.id == cur.id }
            val prevIndex = if (currentIndex > 0) currentIndex - 1 else q.size - 1
            playSong(q[prevIndex], q)
        } else {
            seekTo(0L)
        }
    }

    fun toggleShuffle() {
        val newVal = !_isShuffle.value
        _isShuffle.value = newVal
        mediaController?.shuffleModeEnabled = newVal
        scope.launch(Dispatchers.IO) { preferences.setShuffle(newVal) }
        updateWidgetSnapshot(_currentSong.value, _isPlaying.value)
    }

    fun toggleRepeat() {
        val newMode = when (_repeatMode.value) {
            AppRepeatMode.OFF -> AppRepeatMode.ALL
            AppRepeatMode.ALL -> AppRepeatMode.ONE
            AppRepeatMode.ONE -> AppRepeatMode.OFF
        }
        _repeatMode.value = newMode
        mediaController?.repeatMode = toExoRepeatMode(newMode)
        scope.launch(Dispatchers.IO) { preferences.setRepeatMode(newMode.name) }
        updateWidgetSnapshot(_currentSong.value, _isPlaying.value)
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        _playbackSpeed.value = clamped
        mediaController?.playbackParameters = PlaybackParameters(clamped)
        scope.launch(Dispatchers.IO) { preferences.setPlaybackSpeed(clamped) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        _themeMode.value = mode
        scope.launch(Dispatchers.IO) { preferences.setThemeMode(mode.name) }
    }

    fun setFavoriteSortOrder(order: FavoriteSortOrder) {
        _favoriteSortOrder.value = order
        scope.launch(Dispatchers.IO) { preferences.setFavoriteSortOrder(order.name) }
    }

    fun setSongSortOrder(order: SongSortOrder) {
        _songSortOrder.value = order
        scope.launch(Dispatchers.IO) { preferences.setSongSortOrder(order.name) }
    }

    fun setCrossfadeSeconds(sec: Int) {
        val clamped = sec.coerceIn(0, 10)
        _crossfadeSeconds.value = clamped
        scope.launch(Dispatchers.IO) { preferences.setCrossfadeSeconds(clamped) }
    }

    fun setReplayGainMode(mode: String) {
        _replayGainMode.value = mode
        applyReplayGainVolume(_currentSong.value)
        scope.launch(Dispatchers.IO) { preferences.setReplayGainMode(mode) }
    }

    fun setGapless(enabled: Boolean) {
        _isGapless.value = enabled
        scope.launch(Dispatchers.IO) { preferences.setGapless(enabled) }
    }

    fun setSmartShuffle(enabled: Boolean) {
        _isSmartShuffle.value = enabled
        scope.launch(Dispatchers.IO) { preferences.setSmartShuffle(enabled) }
    }

    fun setSleepFadeEnabled(enabled: Boolean) {
        _isSleepFadeEnabled.value = enabled
        scope.launch(Dispatchers.IO) { preferences.setSleepFadeEnabled(enabled) }
    }

    fun setShowLockScreenArtwork(enabled: Boolean) {
        _showLockScreenArtwork.value = enabled
        scope.launch(Dispatchers.IO) { preferences.setShowLockScreenArtwork(enabled) }
    }

    // EQ & Audiophile persistence wrappers
    fun setEqEnabled(enabled: Boolean) {
        audiophileEngine.setEqEnabled(enabled)
        scope.launch(Dispatchers.IO) { preferences.setEqEnabled(enabled) }
    }

    fun applyEqPreset(preset: com.meomusic.app.data.model.EqPreset) {
        audiophileEngine.applyPreset(preset)
        scope.launch(Dispatchers.IO) {
            preferences.setEqPresetId(preset.id)
            preferences.setEqBands(preset.bands)
        }
    }

    fun setEqBandGain(bandIndex: Int, gainDb: Float) {
        audiophileEngine.setBandGain(bandIndex, gainDb)
        val bands = audiophileEngine.currentBands.value
        scope.launch(Dispatchers.IO) {
            preferences.setEqPresetId("custom")
            preferences.setEqBands(bands)
        }
    }

    fun setBassBoost(strength: Int) {
        audiophileEngine.setBassBoost(strength)
        scope.launch(Dispatchers.IO) { preferences.setBassBoostStrength(strength) }
    }

    fun setPureAudioMode(enabled: Boolean) {
        audiophileEngine.setPureAudioMode(enabled)
        applyReplayGainVolume(_currentSong.value)
        scope.launch(Dispatchers.IO) { preferences.setPureAudioMode(enabled) }
    }

    // Favorites
    fun toggleFavorite(song: Song) {
        setFavorite(song, !song.isFavorite)
    }

    fun setFavorite(song: Song, isFav: Boolean) {
        if (_currentSong.value?.id == song.id) {
            val updated = song.copy(isFavorite = isFav)
            _currentSong.value = updated
            updateWidgetSnapshot(updated, _isPlaying.value)
        }
        _queue.value = _queue.value.map {
            if (it.id == song.id) it.copy(isFavorite = isFav) else it
        }
        scope.launch(Dispatchers.IO) {
            db.songDao().setFavorite(song.id, isFav)
        }
    }

    fun setFavoriteBatch(songs: List<Song>, isFav: Boolean) {
        val ids = songs.map { it.id }.toSet()
        _currentSong.value?.let { cur ->
            if (cur.id in ids) {
                val updated = cur.copy(isFavorite = isFav)
                _currentSong.value = updated
                updateWidgetSnapshot(updated, _isPlaying.value)
            }
        }
        _queue.value = _queue.value.map { if (it.id in ids) it.copy(isFavorite = isFav) else it }
        scope.launch(Dispatchers.IO) {
            songs.forEach { db.songDao().setFavorite(it.id, isFav) }
        }
    }

    fun setFavoriteWithCategory(song: Song, category: SmartFavoriteCategory) {
        if (_currentSong.value?.id == song.id) {
            val updated = song.copy(isFavorite = true, favoriteCategory = category.name)
            _currentSong.value = updated
            updateWidgetSnapshot(updated, _isPlaying.value)
        }
        _queue.value = _queue.value.map {
            if (it.id == song.id) it.copy(isFavorite = true, favoriteCategory = category.name) else it
        }
        scope.launch(Dispatchers.IO) {
            db.songDao().setFavoriteWithCategory(song.id, true, category.name)
        }
    }

    // Queue management (synced directly with MediaController!)
    fun playNextSong(song: Song) {
        val currentList = _queue.value.toMutableList()
        val cur = _currentSong.value
        val existingIdx = currentList.indexOfFirst { it.id == song.id }
        val curIdx = if (cur != null) currentList.indexOfFirst { it.id == cur.id } else -1

        if (existingIdx >= 0 && existingIdx == curIdx) return

        val insertIdx = if (curIdx >= 0) curIdx + 1 else 0
        if (existingIdx >= 0) {
            currentList.removeAt(existingIdx)
            val adjustedIdx = if (existingIdx < insertIdx) insertIdx - 1 else insertIdx
            val targetIdx = adjustedIdx.coerceIn(0, currentList.size)
            currentList.add(targetIdx, song)
            mediaController?.moveMediaItem(existingIdx, targetIdx)
        } else {
            val targetIdx = insertIdx.coerceIn(0, currentList.size)
            currentList.add(targetIdx, song)
            mediaController?.addMediaItem(targetIdx, buildMediaItem(song))
        }
        _queue.value = currentList
        persistQueueStateNow()
    }

    fun addToQueue(song: Song) {
        val currentList = _queue.value.toMutableList()
        if (currentList.none { it.id == song.id }) {
            currentList.add(song)
            _queue.value = currentList
            mediaController?.addMediaItem(buildMediaItem(song))
            persistQueueStateNow()
        }
    }

    fun removeFromQueue(songId: Long) {
        val idx = _queue.value.indexOfFirst { it.id == songId }
        if (idx < 0) return
        val updated = _queue.value.toMutableList().apply { removeAt(idx) }
        _queue.value = updated
        mediaController?.let { controller ->
            if (idx < controller.mediaItemCount) {
                controller.removeMediaItem(idx)
            }
        }
        if (_currentSong.value?.id == songId) {
            if (updated.isNotEmpty()) {
                val nextSong = updated[idx.coerceAtMost(updated.lastIndex)]
                _currentSong.value = nextSong
                _durationMs.value = nextSong.durationMs
            } else {
                pause()
                _currentSong.value = null
                _durationMs.value = 0L
                _playbackPositionMs.value = 0L
                WidgetPreferences.clearPlaybackSnapshot(context)
            }
        }
        persistQueueStateNow()
    }

    fun reorderQueue(fromIndex: Int, toIndex: Int) {
        val list = _queue.value.toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        _queue.value = list
        mediaController?.let { controller ->
            if (fromIndex < controller.mediaItemCount && toIndex < controller.mediaItemCount) {
                controller.moveMediaItem(fromIndex, toIndex)
            }
        }
        persistQueueStateNow()
    }

    fun clearQueue() {
        mediaController?.clearMediaItems()
        _queue.value = emptyList()
        _currentSong.value = null
        _isPlaying.value = false
        _playbackPositionMs.value = 0L
        _durationMs.value = 0L
        stopProgressTicker()
        WidgetPreferences.clearPlaybackSnapshot(context)
        persistQueueStateNow()
    }

    fun playQueueIndex(index: Int) {
        val q = _queue.value
        if (index !in q.indices) return
        val controller = mediaController
        if (controller != null && index < controller.mediaItemCount) {
            controller.seekTo(index, 0L)
            controller.play()
            onActiveSongChanged(q[index], recordHistory = true)
        } else {
            playSong(q[index], q)
        }
    }

    // Sleep Timer
    fun setSleepTimerMinutes(minutes: Int) {
        cancelSleepTimer()
        isSleepAtEndOfSong = false
        val totalSecs = minutes * 60L
        _sleepTimerRemainingSeconds.value = totalSecs

        sleepTimerJob = scope.launch {
            var rem = totalSecs
            while (rem > 0) {
                delay(1000L)
                rem--
                _sleepTimerRemainingSeconds.value = rem
            }
            if (_isSleepFadeEnabled.value) {
                executeSleepFadeThenPause()
            } else {
                pause()
            }
            _sleepTimerRemainingSeconds.value = null
        }
    }

    private suspend fun executeSleepFadeThenPause() {
        val baseVol = computeTargetVolume(_currentSong.value)
        for (step in listOf(0.8f, 0.6f, 0.4f, 0.2f, 0.0f)) {
            mediaController?.volume = baseVol * step
            delay(400L)
        }
        pause()
        mediaController?.volume = baseVol
    }

    fun setSleepTimerEndOfSong() {
        cancelSleepTimer()
        isSleepAtEndOfSong = true
        val remMs = (_durationMs.value - _playbackPositionMs.value).coerceAtLeast(0L)
        _sleepTimerRemainingSeconds.value = remMs / 1000L

        sleepTimerJob = scope.launch {
            while (isSleepAtEndOfSong && isActive) {
                val rem = ((_durationMs.value - _playbackPositionMs.value) / 1000L).coerceAtLeast(0L)
                _sleepTimerRemainingSeconds.value = rem
                delay(1000L)
            }
        }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        isSleepAtEndOfSong = false
        _sleepTimerRemainingSeconds.value = null
    }

    // Song Tag / Pin / Mojibake / Lyrics / Delete
    fun togglePinSong(song: Song) {
        val newPinned = !song.isPinned
        if (_currentSong.value?.id == song.id) {
            _currentSong.value = song.copy(isPinned = newPinned)
        }
        scope.launch(Dispatchers.IO) { db.songDao().setPinned(song.id, newPinned) }
    }

    fun updateSongTags(songId: Long, title: String, artist: String, album: String, genre: String, year: Int) {
        scope.launch(Dispatchers.IO) {
            db.songDao().updateSongTags(songId, title, artist, album, genre, year)
            if (_currentSong.value?.id == songId) {
                withContext(Dispatchers.Main) {
                    _currentSong.value = _currentSong.value?.copy(
                        title = title,
                        artist = artist,
                        album = album,
                        genre = genre,
                        year = year
                    )
                    updateWidgetSnapshot(_currentSong.value, _isPlaying.value)
                }
            }
        }
    }

    fun updateSongLyrics(songId: Long, lyricsText: String?) {
        scope.launch(Dispatchers.IO) {
            db.songDao().updateSongLyrics(songId, lyricsText)
            if (_currentSong.value?.id == songId) {
                withContext(Dispatchers.Main) {
                    _currentSong.value = _currentSong.value?.copy(lyricsText = lyricsText)
                }
            }
        }
    }

    fun cleanAllMojibakeSongs(onComplete: ((Int) -> Unit)? = null) {
        scope.launch(Dispatchers.IO) {
            var fixedCount = 0
            runCatching {
                val allSongs = db.songDao().getAllSongsList()
                for (song in allSongs) {
                    if (VietnameseMetadataCleaner.hasCjkOrMojibake(song.title) ||
                        VietnameseMetadataCleaner.hasCjkOrMojibake(song.artist) ||
                        VietnameseMetadataCleaner.hasCjkOrMojibake(song.album)
                    ) {
                        val fixedTitle = VietnameseMetadataCleaner.cleanMetadata(song.title, song.path, false)
                        val fixedArtist = VietnameseMetadataCleaner.cleanMetadata(song.artist, song.path, true)
                        val fixedAlbum = VietnameseMetadataCleaner.cleanMetadata(song.album, song.path, false)
                        db.songDao().updateSongTags(song.id, fixedTitle, fixedArtist, fixedAlbum, song.genre, song.year)
                        fixedCount++
                        if (_currentSong.value?.id == song.id) {
                            withContext(Dispatchers.Main) {
                                _currentSong.value = _currentSong.value?.copy(
                                    title = fixedTitle,
                                    artist = fixedArtist,
                                    album = fixedAlbum
                                )
                            }
                        }
                    }
                }
            }
            withContext(Dispatchers.Main) { onComplete?.invoke(fixedCount) }
        }
    }

    fun deleteSong(song: Song, deleteFileFromStorage: Boolean = false, onComplete: ((Boolean) -> Unit)? = null) {
        deleteSongs(listOf(song), deleteFileFromStorage) { count ->
            onComplete?.invoke(count > 0)
        }
    }

    fun deleteSongs(songs: List<Song>, deleteFilesFromStorage: Boolean = false, onComplete: ((Int) -> Unit)? = null) {
        scope.launch(Dispatchers.IO) {
            val songIds = songs.map { it.id }
            withContext(Dispatchers.Main) {
                songIds.forEach { removeFromQueue(it) }
            }
            db.songDao().deleteSongsByIds(songIds)
            db.playlistDao().removeSongsFromAllPlaylists(songIds)
            db.playlistDao().getAllPlaylistsList().forEach { pl ->
                db.playlistDao().updatePlaylistSongCount(pl.id)
            }

            if (deleteFilesFromStorage) {
                songs.forEach { song ->
                    runCatching {
                        if (song.path.isNotBlank() && !song.path.startsWith("content://")) {
                            val f = File(song.path)
                            if (f.exists()) f.delete()
                        }
                        if (song.id > 0L) {
                            val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, song.id)
                            context.contentResolver.delete(uri, null, null)
                        }
                    }
                }
            }
            withContext(Dispatchers.Main) { onComplete?.invoke(songs.size) }
        }
    }

    // Complete Playlist Operations (All bugs fixed!)
    fun createPlaylist(
        name: String,
        description: String = "",
        initialSongIds: List<Long> = emptyList(),
        onCreated: ((Long) -> Unit)? = null
    ) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return
        scope.launch(Dispatchers.IO) {
            val newId = db.playlistDao().insertPlaylist(
                PlaylistEntity(
                    name = cleanName,
                    description = description.trim(),
                    artworkUri = null,
                    songCount = 0,
                    isAiGenerated = false
                )
            )
            if (initialSongIds.isNotEmpty()) {
                val refs = initialSongIds.distinct().mapIndexed { idx, sid ->
                    PlaylistSongCrossRef(playlistId = newId, songId = sid, orderIndex = idx)
                }
                db.playlistDao().insertPlaylistSongCrossRefs(refs)
                db.playlistDao().updatePlaylistSongCount(newId)
            }
            withContext(Dispatchers.Main) { onCreated?.invoke(newId) }
        }
    }

    fun renamePlaylist(playlistId: Long, newName: String) {
        val clean = newName.trim()
        if (clean.isBlank()) return
        scope.launch(Dispatchers.IO) {
            db.playlistDao().renamePlaylist(playlistId, clean)
        }
    }

    fun deletePlaylist(playlistId: Long) {
        scope.launch(Dispatchers.IO) {
            db.playlistDao().clearPlaylistSongs(playlistId)
            db.playlistDao().deletePlaylist(playlistId)
        }
    }

    fun duplicatePlaylist(playlistId: Long) {
        scope.launch(Dispatchers.IO) {
            val original = db.playlistDao().getPlaylistById(playlistId) ?: return@launch
            val songIds = db.playlistDao().getSongIdsForPlaylist(playlistId)
            val newPid = db.playlistDao().insertPlaylist(
                PlaylistEntity(
                    name = "${original.name} (Bản sao)",
                    description = original.description,
                    artworkUri = original.artworkUri,
                    songCount = songIds.size
                )
            )
            if (songIds.isNotEmpty()) {
                val refs = songIds.mapIndexed { idx, sid ->
                    PlaylistSongCrossRef(playlistId = newPid, songId = sid, orderIndex = idx)
                }
                db.playlistDao().insertPlaylistSongCrossRefs(refs)
            }
            db.playlistDao().updatePlaylistSongCount(newPid)
        }
    }

    fun addSongsToPlaylist(playlistId: Long, songIds: List<Long>, onComplete: ((Int) -> Unit)? = null) {
        scope.launch(Dispatchers.IO) {
            var nextOrder = (db.playlistDao().getMaxOrderIndex(playlistId) ?: -1) + 1
            val toInsert = mutableListOf<PlaylistSongCrossRef>()
            for (sid in songIds.distinct()) {
                if (db.playlistDao().existsInPlaylist(playlistId, sid) == 0) {
                    toInsert.add(PlaylistSongCrossRef(playlistId = playlistId, songId = sid, orderIndex = nextOrder++))
                }
            }
            if (toInsert.isNotEmpty()) {
                db.playlistDao().insertPlaylistSongCrossRefs(toInsert)
                db.playlistDao().updatePlaylistSongCount(playlistId)
            }
            withContext(Dispatchers.Main) { onComplete?.invoke(toInsert.size) }
        }
    }

    fun removeSongFromPlaylist(playlistId: Long, songId: Long) {
        scope.launch(Dispatchers.IO) {
            db.playlistDao().removeSongFromPlaylist(playlistId, songId)
            db.playlistDao().updatePlaylistSongCount(playlistId)
        }
    }

    fun reorderPlaylistSongs(playlistId: Long, orderedSongIds: List<Long>) {
        scope.launch(Dispatchers.IO) {
            val refs = orderedSongIds.mapIndexed { index, sid ->
                PlaylistSongCrossRef(playlistId = playlistId, songId = sid, orderIndex = index)
            }
            db.playlistDao().replacePlaylistCrossRefs(playlistId, refs)
            db.playlistDao().updatePlaylistSongCount(playlistId)
        }
    }

    fun saveQueueAsPlaylist(playlistName: String, onCreated: ((Long) -> Unit)? = null) {
        val q = _queue.value.filter { it.id > 0L }
        if (q.isEmpty()) return
        createPlaylist(
            name = playlistName,
            description = "Lưu từ hàng đợi phát nhạc (${q.size} bài)",
            initialSongIds = q.map { it.id },
            onCreated = onCreated
        )
    }

    // Real Lyrics (zero fake hardcoded lyrics!)
    suspend fun loadLyricsForSong(song: Song?): List<LyricsLine> = withContext(Dispatchers.IO) {
        if (song == null) return@withContext emptyList()
        LyricsLoader.loadLyrics(song.path, song.lyricsText)
    }

    // Real Music Wrapped computed from Room DB (zero fake stats!)
    suspend fun loadRealMusicWrappedData(): MusicWrappedData = withContext(Dispatchers.IO) {
        val allSongs = db.songDao().getAllSongsList().map { it.toSong() }
        val playedSongs = allSongs.filter { it.playCount > 0 }.sortedByDescending { it.playCount }
        if (playedSongs.isEmpty()) {
            return@withContext MusicWrappedData()
        }
        val topSong = playedSongs.first()
        val topArtist = playedSongs.groupBy { it.artist }
            .maxByOrNull { (_, list) -> list.sumOf { it.playCount } }?.key ?: topSong.artist
        val topAlbum = playedSongs.groupBy { it.album }
            .maxByOrNull { (_, list) -> list.sumOf { it.playCount } }?.key ?: topSong.album
        val topGenre = playedSongs.filter { it.genre.isNotBlank() }
            .groupBy { it.genre }
            .maxByOrNull { (_, list) -> list.sumOf { it.playCount } }?.key ?: topSong.format.label
        val totalMs = playedSongs.sumOf { it.playCount.toLong() * it.durationMs }
        val totalHours = (totalMs / 3600000f * 10f).toInt() / 10f
        val totalPlays = playedSongs.sumOf { it.playCount }

        MusicWrappedData(
            topArtist = topArtist,
            topSong = topSong.title,
            topAlbum = topAlbum,
            topGenre = topGenre,
            totalListeningHours = totalHours,
            totalSongsPlayed = totalPlays,
            topSongs = playedSongs.take(5)
        )
    }

    // Real Backup / Restore & M3U Export / Import
    suspend fun exportBackupJson(): String = backupManager.exportBackupJson()

    suspend fun importBackupJson(json: String): Result<RestoreResult> = backupManager.importBackupJson(json)

    suspend fun exportPlaylistM3u(playlistId: Long): String = backupManager.exportPlaylistToM3u(playlistId)

    suspend fun importPlaylistM3u(name: String, m3uContent: String): Result<Int> =
        backupManager.importPlaylistFromM3u(name, m3uContent)

    private fun updateWidgetSnapshot(song: Song?, playing: Boolean) {
        if (song != null) {
            val artUri = song.artworkUri
            val accent = if (artUri != null && artUri == cachedAlbumAccentUri) cachedAlbumAccentHex else 0L
            WidgetPreferences.updatePlaybackSnapshot(
                context = context,
                title = song.title,
                artist = song.artist,
                artworkUri = artUri,
                isPlaying = playing,
                qualityLabel = song.qualityBadgeText,
                notifyWidget = true,
                songId = song.id,
                isFavorite = song.isFavorite,
                isShuffle = _isShuffle.value,
                repeatMode = _repeatMode.value.name,
                positionMs = _playbackPositionMs.value,
                durationMs = _durationMs.value.takeIf { it > 0L } ?: song.durationMs,
                albumAccentHex = accent
            )
            if (!artUri.isNullOrBlank() && artUri != cachedAlbumAccentUri) {
                extractAlbumAccentForWidget(song.id, artUri)
            }
        } else {
            cachedAlbumAccentUri = null
            cachedAlbumAccentHex = 0L
            WidgetPreferences.clearPlaybackSnapshot(context, notifyWidget = true)
        }
    }

    private fun extractAlbumAccentForWidget(songId: Long, artworkUri: String) {
        scope.launch(Dispatchers.IO) {
            val colorInt = runCatching {
                context.contentResolver.openInputStream(Uri.parse(artworkUri))?.use { stream ->
                    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                    val bmp = BitmapFactory.decodeStream(stream, null, opts) ?: return@use null
                    val palette = Palette.from(bmp).generate()
                    bmp.recycle()
                    palette.getVibrantColor(
                        palette.getLightVibrantColor(
                            palette.getDominantColor(0)
                        )
                    )
                }
            }.getOrNull() ?: 0
            val colorHex = if (colorInt != 0) (colorInt.toLong() and 0xFFFFFFFFL) else 0L
            withContext(Dispatchers.Main) {
                cachedAlbumAccentUri = artworkUri
                cachedAlbumAccentHex = colorHex
                val cur = _currentSong.value
                if (cur != null && cur.id == songId && colorHex != 0L) {
                    WidgetPreferences.updatePlaybackSnapshot(
                        context = context,
                        title = cur.title,
                        artist = cur.artist,
                        artworkUri = cur.artworkUri,
                        isPlaying = _isPlaying.value,
                        qualityLabel = cur.qualityBadgeText,
                        notifyWidget = true,
                        songId = cur.id,
                        isFavorite = cur.isFavorite,
                        isShuffle = _isShuffle.value,
                        repeatMode = _repeatMode.value.name,
                        positionMs = _playbackPositionMs.value,
                        durationMs = _durationMs.value.takeIf { it > 0L } ?: cur.durationMs,
                        albumAccentHex = colorHex
                    )
                }
            }
        }
    }

    private fun persistQueueStateNow() {
        val ids = _queue.value.map { it.id }.filter { it > 0L }.take(300)
        val curId = _currentSong.value?.id?.takeIf { it > 0L } ?: -1L
        val pos = _playbackPositionMs.value
        scope.launch(Dispatchers.IO) {
            preferences.saveQueueState(ids, curId, pos)
        }
    }

    private fun toExoRepeatMode(mode: AppRepeatMode): Int = when (mode) {
        AppRepeatMode.OFF -> Player.REPEAT_MODE_OFF
        AppRepeatMode.ALL -> Player.REPEAT_MODE_ALL
        AppRepeatMode.ONE -> Player.REPEAT_MODE_ONE
    }

    private fun fromExoRepeatMode(exoMode: Int): AppRepeatMode = when (exoMode) {
        Player.REPEAT_MODE_ALL -> AppRepeatMode.ALL
        Player.REPEAT_MODE_ONE -> AppRepeatMode.ONE
        else -> AppRepeatMode.OFF
    }

    companion object {
        @Volatile
        private var INSTANCE: MusicPlayerController? = null

        fun getInstance(context: Context): MusicPlayerController {
            return INSTANCE ?: synchronized(this) {
                val instance = MusicPlayerController(context.applicationContext)
                INSTANCE = instance
                instance
            }
        }
    }
}
