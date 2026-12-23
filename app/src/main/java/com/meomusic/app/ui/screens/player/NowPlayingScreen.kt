package com.meomusic.app.ui.screens.player

import android.graphics.drawable.BitmapDrawable
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.meomusic.app.data.model.LyricsLine
import com.meomusic.app.playback.AppRepeatMode
import com.meomusic.app.playback.MusicPlayerController
import com.meomusic.app.ui.components.AddToPlaylistDialog
import com.meomusic.app.ui.components.AnalogVuMeterPanel
import com.meomusic.app.ui.components.SongQuickActionSheet
import com.meomusic.app.ui.components.SonySlider
import com.meomusic.app.ui.components.SpectrumVisualizerPanel
import com.meomusic.app.ui.components.TagEditorDialog
import com.meomusic.app.ui.theme.XperiaGoldHiRes
import com.meomusic.app.ui.theme.XperiaGoldHiResGlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

private enum class NowPlayingVisualMode(val label: String) {
    VINYL("Đĩa than"),
    COVER_ART("Ảnh bìa"),
    LIVE_VU_SPECTRUM("VU & Phổ")
}

private val PLAYBACK_SPEED_OPTIONS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NowPlayingScreen(
    playerController: MusicPlayerController,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val song by playerController.currentSong.collectAsState()
    val isPlaying by playerController.isPlaying.collectAsState()
    val positionMs by playerController.playbackPositionMs.collectAsState()
    val durationMs by playerController.durationMs.collectAsState()
    val isShuffle by playerController.isShuffle.collectAsState()
    val repeatMode by playerController.repeatMode.collectAsState()
    val playbackSpeed by playerController.playbackSpeed.collectAsState()
    val queue by playerController.queue.collectAsState()
    val sleepTimerSecs by playerController.sleepTimerRemainingSeconds.collectAsState()
    val themeMode by playerController.themeMode.collectAsState()
    val vuLevels by playerController.audiophileEngine.vuLevels.collectAsState()
    val spectrumBands by playerController.audiophileEngine.spectrumBands.collectAsState()

    var visualMode by rememberSaveable { mutableStateOf(NowPlayingVisualMode.VINYL) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var showLyricsSheet by remember { mutableStateOf(false) }
    var showLyricsEditorDialog by remember { mutableStateOf(false) }
    var lyricsEditorText by remember { mutableStateOf("") }
    var showSleepTimerSheet by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showSaveQueueDialog by remember { mutableStateOf(false) }
    var saveQueuePlaylistName by remember { mutableStateOf("") }
    var showAddToPlaylistDialog by remember { mutableStateOf(false) }
    var showQuickActionSheet by remember { mutableStateOf(false) }
    var showTagEditorDialog by remember { mutableStateOf(false) }

    // Async lyrics loading state
    var lyricsList by remember { mutableStateOf<List<LyricsLine>>(emptyList()) }
    var isLyricsLoading by remember { mutableStateOf(false) }

    LaunchedEffect(song?.id, song?.lyricsText, showLyricsSheet) {
        if (showLyricsSheet) {
            isLyricsLoading = true
            lyricsList = playerController.loadLyricsForSong(song)
            isLyricsLoading = false
        }
    }

    val progress = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val bgColor = MaterialTheme.colorScheme.background
    val primaryAccent = MaterialTheme.colorScheme.primary

    // Dynamic Album Glow extracted off the main thread via Palette
    var extractedAccent by remember { mutableStateOf<Color?>(null) }
    val artworkUri = song?.artworkUri
    LaunchedEffect(artworkUri) {
        extractedAccent = if (artworkUri.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    val loader = ImageLoader(context)
                    val request = ImageRequest.Builder(context)
                        .data(artworkUri)
                        .allowHardware(false)
                        .size(128)
                        .build()
                    val result = loader.execute(request)
                    val bitmap = ((result as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
                    if (bitmap != null) {
                        val palette = Palette.from(bitmap).maximumColorCount(12).generate()
                        val colorInt = palette.getVibrantColor(
                            palette.getDominantColor(
                                palette.getMutedColor(0)
                            )
                        )
                        if (colorInt != 0) Color(colorInt) else null
                    } else {
                        null
                    }
                }.getOrNull()
            }
        }
    }

    val animatedGlowColor by animateColorAsState(
        targetValue = extractedAccent ?: primaryAccent,
        animationSpec = tween(durationMillis = 550),
        label = "dynamicAlbumGlow"
    )
    val glowAlpha = if (extractedAccent != null) 0.28f else 0.18f

    BackHandler(onBack = onDismiss)

    // Vinyl Rotation Animation
    val infiniteTransition = rememberInfiniteTransition(label = "vinylRotation")
    val vinylAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "vinylAngle"
    )

    val swipeDownDismissModifier = Modifier.pointerInput(Unit) {
        var totalDragY = 0f
        detectVerticalDragGestures(
            onDragEnd = {
                if (totalDragY > 95f) {
                    onDismiss()
                }
                totalDragY = 0f
            },
            onDragCancel = {
                totalDragY = 0f
            },
            onVerticalDrag = { _, dragAmount ->
                if (dragAmount > 0f) {
                    totalDragY += dragAmount
                } else {
                    totalDragY = (totalDragY + dragAmount).coerceAtLeast(0f)
                }
            }
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Subtle radial ambient glow behind artwork
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(420.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            animatedGlowColor.copy(alpha = glowAlpha),
                            animatedGlowColor.copy(alpha = glowAlpha * 0.35f),
                            Color.Transparent
                        ),
                        center = Offset.Unspecified,
                        radius = 640f
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. Top Bar (swipe down to dismiss enabled cleanly on header)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(swipeDownDismissModifier)
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "Thu nhỏ",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "MEÔ MUSIC",
                        color = primaryAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 2.sp
                    )
                    Text(
                        text = themeMode.displayName.uppercase(Locale.getDefault()),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 9.sp,
                        letterSpacing = 1.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Playback Speed Pill Button
                    Box {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (playbackSpeed != 1.0f) {
                                        primaryAccent.copy(alpha = 0.2f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    }
                                )
                                .border(
                                    1.dp,
                                    if (playbackSpeed != 1.0f) primaryAccent else MaterialTheme.colorScheme.outline,
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable { showSpeedMenu = true }
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "${formatSpeed(playbackSpeed)}x",
                                color = if (playbackSpeed != 1.0f) primaryAccent else MaterialTheme.colorScheme.onSurface,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }

                        DropdownMenu(
                            expanded = showSpeedMenu,
                            onDismissRequest = { showSpeedMenu = false },
                            modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                        ) {
                            PLAYBACK_SPEED_OPTIONS.forEach { spd ->
                                val selected = kotlin.math.abs(playbackSpeed - spd) < 0.01f
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "${formatSpeed(spd)}x" + if (spd == 1.0f) " (Chuẩn)" else "",
                                            color = if (selected) primaryAccent else MaterialTheme.colorScheme.onSurface,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 13.sp
                                        )
                                    },
                                    onClick = {
                                        playerController.setPlaybackSpeed(spd)
                                        showSpeedMenu = false
                                    }
                                )
                            }
                        }
                    }

                    // Visual Mode Switcher: Vinyl -> Cover Art -> Live VU & Spectrum
                    IconButton(
                        onClick = {
                            visualMode = when (visualMode) {
                                NowPlayingVisualMode.VINYL -> NowPlayingVisualMode.COVER_ART
                                NowPlayingVisualMode.COVER_ART -> NowPlayingVisualMode.LIVE_VU_SPECTRUM
                                NowPlayingVisualMode.LIVE_VU_SPECTRUM -> NowPlayingVisualMode.VINYL
                            }
                        }
                    ) {
                        Icon(
                            imageVector = when (visualMode) {
                                NowPlayingVisualMode.VINYL -> Icons.Default.Album
                                NowPlayingVisualMode.COVER_ART -> Icons.Default.Image
                                NowPlayingVisualMode.LIVE_VU_SPECTRUM -> Icons.Default.Equalizer
                            },
                            contentDescription = "Chế độ hiển thị: ${visualMode.label}",
                            tint = primaryAccent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Compact Visual Mode Switcher Chips
            Row(
                modifier = Modifier.padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NowPlayingVisualMode.values().forEach { mode ->
                    val selected = visualMode == mode
                    Text(
                        text = mode.label,
                        color = if (selected) primaryAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (selected) primaryAccent.copy(alpha = 0.14f) else Color.Transparent
                            )
                            .clickable { visualMode = mode }
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }

            // 2. Responsive Visual Stage (BoxWithConstraints + swipe down to dismiss)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .then(swipeDownDismissModifier),
                contentAlignment = Alignment.Center
            ) {
                val artSize = minOf(maxWidth * 0.78f, maxHeight * 0.88f, 280.dp)
                    .coerceAtLeast(136.dp)

                when (visualMode) {
                    NowPlayingVisualMode.VINYL -> {
                        Box(
                            modifier = Modifier
                                .size(artSize)
                                .clickable { visualMode = NowPlayingVisualMode.COVER_ART },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .rotate(if (isPlaying) vinylAngle else 0f)
                                    .clip(CircleShape)
                                    .background(Color(0xFF0E0E12))
                                    .border(2.5.dp, primaryAccent.copy(alpha = 0.55f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val center = Offset(size.width / 2f, size.height / 2f)
                                    val maxRadius = size.width / 2f
                                    for (factor in listOf(0.95f, 0.85f, 0.75f, 0.65f, 0.55f)) {
                                        drawCircle(
                                            color = Color(0xFF26262E),
                                            radius = maxRadius * factor,
                                            center = center,
                                            style = Stroke(width = 1.4f)
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .size(artSize * 0.46f)
                                        .clip(CircleShape)
                                        .border(2.dp, primaryAccent, CircleShape)
                                ) {
                                    if (!song?.artworkUri.isNullOrBlank()) {
                                        AsyncImage(
                                            model = song?.artworkUri,
                                            contentDescription = song?.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(primaryAccent.copy(alpha = 0.2f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.MusicNote,
                                                contentDescription = null,
                                                tint = primaryAccent,
                                                modifier = Modifier.size(34.dp)
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF0A0A0C))
                                            .border(1.dp, Color(0xFF444444), CircleShape)
                                            .align(Alignment.Center)
                                    )
                                }
                            }
                        }
                    }

                    NowPlayingVisualMode.COVER_ART -> {
                        Box(
                            modifier = Modifier
                                .size(artSize)
                                .clip(RoundedCornerShape(24.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(24.dp))
                                .clickable { visualMode = NowPlayingVisualMode.LIVE_VU_SPECTRUM },
                            contentAlignment = Alignment.Center
                        ) {
                            if (!song?.artworkUri.isNullOrBlank()) {
                                AsyncImage(
                                    model = song?.artworkUri,
                                    contentDescription = song?.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.MusicNote,
                                    contentDescription = null,
                                    tint = primaryAccent,
                                    modifier = Modifier.size(56.dp)
                                )
                            }
                        }
                    }

                    NowPlayingVisualMode.LIVE_VU_SPECTRUM -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            AnalogVuMeterPanel(
                                leftLevel = vuLevels.first,
                                rightLevel = vuLevels.second,
                                isPlaying = isPlaying
                            )
                            SpectrumVisualizerPanel(
                                bands = spectrumBands,
                                isPlaying = isPlaying
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 3. Track Info + Playlist & Favorite buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { if (song != null) showQuickActionSheet = true },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song?.title ?: "Chưa chọn bài hát",
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (song != null) {
                            "${song!!.artist} • ${song!!.album}"
                        } else {
                            "Chọn bài hát từ thư viện để bắt đầu"
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { if (song != null) showAddToPlaylistDialog = true }) {
                        Icon(
                            imageVector = Icons.Default.PlaylistAdd,
                            contentDescription = "Thêm vào Playlist",
                            tint = primaryAccent,
                            modifier = Modifier.size(25.dp)
                        )
                    }
                    IconButton(onClick = { song?.let { playerController.toggleFavorite(it) } }) {
                        Icon(
                            imageVector = if (song?.isFavorite == true) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Yêu thích",
                            tint = if (song?.isFavorite == true) Color(0xFFFF4D6D) else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 4. Honest Quality Badges (ONLY verified non-zero specs)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val activeSong = song
                    if (activeSong != null) {
                        val badgeText = activeSong.qualityBadgeText
                        Text(
                            text = badgeText,
                            color = primaryAccent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(primaryAccent.copy(alpha = 0.12f))
                                .border(1.dp, primaryAccent.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )

                        if (activeSong.bitrateKbps > 0 && !badgeText.contains("kbps", ignoreCase = true)) {
                            Text(
                                text = "${activeSong.bitrateKbps} kbps",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        if (activeSong.isHiRes) {
                            Text(
                                text = "Hi-Res AUDIO",
                                color = XperiaGoldHiRes,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(XperiaGoldHiResGlow)
                                    .border(1.dp, XperiaGoldHiRes.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                if (sleepTimerSecs != null) {
                    val m = sleepTimerSecs!! / 60
                    val s = sleepTimerSecs!! % 60
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(primaryAccent.copy(alpha = 0.15f))
                            .border(1.dp, primaryAccent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                            .clickable { showSleepTimerSheet = true }
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Timer,
                            contentDescription = null,
                            tint = primaryAccent,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "%02d:%02d".format(m, s),
                            color = primaryAccent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 5. Progress Scrubber (unobstructed horizontal drag)
            SonySlider(
                value = progress,
                onValueChange = { newRatio ->
                    val targetMs = (newRatio * durationMs).toLong()
                    playerController.seekTo(targetMs)
                }
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatTime(positionMs),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = formatTime(durationMs),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 6. Playback Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { playerController.toggleShuffle() }) {
                    Icon(
                        imageVector = Icons.Default.Shuffle,
                        contentDescription = "Phát ngẫu nhiên",
                        tint = if (isShuffle) primaryAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(23.dp)
                    )
                }

                IconButton(onClick = { playerController.playPrevious() }) {
                    Icon(
                        imageVector = Icons.Default.SkipPrevious,
                        contentDescription = "Bài trước",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(34.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(primaryAccent)
                        .clickable { playerController.togglePlayPause() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Tạm dừng" else "Phát",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(36.dp)
                    )
                }

                IconButton(onClick = { playerController.playNext() }) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = "Bài tiếp theo",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(34.dp)
                    )
                }

                Box(contentAlignment = Alignment.Center) {
                    IconButton(onClick = { playerController.toggleRepeat() }) {
                        Icon(
                            imageVector = when (repeatMode) {
                                AppRepeatMode.ONE -> Icons.Default.RepeatOne
                                else -> Icons.Default.Repeat
                            },
                            contentDescription = "Lặp lại",
                            tint = if (repeatMode != AppRepeatMode.OFF) primaryAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                    if (repeatMode != AppRepeatMode.OFF) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(primaryAccent)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 7. Bottom Action Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomActionButton(
                    icon = Icons.Outlined.Article,
                    label = "Lời bài hát",
                    accentColor = primaryAccent,
                    onClick = { showLyricsSheet = true }
                )
                BottomActionButton(
                    icon = Icons.Outlined.Timer,
                    label = if (sleepTimerSecs != null) "Hẹn (${sleepTimerSecs!! / 60}p)" else "Hẹn giờ",
                    accentColor = if (sleepTimerSecs != null) primaryAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = { showSleepTimerSheet = true }
                )
                BottomActionButton(
                    icon = Icons.Outlined.QueueMusic,
                    label = "Hàng đợi (${queue.size})",
                    accentColor = primaryAccent,
                    onClick = { showQueueSheet = true }
                )
            }
        }

        // ==========================================
        // Modal Sheet 1: Sleep Timer
        // ==========================================
        if (showSleepTimerSheet) {
            ModalBottomSheet(
                onDismissRequest = { showSleepTimerSheet = false },
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Hẹn giờ tắt nhạc",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (sleepTimerSecs != null) {
                            TextButton(onClick = {
                                playerController.cancelSleepTimer()
                                showSleepTimerSheet = false
                            }) {
                                Text("Tắt hẹn giờ", color = Color(0xFFEF4444), fontSize = 12.sp)
                            }
                        }
                    }

                    if (sleepTimerSecs != null) {
                        val m = sleepTimerSecs!! / 60
                        val s = sleepTimerSecs!! % 60
                        Text(
                            text = "Đang đếm ngược: %02d:%02d".format(m, s),
                            color = primaryAccent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
                        )
                    } else {
                        Text(
                            text = "Nhạc sẽ tự động dừng sau khoảng thời gian bạn chọn.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 2.dp, bottom = 12.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        listOf(15, 30, 60, 90).forEach { mins ->
                            Button(
                                onClick = {
                                    playerController.setSleepTimerMinutes(mins)
                                    Toast.makeText(context, "Đã hẹn giờ tắt nhạc $mins phút", Toast.LENGTH_SHORT).show()
                                    showSleepTimerSheet = false
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                )
                            ) {
                                Text("${mins}p", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Button(
                        onClick = {
                            playerController.setSleepTimerEndOfSong()
                            Toast.makeText(context, "Sẽ dừng khi hết bài hát hiện tại", Toast.LENGTH_SHORT).show()
                            showSleepTimerSheet = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(Icons.Default.HourglassBottom, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Dừng khi kết thúc bài hát hiện tại", fontSize = 13.sp)
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }

        // ==========================================
        // Modal Sheet 2: Queue (Reorder + Clear + Save)
        // ==========================================
        if (showQueueSheet) {
            ModalBottomSheet(
                onDismissRequest = { showQueueSheet = false },
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Hàng đợi phát nhạc (${queue.size})",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { playerController.toggleShuffle() }) {
                                Icon(
                                    imageVector = Icons.Default.Shuffle,
                                    contentDescription = "Phát ngẫu nhiên",
                                    tint = if (isShuffle) primaryAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            if (queue.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        playerController.clearQueue()
                                        Toast.makeText(context, "Đã xóa toàn bộ hàng đợi", Toast.LENGTH_SHORT).show()
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteSweep,
                                        contentDescription = "Xóa hàng đợi",
                                        tint = Color(0xFFEF4444),
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (queue.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Hàng đợi đang trống",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(queue, key = { idx, item -> "${item.id}_$idx" }) { idx, itemSong ->
                                val isCurrent = song?.id == itemSong.id
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (isCurrent) primaryAccent.copy(alpha = 0.14f)
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                        )
                                        .clickable {
                                            playerController.playQueueIndex(idx)
                                            showQueueSheet = false
                                        }
                                        .padding(horizontal = 8.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (isCurrent) {
                                        Icon(
                                            imageVector = Icons.Default.VolumeUp,
                                            contentDescription = null,
                                            tint = primaryAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    } else {
                                        Text(
                                            text = "${idx + 1}",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            modifier = Modifier.width(18.dp)
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(8.dp))

                                    AsyncImage(
                                        model = itemSong.artworkUri,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                    )

                                    Spacer(modifier = Modifier.width(10.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = itemSong.title,
                                            color = if (isCurrent) primaryAccent else MaterialTheme.colorScheme.onSurface,
                                            fontSize = 13.sp,
                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${itemSong.artist} • ${formatTime(itemSong.durationMs)}",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    // Move Up button
                                    IconButton(
                                        onClick = { playerController.reorderQueue(idx, idx - 1) },
                                        enabled = idx > 0,
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowUp,
                                            contentDescription = "Di chuyển lên",
                                            tint = if (idx > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    // Move Down button
                                    IconButton(
                                        onClick = { playerController.reorderQueue(idx, idx + 1) },
                                        enabled = idx < queue.lastIndex,
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowDown,
                                            contentDescription = "Di chuyển xuống",
                                            tint = if (idx < queue.lastIndex) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    // Remove button
                                    IconButton(
                                        onClick = { playerController.removeFromQueue(itemSong.id) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Xóa khỏi hàng đợi",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedButton(
                        onClick = {
                            if (queue.isEmpty()) {
                                Toast.makeText(context, "Hàng đợi đang trống", Toast.LENGTH_SHORT).show()
                            } else {
                                saveQueuePlaylistName = "Hàng đợi (${queue.size} bài)"
                                showSaveQueueDialog = true
                            }
                        },
                        enabled = queue.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Lưu Hàng đợi thành Playlist mới", fontSize = 13.sp)
                    }

                    Spacer(modifier = Modifier.height(18.dp))
                }
            }
        }

        // Save Queue As Playlist Dialog
        if (showSaveQueueDialog) {
            AlertDialog(
                onDismissRequest = { showSaveQueueDialog = false },
                containerColor = MaterialTheme.colorScheme.surface,
                title = {
                    Text(
                        text = "Lưu hàng đợi thành Playlist",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    OutlinedTextField(
                        value = saveQueuePlaylistName,
                        onValueChange = { saveQueuePlaylistName = it },
                        label = { Text("Tên Playlist") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val name = saveQueuePlaylistName.trim().ifBlank { "Hàng đợi mới" }
                            playerController.saveQueueAsPlaylist(name) {
                                Toast.makeText(context, "Đã lưu Playlist \"$name\"", Toast.LENGTH_SHORT).show()
                            }
                            showSaveQueueDialog = false
                            showQueueSheet = false
                        }
                    ) {
                        Text("Lưu")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showSaveQueueDialog = false }) {
                        Text("Hủy")
                    }
                }
            )
        }

        // ==========================================
        // Modal Sheet 3: Real Lyrics Sheet (.lrc / Embedded / Manual Edit)
        // ==========================================
        if (showLyricsSheet) {
            val isSynced = remember(lyricsList) { lyricsList.any { it.timeMs >= 0L } }
            val activeLineIndex = remember(lyricsList, positionMs, isSynced) {
                if (!isSynced || lyricsList.isEmpty()) {
                    -1
                } else {
                    lyricsList.indexOfLast { it.timeMs >= 0L && positionMs >= it.timeMs }
                }
            }
            val lyricsListState = rememberLazyListState()

            LaunchedEffect(activeLineIndex) {
                if (activeLineIndex >= 0 && activeLineIndex < lyricsList.size) {
                    runCatching {
                        lyricsListState.animateScrollToItem((activeLineIndex - 2).coerceAtLeast(0))
                    }
                }
            }

            ModalBottomSheet(
                onDismissRequest = { showLyricsSheet = false },
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = song?.title ?: "Lời bài hát",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append(song?.artist ?: "")
                                    if (lyricsList.isNotEmpty()) {
                                        append(if (isSynced) " • Đồng bộ thời gian (.lrc)" else " • Văn bản thuần")
                                    }
                                },
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (song != null && song!!.id > 0L) {
                            TextButton(
                                onClick = {
                                    lyricsEditorText = song?.lyricsText.orEmpty()
                                    showLyricsEditorDialog = true
                                }
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Chỉnh sửa / Dán .lrc", fontSize = 12.sp)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    when {
                        isLyricsLoading -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = primaryAccent, strokeWidth = 2.5.dp)
                            }
                        }

                        lyricsList.isEmpty() -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Article,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(40.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Chưa tìm thấy lời bài hát (.lrc hoặc nhúng trong file)",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                if (song != null && song!!.id > 0L) {
                                    Button(
                                        onClick = {
                                            lyricsEditorText = song?.lyricsText.orEmpty()
                                            showLyricsEditorDialog = true
                                        },
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Thêm / Dán lời bài hát (.lrc)", fontSize = 13.sp)
                                    }
                                }
                            }
                        }

                        else -> {
                            LazyColumn(
                                state = lyricsListState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 380.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                itemsIndexed(lyricsList) { idx, line ->
                                    val isHighlighted = isSynced && idx == activeLineIndex
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable(enabled = isSynced && line.timeMs >= 0L) {
                                                playerController.seekTo(line.timeMs)
                                            }
                                            .padding(horizontal = 8.dp, vertical = 2.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = line.text,
                                            fontSize = when {
                                                !isSynced -> 15.sp
                                                isHighlighted -> 18.sp
                                                else -> 14.sp
                                            },
                                            fontWeight = if (isHighlighted) FontWeight.Bold else FontWeight.Normal,
                                            color = when {
                                                !isSynced -> MaterialTheme.colorScheme.onSurface
                                                isHighlighted -> primaryAccent
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                            },
                                            textAlign = TextAlign.Center
                                        )
                                        if (line.translation.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = line.translation,
                                                fontSize = 12.sp,
                                                fontStyle = FontStyle.Italic,
                                                color = if (isHighlighted) {
                                                    primaryAccent.copy(alpha = 0.8f)
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                                },
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))
                }
            }
        }

        // Lyrics Paste / Edit Dialog
        if (showLyricsEditorDialog && song != null) {
            AlertDialog(
                onDismissRequest = { showLyricsEditorDialog = false },
                containerColor = MaterialTheme.colorScheme.surface,
                title = {
                    Text(
                        text = "Thêm / Chỉnh sửa lời bài hát (.lrc)",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column {
                        Text(
                            text = "Hỗ trợ định dạng LRC đồng bộ (ví dụ: [00:15.50] Lời bài hát) hoặc văn bản thường.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = lyricsEditorText,
                            onValueChange = { lyricsEditorText = it },
                            placeholder = { Text("[00:12.00] Dán lời bài hát vào đây...") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp),
                            maxLines = 14
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val activeSongId = song!!.id
                            val trimmed = lyricsEditorText.trim().ifBlank { null }
                            playerController.updateSongLyrics(activeSongId, trimmed)
                            Toast.makeText(context, "Đã lưu lời bài hát", Toast.LENGTH_SHORT).show()
                            showLyricsEditorDialog = false
                        }
                    ) {
                        Text("Lưu lời bài hát")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showLyricsEditorDialog = false }) {
                        Text("Hủy")
                    }
                }
            )
        }

        if (showAddToPlaylistDialog && song != null) {
            AddToPlaylistDialog(
                song = song!!,
                playerController = playerController,
                onDismiss = { showAddToPlaylistDialog = false }
            )
        }

        if (showQuickActionSheet && song != null) {
            SongQuickActionSheet(
                song = song!!,
                playerController = playerController,
                onDismiss = { showQuickActionSheet = false },
                onOpenTagEditor = { _ -> showTagEditorDialog = true },
                onOpenAddToPlaylist = { _ -> showAddToPlaylistDialog = true }
            )
        }

        if (showTagEditorDialog && song != null) {
            TagEditorDialog(
                song = song!!,
                playerController = playerController,
                onDismiss = { showTagEditorDialog = false }
            )
        }
    }
}

@Composable
private fun BottomActionButton(
    icon: ImageVector,
    label: String,
    accentColor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = accentColor,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun formatSpeed(speed: Float): String {
    return if (speed % 1f == 0f) {
        String.format(Locale.US, "%.1f", speed)
    } else if ((speed * 10f) % 1f == 0f) {
        String.format(Locale.US, "%.1f", speed)
    } else {
        String.format(Locale.US, "%.2f", speed)
    }
}

private fun formatTime(millis: Long): String {
    val totalSeconds = (millis / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.getDefault(), "%d:%02d", minutes, seconds)
}
