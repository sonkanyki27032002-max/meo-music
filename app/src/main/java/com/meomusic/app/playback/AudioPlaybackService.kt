package com.meomusic.app.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.meomusic.app.MainActivity
import com.meomusic.app.R
import com.meomusic.app.playback.audiophile.AudiophileEngine
import com.meomusic.app.playback.audiophile.CodecDetector
import com.meomusic.app.widget.WidgetPreferences
import com.meomusic.app.widget.XperiaMusicWidgetReceiver
import java.util.Locale

/**
 * Primary Media3 [MediaSessionService] backing Meo Music playback.
 *
 * Provides:
 * - Native Android Lock Screen controls, MediaStyle Notification, Bluetooth AVRCP, and headset buttons.
 * - Automatic Audio Focus management and Becoming-Noisy pause on headphone disconnect.
 * - Custom [DefaultAudioSink] injecting [AudiophileEngine.pcmAudioProcessor] for live PCM VU/spectrum.
 * - Automatic attachment of [AudiophileEngine] DSP to ExoPlayer's audioSessionId.
 * - Real decoded track format telemetry pushed to [CodecDetector].
 * - Home Screen Smart Widget synchronization even when the UI Activity is backgrounded or closed.
 */
@UnstableApi
class AudioPlaybackService : MediaSessionService() {

    private var player: ExoPlayer? = null
    private var mediaSession: MediaSession? = null

    private lateinit var audiophileEngine: AudiophileEngine
    private lateinit var codecDetector: CodecDetector

    @Volatile
    private var currentQualityLabel: String = ""

    private val playerListener = object : Player.Listener {

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            audiophileEngine.attachToAudioSession(audioSessionId)
        }

        override fun onTracksChanged(tracks: Tracks) {
            val audioFormat = extractSelectedAudioFormat(tracks) ?: return
            val codecLabel = resolveCodecLabel(audioFormat)
            val sampleRateHz = audioFormat.sampleRate.takeIf { it != Format.NO_VALUE && it > 0 } ?: 0
            val isLossless = isLosslessCodec(audioFormat.sampleMimeType, codecLabel)
            val bitDepth = if (isLossless) pcmEncodingToBitDepth(audioFormat.pcmEncoding) else 0
            val bitrateKbps = audioFormat.bitrate.takeIf { it != Format.NO_VALUE && it > 0 }?.div(1000) ?: 0
            val isHiRes = codecLabel == "DSD" ||
                (isLossless && (bitDepth >= 24 || sampleRateHz >= 88200))

            codecDetector.updateActiveTrackFormat(
                codec = codecLabel,
                sampleRateHz = sampleRateHz,
                bitDepth = bitDepth,
                bitrateKbps = bitrateKbps,
                isHiRes = isHiRes
            )

            currentQualityLabel = buildQualityLabel(codecLabel, bitDepth, sampleRateHz, bitrateKbps)
            syncWidgetSnapshot()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isPlaying) {
                audiophileEngine.pcmAudioProcessor.resetLevels()
            }
            syncWidgetSnapshot()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (mediaItem == null) {
                currentQualityLabel = ""
                audiophileEngine.pcmAudioProcessor.resetLevels()
            }
            syncWidgetSnapshot()
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            syncWidgetSnapshot()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) {
                audiophileEngine.pcmAudioProcessor.resetLevels()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()

        audiophileEngine = AudiophileEngine.getInstance(this)
        codecDetector = CodecDetector.getInstance(this)

        // Native Media3 MediaStyle notification provider (supports Lock Screen controls)
        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .build()
            .apply {
                setSmallIcon(R.drawable.ic_music_placeholder)
            }
        setMediaNotificationProvider(notificationProvider)

        // Custom RenderersFactory injecting our pass-through PCM processor into DefaultAudioSink
        val pcmProcessor = audiophileEngine.pcmAudioProcessor
        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(pcmProcessor))
                    .build()
            }
        }.apply {
            setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
        }

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

        val exoPlayer = ExoPlayer.Builder(this, renderersFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        exoPlayer.addListener(playerListener)
        audiophileEngine.attachToAudioSession(exoPlayer.audioSessionId)
        player = exoPlayer

        val openPlayerIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_NOW_PLAYING, true)
        }
        val sessionActivityIntent = PendingIntent.getActivity(
            this,
            0,
            openPlayerIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        mediaSession = MediaSession.Builder(this, exoPlayer)
            .setSessionActivity(sessionActivityIntent)
            .setCallback(object : MediaSession.Callback {})
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val currentPlayer = player
        if (currentPlayer == null ||
            !currentPlayer.playWhenReady ||
            currentPlayer.mediaItemCount == 0 ||
            currentPlayer.playbackState == Player.STATE_ENDED
        ) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        audiophileEngine.pcmAudioProcessor.resetLevels()
        player?.removeListener(playerListener)
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        player = null
        super.onDestroy()
    }

    private fun syncWidgetSnapshot() {
        val currentPlayer = player ?: return
        val metadata = currentPlayer.mediaMetadata
        val title = metadata.title?.toString()?.takeIf { it.isNotBlank() }
        val artist = metadata.artist?.toString()?.takeIf { it.isNotBlank() }
        val artworkUri = metadata.artworkUri?.toString()?.takeIf { it.isNotBlank() }
        val quality = currentQualityLabel.ifBlank {
            metadata.extras?.getString(EXTRA_QUALITY_LABEL).orEmpty()
        }
        val songId = currentPlayer.currentMediaItem?.mediaId?.toLongOrNull()
            ?: metadata.extras?.getLong("song_id", -1L)
            ?: -1L
        val repeatModeStr = when (currentPlayer.repeatMode) {
            Player.REPEAT_MODE_ALL -> "ALL"
            Player.REPEAT_MODE_ONE -> "ONE"
            else -> "OFF"
        }
        val prevSnapshot = WidgetPreferences.getPlaybackSnapshot(this)
        val sameSong = songId > 0L && prevSnapshot.songId == songId

        runCatching {
            WidgetPreferences.updatePlaybackSnapshot(
                context = this,
                title = title,
                artist = artist,
                artworkUri = artworkUri,
                isPlaying = currentPlayer.isPlaying,
                qualityLabel = quality,
                notifyWidget = true,
                songId = songId,
                isFavorite = if (sameSong) prevSnapshot.isFavorite else false,
                isShuffle = currentPlayer.shuffleModeEnabled,
                repeatMode = repeatModeStr,
                positionMs = currentPlayer.currentPosition.coerceAtLeast(0L),
                durationMs = currentPlayer.duration.coerceAtLeast(0L),
                albumAccentHex = if (sameSong) prevSnapshot.albumAccentHex else 0L
            )
        }
    }

    private fun extractSelectedAudioFormat(tracks: Tracks): Format? {
        for (group in tracks.groups) {
            if (group.type == C.TRACK_TYPE_AUDIO && group.isSelected) {
                for (i in 0 until group.length) {
                    if (group.isTrackSelected(i)) {
                        return group.getTrackFormat(i)
                    }
                }
            }
        }
        for (group in tracks.groups) {
            if (group.type == C.TRACK_TYPE_AUDIO && group.length > 0) {
                return group.getTrackFormat(0)
            }
        }
        return null
    }

    private fun resolveCodecLabel(format: Format): String {
        val mime = format.sampleMimeType?.lowercase(Locale.US).orEmpty()
        return when {
            mime == MimeTypes.AUDIO_FLAC -> "FLAC"
            mime == MimeTypes.AUDIO_ALAC -> "ALAC"
            mime == MimeTypes.AUDIO_RAW -> "WAV / PCM"
            mime == MimeTypes.AUDIO_MPEG || mime == MimeTypes.AUDIO_MPEG_L1 || mime == MimeTypes.AUDIO_MPEG_L2 -> "MP3"
            mime == MimeTypes.AUDIO_AAC -> "AAC"
            mime == MimeTypes.AUDIO_OPUS -> "Opus"
            mime == MimeTypes.AUDIO_VORBIS -> "Vorbis"
            mime.contains("dsd") || mime.contains("dsf") -> "DSD"
            mime.startsWith("audio/") -> mime.removePrefix("audio/").uppercase(Locale.US)
            !format.codecs.isNullOrBlank() -> format.codecs!!.uppercase(Locale.US)
            else -> "Audio"
        }
    }

    private fun isLosslessCodec(sampleMimeType: String?, codecLabel: String): Boolean {
        val mime = sampleMimeType?.lowercase(Locale.US).orEmpty()
        return mime == MimeTypes.AUDIO_FLAC ||
            mime == MimeTypes.AUDIO_ALAC ||
            mime == MimeTypes.AUDIO_RAW ||
            codecLabel == "FLAC" ||
            codecLabel == "ALAC" ||
            codecLabel == "WAV / PCM" ||
            codecLabel == "DSD"
    }

    private fun pcmEncodingToBitDepth(pcmEncoding: Int): Int = when (pcmEncoding) {
        C.ENCODING_PCM_8BIT -> 8
        C.ENCODING_PCM_16BIT, C.ENCODING_PCM_16BIT_BIG_ENDIAN -> 16
        C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 24
        C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN, C.ENCODING_PCM_FLOAT -> 32
        else -> 0
    }

    private fun buildQualityLabel(
        codec: String,
        bitDepth: Int,
        sampleRateHz: Int,
        bitrateKbps: Int
    ): String {
        val parts = mutableListOf(codec)
        if (bitDepth > 0 && sampleRateHz > 0) {
            parts.add("${bitDepth}-bit / ${formatSampleRateKhz(sampleRateHz)}")
        } else if (sampleRateHz > 0) {
            parts.add(formatSampleRateKhz(sampleRateHz))
        }
        if (bitDepth == 0 && bitrateKbps > 0) {
            parts.add("$bitrateKbps kbps")
        }
        return parts.joinToString(" • ")
    }

    private fun formatSampleRateKhz(sampleRateHz: Int): String {
        return if (sampleRateHz % 1000 == 0) {
            "${sampleRateHz / 1000} kHz"
        } else {
            String.format(Locale.US, "%.1f kHz", sampleRateHz / 1000.0)
        }
    }

    companion object {
        const val EXTRA_OPEN_NOW_PLAYING = "com.meomusic.app.EXTRA_OPEN_NOW_PLAYING"
        const val EXTRA_QUALITY_LABEL = "com.meomusic.app.EXTRA_QUALITY_LABEL"
    }
}
