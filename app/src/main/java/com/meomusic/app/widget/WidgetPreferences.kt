package com.meomusic.app.widget

import android.content.Context
import android.content.SharedPreferences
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

data class WidgetConfig(
    val style: WidgetStyle = WidgetStyle.TRANSPARENT_GLASS,
    val accentColorHex: Long = 0xFFE5B869L,
    val transparencyPercent: Int = 65,
    val showClock: Boolean = true,
    val showGregorianDate: Boolean = true,
    val showLunarDate: Boolean = true,
    val showCanChi: Boolean = false,
    val showArtwork: Boolean = true,
    val use24HourFormat: Boolean = true,
    val fontScale: WidgetFontScale = WidgetFontScale.MEDIUM
)

data class WidgetPlaybackSnapshot(
    val title: String?,
    val artist: String?,
    val artworkUri: String?,
    val isPlaying: Boolean,
    val qualityLabel: String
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

    private const val KEY_SNAP_TITLE = "snap_title"
    private const val KEY_SNAP_ARTIST = "snap_artist"
    private const val KEY_SNAP_ARTWORK_URI = "snap_artwork_uri"
    private const val KEY_SNAP_IS_PLAYING = "snap_is_playing"
    private const val KEY_SNAP_QUALITY_LABEL = "snap_quality_label"

    val ACCENT_OPTIONS: List<WidgetAccentOption> = listOf(
        WidgetAccentOption("Gold Champagne", 0xFFE5B869L),
        WidgetAccentOption("Xperia Purple", 0xFF8F72FFL),
        WidgetAccentOption("Sonic Silver", 0xFFD0D5DDL),
        WidgetAccentOption("Retro Amber", 0xFFF5A623L),
        WidgetAccentOption("Audiophile Emerald", 0xFF34D399L)
    )

    @Volatile
    private var configFlowInternal: MutableStateFlow<WidgetConfig>? = null

    private fun prefs(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun getConfig(context: Context): WidgetConfig {
        val sp = prefs(context)
        val styleName = sp.getString(KEY_STYLE, WidgetStyle.TRANSPARENT_GLASS.name)
        val style = WidgetStyle.entries.firstOrNull { it.name == styleName }
            ?: WidgetStyle.TRANSPARENT_GLASS

        val fontScaleName = sp.getString(KEY_FONT_SCALE, WidgetFontScale.MEDIUM.name)
        val fontScale = WidgetFontScale.entries.firstOrNull { it.name == fontScaleName }
            ?: WidgetFontScale.MEDIUM

        return WidgetConfig(
            style = style,
            accentColorHex = sp.getLong(KEY_ACCENT_COLOR, 0xFFE5B869L),
            transparencyPercent = sp.getInt(KEY_TRANSPARENCY, 65).coerceIn(0, 100),
            showClock = sp.getBoolean(KEY_SHOW_CLOCK, true),
            showGregorianDate = sp.getBoolean(KEY_SHOW_GREGORIAN, true),
            showLunarDate = sp.getBoolean(KEY_SHOW_LUNAR, true),
            showCanChi = sp.getBoolean(KEY_SHOW_CANCHI, false),
            showArtwork = sp.getBoolean(KEY_SHOW_ARTWORK, true),
            use24HourFormat = sp.getBoolean(KEY_USE_24H, true),
            fontScale = fontScale
        )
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
        prefs(context).edit()
            .putString(KEY_STYLE, sanitized.style.name)
            .putLong(KEY_ACCENT_COLOR, sanitized.accentColorHex)
            .putInt(KEY_TRANSPARENCY, sanitized.transparencyPercent)
            .putBoolean(KEY_SHOW_CLOCK, sanitized.showClock)
            .putBoolean(KEY_SHOW_GREGORIAN, sanitized.showGregorianDate)
            .putBoolean(KEY_SHOW_LUNAR, sanitized.showLunarDate)
            .putBoolean(KEY_SHOW_CANCHI, sanitized.showCanChi)
            .putBoolean(KEY_SHOW_ARTWORK, sanitized.showArtwork)
            .putBoolean(KEY_USE_24H, sanitized.use24HourFormat)
            .putString(KEY_FONT_SCALE, sanitized.fontScale.name)
            .apply()

        configFlowInternal?.value = sanitized

        if (notifyWidget) {
            runCatching { XperiaMusicWidgetReceiver.requestUpdate(context) }
        }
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
        notifyWidget: Boolean = true
    ) {
        val current = getPlaybackSnapshot(context)
        val next = WidgetPlaybackSnapshot(
            title = title?.takeIf { it.isNotBlank() },
            artist = artist?.takeIf { it.isNotBlank() },
            artworkUri = artworkUri?.takeIf { it.isNotBlank() },
            isPlaying = isPlaying,
            qualityLabel = qualityLabel
        )
        if (current == next) return

        prefs(context).edit()
            .putString(KEY_SNAP_TITLE, next.title)
            .putString(KEY_SNAP_ARTIST, next.artist)
            .putString(KEY_SNAP_ARTWORK_URI, next.artworkUri)
            .putBoolean(KEY_SNAP_IS_PLAYING, next.isPlaying)
            .putString(KEY_SNAP_QUALITY_LABEL, next.qualityLabel)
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
            qualityLabel = sp.getString(KEY_SNAP_QUALITY_LABEL, "") ?: ""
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
            notifyWidget = notifyWidget
        )
    }
}
