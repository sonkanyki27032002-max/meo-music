package com.meomusic.app.data.local

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.meomusic.app.data.local.entity.PlaylistEntity
import com.meomusic.app.data.local.entity.PlaylistSongCrossRef
import com.meomusic.app.data.local.entity.SongEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class AppDatabaseAndPlaylistTest {

    private lateinit var context: Context
    private lateinit var inMemoryDb: AppDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        inMemoryDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        inMemoryDb.close()
    }

    @Test
    fun `MIGRATION_3_4 preserves all existing songs favorites playlists crossRefs and history while adding v4 schema`() = runTest {
        val dbName = "meo_migration_3_4_test.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()

        // 1. Create a real SQLite database matching exact Room v3 schema & seed user data
        val sqliteV3 = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        sqliteV3.execSQL(
            """
            CREATE TABLE IF NOT EXISTS songs (
                id INTEGER NOT NULL PRIMARY KEY,
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                album TEXT NOT NULL,
                durationMs INTEGER NOT NULL,
                path TEXT NOT NULL,
                artworkUri TEXT,
                format TEXT NOT NULL,
                sampleRateHz INTEGER NOT NULL,
                bitDepth INTEGER NOT NULL,
                bitrateKbps INTEGER NOT NULL,
                isFavorite INTEGER NOT NULL,
                playCount INTEGER NOT NULL,
                dateAdded INTEGER NOT NULL,
                year INTEGER NOT NULL,
                genre TEXT NOT NULL,
                isPinned INTEGER NOT NULL,
                favoriteCategory TEXT NOT NULL
            )
            """.trimIndent()
        )
        sqliteV3.execSQL(
            """
            CREATE TABLE IF NOT EXISTS playback_history (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                songId INTEGER NOT NULL,
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                album TEXT NOT NULL,
                durationMs INTEGER NOT NULL,
                artworkUri TEXT,
                playedAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        sqliteV3.execSQL(
            """
            CREATE TABLE IF NOT EXISTS albums (
                id INTEGER NOT NULL PRIMARY KEY,
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                artworkUri TEXT,
                songCount INTEGER NOT NULL,
                year INTEGER NOT NULL,
                isHiRes INTEGER NOT NULL
            )
            """.trimIndent()
        )
        sqliteV3.execSQL(
            """
            CREATE TABLE IF NOT EXISTS artists (
                id INTEGER NOT NULL PRIMARY KEY,
                name TEXT NOT NULL,
                artworkUri TEXT,
                songCount INTEGER NOT NULL,
                albumCount INTEGER NOT NULL
            )
            """.trimIndent()
        )
        sqliteV3.execSQL(
            """
            CREATE TABLE IF NOT EXISTS playlists (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                name TEXT NOT NULL,
                description TEXT NOT NULL,
                artworkUri TEXT,
                songCount INTEGER NOT NULL,
                isAiGenerated INTEGER NOT NULL,
                isFavoritePlaylist INTEGER NOT NULL
            )
            """.trimIndent()
        )
        sqliteV3.execSQL(
            """
            CREATE TABLE IF NOT EXISTS playlist_songs (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                playlistId INTEGER NOT NULL,
                songId INTEGER NOT NULL,
                orderIndex INTEGER NOT NULL
            )
            """.trimIndent()
        )
        sqliteV3.execSQL(
            """
            CREATE TABLE IF NOT EXISTS eq_presets (
                id TEXT NOT NULL PRIMARY KEY,
                name TEXT NOT NULL,
                bandsJson TEXT NOT NULL,
                isCustom INTEGER NOT NULL
            )
            """.trimIndent()
        )

        // Seed v3 rows: 1 regular song, 1 favorite pinned song, 1 playlist, 1 cross-ref, 1 playback history
        sqliteV3.execSQL(
            """
            INSERT INTO songs (id, title, artist, album, durationMs, path, artworkUri, format, sampleRateHz, bitDepth, bitrateKbps, isFavorite, playCount, dateAdded, year, genre, isPinned, favoriteCategory)
            VALUES (101, 'Lạc Trôi', 'Sơn Tùng M-TP', 'Single', 233000, '/music/lac_troi.flac', NULL, 'FLAC', 96000, 24, 3100, 0, 5, 1700000001, 2017, 'V-Pop', 0, 'LOVE')
            """.trimIndent()
        )
        sqliteV3.execSQL(
            """
            INSERT INTO songs (id, title, artist, album, durationMs, path, artworkUri, format, sampleRateHz, bitDepth, bitrateKbps, isFavorite, playCount, dateAdded, year, genre, isPinned, favoriteCategory)
            VALUES (102, 'Đêm Đông', 'Lệ Quyên', 'Acoustic', 260000, '/music/dem_dong.flac', NULL, 'FLAC', 44100, 16, 950, 1, 12, 1700000002, 2020, 'Bolero', 1, 'VERY_GOOD')
            """.trimIndent()
        )
        sqliteV3.execSQL(
            """
            INSERT INTO playlists (id, name, description, artworkUri, songCount, isAiGenerated, isFavoritePlaylist)
            VALUES (10, 'Audiophile Late Night', 'Hi-Res Classics', NULL, 1, 0, 0)
            """.trimIndent()
        )
        sqliteV3.execSQL(
            """
            INSERT INTO playlist_songs (id, playlistId, songId, orderIndex)
            VALUES (1, 10, 101, 0)
            """.trimIndent()
        )
        sqliteV3.execSQL(
            """
            INSERT INTO playback_history (id, songId, title, artist, album, durationMs, artworkUri, playedAt)
            VALUES (1, 102, 'Đêm Đông', 'Lệ Quyên', 'Acoustic', 260000, NULL, 1700009999)
            """.trimIndent()
        )
        sqliteV3.version = 3
        sqliteV3.close()

        // 2. Open with Room v4 + MIGRATION_3_4 (runs real migration AND Room's full v4 schema validation!)
        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_3_4)
            .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
            .allowMainThreadQueries()
            .build()

        try {
            // Verify ALL existing data survived intact
            val song101 = migratedDb.songDao().getSongById(101L)
            assertNotNull(song101)
            assertEquals("Lạc Trôi", song101!!.title)
            assertEquals(96000, song101.sampleRateHz)
            assertEquals(24, song101.bitDepth)
            assertEquals("", song101.albumArtist)
            assertNull(song101.replayGainTrackDb)
            assertNull(song101.replayGainAlbumDb)
            assertNull(song101.lyricsText)

            val song102 = migratedDb.songDao().getSongById(102L)
            assertNotNull(song102)
            assertTrue(song102!!.isFavorite)
            assertTrue(song102.isPinned)
            assertEquals("VERY_GOOD", song102.favoriteCategory)
            assertEquals(12, song102.playCount)

            val playlist = migratedDb.playlistDao().getPlaylistById(10L)
            assertNotNull(playlist)
            assertEquals("Audiophile Late Night", playlist!!.name)
            assertEquals(listOf(101L), migratedDb.playlistDao().getSongIdsForPlaylist(10L))

            val history = migratedDb.playbackHistoryDao().getAllHistoryList(limit = 10)
            assertEquals(1, history.size)
            assertEquals(102L, history[0].songId)
            assertEquals("Đêm Đông", history[0].title)

            // Verify new columns & indices exist in SQLite metadata
            val supportDb = migratedDb.openHelper.readableDatabase
            val songColumns = mutableSetOf<String>()
            supportDb.query("PRAGMA table_info(songs)").use { cursor ->
                val nameCol = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    songColumns.add(cursor.getString(nameCol))
                }
            }
            assertTrue(songColumns.containsAll(listOf("albumArtist", "replayGainTrackDb", "replayGainAlbumDb", "lyricsText")))

            val songIndices = mutableSetOf<String>()
            supportDb.query("PRAGMA index_list(songs)").use { cursor ->
                val nameCol = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    songIndices.add(cursor.getString(nameCol))
                }
            }
            assertTrue(
                songIndices.containsAll(
                    listOf("index_songs_album", "index_songs_artist", "index_songs_isFavorite", "index_songs_genre")
                )
            )

            val playlistSongIndices = mutableSetOf<String>()
            supportDb.query("PRAGMA index_list(playlist_songs)").use { cursor ->
                val nameCol = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    playlistSongIndices.add(cursor.getString(nameCol))
                }
            }
            assertTrue(
                playlistSongIndices.containsAll(
                    listOf("index_playlist_songs_playlistId", "index_playlist_songs_songId")
                )
            )
        } finally {
            migratedDb.close()
            dbFile.delete()
        }
    }

    @Test
    fun `full Playlist CRUD reorder duplicate prevention and insertPlaylistIgnore protection`() = runTest {
        val songDao = inMemoryDb.songDao()
        val playlistDao = inMemoryDb.playlistDao()

        val s1 = sampleSong(1L, "Track One", "/music/one.flac")
        val s2 = sampleSong(2L, "Track Two", "/music/two.flac")
        val s3 = sampleSong(3L, "Track Three", "/music/three.flac")
        songDao.insertSongs(listOf(s1, s2, s3))

        // 1. Create playlist & observe via observePlaylistById
        val playlistId = playlistDao.insertPlaylist(
            PlaylistEntity(name = "Walkman Mix", description = "Test mix")
        )
        assertTrue(playlistId > 0L)
        val observed = playlistDao.observePlaylistById(playlistId).first()
        assertNotNull(observed)
        assertEquals("Walkman Mix", observed!!.name)

        // 2. Add songs while preventing duplicates via existsInPlaylist and appending orderIndex
        suspend fun addSongUnique(songId: Long) {
            if (playlistDao.existsInPlaylist(playlistId, songId) == 0) {
                val nextOrder = (playlistDao.getMaxOrderIndex(playlistId) ?: -1) + 1
                playlistDao.insertPlaylistSongCrossRef(
                    PlaylistSongCrossRef(playlistId = playlistId, songId = songId, orderIndex = nextOrder)
                )
                playlistDao.updatePlaylistSongCount(playlistId)
            }
        }
        addSongUnique(1L)
        addSongUnique(2L)
        addSongUnique(3L)
        addSongUnique(2L) // duplicate attempt should be ignored

        assertEquals(listOf(1L, 2L, 3L), playlistDao.getSongIdsForPlaylist(playlistId))
        assertEquals(3, playlistDao.getPlaylistById(playlistId)!!.songCount)

        // 3. Reorder via replacePlaylistCrossRefs -> [3, 1, 2]
        playlistDao.replacePlaylistCrossRefs(
            playlistId,
            listOf(
                PlaylistSongCrossRef(playlistId = playlistId, songId = 3L, orderIndex = 0),
                PlaylistSongCrossRef(playlistId = playlistId, songId = 1L, orderIndex = 1),
                PlaylistSongCrossRef(playlistId = playlistId, songId = 2L, orderIndex = 2)
            )
        )
        val reordered = playlistDao.getSongsForPlaylist(playlistId).first()
        assertEquals(listOf(3L, 1L, 2L), reordered.map { it.id })

        // 4. Rename playlist
        playlistDao.renamePlaylist(playlistId, "Walkman Signature")
        assertEquals("Walkman Signature", playlistDao.observePlaylistById(playlistId).first()!!.name)

        // 5. Remove single song from playlist without deleting song from songs table
        playlistDao.removeSongFromPlaylist(playlistId, 1L)
        playlistDao.updatePlaylistSongCount(playlistId)
        assertEquals(listOf(3L, 2L), playlistDao.getSongIdsForPlaylist(playlistId))
        assertEquals(2, playlistDao.getPlaylistById(playlistId)!!.songCount)
        assertNotNull("Removing from playlist must NOT delete song from library", songDao.getSongById(1L))

        // 6. Delete playlist
        playlistDao.clearPlaylistSongs(playlistId)
        playlistDao.deletePlaylist(playlistId)
        assertNull(playlistDao.getPlaylistById(playlistId))

        // 7. Verify insertPlaylistIgnore does NOT overwrite existing Favorite playlist
        val favId = playlistDao.insertPlaylistIgnore(
            PlaylistEntity(id = 1L, name = "Bài hát yêu thích", description = "Original", isFavoritePlaylist = true)
        )
        assertEquals(1L, favId)
        val ignoredId = playlistDao.insertPlaylistIgnore(
            PlaylistEntity(id = 1L, name = "Overwritten Name", description = "Should be ignored", isFavoritePlaylist = true)
        )
        assertEquals(-1L, ignoredId)
        val favPlaylist = playlistDao.getPlaylistById(1L)
        assertEquals("Bài hát yêu thích", favPlaylist!!.name)
        assertEquals("Original", favPlaylist.description)
    }

    private fun sampleSong(id: Long, title: String, path: String) = SongEntity(
        id = id,
        title = title,
        artist = "Artist $id",
        album = "Album $id",
        durationMs = 200_000L,
        path = path,
        artworkUri = null,
        format = "FLAC",
        sampleRateHz = 96_000,
        bitDepth = 24,
        bitrateKbps = 2800,
        isFavorite = false,
        playCount = 0,
        dateAdded = 1700000000L + id
    )
}
