package com.meomusic.app.widget

import android.app.Application
import android.content.Context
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
        // Small: minWidthDp < 210 OR minHeightDp < 95
        assertEquals(R.layout.widget_smart_small, XperiaMusicWidgetReceiver.selectLayoutRes(180, 120))
        assertEquals(R.layout.widget_smart_small, XperiaMusicWidgetReceiver.selectLayoutRes(209, 160))
        assertEquals(R.layout.widget_smart_small, XperiaMusicWidgetReceiver.selectLayoutRes(300, 94))

        // Medium: minWidthDp >= 210 AND minHeightDp in 95..154
        assertEquals(R.layout.widget_smart_medium, XperiaMusicWidgetReceiver.selectLayoutRes(210, 95))
        assertEquals(R.layout.widget_smart_medium, XperiaMusicWidgetReceiver.selectLayoutRes(280, 120))
        assertEquals(R.layout.widget_smart_medium, XperiaMusicWidgetReceiver.selectLayoutRes(320, 154))

        // Large: minWidthDp >= 210 AND minHeightDp >= 155
        assertEquals(R.layout.widget_smart_large, XperiaMusicWidgetReceiver.selectLayoutRes(210, 155))
        assertEquals(R.layout.widget_smart_large, XperiaMusicWidgetReceiver.selectLayoutRes(320, 220))
    }

    @Test
    fun `WidgetPreferences saveConfig and getConfig roundtrip persists all fields accurately`() {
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
            fontScale = WidgetFontScale.LARGE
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

        // Transparency out-of-range values should be clamped to [0, 100]
        WidgetPreferences.saveConfig(context, customConfig.copy(transparencyPercent = 150), notifyWidget = false)
        assertEquals(100, WidgetPreferences.getConfig(context).transparencyPercent)

        WidgetPreferences.saveConfig(context, customConfig.copy(transparencyPercent = -20), notifyWidget = false)
        assertEquals(0, WidgetPreferences.getConfig(context).transparencyPercent)
    }

    @Test
    fun `WidgetPreferences updatePlaybackSnapshot and clearPlaybackSnapshot persist and clear snapshot`() {
        WidgetPreferences.updatePlaybackSnapshot(
            context = context,
            title = "Lạc Trôi",
            artist = "Sơn Tùng M-TP",
            artworkUri = "content://media/external/audio/albumart/1",
            isPlaying = true,
            qualityLabel = "FLAC • 24-bit / 96 kHz",
            notifyWidget = false
        )

        val snap = WidgetPreferences.getPlaybackSnapshot(context)
        assertEquals("Lạc Trôi", snap.title)
        assertEquals("Sơn Tùng M-TP", snap.artist)
        assertEquals("content://media/external/audio/albumart/1", snap.artworkUri)
        assertTrue(snap.isPlaying)
        assertEquals("FLAC • 24-bit / 96 kHz", snap.qualityLabel)

        WidgetPreferences.clearPlaybackSnapshot(context, notifyWidget = false)
        val cleared = WidgetPreferences.getPlaybackSnapshot(context)
        assertNull(cleared.title)
        assertNull(cleared.artist)
        assertNull(cleared.artworkUri)
        assertFalse(cleared.isPlaying)
        assertEquals("", cleared.qualityLabel)
    }

    @Test
    fun `buildRemoteViews renders Small Medium and Large layouts without error`() {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 23)
        }
        val config = WidgetConfig(
            style = WidgetStyle.TRANSPARENT_GLASS,
            showClock = true,
            showGregorianDate = true,
            showLunarDate = true,
            showCanChi = true,
            showArtwork = true
        )
        val snapshot = WidgetPlaybackSnapshot(
            title = "Đêm Đông",
            artist = "Lệ Quyên",
            artworkUri = null,
            isPlaying = true,
            qualityLabel = "FLAC • 24-bit / 96 kHz"
        )

        val smallViews = XperiaMusicWidgetReceiver.buildRemoteViews(
            context, R.layout.widget_smart_small, config, snapshot, cal
        )
        val mediumViews = XperiaMusicWidgetReceiver.buildRemoteViews(
            context, R.layout.widget_smart_medium, config, snapshot, cal
        )
        val largeViews = XperiaMusicWidgetReceiver.buildRemoteViews(
            context, R.layout.widget_smart_large, config, snapshot, cal
        )

        assertNotNull(smallViews)
        assertNotNull(mediumViews)
        assertNotNull(largeViews)
    }
}
