package com.meomusic.app.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import com.meomusic.app.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class WidgetStyle(val label: String) {
    SIGNATURE_GOLD("Black & Gold Signature"),
    TRANSPARENT_GLASS("Kính trong suốt"),
    MIDNIGHT_DARK("Đen nhám OLED"),
    LIGHT_FROST("Sương mờ sáng")
}

enum class WidgetFontScale(val label: String, val scale: Float) {
    SMALL("Nhỏ", 0.88f),
    MEDIUM("Vừa", 1.0f),
    LARGE("Lớn", 1.14f)
}

data class WidgetAccentOption(
    val name: String,
    val colorHex: Long
)

enum class CatWidgetTheme(
    val displayName: String,
    val subtitle: String,
    val catDrawableRes: Int,
    val defaultBorderHex: Long,
    val defaultBgHex: Long,
    val isWooden: Boolean = false,
    val isCatEarsFrame: Boolean = false,
    val hasPawDecor: Boolean = false,
    val hasEqDecor: Boolean = false
) {
    SLEEPY_CAT(
        "Sleepy Cat",
        "Mèo xám trắng ngủ bình yên • Zzz",
        R.drawable.cat_widget_sleepy,
        0xFF4ADE80L,
        0xFF0A2416L
    ),
    HEADPHONE_CAT(
        "Headphone Cat",
        "Mèo đeo tai nghe thư giãn • Neon Green",
        R.drawable.cat_widget_headphone,
        0xFF4ADE80L,
        0xFF0B2918L,
        hasEqDecor = true
    ),
    PEEKING_CAT(
        "Peeking Cat",
        "Mèo mở mắt to bám mép khung",
        R.drawable.cat_widget_peeking,
        0xFF4ADE80L,
        0xFF0D2818L,
        hasPawDecor = true
    ),
    ORANGE_CAT(
        "Orange Cat",
        "Mèo cam ngủ ấm áp • Cozy Wooden",
        R.drawable.cat_widget_orange,
        0xFFD97706L,
        0xFF4E2A14L,
        isWooden = true,
        hasPawDecor = true
    ),
    PLAYFUL_CAT(
        "Playful Cat",
        "Mèo nằm ngửa giơ chân hồng • Dấu chân mèo",
        R.drawable.cat_widget_playful,
        0xFF34D399L,
        0xFF0A2322L,
        hasPawDecor = true
    ),
    CAT_EARS_PLAYER(
        "Cat Ears Player",
        "Khung tai mèo phát sáng Neon",
        R.drawable.cat_widget_ears,
        0xFF4ADE80L,
        0xFF0A2416L,
        isCatEarsFrame = true,
        hasPawDecor = true
    )
}

enum class WidgetDisplayMode(val label: String, val subtitle: String) {
    MUSIC_CAT("Music Cat Widget", "Mèo 3D + Trình phát nhạc đầy đủ"),
    CLOCK_CALENDAR("Clock & Calendar", "Đồng hồ + Lịch Dương + Lịch Âm Việt Nam"),
    COMBINED("Music + Clock + Lunar", "Kết hợp Mèo 3D + Nhạc + Đồng hồ & Lịch Âm")
}

enum class CatMoodState {
    SLEEPING,
    LISTENING,
    HAPPY
}

data class WidgetConfig(
    val style: WidgetStyle = WidgetStyle.TRANSPARENT_GLASS,
    val accentColorHex: Long = 0xFF4ADE80L,
    val transparencyPercent: Int = 30,
    val showClock: Boolean = true,
    val showGregorianDate: Boolean = true,
    val showLunarDate: Boolean = true,
    val showCanChi: Boolean = false,
    val showArtwork: Boolean = true,
    val use24HourFormat: Boolean = true,
    val fontScale: WidgetFontScale = WidgetFontScale.MEDIUM,
    val catTheme: CatWidgetTheme = CatWidgetTheme.SLEEPY_CAT,
    val displayMode: WidgetDisplayMode = WidgetDisplayMode.COMBINED,
    val borderColorHex: Long = 0xFF4ADE80L,
    val backgroundColorHex: Long = 0xFF0A2416L,
    val neonGlowEnabled: Boolean = true,
    val showProgressBar: Boolean = true,
    val showFavoriteButton: Boolean = true,
    val dynamicAlbumColorEnabled: Boolean = true
)

data class WidgetPlaybackSnapshot(
    val title: String? = null,
    val artist: String? = null,
    val artworkUri: String? = null,
    val isPlaying: Boolean = false,
    val qualityLabel: String = "",
    val songId: Long = -1L,
    val isFavorite: Boolean = false,
    val isShuffle: Boolean = false,
    val repeatMode: String = "OFF",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val albumAccentHex: Long = 0L
)

object WidgetPreferences {

    private const val PREFS_NAME = "meo_smart_widget_prefs"

    private const val KEY_STYLE = "widget_style"
    private const val KEY_ACCENT_COLOR = "widget_accent_color"
    private const val KEY_TRANSPARENCY = "widget_transparency_percent"
    private const val KEY_SHOW_CLOCK = "widget_show_clock"
    private const val KEY_SHOW_GREGORIAN = "widget_show_gregorian_date"
    private const val KEY_SHOW_LUNAR = "widget_show_lunar_date"
    private const val KEY_SHOW_CANCHI = "widget_show_canchi"
    private const val KEY_SHOW_ARTWORK = "widget_show_artwork"
    private const val KEY_USE_24H = "widget_use_24h_format"
    private const val KEY_FONT_SCALE = "widget_font_scale"

    private const val KEY_CAT_THEME = "widget_cat_theme"
    private const val KEY_DISPLAY_MODE = "widget_display_mode"
    private const val KEY_BORDER_COLOR = "widget_border_color"
    private const val KEY_BG_COLOR = "widget_bg_color"
    private const val KEY_NEON_GLOW = "widget_neon_glow"
    private const val KEY_SHOW_PROGRESS = "widget_show_progress"
    private const val KEY_SHOW_FAVORITE = "widget_show_favorite"
    private const val KEY_DYNAMIC_ALBUM_COLOR = "widget_dynamic_album_color"
    private const val KEY_HAS_CUSTOM = "has_custom"

    private const val KEY_SNAP_TITLE = "snap_title"
    private const val KEY_SNAP_ARTIST = "snap_artist"
    private const val KEY_SNAP_ARTWORK_URI = "snap_artwork_uri"
    private const val KEY_SNAP_IS_PLAYING = "snap_is_playing"
    private const val KEY_SNAP_QUALITY_LABEL = "snap_quality_label"
    private const val KEY_SNAP_SONG_ID = "snap_song_id"
    private const val KEY_SNAP_IS_FAVORITE = "snap_is_favorite"
    private const val KEY_SNAP_IS_SHUFFLE = "snap_is_shuffle"
    private const val KEY_SNAP_REPEAT_MODE = "snap_repeat_mode"
    private const val KEY_SNAP_POSITION_MS = "snap_position_ms"
    private const val KEY_SNAP_DURATION_MS = "snap_duration_ms"
    private const val KEY_SNAP_ALBUM_ACCENT = "snap_album_accent"

    val ACCENT_OPTIONS: List<WidgetAccentOption> = listOf(
        WidgetAccentOption("Gold Champagne", 0xFFE5B869L),
        WidgetAccentOption("Xperia Purple", 0xFF8F72FFL),
        WidgetAccentOption("Sonic Silver", 0xFFD0D5DDL),
        WidgetAccentOption("Retro Amber", 0xFFF5A623L),
        WidgetAccentOption("Audiophile Emerald", 0xFF34D399L)
    )

    val BORDER_COLOR_OPTIONS: List<WidgetAccentOption> = listOf(
        WidgetAccentOption("Neon Green", 0xFF4ADE80L),
        WidgetAccentOption("Champagne Gold", 0xFFE5B869L),
        WidgetAccentOption("Cyan Glow", 0xFF38BDF8L),
        WidgetAccentOption("Cozy Amber", 0xFFD97706L),
        WidgetAccentOption("Orchid Purple", 0xFFA855F7L),
        WidgetAccentOption("Rose Pink", 0xFFFB7185L),
        WidgetAccentOption("Pure White", 0xFFFFFFFFL)
    )

    val BG_COLOR_OPTIONS: List<WidgetAccentOption> = listOf(
        WidgetAccentOption("Emerald Dark", 0xFF0A2416L),
        WidgetAccentOption("Obsidian", 0xFF0B0D12L),
        WidgetAccentOption("Cozy Walnut", 0xFF4E2A14L),
        WidgetAccentOption("Deep Teal", 0xFF0A1F28L),
        WidgetAccentOption("Midnight Violet", 0xFF1A122BL),
        WidgetAccentOption("Frosted Light", 0xFFE8EEF2L)
    )

    @Volatile
    private var configFlowInternal: MutableStateFlow<WidgetConfig>? = null

    private fun prefs(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private fun widgetPrefix(appWidgetId: Int): String = "w_${appWidgetId}_"

    private fun readConfig(sp: SharedPreferences, prefix: String, fallback: WidgetConfig): WidgetConfig {
        val styleName = sp.getString(prefix + KEY_STYLE, fallback.style.name)
        val style = WidgetStyle.entries.firstOrNull { it.name == styleName } ?: fallback.style

        val fontScaleName = sp.getString(prefix + KEY_FONT_SCALE, fallback.fontScale.name)
        val fontScale = WidgetFontScale.entries.firstOrNull { it.name == fontScaleName } ?: fallback.fontScale

        val catThemeName = sp.getString(prefix + KEY_CAT_THEME, fallback.catTheme.name)
        val catTheme = CatWidgetTheme.entries.firstOrNull { it.name == catThemeName } ?: fallback.catTheme

        val displayModeName = sp.getString(prefix + KEY_DISPLAY_MODE, fallback.displayMode.name)
        val displayMode = WidgetDisplayMode.entries.firstOrNull { it.name == displayModeName } ?: fallback.displayMode

        return WidgetConfig(
            style = style,
            accentColorHex = sp.getLong(prefix + KEY_ACCENT_COLOR, fallback.accentColorHex),
            transparencyPercent = sp.getInt(prefix + KEY_TRANSPARENCY, fallback.transparencyPercent).coerceIn(0, 100),
            showClock = sp.getBoolean(prefix + KEY_SHOW_CLOCK, fallback.showClock),
            showGregorianDate = sp.getBoolean(prefix + KEY_SHOW_GREGORIAN, fallback.showGregorianDate),
            showLunarDate = sp.getBoolean(prefix + KEY_SHOW_LUNAR, fallback.showLunarDate),
            showCanChi = sp.getBoolean(prefix + KEY_SHOW_CANCHI, fallback.showCanChi),
            showArtwork = sp.getBoolean(prefix + KEY_SHOW_ARTWORK, fallback.showArtwork),
            use24HourFormat = sp.getBoolean(prefix + KEY_USE_24H, fallback.use24HourFormat),
            fontScale = fontScale,
            catTheme = catTheme,
            displayMode = displayMode,
            borderColorHex = sp.getLong(prefix + KEY_BORDER_COLOR, fallback.borderColorHex),
            backgroundColorHex = sp.getLong(prefix + KEY_BG_COLOR, fallback.backgroundColorHex),
            neonGlowEnabled = sp.getBoolean(prefix + KEY_NEON_GLOW, fallback.neonGlowEnabled),
            showProgressBar = sp.getBoolean(prefix + KEY_SHOW_PROGRESS, fallback.showProgressBar),
            showFavoriteButton = sp.getBoolean(prefix + KEY_SHOW_FAVORITE, fallback.showFavoriteButton),
            dynamicAlbumColorEnabled = sp.getBoolean(prefix + KEY_DYNAMIC_ALBUM_COLOR, fallback.dynamicAlbumColorEnabled)
        )
    }

    private fun writeConfig(editor: SharedPreferences.Editor, prefix: String, config: WidgetConfig) {
        editor
            .putString(prefix + KEY_STYLE, config.style.name)
            .putLong(prefix + KEY_ACCENT_COLOR, config.accentColorHex)
            .putInt(prefix + KEY_TRANSPARENCY, config.transparencyPercent)
            .putBoolean(prefix + KEY_SHOW_CLOCK, config.showClock)
            .putBoolean(prefix + KEY_SHOW_GREGORIAN, config.showGregorianDate)
            .putBoolean(prefix + KEY_SHOW_LUNAR, config.showLunarDate)
            .putBoolean(prefix + KEY_SHOW_CANCHI, config.showCanChi)
            .putBoolean(prefix + KEY_SHOW_ARTWORK, config.showArtwork)
            .putBoolean(prefix + KEY_USE_24H, config.use24HourFormat)
            .putString(prefix + KEY_FONT_SCALE, config.fontScale.name)
            .putString(prefix + KEY_CAT_THEME, config.catTheme.name)
            .putString(prefix + KEY_DISPLAY_MODE, config.displayMode.name)
            .putLong(prefix + KEY_BORDER_COLOR, config.borderColorHex)
            .putLong(prefix + KEY_BG_COLOR, config.backgroundColorHex)
            .putBoolean(prefix + KEY_NEON_GLOW, config.neonGlowEnabled)
            .putBoolean(prefix + KEY_SHOW_PROGRESS, config.showProgressBar)
            .putBoolean(prefix + KEY_SHOW_FAVORITE, config.showFavoriteButton)
            .putBoolean(prefix + KEY_DYNAMIC_ALBUM_COLOR, config.dynamicAlbumColorEnabled)
    }

    fun getConfig(context: Context): WidgetConfig {
        return readConfig(prefs(context), "", WidgetConfig())
    }

    fun getConfigForWidget(context: Context, appWidgetId: Int): WidgetConfig {
        val globalConfig = getConfig(context)
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return globalConfig
        val sp = prefs(context)
        val prefix = widgetPrefix(appWidgetId)
        if (!sp.getBoolean(prefix + KEY_HAS_CUSTOM, false)) {
            return globalConfig
        }
        return readConfig(sp, prefix, globalConfig)
    }

    fun observeConfig(context: Context): StateFlow<WidgetConfig> {
        val existing = configFlowInternal
        if (existing != null) {
            existing.value = getConfig(context)
            return existing.asStateFlow()
        }
        return synchronized(this) {
            configFlowInternal ?: MutableStateFlow(getConfig(context)).also {
                configFlowInternal = it
            }
        }.asStateFlow()
    }

    fun saveConfig(
        context: Context,
        config: WidgetConfig,
        notifyWidget: Boolean = true
    ) {
        val sanitized = config.copy(
            transparencyPercent = config.transparencyPercent.coerceIn(0, 100)
        )
        val editor = prefs(context).edit()
        writeConfig(editor, "", sanitized)
        editor.apply()

        configFlowInternal?.value = sanitized

        if (notifyWidget) {
            runCatching { XperiaMusicWidgetReceiver.requestUpdate(context) }
        }
    }

    fun saveConfigForWidget(
        context: Context,
        appWidgetId: Int,
        config: WidgetConfig,
        notifyWidget: Boolean = true
    ) {
        val sanitized = config.copy(
            transparencyPercent = config.transparencyPercent.coerceIn(0, 100)
        )
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            // Apply globally and clear custom overrides on placed widgets so all reflect global preset
            val placedIds = getPlacedWidgetIds(context)
            val sp = prefs(context)
            val editor = sp.edit()
            writeConfig(editor, "", sanitized)
            for (id in placedIds) {
                val p = widgetPrefix(id)
                sp.all.keys.filter { it.startsWith(p) }.forEach { editor.remove(it) }
            }
            editor.apply()
            configFlowInternal?.value = sanitized
            if (notifyWidget) {
                runCatching { XperiaMusicWidgetReceiver.requestUpdate(context) }
            }
            return
        }

        val prefix = widgetPrefix(appWidgetId)
        val editor = prefs(context).edit()
        writeConfig(editor, prefix, sanitized)
        editor.putBoolean(prefix + KEY_HAS_CUSTOM, true)
        editor.apply()

        if (notifyWidget) {
            runCatching { XperiaMusicWidgetReceiver.requestUpdateWidget(context, appWidgetId) }
        }
    }

    fun deleteConfigForWidget(context: Context, appWidgetId: Int) {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        val sp = prefs(context)
        val prefix = widgetPrefix(appWidgetId)
        val keysToRemove = sp.all.keys.filter { it.startsWith(prefix) }
        if (keysToRemove.isEmpty()) return
        val editor = sp.edit()
        keysToRemove.forEach { editor.remove(it) }
        editor.apply()
    }

    fun hasCustomConfigForWidget(context: Context, appWidgetId: Int): Boolean {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return false
        return prefs(context).getBoolean(widgetPrefix(appWidgetId) + KEY_HAS_CUSTOM, false)
    }

    fun getPlacedWidgetIds(context: Context): IntArray {
        return runCatching {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            manager.getAppWidgetIds(ComponentName(appContext, XperiaMusicWidgetReceiver::class.java))
        }.getOrDefault(IntArray(0))
    }

    fun updateConfig(
        context: Context,
        notifyWidget: Boolean = true,
        transform: (WidgetConfig) -> WidgetConfig
    ): WidgetConfig {
        val updated = transform(getConfig(context))
        saveConfig(context, updated, notifyWidget = notifyWidget)
        return updated
    }

    fun updatePlaybackSnapshot(
        context: Context,
        title: String?,
        artist: String?,
        artworkUri: String?,
        isPlaying: Boolean,
        qualityLabel: String,
        notifyWidget: Boolean = true,
        songId: Long = -1L,
        isFavorite: Boolean = false,
        isShuffle: Boolean = false,
        repeatMode: String = "OFF",
        positionMs: Long = 0L,
        durationMs: Long = 0L,
        albumAccentHex: Long = 0L
    ) {
        val current = getPlaybackSnapshot(context)
        val next = WidgetPlaybackSnapshot(
            title = title?.takeIf { it.isNotBlank() },
            artist = artist?.takeIf { it.isNotBlank() },
            artworkUri = artworkUri?.takeIf { it.isNotBlank() },
            isPlaying = isPlaying,
            qualityLabel = qualityLabel,
            songId = songId,
            isFavorite = isFavorite,
            isShuffle = isShuffle,
            repeatMode = repeatMode.ifBlank { "OFF" },
            positionMs = positionMs.coerceAtLeast(0L),
            durationMs = durationMs.coerceAtLeast(0L),
            albumAccentHex = albumAccentHex
        )
        if (current == next) return

        prefs(context).edit()
            .putString(KEY_SNAP_TITLE, next.title)
            .putString(KEY_SNAP_ARTIST, next.artist)
            .putString(KEY_SNAP_ARTWORK_URI, next.artworkUri)
            .putBoolean(KEY_SNAP_IS_PLAYING, next.isPlaying)
            .putString(KEY_SNAP_QUALITY_LABEL, next.qualityLabel)
            .putLong(KEY_SNAP_SONG_ID, next.songId)
            .putBoolean(KEY_SNAP_IS_FAVORITE, next.isFavorite)
            .putBoolean(KEY_SNAP_IS_SHUFFLE, next.isShuffle)
            .putString(KEY_SNAP_REPEAT_MODE, next.repeatMode)
            .putLong(KEY_SNAP_POSITION_MS, next.positionMs)
            .putLong(KEY_SNAP_DURATION_MS, next.durationMs)
            .putLong(KEY_SNAP_ALBUM_ACCENT, next.albumAccentHex)
            .apply()

        if (notifyWidget) {
            runCatching { XperiaMusicWidgetReceiver.requestUpdate(context) }
        }
    }

    fun getPlaybackSnapshot(context: Context): WidgetPlaybackSnapshot {
        val sp = prefs(context)
        return WidgetPlaybackSnapshot(
            title = sp.getString(KEY_SNAP_TITLE, null),
            artist = sp.getString(KEY_SNAP_ARTIST, null),
            artworkUri = sp.getString(KEY_SNAP_ARTWORK_URI, null),
            isPlaying = sp.getBoolean(KEY_SNAP_IS_PLAYING, false),
            qualityLabel = sp.getString(KEY_SNAP_QUALITY_LABEL, "") ?: "",
            songId = sp.getLong(KEY_SNAP_SONG_ID, -1L),
            isFavorite = sp.getBoolean(KEY_SNAP_IS_FAVORITE, false),
            isShuffle = sp.getBoolean(KEY_SNAP_IS_SHUFFLE, false),
            repeatMode = sp.getString(KEY_SNAP_REPEAT_MODE, "OFF") ?: "OFF",
            positionMs = sp.getLong(KEY_SNAP_POSITION_MS, 0L),
            durationMs = sp.getLong(KEY_SNAP_DURATION_MS, 0L),
            albumAccentHex = sp.getLong(KEY_SNAP_ALBUM_ACCENT, 0L)
        )
    }

    fun clearPlaybackSnapshot(context: Context, notifyWidget: Boolean = true) {
        updatePlaybackSnapshot(
            context = context,
            title = null,
            artist = null,
            artworkUri = null,
            isPlaying = false,
            qualityLabel = "",
            notifyWidget = notifyWidget,
            songId = -1L,
            isFavorite = false,
            isShuffle = false,
            repeatMode = "OFF",
            positionMs = 0L,
            durationMs = 0L,
            albumAccentHex = 0L
        )
    }
}
