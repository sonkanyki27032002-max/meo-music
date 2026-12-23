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
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.meomusic.app.MainActivity
import com.meomusic.app.R
import com.meomusic.app.playback.AudioPlaybackService
import com.meomusic.app.playback.MusicPlayerController
import java.io.File
import java.util.Calendar
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min
import kotlin.math.roundToInt

class XperiaMusicWidgetReceiver : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        scheduleMidnightRefresh(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        cancelMidnightRefresh(context)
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
            ACTION_PREVIOUS -> handlePlaybackAction(context, intent.action!!)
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
        val currentSong = playerController?.currentSong?.value
        val hasPlayerQueue = playerController != null && playerController.queue.value.isNotEmpty()
        val hasSessionMedia = mediaController != null && mediaController.mediaItemCount > 0

        when (action) {
            ACTION_PLAY_PAUSE -> {
                when {
                    hasSessionMedia && mediaController != null -> {
                        if (mediaController.isPlaying) {
                            mediaController.pause()
                            updateSnapshotPlayState(context, currentSong, mediaController, isPlaying = false)
                        } else {
                            mediaController.play()
                            updateSnapshotPlayState(context, currentSong, mediaController, isPlaying = true)
                        }
                    }
                    playerController != null && currentSong != null -> {
                        if (playerController.isPlaying.value) {
                            playerController.pause()
                            WidgetPreferences.updatePlaybackSnapshot(
                                context = context,
                                title = currentSong.title,
                                artist = currentSong.artist,
                                artworkUri = currentSong.artworkUri,
                                isPlaying = false,
                                qualityLabel = currentSong.qualityBadgeText,
                                notifyWidget = false
                            )
                        } else {
                            playerController.playSong(currentSong, playerController.queue.value)
                            WidgetPreferences.updatePlaybackSnapshot(
                                context = context,
                                title = currentSong.title,
                                artist = currentSong.artist,
                                artworkUri = currentSong.artworkUri,
                                isPlaying = true,
                                qualityLabel = currentSong.qualityBadgeText,
                                notifyWidget = false
                            )
                        }
                    }
                    else -> openMainActivity(context)
                }
            }

            ACTION_NEXT -> {
                when {
                    hasPlayerQueue && playerController != null && currentSong != null -> {
                        playerController.playNext()
                        playerController.currentSong.value?.let { nextSong ->
                            WidgetPreferences.updatePlaybackSnapshot(
                                context = context,
                                title = nextSong.title,
                                artist = nextSong.artist,
                                artworkUri = nextSong.artworkUri,
                                isPlaying = playerController.isPlaying.value,
                                qualityLabel = nextSong.qualityBadgeText,
                                notifyWidget = false
                            )
                        }
                    }
                    hasSessionMedia && mediaController != null -> {
                        if (mediaController.hasNextMediaItem()) {
                            mediaController.seekToNext()
                        } else {
                            mediaController.seekTo(0L)
                        }
                        updateSnapshotPlayState(context, currentSong, mediaController, isPlaying = mediaController.isPlaying)
                    }
                    else -> openMainActivity(context)
                }
            }

            ACTION_PREVIOUS -> {
                when {
                    hasPlayerQueue && playerController != null && currentSong != null -> {
                        playerController.playPrevious()
                        playerController.currentSong.value?.let { prevSong ->
                            WidgetPreferences.updatePlaybackSnapshot(
                                context = context,
                                title = prevSong.title,
                                artist = prevSong.artist,
                                artworkUri = prevSong.artworkUri,
                                isPlaying = playerController.isPlaying.value,
                                qualityLabel = prevSong.qualityBadgeText,
                                notifyWidget = false
                            )
                        }
                    }
                    hasSessionMedia && mediaController != null -> {
                        if (mediaController.currentPosition > 3000L) {
                            mediaController.seekTo(0L)
                        } else if (mediaController.hasPreviousMediaItem()) {
                            mediaController.seekToPrevious()
                        } else {
                            mediaController.seekTo(0L)
                        }
                        updateSnapshotPlayState(context, currentSong, mediaController, isPlaying = mediaController.isPlaying)
                    }
                    else -> openMainActivity(context)
                }
            }
        }
    }

    private fun updateSnapshotPlayState(
        context: Context,
        currentSong: com.meomusic.app.data.model.Song?,
        mediaController: MediaController,
        isPlaying: Boolean
    ) {
        val existing = WidgetPreferences.getPlaybackSnapshot(context)
        val metadata = mediaController.mediaMetadata
        val title = currentSong?.title
            ?: metadata.title?.toString()
            ?: existing.title
        val artist = currentSong?.artist
            ?: metadata.artist?.toString()
            ?: existing.artist
        val artworkUri = currentSong?.artworkUri
            ?: metadata.artworkUri?.toString()
            ?: existing.artworkUri
        val quality = currentSong?.qualityBadgeText ?: existing.qualityLabel

        WidgetPreferences.updatePlaybackSnapshot(
            context = context,
            title = title,
            artist = artist,
            artworkUri = artworkUri,
            isPlaying = isPlaying,
            qualityLabel = quality,
            notifyWidget = false
        )
    }

    private fun openMainActivity(context: Context) {
        runCatching {
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            context.startActivity(launchIntent)
        }
    }

    companion object {
        const val ACTION_PLAY_PAUSE = "com.meomusic.app.ACTION_WIDGET_PLAY_PAUSE"
        const val ACTION_NEXT = "com.meomusic.app.ACTION_WIDGET_NEXT"
        const val ACTION_PREVIOUS = "com.meomusic.app.ACTION_WIDGET_PREVIOUS"
        const val ACTION_MIDNIGHT_REFRESH = "com.meomusic.app.ACTION_WIDGET_MIDNIGHT_REFRESH"

        private const val REQUEST_CODE_OPEN_APP = 100
        private const val REQUEST_CODE_PLAY_PAUSE = 101
        private const val REQUEST_CODE_NEXT = 102
        private const val REQUEST_CODE_PREVIOUS = 103
        private const val REQUEST_CODE_MIDNIGHT = 104

        private const val ARTWORK_TARGET_PX = 160
        private const val ARTWORK_CORNER_RADIUS_PX = 24f

        fun selectLayoutRes(minWidthDp: Int, minHeightDp: Int): Int {
            return when {
                minWidthDp < 210 || minHeightDp < 95 -> R.layout.widget_smart_small
                minHeightDp >= 155 -> R.layout.widget_smart_large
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
            val minWidthDp = if (rawMinWidth > 0) rawMinWidth else 250
            val minHeightDp = if (rawMinHeight > 0) rawMinHeight else 110

            val layoutRes = selectLayoutRes(minWidthDp, minHeightDp)
            val config = WidgetPreferences.getConfig(context)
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

            // 1. Apply background style and transparency (0 = opaque, 100 = fully transparent)
            val bgAlpha = (((100 - config.transparencyPercent.coerceIn(0, 100)) / 100f) * 255f)
                .roundToInt()
                .coerceIn(0, 255)

            if (bgAlpha <= 0) {
                views.setViewVisibility(R.id.widget_bg_tint, View.INVISIBLE)
            } else {
                views.setViewVisibility(R.id.widget_bg_tint, View.VISIBLE)
                val bgDrawable = when (config.style) {
                    WidgetStyle.SIGNATURE_GOLD -> R.drawable.widget_gold_bg
                    WidgetStyle.TRANSPARENT_GLASS -> R.drawable.widget_glass_bg
                    WidgetStyle.MIDNIGHT_DARK -> R.drawable.widget_glass_bg
                    WidgetStyle.LIGHT_FROST -> R.drawable.widget_glass_light_bg
                }
                views.setImageViewResource(R.id.widget_bg_tint, bgDrawable)
                if (config.style == WidgetStyle.MIDNIGHT_DARK) {
                    views.setInt(R.id.widget_bg_tint, "setColorFilter", Color.rgb(8, 8, 10))
                }
                views.setInt(R.id.widget_bg_tint, "setImageAlpha", bgAlpha)
            }

            // 2. Compute accessible contrast colors
            val isLightSurface = config.style == WidgetStyle.LIGHT_FROST && config.transparencyPercent < 70
            val primaryTextColor = if (isLightSurface) Color.parseColor("#141418") else Color.WHITE
            val secondaryTextColor = if (isLightSurface) Color.parseColor("#475569") else Color.parseColor("#CBD5E1")
            val rawAccent = (config.accentColorHex or 0xFF000000L).toInt()
            val accentColor = if (isLightSurface && isLightColor(rawAccent)) {
                darkenColor(rawAccent, 0.55f)
            } else {
                rawAccent
            }

            // 3. Apply clock + Vietnamese Gregorian & Lunar calendar
            val scale = config.fontScale.scale
            val lunar = VietnameseLunarCalendar.fromCalendar(calendar)
            val hasClockSection = layoutRes == R.layout.widget_smart_small ||
                layoutRes == R.layout.widget_smart_medium ||
                layoutRes == R.layout.widget_smart_large

            if (hasClockSection) {
                val timePattern = if (config.use24HourFormat) "HH:mm" else "hh:mm a"
                views.setViewVisibility(R.id.widget_clock, if (config.showClock) View.VISIBLE else View.GONE)
                views.setCharSequence(R.id.widget_clock, "setFormat24Hour", timePattern)
                views.setCharSequence(R.id.widget_clock, "setFormat12Hour", timePattern)
                views.setTextColor(R.id.widget_clock, primaryTextColor)

                views.setViewVisibility(
                    R.id.widget_gregorian_date,
                    if (config.showGregorianDate) View.VISIBLE else View.GONE
                )
                views.setTextViewText(
                    R.id.widget_gregorian_date,
                    VietnameseLunarCalendar.formatGregorianVietnamese(calendar)
                )
                views.setTextColor(R.id.widget_gregorian_date, secondaryTextColor)

                views.setViewVisibility(
                    R.id.widget_lunar_date,
                    if (config.showLunarDate) View.VISIBLE else View.GONE
                )
                views.setTextViewText(
                    R.id.widget_lunar_date,
                    VietnameseLunarCalendar.formatLunarShort(lunar)
                )
                views.setTextColor(R.id.widget_lunar_date, accentColor)

                views.setViewVisibility(
                    R.id.widget_canchi_date,
                    if (config.showCanChi) View.VISIBLE else View.GONE
                )
                views.setTextViewText(
                    R.id.widget_canchi_date,
                    VietnameseLunarCalendar.formatCanChi(lunar)
                )
                views.setTextColor(R.id.widget_canchi_date, secondaryTextColor)

                val (clockSp, gregSp, lunarSp, canChiSp) = when (layoutRes) {
                    R.layout.widget_smart_small -> QuadFloat(30f, 12f, 11f, 10f)
                    R.layout.widget_smart_large -> QuadFloat(38f, 13f, 12f, 11f)
                    else -> QuadFloat(28f, 11f, 10.5f, 9.5f)
                }
                views.setTextViewTextSize(R.id.widget_clock, TypedValue.COMPLEX_UNIT_SP, clockSp * scale)
                views.setTextViewTextSize(R.id.widget_gregorian_date, TypedValue.COMPLEX_UNIT_SP, gregSp * scale)
                views.setTextViewTextSize(R.id.widget_lunar_date, TypedValue.COMPLEX_UNIT_SP, lunarSp * scale)
                views.setTextViewTextSize(R.id.widget_canchi_date, TypedValue.COMPLEX_UNIT_SP, canChiSp * scale)
            }

            // 4. Open MainActivity on tapping widget root
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            val openPendingIntent = PendingIntent.getActivity(
                context,
                REQUEST_CODE_OPEN_APP,
                openAppIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            views.setOnClickPendingIntent(R.id.widget_root, openPendingIntent)

            // 5. Player section (Medium, Large, and legacy Xperia fallback layouts)
            val hasPlayerSection = layoutRes != R.layout.widget_smart_small
            if (hasPlayerSection) {
                if (layoutRes == R.layout.widget_smart_medium || layoutRes == R.layout.widget_smart_large) {
                    val dividerColor = Color.argb(
                        76,
                        Color.red(accentColor),
                        Color.green(accentColor),
                        Color.blue(accentColor)
                    )
                    views.setInt(R.id.widget_divider, "setBackgroundColor", dividerColor)
                }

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
                    "Meo Music Signature"
                }

                views.setTextViewText(R.id.widget_song_title, displayTitle)
                views.setTextViewText(R.id.widget_artist_name, displaySubtitle)
                views.setTextColor(R.id.widget_song_title, primaryTextColor)
                views.setTextColor(R.id.widget_artist_name, secondaryTextColor)

                val (titleSp, artistSp) = if (layoutRes == R.layout.widget_smart_medium) {
                    13f to 10.5f
                } else {
                    15f to 12f
                }
                views.setTextViewTextSize(R.id.widget_song_title, TypedValue.COMPLEX_UNIT_SP, titleSp * scale)
                views.setTextViewTextSize(R.id.widget_artist_name, TypedValue.COMPLEX_UNIT_SP, artistSp * scale)

                // Album artwork
                views.setViewVisibility(
                    R.id.widget_artwork_container,
                    if (config.showArtwork) View.VISIBLE else View.GONE
                )
                if (config.showArtwork) {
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

                // Playback controls
                views.setImageViewResource(
                    R.id.widget_btn_play_pause,
                    if (snapshot.isPlaying && hasTrack) R.drawable.ic_pause else R.drawable.ic_play
                )
                views.setInt(R.id.widget_btn_previous, "setColorFilter", primaryTextColor)
                views.setInt(R.id.widget_btn_next, "setColorFilter", primaryTextColor)

                views.setOnClickPendingIntent(
                    R.id.widget_btn_previous,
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

        private data class QuadFloat(val a: Float, val b: Float, val c: Float, val d: Float)
    }
}
