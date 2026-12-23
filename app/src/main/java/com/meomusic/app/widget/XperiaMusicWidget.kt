package com.meomusic.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.meomusic.app.MainActivity
import com.meomusic.app.R
import com.meomusic.app.data.model.Song
import com.meomusic.app.playback.AudioPlaybackService
import com.meomusic.app.playback.MusicPlayerController
import java.io.File
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
class XperiaMusicWidgetReceiver : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        scheduleMidnightRefresh(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        cancelMidnightRefresh(context)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        for (appWidgetId in appWidgetIds) {
            WidgetPreferences.deleteConfigForWidget(context, appWidgetId)
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
        if (appWidgetIds.isNotEmpty()) {
            scheduleMidnightRefresh(context)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        updateAppWidget(context, appWidgetManager, appWidgetId, newOptions)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_PLAY_PAUSE,
            ACTION_NEXT,
            ACTION_PREVIOUS,
            ACTION_SHUFFLE,
            ACTION_REPEAT,
            ACTION_FAVORITE -> handlePlaybackAction(context, intent.action!!)
            ACTION_MIDNIGHT_REFRESH -> {
                requestUpdate(context)
                scheduleMidnightRefresh(context)
            }
        }
    }

    private fun handlePlaybackAction(context: Context, action: String) {
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        val finished = AtomicBoolean(false)
        val mainHandler = Handler(Looper.getMainLooper())

        fun finishSafely() {
            if (finished.compareAndSet(false, true)) {
                runCatching { pendingResult.finish() }
            }
        }

        // Guard against BroadcastReceiver ANR timeout
        val timeoutRunnable = Runnable { finishSafely() }
        mainHandler.postDelayed(timeoutRunnable, 6000L)

        try {
            val sessionToken = SessionToken(
                appContext,
                ComponentName(appContext, AudioPlaybackService::class.java)
            )
            val controllerFuture = MediaController.Builder(appContext, sessionToken).buildAsync()
            controllerFuture.addListener({
                try {
                    val mediaController = runCatching { controllerFuture.get() }.getOrNull()
                    val playerController = runCatching {
                        MusicPlayerController.getInstance(appContext)
                    }.getOrNull()

                    executePlaybackCommand(appContext, action, mediaController, playerController)
                    requestUpdate(appContext)
                } finally {
                    runCatching { MediaController.releaseFuture(controllerFuture) }
                    mainHandler.removeCallbacks(timeoutRunnable)
                    finishSafely()
                }
            }, ContextCompat.getMainExecutor(appContext))
        } catch (_: Exception) {
            mainHandler.removeCallbacks(timeoutRunnable)
            finishSafely()
        }
    }

    private fun executePlaybackCommand(
        context: Context,
        action: String,
        mediaController: MediaController?,
        playerController: MusicPlayerController?
    ) {
        val existing = WidgetPreferences.getPlaybackSnapshot(context)
        val currentSong = playerController?.currentSong?.value
        val hasPlayerQueue = playerController != null && playerController.queue.value.isNotEmpty()
        val hasSessionMedia = mediaController != null && mediaController.mediaItemCount > 0

        when (action) {
            ACTION_PLAY_PAUSE -> {
                when {
                    hasSessionMedia && mediaController != null -> {
                        if (mediaController.isPlaying) {
                            mediaController.pause()
                            syncSnapshotFromControllers(context, currentSong, playerController, mediaController, isPlayingOverride = false)
                        } else {
                            mediaController.play()
                            syncSnapshotFromControllers(context, currentSong, playerController, mediaController, isPlayingOverride = true)
                        }
                    }
                    playerController != null && currentSong != null -> {
                        if (playerController.isPlaying.value) {
                            playerController.pause()
                            syncSnapshotFromControllers(context, currentSong, playerController, mediaController, isPlayingOverride = false)
                        } else {
                            playerController.playSong(currentSong, playerController.queue.value)
                            syncSnapshotFromControllers(context, currentSong, playerController, mediaController, isPlayingOverride = true)
                        }
                    }
                    else -> openMainActivity(context, openNowPlaying = false)
                }
            }

            ACTION_NEXT -> {
                when {
                    hasPlayerQueue && playerController != null && currentSong != null -> {
                        playerController.playNext()
                        syncSnapshotFromControllers(
                            context,
                            playerController.currentSong.value,
                            playerController,
                            mediaController
                        )
                    }
                    hasSessionMedia && mediaController != null -> {
                        if (mediaController.hasNextMediaItem()) {
                            mediaController.seekToNext()
                        } else {
                            mediaController.seekTo(0L)
                        }
                        syncSnapshotFromControllers(context, currentSong, playerController, mediaController)
                    }
                    else -> openMainActivity(context, openNowPlaying = false)
                }
            }

            ACTION_PREVIOUS -> {
                when {
                    hasPlayerQueue && playerController != null && currentSong != null -> {
                        playerController.playPrevious()
                        syncSnapshotFromControllers(
                            context,
                            playerController.currentSong.value,
                            playerController,
                            mediaController
                        )
                    }
                    hasSessionMedia && mediaController != null -> {
                        if (mediaController.currentPosition > 3000L) {
                            mediaController.seekTo(0L)
                        } else if (mediaController.hasPreviousMediaItem()) {
                            mediaController.seekToPrevious()
                        } else {
                            mediaController.seekTo(0L)
                        }
                        syncSnapshotFromControllers(context, currentSong, playerController, mediaController)
                    }
                    else -> openMainActivity(context, openNowPlaying = false)
                }
            }

            ACTION_SHUFFLE -> {
                if (playerController != null) {
                    playerController.toggleShuffle()
                    syncSnapshotFromControllers(
                        context,
                        playerController.currentSong.value,
                        playerController,
                        mediaController
                    )
                } else if (mediaController != null) {
                    val nextShuffle = !mediaController.shuffleModeEnabled
                    mediaController.shuffleModeEnabled = nextShuffle
                    WidgetPreferences.updatePlaybackSnapshot(
                        context = context,
                        title = existing.title,
                        artist = existing.artist,
                        artworkUri = existing.artworkUri,
                        isPlaying = existing.isPlaying,
                        qualityLabel = existing.qualityLabel,
                        notifyWidget = false,
                        songId = existing.songId,
                        isFavorite = existing.isFavorite,
                        isShuffle = nextShuffle,
                        repeatMode = existing.repeatMode,
                        positionMs = existing.positionMs,
                        durationMs = existing.durationMs,
                        albumAccentHex = existing.albumAccentHex
                    )
                }
            }

            ACTION_REPEAT -> {
                if (playerController != null) {
                    playerController.toggleRepeat()
                    syncSnapshotFromControllers(
                        context,
                        playerController.currentSong.value,
                        playerController,
                        mediaController
                    )
                } else if (mediaController != null) {
                    val nextExoRepeat = when (mediaController.repeatMode) {
                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        else -> Player.REPEAT_MODE_OFF
                    }
                    mediaController.repeatMode = nextExoRepeat
                    val nextLabel = when (nextExoRepeat) {
                        Player.REPEAT_MODE_ALL -> "ALL"
                        Player.REPEAT_MODE_ONE -> "ONE"
                        else -> "OFF"
                    }
                    WidgetPreferences.updatePlaybackSnapshot(
                        context = context,
                        title = existing.title,
                        artist = existing.artist,
                        artworkUri = existing.artworkUri,
                        isPlaying = existing.isPlaying,
                        qualityLabel = existing.qualityLabel,
                        notifyWidget = false,
                        songId = existing.songId,
                        isFavorite = existing.isFavorite,
                        isShuffle = existing.isShuffle,
                        repeatMode = nextLabel,
                        positionMs = existing.positionMs,
                        durationMs = existing.durationMs,
                        albumAccentHex = existing.albumAccentHex
                    )
                }
            }

            ACTION_FAVORITE -> {
                if (playerController != null) {
                    val song = playerController.currentSong.value
                    if (song != null) {
                        playerController.toggleFavorite(song)
                        syncSnapshotFromControllers(
                            context,
                            playerController.currentSong.value,
                            playerController,
                            mediaController
                        )
                    } else {
                        openMainActivity(context, openNowPlaying = false)
                    }
                } else {
                    openMainActivity(context, openNowPlaying = false)
                }
            }
        }
    }

    private fun syncSnapshotFromControllers(
        context: Context,
        song: Song?,
        playerController: MusicPlayerController?,
        mediaController: MediaController?,
        isPlayingOverride: Boolean? = null
    ) {
        val existing = WidgetPreferences.getPlaybackSnapshot(context)
        val metadata = mediaController?.mediaMetadata
        val title = song?.title
            ?: metadata?.title?.toString()?.takeIf { it.isNotBlank() }
            ?: existing.title
        val artist = song?.artist
            ?: metadata?.artist?.toString()?.takeIf { it.isNotBlank() }
            ?: existing.artist
        val artworkUri = song?.artworkUri
            ?: metadata?.artworkUri?.toString()?.takeIf { it.isNotBlank() }
            ?: existing.artworkUri
        val quality = song?.qualityBadgeText ?: existing.qualityLabel
        val isPlaying = isPlayingOverride
            ?: mediaController?.isPlaying
            ?: playerController?.isPlaying?.value
            ?: existing.isPlaying
        val isShuffle = playerController?.isShuffle?.value
            ?: mediaController?.shuffleModeEnabled
            ?: existing.isShuffle
        val repeatMode = playerController?.repeatMode?.value?.name
            ?: mediaController?.let {
                when (it.repeatMode) {
                    Player.REPEAT_MODE_ALL -> "ALL"
                    Player.REPEAT_MODE_ONE -> "ONE"
                    else -> "OFF"
                }
            }
            ?: existing.repeatMode
        val positionMs = mediaController?.currentPosition?.coerceAtLeast(0L)
            ?: playerController?.playbackPositionMs?.value
            ?: existing.positionMs
        val durationMs = mediaController?.duration?.takeIf { it > 0L }
            ?: song?.durationMs?.takeIf { it > 0L }
            ?: playerController?.durationMs?.value?.takeIf { it > 0L }
            ?: existing.durationMs

        WidgetPreferences.updatePlaybackSnapshot(
            context = context,
            title = title,
            artist = artist,
            artworkUri = artworkUri,
            isPlaying = isPlaying,
            qualityLabel = quality,
            notifyWidget = false,
            songId = song?.id ?: existing.songId,
            isFavorite = song?.isFavorite ?: existing.isFavorite,
            isShuffle = isShuffle,
            repeatMode = repeatMode,
            positionMs = positionMs,
            durationMs = durationMs,
            albumAccentHex = existing.albumAccentHex
        )
    }

    private fun openMainActivity(context: Context, openNowPlaying: Boolean) {
        runCatching {
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                if (openNowPlaying) {
                    putExtra(AudioPlaybackService.EXTRA_OPEN_NOW_PLAYING, true)
                }
            }
            context.startActivity(launchIntent)
        }
    }

    companion object {
        const val ACTION_PLAY_PAUSE = "com.meomusic.app.ACTION_WIDGET_PLAY_PAUSE"
        const val ACTION_NEXT = "com.meomusic.app.ACTION_WIDGET_NEXT"
        const val ACTION_PREVIOUS = "com.meomusic.app.ACTION_WIDGET_PREVIOUS"
        const val ACTION_SHUFFLE = "com.meomusic.app.ACTION_WIDGET_SHUFFLE"
        const val ACTION_REPEAT = "com.meomusic.app.ACTION_WIDGET_REPEAT"
        const val ACTION_FAVORITE = "com.meomusic.app.ACTION_WIDGET_FAVORITE"
        const val ACTION_MIDNIGHT_REFRESH = "com.meomusic.app.ACTION_WIDGET_MIDNIGHT_REFRESH"

        private const val REQUEST_CODE_OPEN_APP = 100
        private const val REQUEST_CODE_PLAY_PAUSE = 101
        private const val REQUEST_CODE_NEXT = 102
        private const val REQUEST_CODE_PREVIOUS = 103
        private const val REQUEST_CODE_MIDNIGHT = 104
        private const val REQUEST_CODE_SHUFFLE = 105
        private const val REQUEST_CODE_REPEAT = 106
        private const val REQUEST_CODE_FAVORITE = 107
        private const val REQUEST_CODE_OPEN_NOW_PLAYING = 108

        private const val ARTWORK_TARGET_PX = 160
        private const val ARTWORK_CORNER_RADIUS_PX = 24f

        fun selectLayoutRes(minWidthDp: Int, minHeightDp: Int): Int {
            return when {
                minWidthDp < 210 || minHeightDp < 115 -> R.layout.widget_smart_small
                minHeightDp >= 175 -> R.layout.widget_smart_large
                else -> R.layout.widget_smart_medium
            }
        }

        fun requestUpdate(context: Context) {
            runCatching {
                val appContext = context.applicationContext
                val appWidgetManager = AppWidgetManager.getInstance(appContext)
                val componentName = ComponentName(appContext, XperiaMusicWidgetReceiver::class.java)
                val ids = appWidgetManager.getAppWidgetIds(componentName)
                if (ids.isEmpty()) return
                for (id in ids) {
                    updateAppWidget(appContext, appWidgetManager, id)
                }
                scheduleMidnightRefresh(appContext)
            }
        }

        fun requestUpdateWidget(context: Context, appWidgetId: Int) {
            if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
                requestUpdate(context)
                return
            }
            runCatching {
                val appContext = context.applicationContext
                val appWidgetManager = AppWidgetManager.getInstance(appContext)
                updateAppWidget(appContext, appWidgetManager, appWidgetId)
            }
        }

        fun updateAppWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            overrideOptions: Bundle? = null
        ) {
            val options = overrideOptions ?: runCatching {
                appWidgetManager.getAppWidgetOptions(appWidgetId)
            }.getOrNull()

            val rawMinWidth = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0
            val rawMinHeight = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) ?: 0
            val minWidthDp = if (rawMinWidth > 0) rawMinWidth else 260
            val minHeightDp = if (rawMinHeight > 0) rawMinHeight else 130

            val layoutRes = selectLayoutRes(minWidthDp, minHeightDp)
            val config = WidgetPreferences.getConfigForWidget(context, appWidgetId)
            val snapshot = WidgetPreferences.getPlaybackSnapshot(context)
            val views = buildRemoteViews(context, layoutRes, config, snapshot)

            runCatching {
                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
        }

        internal fun buildRemoteViews(
            context: Context,
            layoutRes: Int,
            config: WidgetConfig,
            snapshot: WidgetPlaybackSnapshot,
            calendar: Calendar = Calendar.getInstance()
        ): RemoteViews {
            val views = RemoteViews(context.packageName, layoutRes)

            // 1. Render premium Cat frame card (Glass / Neon / Wooden / Cat-Ears)
            val (frameW, frameH) = when (layoutRes) {
                R.layout.widget_smart_small -> 440 to 240
                R.layout.widget_smart_large -> 680 to 350
                else -> 680 to 260
            }
            val frameBitmap = CatWidgetRenderer.renderFrameBitmap(
                config = config,
                widthPx = frameW,
                heightPx = frameH,
                albumAccentHex = snapshot.albumAccentHex
            )
            views.setImageViewBitmap(R.id.widget_frame_bg, frameBitmap)

            // 2. Overlapping 3D Cat & Floating Mood Badge
            views.setImageViewResource(R.id.widget_cat_art, config.catTheme.catDrawableRes)
            val mood = CatWidgetRenderer.resolveCatMood(snapshot)
            val moodBadge = CatWidgetRenderer.renderMoodBadgeBitmap(
                mood = mood,
                borderColorHex = config.borderColorHex,
                neonGlow = config.neonGlowEnabled
            )
            views.setImageViewBitmap(R.id.widget_cat_mood_badge, moodBadge)

            // 3. Accessible contrast colors
            val bgColorInt = (config.backgroundColorHex or 0xFF000000L).toInt()
            val isLightSurface = !config.catTheme.isWooden &&
                (config.style == WidgetStyle.LIGHT_FROST || isLightColor(bgColorInt)) &&
                config.transparencyPercent < 70

            val primaryTextColor = if (isLightSurface) Color.parseColor("#141418") else Color.WHITE
            val secondaryTextColor = if (isLightSurface) Color.parseColor("#475569") else Color.parseColor("#CBD5E1")
            val rawAccent = (config.borderColorHex or 0xFF000000L).toInt()
            val accentColor = if (isLightSurface && isLightColor(rawAccent)) {
                darkenColor(rawAccent, 0.55f)
            } else {
                rawAccent
            }

            val scale = config.fontScale.scale
            val isSmallLayout = layoutRes == R.layout.widget_smart_small
            val isLargeLayout = layoutRes == R.layout.widget_smart_large

            // 4. Display mode visibility routing
            val showClockContainer = when (config.displayMode) {
                WidgetDisplayMode.MUSIC_CAT -> false
                WidgetDisplayMode.CLOCK_CALENDAR -> true
                WidgetDisplayMode.COMBINED -> true
            }
            val showMusicContainer = when (config.displayMode) {
                WidgetDisplayMode.MUSIC_CAT -> true
                WidgetDisplayMode.CLOCK_CALENDAR -> false
                WidgetDisplayMode.COMBINED -> true
            }
            val isCompactSmallCombined = isSmallLayout && config.displayMode == WidgetDisplayMode.COMBINED

            views.setViewVisibility(
                R.id.widget_clock_container,
                if (showClockContainer) View.VISIBLE else View.GONE
            )
            views.setViewVisibility(
                R.id.widget_music_container,
                if (showMusicContainer) View.VISIBLE else View.GONE
            )

            // 5. Clock + Gregorian + Vietnamese Lunar + Can Chi
            if (showClockContainer) {
                val lunar = VietnameseLunarCalendar.fromCalendar(calendar)
                val timePattern = if (config.use24HourFormat) "HH:mm" else "hh:mm a"

                views.setViewVisibility(R.id.widget_clock, if (config.showClock) View.VISIBLE else View.GONE)
                views.setCharSequence(R.id.widget_clock, "setFormat24Hour", timePattern)
                views.setCharSequence(R.id.widget_clock, "setFormat12Hour", timePattern)
                views.setTextColor(R.id.widget_clock, primaryTextColor)

                val showGreg = config.showGregorianDate && !isCompactSmallCombined
                views.setViewVisibility(R.id.widget_date_gregorian, if (showGreg) View.VISIBLE else View.GONE)
                views.setTextViewText(
                    R.id.widget_date_gregorian,
                    VietnameseLunarCalendar.formatGregorianVietnamese(calendar)
                )
                views.setTextColor(R.id.widget_date_gregorian, secondaryTextColor)

                val showLunar = config.showLunarDate
                views.setViewVisibility(R.id.widget_date_lunar, if (showLunar) View.VISIBLE else View.GONE)
                views.setTextViewText(
                    R.id.widget_date_lunar,
                    VietnameseLunarCalendar.formatLunarShort(lunar)
                )
                views.setTextColor(R.id.widget_date_lunar, accentColor)

                val showCanChi = config.showCanChi && !isCompactSmallCombined
                views.setViewVisibility(R.id.widget_date_canchi, if (showCanChi) View.VISIBLE else View.GONE)
                views.setTextViewText(
                    R.id.widget_date_canchi,
                    VietnameseLunarCalendar.formatCanChi(lunar)
                )
                views.setTextColor(R.id.widget_date_canchi, secondaryTextColor)

                val (clockSp, gregSp, lunarSp, canChiSp) = when {
                    isCompactSmallCombined -> QuadFloat(21f, 10f, 9.5f, 8.5f)
                    isSmallLayout -> QuadFloat(26f, 11f, 10.5f, 9.5f)
                    isLargeLayout -> QuadFloat(36f, 13f, 12f, 11f)
                    else -> QuadFloat(28f, 11f, 10.5f, 9.5f)
                }
                views.setTextViewTextSize(R.id.widget_clock, TypedValue.COMPLEX_UNIT_SP, clockSp * scale)
                views.setTextViewTextSize(R.id.widget_date_gregorian, TypedValue.COMPLEX_UNIT_SP, gregSp * scale)
                views.setTextViewTextSize(R.id.widget_date_lunar, TypedValue.COMPLEX_UNIT_SP, lunarSp * scale)
                views.setTextViewTextSize(R.id.widget_date_canchi, TypedValue.COMPLEX_UNIT_SP, canChiSp * scale)
            }

            // 6. Click on widget root opens MainActivity
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            val openAppPendingIntent = PendingIntent.getActivity(
                context,
                REQUEST_CODE_OPEN_APP,
                openAppIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            views.setOnClickPendingIntent(R.id.widget_root, openAppPendingIntent)

            // 7. Music Player Section
            if (showMusicContainer) {
                val hasTrack = !snapshot.title.isNullOrBlank()
                val displayTitle = if (hasTrack) snapshot.title!! else "Chạm để nghe nhạc"
                val displaySubtitle = if (hasTrack) {
                    val artist = snapshot.artist?.takeIf { it.isNotBlank() } ?: "Unknown Artist"
                    if (snapshot.qualityLabel.isNotBlank()) {
                        "$artist • ${snapshot.qualityLabel}"
                    } else {
                        artist
                    }
                } else {
                    "Meo Music"
                }

                views.setTextViewText(R.id.widget_song_title, displayTitle)
                views.setTextViewText(R.id.widget_artist_name, displaySubtitle)
                views.setTextColor(R.id.widget_song_title, primaryTextColor)
                views.setTextColor(R.id.widget_artist_name, secondaryTextColor)

                val (titleSp, artistSp) = when {
                    isSmallLayout -> 11.5f to 9.5f
                    isLargeLayout -> 15.5f to 12f
                    else -> 13.5f to 10.5f
                }
                views.setTextViewTextSize(R.id.widget_song_title, TypedValue.COMPLEX_UNIT_SP, titleSp * scale)
                views.setTextViewTextSize(R.id.widget_artist_name, TypedValue.COMPLEX_UNIT_SP, artistSp * scale)

                // Open Now Playing on artwork or song title click
                val openNowPlayingIntent = Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra(AudioPlaybackService.EXTRA_OPEN_NOW_PLAYING, true)
                }
                val openNowPlayingPendingIntent = PendingIntent.getActivity(
                    context,
                    REQUEST_CODE_OPEN_NOW_PLAYING,
                    openNowPlayingIntent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                views.setOnClickPendingIntent(R.id.widget_artwork, openNowPlayingPendingIntent)
                views.setOnClickPendingIntent(R.id.widget_song_title, openNowPlayingPendingIntent)

                // Album artwork
                val showArtworkNow = config.showArtwork && !isCompactSmallCombined
                views.setViewVisibility(R.id.widget_artwork, if (showArtworkNow) View.VISIBLE else View.GONE)
                if (showArtworkNow) {
                    val artworkBitmap = if (hasTrack) {
                        loadRoundedArtworkBitmap(context, snapshot.artworkUri)
                    } else {
                        null
                    }
                    if (artworkBitmap != null) {
                        views.setImageViewBitmap(R.id.widget_artwork, artworkBitmap)
                    } else {
                        views.setImageViewResource(R.id.widget_artwork, R.drawable.ic_music_placeholder)
                    }
                }

                // Real ProgressBar & timestamps
                val showProgressNow = config.showProgressBar && !isCompactSmallCombined
                views.setViewVisibility(
                    R.id.widget_progress_container,
                    if (showProgressNow) View.VISIBLE else View.GONE
                )
                if (showProgressNow) {
                    val progressPermille = if (snapshot.durationMs > 0L) {
                        ((snapshot.positionMs.coerceIn(0L, snapshot.durationMs) * 1000L) / snapshot.durationMs)
                            .toInt()
                            .coerceIn(0, 1000)
                    } else {
                        0
                    }
                    views.setProgressBar(R.id.widget_progress_bar, 1000, progressPermille, false)
                    views.setTextViewText(R.id.widget_time_current, formatDuration(snapshot.positionMs))
                    views.setTextViewText(R.id.widget_time_total, formatDuration(snapshot.durationMs))
                    views.setTextColor(R.id.widget_time_current, secondaryTextColor)
                    views.setTextColor(R.id.widget_time_total, secondaryTextColor)
                }

                // Play/Pause neon/wooden circular backdrop & icon
                val playBgBitmap = CatWidgetRenderer.renderPlayButtonBitmap(config)
                views.setImageViewBitmap(R.id.widget_btn_play_bg, playBgBitmap)
                views.setImageViewResource(
                    R.id.widget_btn_play_pause,
                    if (snapshot.isPlaying && hasTrack) R.drawable.ic_pause else R.drawable.ic_play
                )
                views.setInt(R.id.widget_btn_play_pause, "setColorFilter", Color.WHITE)

                // Prev & Next
                views.setInt(R.id.widget_btn_prev, "setColorFilter", primaryTextColor)
                views.setInt(R.id.widget_btn_next, "setColorFilter", primaryTextColor)

                // Shuffle & Repeat (hidden on ultra-compact Small layout)
                val showSecondaryControls = !isSmallLayout
                views.setViewVisibility(
                    R.id.widget_btn_shuffle,
                    if (showSecondaryControls) View.VISIBLE else View.GONE
                )
                views.setViewVisibility(
                    R.id.widget_btn_repeat,
                    if (showSecondaryControls) View.VISIBLE else View.GONE
                )
                if (showSecondaryControls) {
                    val inactiveControlTint = withAlpha(secondaryTextColor, 180)
                    views.setInt(
                        R.id.widget_btn_shuffle,
                        "setColorFilter",
                        if (snapshot.isShuffle) accentColor else inactiveControlTint
                    )
                    val isRepeatOne = snapshot.repeatMode.equals("ONE", ignoreCase = true)
                    val isRepeatActive = !snapshot.repeatMode.equals("OFF", ignoreCase = true)
                    views.setImageViewResource(
                        R.id.widget_btn_repeat,
                        if (isRepeatOne) R.drawable.ic_repeat_one else R.drawable.ic_repeat
                    )
                    views.setInt(
                        R.id.widget_btn_repeat,
                        "setColorFilter",
                        if (isRepeatActive) accentColor else inactiveControlTint
                    )
                }

                // Favorite heart button
                val showFavNow = config.showFavoriteButton && !isCompactSmallCombined
                views.setViewVisibility(R.id.widget_btn_favorite, if (showFavNow) View.VISIBLE else View.GONE)
                if (showFavNow) {
                    val isFav = hasTrack && snapshot.isFavorite
                    views.setImageViewResource(
                        R.id.widget_btn_favorite,
                        if (isFav) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline
                    )
                    views.setInt(
                        R.id.widget_btn_favorite,
                        "setColorFilter",
                        if (isFav) Color.parseColor("#FB7185") else secondaryTextColor
                    )
                }

                // Wire all real playback PendingIntents
                views.setOnClickPendingIntent(
                    R.id.widget_btn_prev,
                    createActionPendingIntent(context, ACTION_PREVIOUS, REQUEST_CODE_PREVIOUS)
                )
                views.setOnClickPendingIntent(
                    R.id.widget_btn_play_pause,
                    createActionPendingIntent(context, ACTION_PLAY_PAUSE, REQUEST_CODE_PLAY_PAUSE)
                )
                views.setOnClickPendingIntent(
                    R.id.widget_btn_next,
                    createActionPendingIntent(context, ACTION_NEXT, REQUEST_CODE_NEXT)
                )
                views.setOnClickPendingIntent(
                    R.id.widget_btn_shuffle,
                    createActionPendingIntent(context, ACTION_SHUFFLE, REQUEST_CODE_SHUFFLE)
                )
                views.setOnClickPendingIntent(
                    R.id.widget_btn_repeat,
                    createActionPendingIntent(context, ACTION_REPEAT, REQUEST_CODE_REPEAT)
                )
                views.setOnClickPendingIntent(
                    R.id.widget_btn_favorite,
                    createActionPendingIntent(context, ACTION_FAVORITE, REQUEST_CODE_FAVORITE)
                )
            }

            return views
        }

        private fun createActionPendingIntent(
            context: Context,
            action: String,
            requestCode: Int
        ): PendingIntent {
            val intent = Intent(context, XperiaMusicWidgetReceiver::class.java).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }

        fun scheduleMidnightRefresh(context: Context) {
            runCatching {
                val appContext = context.applicationContext
                val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                    ?: return
                val nextMidnight = Calendar.getInstance().apply {
                    add(Calendar.DAY_OF_YEAR, 1)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 5)
                    set(Calendar.MILLISECOND, 0)
                }
                val pendingIntent = createActionPendingIntent(
                    appContext,
                    ACTION_MIDNIGHT_REFRESH,
                    REQUEST_CODE_MIDNIGHT
                )
                // Low-power non-waking inexact RTC alarm (zero battery drain, no special permission needed)
                alarmManager.set(AlarmManager.RTC, nextMidnight.timeInMillis, pendingIntent)
            }
        }

        fun cancelMidnightRefresh(context: Context) {
            runCatching {
                val appContext = context.applicationContext
                val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                    ?: return
                val pendingIntent = createActionPendingIntent(
                    appContext,
                    ACTION_MIDNIGHT_REFRESH,
                    REQUEST_CODE_MIDNIGHT
                )
                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
            }
        }

        private fun formatDuration(durationMs: Long): String {
            val totalSeconds = (durationMs.coerceAtLeast(0L)) / 1000L
            val hours = totalSeconds / 3600L
            val minutes = (totalSeconds % 3600L) / 60L
            val seconds = totalSeconds % 60L
            return if (hours > 0L) {
                String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format(Locale.US, "%02d:%02d", minutes, seconds)
            }
        }

        private fun loadRoundedArtworkBitmap(context: Context, artworkUriString: String?): Bitmap? {
            if (artworkUriString.isNullOrBlank()) return null
            return try {
                val decoded = decodeSampledBitmap(context, artworkUriString, ARTWORK_TARGET_PX)
                    ?: return null
                val square = centerCropSquare(decoded, ARTWORK_TARGET_PX)
                if (square !== decoded) decoded.recycle()
                val rounded = createRoundedBitmap(square, ARTWORK_CORNER_RADIUS_PX)
                if (rounded !== square) square.recycle()
                rounded
            } catch (_: OutOfMemoryError) {
                null
            } catch (_: SecurityException) {
                null
            } catch (_: Exception) {
                null
            }
        }

        private fun decodeSampledBitmap(context: Context, uriString: String, targetSize: Int): Bitmap? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            val uri = Uri.parse(uriString)
            val isFilePath = uri.scheme.isNullOrBlank()

            if (isFilePath) {
                val file = File(uriString)
                if (!file.exists()) return null
                BitmapFactory.decodeFile(file.absolutePath, bounds)
            } else {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                } ?: return null
            }

            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while (bounds.outWidth / (sampleSize * 2) >= targetSize &&
                bounds.outHeight / (sampleSize * 2) >= targetSize
            ) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }

            return if (isFilePath) {
                BitmapFactory.decodeFile(uriString, decodeOptions)
            } else {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOptions)
                }
            }
        }

        private fun centerCropSquare(source: Bitmap, size: Int): Bitmap {
            val minEdge = min(source.width, source.height)
            val xOffset = (source.width - minEdge) / 2
            val yOffset = (source.height - minEdge) / 2
            val cropped = Bitmap.createBitmap(source, xOffset, yOffset, minEdge, minEdge)
            val scaled = Bitmap.createScaledBitmap(cropped, size, size, true)
            if (scaled !== cropped) cropped.recycle()
            return scaled
        }

        private fun createRoundedBitmap(source: Bitmap, radiusPx: Float): Bitmap {
            val output = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val rect = Rect(0, 0, source.width, source.height)
            val rectF = RectF(rect)
            canvas.drawARGB(0, 0, 0, 0)
            canvas.drawRoundRect(rectF, radiusPx, radiusPx, paint)
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            canvas.drawBitmap(source, rect, rect, paint)
            return output
        }

        private fun isLightColor(color: Int): Boolean {
            val luminance = (0.299 * Color.red(color) +
                0.587 * Color.green(color) +
                0.114 * Color.blue(color)) / 255.0
            return luminance > 0.72
        }

        private fun darkenColor(color: Int, factor: Float): Int {
            val r = (Color.red(color) * factor).roundToInt().coerceIn(0, 255)
            val g = (Color.green(color) * factor).roundToInt().coerceIn(0, 255)
            val b = (Color.blue(color) * factor).roundToInt().coerceIn(0, 255)
            return Color.argb(Color.alpha(color), r, g, b)
        }

        private fun withAlpha(color: Int, alpha: Int): Int {
            return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
        }

        private data class QuadFloat(val a: Float, val b: Float, val c: Float, val d: Float)
    }
}
