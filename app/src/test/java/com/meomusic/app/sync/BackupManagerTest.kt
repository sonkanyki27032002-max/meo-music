package com.meomusic.app.sync

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.meomusic.app.data.local.AppDatabase
import com.meomusic.app.data.local.entity.EqPresetEntity
import com.meomusic.app.data.local.entity.PlaybackHistoryEntity
import com.meomusic.app.data.local.entity.PlaylistEntity
import com.meomusic.app.data.local.entity.PlaylistSongCrossRef
import com.meomusic.app.data.local.entity.SongEntity
import com.meomusic.app.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class BackupManagerTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var prefsRepo: UserPreferencesRepository
    private lateinit var backupManager: BackupManager

    @Before
    fun setUp() {
        resetSingletons()
        context = ApplicationProvider.getApplicationContext()
        db = AppDatabase.getDatabase(context)
        prefsRepo = UserPreferencesRepository.getInstance(context)
        backupManager = BackupManager(context)
    }

    @After
    fun tearDown() {
        resetSingletons()
    }

    private fun resetSingletons() {
        runCatching {
            val dbField = AppDatabase::class.java.getDeclaredField("INSTANCE")
            dbField.isAccessible = true
            val existing = dbField.get(null) as? AppDatabase
            existing?.close()
            dbField.set(null, null)
        }
        runCatching {
            val prefsField = UserPreferencesRepository::class.java.getDeclaredField("INSTANCE")
            prefsField.isAccessible = true
            prefsField.set(null, null)
        }
    }

    @Test
    fun `full Backup and Restore roundtrip restores favorites playlists history EQ presets and settings`() = runBlocking {
        // 1. Seed songs, favorites (with category & pinned), custom playlist, history, EQ preset, and settings
        val song1 = SongEntity(
            id = 1L,
            title = "Lạc Trôi",
            artist = "Sơn Tùng M-TP",
            album = "Single",
            durationMs = 233_000L,
            path = "/storage/emulated/0/Music/LacTroi.flac",
            artworkUri = null,
            format = "FLAC",
            sampleRateHz = 96_000,
            bitDepth = 24,
            bitrateKbps = 3100,
            isFavorite = true,
            playCount = 15,
            dateAdded = 1700000001L,
            isPinned = true,
            favoriteCategory = "VERY_GOOD"
        )
        val song2 = SongEntity(
            id = 2L,
            title = "Đêm Đông",
            artist = "Lệ Quyên",
            album = "Acoustic",
            durationMs = 240_000L,
            path = "/storage/emulated/0/Music/DemDong.flac",
            artworkUri = null,
            format = "FLAC",
            sampleRateHz = 44_100,
            bitDepth = 16,
            bitrateKbps = 920,
            isFavorite = false,
            playCount = 4,
            dateAdded = 1700000002L
        )
        db.songDao().insertSongs(listOf(song1, song2))

        val customPlaylistId = db.playlistDao().insertPlaylist(
            PlaylistEntity(name = "Audiophile Gold", description = "Top Hi-Res tracks", songCount = 2)
        )
        db.playlistDao().insertPlaylistSongCrossRefs(
            listOf(
                PlaylistSongCrossRef(playlistId = customPlaylistId, songId = 1L, orderIndex = 0),
                PlaylistSongCrossRef(playlistId = customPlaylistId, songId = 2L, orderIndex = 1)
            )
        )

        db.playbackHistoryDao().insertHistory(
            PlaybackHistoryEntity(
                songId = 1L,
                title = song1.title,
                artist = song1.artist,
                album = song1.album,
                durationMs = song1.durationMs,
                artworkUri = null,
                playedAt = 1700010000L
            )
        )

        db.eqPresetDao().savePreset(
            EqPresetEntity(
                id = "custom_warm",
                name = "Warm Tube",
                bandsJson = "[3.0,2.0,1.0,0.0,0.0,0.5,1.0,1.5,2.0,2.0]",
                isCustom = true
            )
        )

        prefsRepo.setCrossfadeSeconds(5)
        prefsRepo.setReplayGainMode("Album")
        prefsRepo.setPureAudioMode(true)
        prefsRepo.setBassBoostStrength(450)

        // 2. Export backup JSON and verify real non-empty arrays
        val backupJson = backupManager.exportBackupJson()
        val parsed = JSONObject(backupJson)
        assertTrue(parsed.getJSONArray("favorites").length() == 1)
        assertTrue(parsed.getJSONArray("playlists").length() == 1)
        assertTrue(parsed.getJSONArray("history").length() == 1)
        assertTrue(parsed.getJSONArray("eqPresets").length() == 1)
        assertNotNull(parsed.optJSONObject("settings"))

        // 3. Wipe user metadata (favorites, playlists, history, eq presets, settings) simulating fresh install
        db.songDao().setFavoriteWithCategory(1L, false, "LOVE")
        db.songDao().setPinned(1L, false)
        db.playlistDao().clearPlaylistSongs(customPlaylistId)
        db.playlistDao().deletePlaylist(customPlaylistId)
        db.playbackHistoryDao().clearHistory()
        db.eqPresetDao().deletePreset("custom_warm")
        prefsRepo.setCrossfadeSeconds(0)
        prefsRepo.setReplayGainMode("Track")
        prefsRepo.setPureAudioMode(false)
        prefsRepo.setBassBoostStrength(0)

        // 4. Import backup JSON and verify full restoration
        val restoreResult = backupManager.importBackupJson(backupJson).getOrThrow()
        assertEquals(1, restoreResult.favoritesRestored)
        assertEquals(1, restoreResult.playlistsRestored)
        assertEquals(1, restoreResult.historyRestored)
        assertEquals(1, restoreResult.eqPresetsRestored)
        assertTrue(restoreResult.settingsRestored)

        val restoredSong1 = db.songDao().getSongById(1L)!!
        assertTrue(restoredSong1.isFavorite)
        assertTrue(restoredSong1.isPinned)
        assertEquals("VERY_GOOD", restoredSong1.favoriteCategory)
        assertEquals(15, restoredSong1.playCount)

        val restoredPlaylists = db.playlistDao().getAllPlaylistsList()
        val restoredPl = restoredPlaylists.firstOrNull { it.name == "Audiophile Gold" }
        assertNotNull(restoredPl)
        assertEquals(listOf(1L, 2L), db.playlistDao().getSongIdsForPlaylist(restoredPl!!.id))

        val restoredHistory = db.playbackHistoryDao().getAllHistoryList(limit = 10)
        assertEquals(1, restoredHistory.size)
        assertEquals(1700010000L, restoredHistory[0].playedAt)

        val restoredPresets = db.eqPresetDao().getAllPresetsList()
        assertTrue(restoredPresets.any { it.id == "custom_warm" && it.name == "Warm Tube" })

        val restoredSettings = prefsRepo.getCurrentSettings()
        assertEquals(5, restoredSettings.crossfadeSeconds)
        assertEquals("Album", restoredSettings.replayGainMode)
        assertTrue(restoredSettings.isPureAudioMode)
        assertEquals(450, restoredSettings.bassBoostStrength)
    }

    @Test
    fun `exportPlaylistToM3u and importPlaylistFromM3u roundtrip matches songs by path and filename`() = runBlocking {
        val s1 = SongEntity(
            id = 10L,
            title = "Nơi Này Có Anh",
            artist = "Sơn Tùng M-TP",
            album = "Single",
            durationMs = 260_000L,
            path = "/storage/emulated/0/Music/NoiNayCoAnh.flac",
            artworkUri = null,
            format = "FLAC",
            sampleRateHz = 48_000,
            bitDepth = 24,
            bitrateKbps = 1500,
            isFavorite = false,
            playCount = 0,
            dateAdded = 1700000010L
        )
        val s2 = SongEntity(
            id = 11L,
            title = "Chạy Ngay Đi",
            artist = "Sơn Tùng M-TP",
            album = "Single",
            durationMs = 248_000L,
            path = "/storage/emulated/0/Music/ChayNgayDi.mp3",
            artworkUri = null,
            format = "MP3",
            sampleRateHz = 44_100,
            bitDepth = 0,
            bitrateKbps = 320,
            isFavorite = false,
            playCount = 0,
            dateAdded = 1700000011L
        )
        db.songDao().insertSongs(listOf(s1, s2))

        val sourcePlaylistId = db.playlistDao().insertPlaylist(PlaylistEntity(name = "Export Source"))
        db.playlistDao().insertPlaylistSongCrossRefs(
            listOf(
                PlaylistSongCrossRef(playlistId = sourcePlaylistId, songId = 10L, orderIndex = 0),
                PlaylistSongCrossRef(playlistId = sourcePlaylistId, songId = 11L, orderIndex = 1)
            )
        )

        // Export to M3U
        val m3u = backupManager.exportPlaylistToM3u(sourcePlaylistId)
        assertTrue(m3u.startsWith("#EXTM3U"))
        assertTrue(m3u.contains("#EXTINF:260,Sơn Tùng M-TP - Nơi Này Có Anh"))
        assertTrue(m3u.contains("/storage/emulated/0/Music/NoiNayCoAnh.flac"))
        assertTrue(m3u.contains("/storage/emulated/0/Music/ChayNgayDi.mp3"))

        // Import M3U with exact path + moved-directory filename fallback
        val movedM3u = """
            #EXTM3U
            #EXTINF:260,Sơn Tùng M-TP - Nơi Này Có Anh
            /storage/emulated/0/Music/NoiNayCoAnh.flac
            #EXTINF:248,Sơn Tùng M-TP - Chạy Ngay Đi
            /sdcard/OtherFolder/ChayNgayDi.mp3
        """.trimIndent()

        val importedCount = backupManager.importPlaylistFromM3u("Imported M3U Mix", movedM3u).getOrThrow()
        assertEquals(2, importedCount)

        val importedPl = db.playlistDao().getAllPlaylistsList().firstOrNull { it.name == "Imported M3U Mix" }
        assertNotNull(importedPl)
        assertEquals(listOf(10L, 11L), db.playlistDao().getSongIdsForPlaylist(importedPl!!.id))
    }
}
