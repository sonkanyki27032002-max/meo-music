package com.meomusic.app

import android.app.Application
import com.meomusic.app.data.scanner.LocalMusicScanner
import com.meomusic.app.playback.MusicPlayerController
import com.meomusic.app.widget.XperiaMusicWidgetReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MeoMusicApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()

        // Initialize audio engine & player controller singleton (restores saved settings & queue)
        MusicPlayerController.getInstance(this)

        // Refresh Home Screen Smart Widget on app process start
        runCatching { XperiaMusicWidgetReceiver.requestUpdate(this) }

        // Only scan local storage if runtime audio permission is already granted
        appScope.launch {
            val scanner = LocalMusicScanner.getInstance(this@MeoMusicApp)
            if (scanner.hasAudioPermission()) {
                scanner.scanStorage()
            }
        }
    }
}
