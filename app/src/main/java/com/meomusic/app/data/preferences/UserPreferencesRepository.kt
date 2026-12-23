package com.meomusic.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "meo_music_prefs")

data class UserSettings(
    val themeMode: String = "SIGNATURE_WM1ZM2",
    val isShuffle: Boolean = false,
    val repeatMode: String = "OFF",
    val playbackSpeed: Float = 1.0f,
    val crossfadeSeconds: Int = 0,
    val replayGainMode: String = "Track",
    val isGapless: Boolean = true,
    val isSmartShuffle: Boolean = true,
    val isSleepFadeEnabled: Boolean = true,
    val isPureAudioMode: Boolean = false,
    val isEqEnabled: Boolean = true,
    val eqPresetId: String = "sony_signature",
    val eqBandsCsv: String = "3.5,2.5,1.0,0.0,-0.5,0.5,1.5,2.0,3.0,2.5",
    val bassBoostStrength: Int = 0,
    val excludedFolders: Set<String> = emptySet(),
    val includedFolders: Set<String> = emptySet(),
    val songSortOrder: String = "RECENTLY_ADDED",
    val favoriteSortOrder: String = "RECENTLY_ADDED",
    val savedQueueIdsCsv: String = "",
    val savedCurrentSongId: Long = -1L,
    val savedPositionMs: Long = 0L,
    val autoCheckUpdates: Boolean = true,
    val lastUpdateCheckMs: Long = 0L,
    val customManifestUrl: String = "",
    val showLockScreenArtwork: Boolean = true
)

class UserPreferencesRepository private constructor(context: Context) {

    private val appContext: Context = context.applicationContext
    private val dataStore: DataStore<Preferences> = appContext.dataStore

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val IS_SHUFFLE = booleanPreferencesKey("is_shuffle")
        val REPEAT_MODE = stringPreferencesKey("repeat_mode")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val CROSSFADE_SECONDS = intPreferencesKey("crossfade_seconds")
        val REPLAY_GAIN_MODE = stringPreferencesKey("replay_gain_mode")
        val IS_GAPLESS = booleanPreferencesKey("is_gapless")
        val IS_SMART_SHUFFLE = booleanPreferencesKey("is_smart_shuffle")
        val IS_SLEEP_FADE_ENABLED = booleanPreferencesKey("is_sleep_fade_enabled")
        val IS_PURE_AUDIO_MODE = booleanPreferencesKey("is_pure_audio_mode")
        val IS_EQ_ENABLED = booleanPreferencesKey("is_eq_enabled")
        val EQ_PRESET_ID = stringPreferencesKey("eq_preset_id")
        val EQ_BANDS_CSV = stringPreferencesKey("eq_bands_csv")
        val BASS_BOOST_STRENGTH = intPreferencesKey("bass_boost_strength")
        val EXCLUDED_FOLDERS = stringSetPreferencesKey("excluded_folders")
        val INCLUDED_FOLDERS = stringSetPreferencesKey("included_folders")
        val SONG_SORT_ORDER = stringPreferencesKey("song_sort_order")
        val FAVORITE_SORT_ORDER = stringPreferencesKey("favorite_sort_order")
        val SAVED_QUEUE_IDS_CSV = stringPreferencesKey("saved_queue_ids_csv")
        val SAVED_CURRENT_SONG_ID = longPreferencesKey("saved_current_song_id")
        val SAVED_POSITION_MS = longPreferencesKey("saved_position_ms")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val LAST_UPDATE_CHECK_MS = longPreferencesKey("last_update_check_ms")
        val CUSTOM_MANIFEST_URL = stringPreferencesKey("custom_manifest_url")
        val SHOW_LOCK_SCREEN_ARTWORK = booleanPreferencesKey("show_lock_screen_artwork")
    }

    val settingsFlow: Flow<UserSettings> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> mapPreferences(prefs) }

    suspend fun getCurrentSettings(): UserSettings = settingsFlow.first()

    suspend fun setThemeMode(mode: String) {
        dataStore.edit { it[Keys.THEME_MODE] = mode }
    }

    suspend fun setShuffle(enabled: Boolean) {
        dataStore.edit { it[Keys.IS_SHUFFLE] = enabled }
    }

    suspend fun setRepeatMode(mode: String) {
        dataStore.edit { it[Keys.REPEAT_MODE] = mode }
    }

    suspend fun setPlaybackSpeed(speed: Float) {
        dataStore.edit { it[Keys.PLAYBACK_SPEED] = speed.coerceIn(0.25f, 3.0f) }
    }

    suspend fun setCrossfadeSeconds(seconds: Int) {
        dataStore.edit { it[Keys.CROSSFADE_SECONDS] = seconds.coerceIn(0, 12) }
    }

    suspend fun setReplayGainMode(mode: String) {
        dataStore.edit { it[Keys.REPLAY_GAIN_MODE] = mode }
    }

    suspend fun setGapless(enabled: Boolean) {
        dataStore.edit { it[Keys.IS_GAPLESS] = enabled }
    }

    suspend fun setSmartShuffle(enabled: Boolean) {
        dataStore.edit { it[Keys.IS_SMART_SHUFFLE] = enabled }
    }

    suspend fun setSleepFadeEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.IS_SLEEP_FADE_ENABLED] = enabled }
    }

    suspend fun setPureAudioMode(enabled: Boolean) {
        dataStore.edit { it[Keys.IS_PURE_AUDIO_MODE] = enabled }
    }

    suspend fun setEqEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.IS_EQ_ENABLED] = enabled }
    }

    suspend fun setEqPresetId(presetId: String) {
        dataStore.edit { it[Keys.EQ_PRESET_ID] = presetId }
    }

    suspend fun setEqBandsCsv(bandsCsv: String) {
        dataStore.edit { it[Keys.EQ_BANDS_CSV] = bandsCsv }
    }

    suspend fun setEqBands(bands: List<Float>) {
        setEqBandsCsv(bands.joinToString(","))
    }

    suspend fun setBassBoostStrength(strength: Int) {
        dataStore.edit { it[Keys.BASS_BOOST_STRENGTH] = strength.coerceIn(0, 1000) }
    }

    suspend fun setExcludedFolders(folders: Set<String>) {
        val normalized = folders.map { it.trimEnd('/', '\\') }.filter { it.isNotBlank() }.toSet()
        dataStore.edit { it[Keys.EXCLUDED_FOLDERS] = normalized }
    }

    suspend fun addExcludedFolder(path: String) {
        val normalized = path.trimEnd('/', '\\')
        if (normalized.isBlank()) return
        dataStore.edit { prefs ->
            val current = prefs[Keys.EXCLUDED_FOLDERS] ?: emptySet()
            prefs[Keys.EXCLUDED_FOLDERS] = current + normalized
        }
    }

    suspend fun removeExcludedFolder(path: String) {
        val normalized = path.trimEnd('/', '\\')
        dataStore.edit { prefs ->
            val current = prefs[Keys.EXCLUDED_FOLDERS] ?: emptySet()
            prefs[Keys.EXCLUDED_FOLDERS] = current - normalized
        }
    }

    suspend fun setIncludedFolders(folders: Set<String>) {
        val normalized = folders.map { it.trimEnd('/', '\\') }.filter { it.isNotBlank() }.toSet()
        dataStore.edit { it[Keys.INCLUDED_FOLDERS] = normalized }
    }

    suspend fun addIncludedFolder(path: String) {
        val normalized = path.trimEnd('/', '\\')
        if (normalized.isBlank()) return
        dataStore.edit { prefs ->
            val current = prefs[Keys.INCLUDED_FOLDERS] ?: emptySet()
            prefs[Keys.INCLUDED_FOLDERS] = current + normalized
        }
    }

    suspend fun removeIncludedFolder(path: String) {
        val normalized = path.trimEnd('/', '\\')
        dataStore.edit { prefs ->
            val current = prefs[Keys.INCLUDED_FOLDERS] ?: emptySet()
            prefs[Keys.INCLUDED_FOLDERS] = current - normalized
        }
    }

    suspend fun setSongSortOrder(order: String) {
        dataStore.edit { it[Keys.SONG_SORT_ORDER] = order }
    }

    suspend fun setFavoriteSortOrder(order: String) {
        dataStore.edit { it[Keys.FAVORITE_SORT_ORDER] = order }
    }

    suspend fun setSavedQueueIdsCsv(queueIdsCsv: String) {
        dataStore.edit { it[Keys.SAVED_QUEUE_IDS_CSV] = queueIdsCsv }
    }

    suspend fun setSavedCurrentSongId(songId: Long) {
        dataStore.edit { it[Keys.SAVED_CURRENT_SONG_ID] = songId }
    }

    suspend fun setSavedPositionMs(positionMs: Long) {
        dataStore.edit { it[Keys.SAVED_POSITION_MS] = positionMs.coerceAtLeast(0L) }
    }

    suspend fun saveQueueState(queueIds: List<Long>, currentSongId: Long, positionMs: Long) {
        val csv = queueIds.joinToString(",")
        dataStore.edit { prefs ->
            prefs[Keys.SAVED_QUEUE_IDS_CSV] = csv
            prefs[Keys.SAVED_CURRENT_SONG_ID] = currentSongId
            prefs[Keys.SAVED_POSITION_MS] = positionMs.coerceAtLeast(0L)
        }
    }

    suspend fun setAutoCheckUpdates(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_CHECK_UPDATES] = enabled }
    }

    suspend fun setLastUpdateCheckMs(timestampMs: Long) {
        dataStore.edit { it[Keys.LAST_UPDATE_CHECK_MS] = timestampMs }
    }

    suspend fun setCustomManifestUrl(url: String) {
        dataStore.edit { it[Keys.CUSTOM_MANIFEST_URL] = url.trim() }
    }

    suspend fun setShowLockScreenArtwork(show: Boolean) {
        dataStore.edit { it[Keys.SHOW_LOCK_SCREEN_ARTWORK] = show }
    }

    suspend fun restoreSettings(settings: UserSettings) {
        dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = settings.themeMode
            prefs[Keys.IS_SHUFFLE] = settings.isShuffle
            prefs[Keys.REPEAT_MODE] = settings.repeatMode
            prefs[Keys.PLAYBACK_SPEED] = settings.playbackSpeed.coerceIn(0.25f, 3.0f)
            prefs[Keys.CROSSFADE_SECONDS] = settings.crossfadeSeconds.coerceIn(0, 12)
            prefs[Keys.REPLAY_GAIN_MODE] = settings.replayGainMode
            prefs[Keys.IS_GAPLESS] = settings.isGapless
            prefs[Keys.IS_SMART_SHUFFLE] = settings.isSmartShuffle
            prefs[Keys.IS_SLEEP_FADE_ENABLED] = settings.isSleepFadeEnabled
            prefs[Keys.IS_PURE_AUDIO_MODE] = settings.isPureAudioMode
            prefs[Keys.IS_EQ_ENABLED] = settings.isEqEnabled
            prefs[Keys.EQ_PRESET_ID] = settings.eqPresetId
            prefs[Keys.EQ_BANDS_CSV] = settings.eqBandsCsv
            prefs[Keys.BASS_BOOST_STRENGTH] = settings.bassBoostStrength.coerceIn(0, 1000)
            prefs[Keys.EXCLUDED_FOLDERS] = settings.excludedFolders
            prefs[Keys.INCLUDED_FOLDERS] = settings.includedFolders
            prefs[Keys.SONG_SORT_ORDER] = settings.songSortOrder
            prefs[Keys.FAVORITE_SORT_ORDER] = settings.favoriteSortOrder
            prefs[Keys.AUTO_CHECK_UPDATES] = settings.autoCheckUpdates
            prefs[Keys.CUSTOM_MANIFEST_URL] = settings.customManifestUrl
            prefs[Keys.SHOW_LOCK_SCREEN_ARTWORK] = settings.showLockScreenArtwork
        }
    }

    private fun mapPreferences(prefs: Preferences): UserSettings {
        val defaults = UserSettings()
        return UserSettings(
            themeMode = prefs[Keys.THEME_MODE] ?: defaults.themeMode,
            isShuffle = prefs[Keys.IS_SHUFFLE] ?: defaults.isShuffle,
            repeatMode = prefs[Keys.REPEAT_MODE] ?: defaults.repeatMode,
            playbackSpeed = prefs[Keys.PLAYBACK_SPEED] ?: defaults.playbackSpeed,
            crossfadeSeconds = prefs[Keys.CROSSFADE_SECONDS] ?: defaults.crossfadeSeconds,
            replayGainMode = prefs[Keys.REPLAY_GAIN_MODE] ?: defaults.replayGainMode,
            isGapless = prefs[Keys.IS_GAPLESS] ?: defaults.isGapless,
            isSmartShuffle = prefs[Keys.IS_SMART_SHUFFLE] ?: defaults.isSmartShuffle,
            isSleepFadeEnabled = prefs[Keys.IS_SLEEP_FADE_ENABLED] ?: defaults.isSleepFadeEnabled,
            isPureAudioMode = prefs[Keys.IS_PURE_AUDIO_MODE] ?: defaults.isPureAudioMode,
            isEqEnabled = prefs[Keys.IS_EQ_ENABLED] ?: defaults.isEqEnabled,
            eqPresetId = prefs[Keys.EQ_PRESET_ID] ?: defaults.eqPresetId,
            eqBandsCsv = prefs[Keys.EQ_BANDS_CSV] ?: defaults.eqBandsCsv,
            bassBoostStrength = prefs[Keys.BASS_BOOST_STRENGTH] ?: defaults.bassBoostStrength,
            excludedFolders = prefs[Keys.EXCLUDED_FOLDERS] ?: defaults.excludedFolders,
            includedFolders = prefs[Keys.INCLUDED_FOLDERS] ?: defaults.includedFolders,
            songSortOrder = prefs[Keys.SONG_SORT_ORDER] ?: defaults.songSortOrder,
            favoriteSortOrder = prefs[Keys.FAVORITE_SORT_ORDER] ?: defaults.favoriteSortOrder,
            savedQueueIdsCsv = prefs[Keys.SAVED_QUEUE_IDS_CSV] ?: defaults.savedQueueIdsCsv,
            savedCurrentSongId = prefs[Keys.SAVED_CURRENT_SONG_ID] ?: defaults.savedCurrentSongId,
            savedPositionMs = prefs[Keys.SAVED_POSITION_MS] ?: defaults.savedPositionMs,
            autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: defaults.autoCheckUpdates,
            lastUpdateCheckMs = prefs[Keys.LAST_UPDATE_CHECK_MS] ?: defaults.lastUpdateCheckMs,
            customManifestUrl = prefs[Keys.CUSTOM_MANIFEST_URL] ?: defaults.customManifestUrl,
            showLockScreenArtwork = prefs[Keys.SHOW_LOCK_SCREEN_ARTWORK] ?: defaults.showLockScreenArtwork
        )
    }

    companion object {
        @Volatile
        private var INSTANCE: UserPreferencesRepository? = null

        fun getInstance(context: Context): UserPreferencesRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: UserPreferencesRepository(context.applicationContext).also {
                    INSTANCE = it
                }
            }
        }
    }
}
