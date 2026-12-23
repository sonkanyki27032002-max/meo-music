package com.meomusic.app.widget

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.meomusic.app.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class SmartWidgetLayoutAndPrefsTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun `selectLayoutRes chooses Small Medium and Large widget layouts accurately`() {
        // Small: minWidthDp < 210 OR minHeightDp < 115
        assertEquals(R.layout.widget_smart_small, XperiaMusicWidgetReceiver.selectLayoutRes(180, 120))
        assertEquals(R.layout.widget_smart_small, XperiaMusicWidgetReceiver.selectLayoutRes(209, 180))
        assertEquals(R.layout.widget_smart_small, XperiaMusicWidgetReceiver.selectLayoutRes(300, 114))

        // Medium: minWidthDp >= 210 AND minHeightDp in 115..174
        assertEquals(R.layout.widget_smart_medium, XperiaMusicWidgetReceiver.selectLayoutRes(210, 115))
        assertEquals(R.layout.widget_smart_medium, XperiaMusicWidgetReceiver.selectLayoutRes(280, 140))
        assertEquals(R.layout.widget_smart_medium, XperiaMusicWidgetReceiver.selectLayoutRes(320, 174))

        // Large: minWidthDp >= 210 AND minHeightDp >= 175
        assertEquals(R.layout.widget_smart_large, XperiaMusicWidgetReceiver.selectLayoutRes(210, 175))
        assertEquals(R.layout.widget_smart_large, XperiaMusicWidgetReceiver.selectLayoutRes(320, 240))
    }

    @Test
    fun `six CatWidgetThemes each have unique high-res drawable and expected theme traits`() {
        val themes = CatWidgetTheme.values()
        assertEquals(6, themes.size)
        val uniqueDrawables = themes.map { it.catDrawableRes }.toSet()
        assertEquals("Every Cat Theme must have its own distinct cat image", 6, uniqueDrawables.size)

        assertTrue(CatWidgetTheme.ORANGE_CAT.isWooden)
        assertTrue(CatWidgetTheme.CAT_EARS_PLAYER.isCatEarsFrame)
        assertTrue(CatWidgetTheme.HEADPHONE_CAT.hasEqDecor)
        assertTrue(CatWidgetTheme.PLAYFUL_CAT.hasPawDecor)
        assertTrue(CatWidgetTheme.PEEKING_CAT.hasPawDecor)
    }

    @Test
    fun `WidgetPreferences saveConfig and getConfig roundtrip persists all Phase 15 fields accurately`() {
        val customConfig = WidgetConfig(
            style = WidgetStyle.SIGNATURE_GOLD,
            accentColorHex = 0xFF34D399L,
            transparencyPercent = 42,
            showClock = false,
            showGregorianDate = false,
            showLunarDate = true,
            showCanChi = true,
            showArtwork = false,
            use24HourFormat = false,
            fontScale = WidgetFontScale.LARGE,
            catTheme = CatWidgetTheme.CAT_EARS_PLAYER,
            displayMode = WidgetDisplayMode.MUSIC_CAT,
            borderColorHex = 0xFF38BDF8L,
            backgroundColorHex = 0xFF0A1F28L,
            neonGlowEnabled = false,
            showProgressBar = false,
            showFavoriteButton = false,
            dynamicAlbumColorEnabled = false
        )

        WidgetPreferences.saveConfig(context, customConfig, notifyWidget = false)
        val loaded = WidgetPreferences.getConfig(context)

        assertEquals(WidgetStyle.SIGNATURE_GOLD, loaded.style)
        assertEquals(0xFF34D399L, loaded.accentColorHex)
        assertEquals(42, loaded.transparencyPercent)
        assertFalse(loaded.showClock)
        assertFalse(loaded.showGregorianDate)
        assertTrue(loaded.showLunarDate)
        assertTrue(loaded.showCanChi)
        assertFalse(loaded.showArtwork)
        assertFalse(loaded.use24HourFormat)
        assertEquals(WidgetFontScale.LARGE, loaded.fontScale)
        assertEquals(CatWidgetTheme.CAT_EARS_PLAYER, loaded.catTheme)
        assertEquals(WidgetDisplayMode.MUSIC_CAT, loaded.displayMode)
        assertEquals(0xFF38BDF8L, loaded.borderColorHex)
        assertEquals(0xFF0A1F28L, loaded.backgroundColorHex)
        assertFalse(loaded.neonGlowEnabled)
        assertFalse(loaded.showProgressBar)
        assertFalse(loaded.showFavoriteButton)
        assertFalse(loaded.dynamicAlbumColorEnabled)

        // Transparency out-of-range values should be clamped to [0, 100]
        WidgetPreferences.saveConfig(context, customConfig.copy(transparencyPercent = 150), notifyWidget = false)
        assertEquals(100, WidgetPreferences.getConfig(context).transparencyPercent)

        WidgetPreferences.saveConfig(context, customConfig.copy(transparencyPercent = -20), notifyWidget = false)
        assertEquals(0, WidgetPreferences.getConfig(context).transparencyPercent)
    }

    @Test
    fun `per-widget configuration isolates individual placed widgets and cleans up on delete`() {
        val globalCfg = WidgetConfig(catTheme = CatWidgetTheme.SLEEPY_CAT, displayMode = WidgetDisplayMode.COMBINED)
        WidgetPreferences.saveConfig(context, globalCfg, notifyWidget = false)

        val widget1Cfg = globalCfg.copy(catTheme = CatWidgetTheme.ORANGE_CAT, displayMode = WidgetDisplayMode.MUSIC_CAT)
        val widget2Cfg = globalCfg.copy(catTheme = CatWidgetTheme.PLAYFUL_CAT, displayMode = WidgetDisplayMode.CLOCK_CALENDAR)

        WidgetPreferences.saveConfigForWidget(context, 101, widget1Cfg, notifyWidget = false)
        WidgetPreferences.saveConfigForWidget(context, 102, widget2Cfg, notifyWidget = false)

        assertTrue(WidgetPreferences.hasCustomConfigForWidget(context, 101))
        assertTrue(WidgetPreferences.hasCustomConfigForWidget(context, 102))
        assertFalse(WidgetPreferences.hasCustomConfigForWidget(context, 999))

        assertEquals(CatWidgetTheme.ORANGE_CAT, WidgetPreferences.getConfigForWidget(context, 101).catTheme)
        assertEquals(WidgetDisplayMode.MUSIC_CAT, WidgetPreferences.getConfigForWidget(context, 101).displayMode)
        assertEquals(CatWidgetTheme.PLAYFUL_CAT, WidgetPreferences.getConfigForWidget(context, 102).catTheme)
        assertEquals(WidgetDisplayMode.CLOCK_CALENDAR, WidgetPreferences.getConfigForWidget(context, 102).displayMode)
        // Unconfigured widget falls back to global
        assertEquals(CatWidgetTheme.SLEEPY_CAT, WidgetPreferences.getConfigForWidget(context, 999).catTheme)

        // Delete widget 101 config -> falls back to global
        WidgetPreferences.deleteConfigForWidget(context, 101)
        assertFalse(WidgetPreferences.hasCustomConfigForWidget(context, 101))
        assertEquals(CatWidgetTheme.SLEEPY_CAT, WidgetPreferences.getConfigForWidget(context, 101).catTheme)
    }

    @Test
    fun `WidgetPreferences updatePlaybackSnapshot and clearPlaybackSnapshot persist all 12 fields`() {
        WidgetPreferences.updatePlaybackSnapshot(
            context = context,
            title = "Là Ai Từ Bỏ Là Ai Vô Tình",
            artist = "Trung Quân",
            artworkUri = "content://media/external/audio/albumart/1",
            isPlaying = true,
            qualityLabel = "FLAC • 24-bit / 96 kHz",
            notifyWidget = false,
            songId = 42L,
            isFavorite = true,
            isShuffle = true,
            repeatMode = "ONE",
            positionMs = 84_000L,
            durationMs = 272_000L,
            albumAccentHex = 0xFF22C55EL
        )

        val snap = WidgetPreferences.getPlaybackSnapshot(context)
        assertEquals("Là Ai Từ Bỏ Là Ai Vô Tình", snap.title)
        assertEquals("Trung Quân", snap.artist)
        assertEquals("content://media/external/audio/albumart/1", snap.artworkUri)
        assertTrue(snap.isPlaying)
        assertEquals("FLAC • 24-bit / 96 kHz", snap.qualityLabel)
        assertEquals(42L, snap.songId)
        assertTrue(snap.isFavorite)
        assertTrue(snap.isShuffle)
        assertEquals("ONE", snap.repeatMode)
        assertEquals(84_000L, snap.positionMs)
        assertEquals(272_000L, snap.durationMs)
        assertEquals(0xFF22C55EL, snap.albumAccentHex)

        WidgetPreferences.clearPlaybackSnapshot(context, notifyWidget = false)
        val cleared = WidgetPreferences.getPlaybackSnapshot(context)
        assertNull(cleared.title)
        assertNull(cleared.artist)
        assertFalse(cleared.isPlaying)
        assertFalse(cleared.isFavorite)
        assertEquals(-1L, cleared.songId)
        assertEquals(0L, cleared.positionMs)
    }

    @Test
    fun `CatWidgetRenderer resolves moods and renders memory-safe Bitmaps for all 6 themes`() {
        assertEquals(
            CatMoodState.SLEEPING,
            CatWidgetRenderer.resolveCatMood(WidgetPlaybackSnapshot(title = "Song", isPlaying = false, isFavorite = false))
        )
        assertEquals(
            CatMoodState.LISTENING,
            CatWidgetRenderer.resolveCatMood(WidgetPlaybackSnapshot(title = "Song", isPlaying = true, isFavorite = false))
        )
        assertEquals(
            CatMoodState.HAPPY,
            CatWidgetRenderer.resolveCatMood(WidgetPlaybackSnapshot(title = "Song", isPlaying = true, isFavorite = true))
        )

        for (theme in CatWidgetTheme.values()) {
            val cfg = WidgetConfig(
                catTheme = theme,
                borderColorHex = theme.defaultBorderHex,
                backgroundColorHex = theme.defaultBgHex,
                neonGlowEnabled = true,
                dynamicAlbumColorEnabled = true
            )
            val frame = CatWidgetRenderer.renderFrameBitmap(cfg, 680, 270, 0xFF4ADE80L)
            assertNotNull(frame)
            assertEquals(Bitmap.Config.ARGB_8888, frame.config)
            assertTrue(frame.width in 240..720)
            assertTrue(frame.height in 120..360)
            frame.recycle()

            val playBtn = CatWidgetRenderer.renderPlayButtonBitmap(cfg, 112)
            assertNotNull(playBtn)
            playBtn.recycle()
        }

        for (mood in CatMoodState.values()) {
            val badge = CatWidgetRenderer.renderMoodBadgeBitmap(mood, 0xFF4ADE80L, true)
            assertNotNull(badge)
            badge.recycle()
        }
    }

    @Test
    fun `buildRemoteViews renders all 6 Cat Themes across all 3 sizes and 3 display modes without error`() {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 23)
        }
        val snapshot = WidgetPlaybackSnapshot(
            title = "Là Ai Từ Bỏ Là Ai Vô Tình",
            artist = "Trung Quân",
            artworkUri = null,
            isPlaying = true,
            qualityLabel = "FLAC • 24-bit / 96 kHz",
            songId = 7L,
            isFavorite = true,
            isShuffle = true,
            repeatMode = "ALL",
            positionMs = 84_000L,
            durationMs = 272_000L,
            albumAccentHex = 0xFF4ADE80L
        )
        val layouts = listOf(
            R.layout.widget_smart_small,
            R.layout.widget_smart_medium,
            R.layout.widget_smart_large
        )

        for (theme in CatWidgetTheme.values()) {
            for (mode in WidgetDisplayMode.values()) {
                val cfg = WidgetConfig(
                    catTheme = theme,
                    displayMode = mode,
                    borderColorHex = theme.defaultBorderHex,
                    backgroundColorHex = theme.defaultBgHex,
                    showClock = true,
                    showGregorianDate = true,
                    showLunarDate = true,
                    showCanChi = true,
                    showArtwork = true,
                    showProgressBar = true,
                    showFavoriteButton = true
                )
                for (layoutRes in layouts) {
                    val views = XperiaMusicWidgetReceiver.buildRemoteViews(
                        context, layoutRes, cfg, snapshot, cal
                    )
                    assertNotNull("RemoteViews failed for $theme / $mode / $layoutRes", views)
                }
            }
        }
    }
}
