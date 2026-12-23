package com.meomusic.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.meomusic.app.data.model.Song
import com.meomusic.app.data.scanner.LocalMusicScanner
import com.meomusic.app.playback.AudioPlaybackService
import com.meomusic.app.playback.MusicPlayerController
import com.meomusic.app.ui.components.AddToPlaylistDialog
import com.meomusic.app.ui.components.BottomNavBar
import com.meomusic.app.ui.components.MiniPlayer
import com.meomusic.app.ui.components.NavTab
import com.meomusic.app.ui.screens.audiophile.AudiophileScreen
import com.meomusic.app.ui.screens.home.HomeScreen
import com.meomusic.app.ui.screens.library.LibraryScreen
import com.meomusic.app.ui.screens.player.NowPlayingScreen
import com.meomusic.app.ui.screens.search.SearchScreen
import com.meomusic.app.ui.screens.settings.SettingsScreen
import com.meomusic.app.ui.theme.MeoMusicTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var playerController: MusicPlayerController
    private val openNowPlayingSignal = MutableStateFlow(false)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val audioGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            grants[Manifest.permission.READ_MEDIA_AUDIO] == true
        } else {
            grants[Manifest.permission.READ_EXTERNAL_STORAGE] == true
        }
        if (audioGranted) {
            lifecycleScope.launch(Dispatchers.IO) {
                LocalMusicScanner.getInstance(this@MainActivity).scanStorage()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Edge-to-edge system bar handling (respects camera cutouts & gesture navigation)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        playerController = MusicPlayerController.getInstance(this)
        requestNeededPermissions()
        handleIncomingIntent(intent)
        triggerAutoUpdateCheckIfEnabled()

        setContent {
            val themeMode by playerController.themeMode.collectAsState()
            val expandSignal by openNowPlayingSignal.collectAsState()

            MeoMusicTheme(themeMode = themeMode) {
                MainAppContainer(
                    playerController = playerController,
                    expandNowPlayingSignal = expandSignal,
                    onConsumeExpandSignal = { openNowPlayingSignal.value = false }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(AudioPlaybackService.EXTRA_OPEN_NOW_PLAYING, false)) {
            openNowPlayingSignal.value = true
        }
        if (intent.action == Intent.ACTION_VIEW && intent.data != null) {
            playerController.playExternalUri(intent.data!!)
            openNowPlayingSignal.value = true
        }
    }

    private fun triggerAutoUpdateCheckIfEnabled() {
        lifecycleScope.launch(Dispatchers.IO) {
            val settings = playerController.preferences.getCurrentSettings()
            if (settings.autoCheckUpdates) {
                val now = System.currentTimeMillis()
                // Throttle automatic background checks to at most once every 12 hours
                if (now - settings.lastUpdateCheckMs >= 12 * 3600 * 1000L) {
                    runCatching {
                        playerController.updateManager.checkForUpdates(settings.customManifestUrl)
                    }
                }
            }
        }
    }

    private fun requestNeededPermissions() {
        val permissions = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                permissions.add(Manifest.permission.READ_MEDIA_AUDIO)
            }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                permissions.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                permissions.add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }
        if (permissions.isNotEmpty()) {
            permissionLauncher.launch(permissions.toTypedArray())
        }
    }
}

@Composable
fun MainAppContainer(
    playerController: MusicPlayerController,
    expandNowPlayingSignal: Boolean = false,
    onConsumeExpandSignal: () -> Unit = {}
) {
    var currentTab by rememberSaveable { mutableStateOf(NavTab.HOME) }
    var libraryRequestedTab by rememberSaveable { mutableStateOf(0) }
    var isNowPlayingExpanded by rememberSaveable { mutableStateOf(false) }
    var playlistPickerSong by remember { mutableStateOf<Song?>(null) }

    val currentSong by playerController.currentSong.collectAsState()
    val isPlaying by playerController.isPlaying.collectAsState()
    val positionMs by playerController.playbackPositionMs.collectAsState()
    val durationMs by playerController.durationMs.collectAsState()
    val updateStatus by playerController.updateManager.status.collectAsState()

    val hasUpdateBadge = updateStatus is com.meomusic.app.update.UpdateStatus.UpdateAvailable ||
        updateStatus is com.meomusic.app.update.UpdateStatus.ReadyToInstall

    LaunchedEffect(expandNowPlayingSignal) {
        if (expandNowPlayingSignal) {
            isNowPlayingExpanded = true
            onConsumeExpandSignal()
        }
    }

    val progress = if (durationMs > 0) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    // Clean Predictive Back Stack for Android Gesture Navigation
    BackHandler(enabled = playlistPickerSong != null) {
        playlistPickerSong = null
    }
    BackHandler(enabled = isNowPlayingExpanded && playlistPickerSong == null) {
        isNowPlayingExpanded = false
    }
    BackHandler(enabled = currentTab != NavTab.HOME && !isNowPlayingExpanded && playlistPickerSong == null) {
        currentTab = NavTab.HOME
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Scaffold(
            bottomBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    if (currentSong != null && !isNowPlayingExpanded) {
                        MiniPlayer(
                            song = currentSong,
                            isPlaying = isPlaying,
                            progress = progress,
                            onPlayPauseClick = { playerController.togglePlayPause() },
                            onNextClick = { playerController.playNext() },
                            onClick = { isNowPlayingExpanded = true }
                        )
                    }
                    BottomNavBar(
                        currentTab = currentTab,
                        showSettingsBadge = hasUpdateBadge,
                        onTabSelected = { currentTab = it }
                    )
                }
            },
            containerColor = MaterialTheme.colorScheme.background
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                when (currentTab) {
                    NavTab.HOME -> HomeScreen(
                        playerController = playerController,
                        onOpenSearch = { currentTab = NavTab.SEARCH },
                        onSongClick = { song ->
                            playerController.playSong(song)
                            isNowPlayingExpanded = true
                        },
                        onOpenLibraryTab = { tabIndex ->
                            libraryRequestedTab = tabIndex
                            currentTab = NavTab.LIBRARY
                        },
                        onOpenUpdateSettings = { currentTab = NavTab.SETTINGS }
                    )
                    NavTab.LIBRARY -> LibraryScreen(
                        playerController = playerController,
                        initialTab = libraryRequestedTab,
                        onSongClick = { song ->
                            playerController.playSong(song)
                            isNowPlayingExpanded = true
                        }
                    )
                    NavTab.SEARCH -> SearchScreen(
                        playerController = playerController,
                        onSongClick = { song ->
                            playerController.playSong(song)
                            isNowPlayingExpanded = true
                        }
                    )
                    NavTab.AUDIOPHILE -> AudiophileScreen(
                        playerController = playerController,
                        onBack = { currentTab = NavTab.HOME }
                    )
                    NavTab.SETTINGS -> SettingsScreen(
                        playerController = playerController,
                        onBack = { currentTab = NavTab.HOME }
                    )
                }
            }
        }

        // Full Screen Animated Now Playing Sheet
        AnimatedVisibility(
            visible = isNowPlayingExpanded,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            NowPlayingScreen(
                playerController = playerController,
                onDismiss = { isNowPlayingExpanded = false }
            )
        }

        // Global Add To Playlist Dialog
        if (playlistPickerSong != null) {
            AddToPlaylistDialog(
                song = playlistPickerSong!!,
                playerController = playerController,
                onDismiss = { playlistPickerSong = null }
            )
        }
    }
}
