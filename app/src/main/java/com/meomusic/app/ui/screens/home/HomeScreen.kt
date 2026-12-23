package com.meomusic.app.ui.screens.home

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.meomusic.app.data.local.AppDatabase
import com.meomusic.app.data.local.entity.PlaybackHistoryEntity
import com.meomusic.app.data.model.MusicWrappedData
import com.meomusic.app.data.model.Song
import com.meomusic.app.playback.MusicPlayerController
import com.meomusic.app.ui.components.AddToPlaylistDialog
import com.meomusic.app.ui.components.DeleteSongDialog
import com.meomusic.app.ui.components.MascotSunnyCat
import com.meomusic.app.ui.components.MusicWrappedDialog
import com.meomusic.app.ui.components.SongQuickActionSheet
import com.meomusic.app.ui.components.TagEditorDialog
import com.meomusic.app.ui.theme.GoldChampagne
import com.meomusic.app.update.UpdateStatus
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

private data class DailyPlayStat(
    val label: String,
    val playCount: Int
)

@Composable
fun HomeScreen(
    playerController: MusicPlayerController,
    onOpenSearch: () -> Unit,
    onSongClick: (Song) -> Unit,
    onOpenLibraryTab: (Int) -> Unit,
    onOpenUpdateSettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val db = remember { AppDatabase.getDatabase(context) }
    val scanner = playerController.scanner

    val sevenDaysAgoMs = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, -6)
        }.timeInMillis
    }

    // Real data flows from Room DB
    val allSongsEntities by db.songDao().getAllSongs().collectAsState(initial = emptyList())
    val favoriteEntities by db.songDao().getFavoriteSongs().collectAsState(initial = emptyList())
    val mostPlayedEntities by db.songDao().getMostPlayedSongs(20).collectAsState(initial = emptyList())
    val recentlyAddedEntities by db.songDao().getRecentlyAddedSongs(20).collectAsState(initial = emptyList())
    val playlists by db.playlistDao().getAllPlaylists().collectAsState(initial = emptyList())
    val totalListeningTimeMs by db.songDao().getTotalListeningTimeMs().collectAsState(initial = 0L)
    val weeklyHistory by db.playbackHistoryDao().getHistorySince(sevenDaysAgoMs).collectAsState(initial = emptyList())
    val updateStatus by playerController.updateManager.status.collectAsState()

    var isScanning by remember { mutableStateOf(false) }
    var smartFilter by remember { mutableStateOf("Tất cả") }

    var showWrappedDialog by remember { mutableStateOf(false) }
    var wrappedData by remember { mutableStateOf<MusicWrappedData?>(null) }

    var quickActionSong by remember { mutableStateOf<Song?>(null) }
    var addToPlaylistSong by remember { mutableStateOf<Song?>(null) }
    var tagEditorSong by remember { mutableStateOf<Song?>(null) }
    var deleteSongTarget by remember { mutableStateOf<Song?>(null) }

    LaunchedEffect(showWrappedDialog) {
        if (showWrappedDialog) {
            wrappedData = playerController.loadRealMusicWrappedData()
        } else {
            wrappedData = null
        }
    }

    val totalHours = remember(totalListeningTimeMs) {
        String.format(Locale.US, "%.1f", (totalListeningTimeMs ?: 0L) / 3600000f)
    }

    val totalPlaysAll = remember(allSongsEntities) {
        allSongsEntities.sumOf { it.playCount }
    }

    val losslessCount = remember(allSongsEntities) {
        allSongsEntities.count { entity ->
            val fmt = entity.toSong().format
            fmt.isLossless || fmt.isHiRes
        }
    }

    val weeklyStats = remember(weeklyHistory, sevenDaysAgoMs) {
        computeWeeklyListeningStats(weeklyHistory, sevenDaysAgoMs)
    }

    val lateNightEntities = remember(allSongsEntities) {
        allSongsEntities.filter { entity ->
            entity.favoriteCategory == "SLEEP" ||
                entity.favoriteCategory == "RELAX" ||
                entity.genre.contains("Acoustic", ignoreCase = true) ||
                entity.genre.contains("Chill", ignoreCase = true) ||
                entity.genre.contains("Lo-Fi", ignoreCase = true) ||
                entity.genre.contains("Ambient", ignoreCase = true) ||
                entity.genre.contains("Piano", ignoreCase = true) ||
                entity.genre.contains("Ballad", ignoreCase = true)
        }
    }

    val filteredHomeEntities = remember(
        smartFilter,
        allSongsEntities,
        mostPlayedEntities,
        recentlyAddedEntities,
        favoriteEntities,
        lateNightEntities
    ) {
        when (smartFilter) {
            "🔥 Nghe nhiều nhất" -> mostPlayedEntities.filter { it.playCount > 0 }.ifEmpty { mostPlayedEntities }
            "⏳ Mới thêm" -> recentlyAddedEntities
            "❤️ Yêu thích" -> favoriteEntities
            "🌙 Nhạc đêm khuya" -> lateNightEntities
            else -> allSongsEntities
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 110.dp)
    ) {
        // 1. Header with App Logo, Mascot and Search
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "MEO MUSIC",
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = "OFFLINE HI-RES",
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(MaterialTheme.colorScheme.primary)
                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = "Bảng điều khiển & Thư viện âm thanh",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onOpenSearch,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Tìm kiếm",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        MascotSunnyCat(size = 36.dp)
                    }
                }
            }
        }

        // 1b. Sleek Compact Update Banner (Only when real update available or ready to install)
        val updateBannerText: String? = when (val status = updateStatus) {
            is UpdateStatus.UpdateAvailable ->
                "Có phiên bản mới v${status.manifest.versionName} — Nhấn để cập nhật"
            is UpdateStatus.ReadyToInstall ->
                "Bản cập nhật v${status.manifest.versionName} đã sẵn sàng cài đặt — Nhấn để mở"
            else -> null
        }

        if (updateBannerText != null) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp)
                        .clickable { onOpenUpdateSettings() },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = GoldChampagne.copy(alpha = 0.14f)),
                    border = BorderStroke(1.dp, GoldChampagne.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.SystemUpdate,
                            contentDescription = null,
                            tint = GoldChampagne,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = updateBannerText,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = GoldChampagne,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // 2. Dashboard Statistics Cards (Deep-link to exact Library tabs)
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DashboardMetricCard(
                        title = "Tổng bài hát",
                        value = "${allSongsEntities.size}",
                        icon = Icons.Default.Audiotrack,
                        modifier = Modifier.weight(1f),
                        onClick = { onOpenLibraryTab(0) }
                    )
                    DashboardMetricCard(
                        title = "Yêu thích",
                        value = "${favoriteEntities.size}",
                        icon = Icons.Default.Favorite,
                        iconTint = Color(0xFFEF4444),
                        modifier = Modifier.weight(1f),
                        onClick = { onOpenLibraryTab(1) }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DashboardMetricCard(
                        title = "Playlist",
                        value = "${playlists.size}",
                        icon = Icons.Default.QueueMusic,
                        modifier = Modifier.weight(1f),
                        onClick = { onOpenLibraryTab(2) }
                    )
                    DashboardMetricCard(
                        title = "Giờ đã nghe",
                        value = "${totalHours}h",
                        icon = Icons.Default.Schedule,
                        modifier = Modifier.weight(1f),
                        onClick = { showWrappedDialog = true }
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Quick Action Bar: Phát tất cả, Trộn bài, Tiếp tục nghe
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val songs = allSongsEntities.map { it.toSong() }
                            if (songs.isNotEmpty()) playerController.playSong(songs.first(), songs)
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Phát tất cả", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }

                    Button(
                        onClick = {
                            val songs = allSongsEntities.map { it.toSong() }.shuffled()
                            if (songs.isNotEmpty()) playerController.playSong(songs.first(), songs)
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Icon(Icons.Default.Shuffle, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Trộn bài", color = MaterialTheme.colorScheme.onSurface, fontSize = 11.sp, maxLines = 1)
                    }

                    Button(
                        onClick = { playerController.play() },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Icon(Icons.Default.History, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Tiếp tục", color = MaterialTheme.colorScheme.onSurface, fontSize = 11.sp, maxLines = 1)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Music Wrapped Banner
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showWrappedDialog = true },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        Brush.linearGradient(listOf(GoldChampagne, MaterialTheme.colorScheme.outline))
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(GoldChampagne.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.WorkspacePremium,
                                contentDescription = null,
                                tint = GoldChampagne,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "MEO MUSIC WRAPPED",
                                color = GoldChampagne,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = "Tổng kết dữ liệu nghe nhạc thực tế trên thiết bị của bạn",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = GoldChampagne)
                    }
                }
            }
        }

        // 3. Scan Storage Bar if Empty
        if (allSongsEntities.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Chưa có bài hát trong máy",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Quét bộ nhớ thiết bị để tự động tải MP3, FLAC, WAV, AAC, M4A, OGG vào thư viện",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = {
                                scope.launch {
                                    isScanning = true
                                    val count = scanner.scanStorage()
                                    isScanning = false
                                    Toast.makeText(context, "Đã tìm thấy $count bài hát trên máy", Toast.LENGTH_SHORT).show()
                                }
                            },
                            enabled = !isScanning,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            if (isScanning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Đang quét bộ nhớ...")
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Quét nhạc trong máy")
                            }
                        }
                    }
                }
            }
        }

        // 4. Smart Music Pills
        item {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Smart Music",
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "Lọc nhanh thư viện",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val smartTabs = listOf("Tất cả", "🔥 Nghe nhiều nhất", "⏳ Mới thêm", "❤️ Yêu thích", "🌙 Nhạc đêm khuya")
                items(smartTabs) { tab ->
                    val isSelected = smartFilter == tab
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .clickable { smartFilter = tab }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = tab,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }

        // 5. Honest Library Banner / Quick Play
        if (allSongsEntities.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(16.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.surfaceVariant,
                                    MaterialTheme.colorScheme.surface
                                )
                            )
                        )
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column {
                            Text(
                                text = "PHÁT TOÀN BỘ THƯ VIỆN",
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Thư viện nhạc Hi-Res & Lossless Offline • Media3 Engine",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${allSongsEntities.size} bài hát cục bộ • $losslessCount bản Lossless/Hi-Res",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Phát nhạc offline không cần mạng",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Button(
                                onClick = {
                                    val list = allSongsEntities.map { it.toSong() }
                                    if (list.isNotEmpty()) {
                                        playerController.playSong(list.first(), list)
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Phát ngay", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // 6. Favorites Quick Access Carousel
        if (favoriteEntities.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(20.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Yêu thích (${favoriteEntities.size})",
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Xem tất cả >",
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { onOpenLibraryTab(1) }
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(favoriteEntities, key = { it.id }) { entity ->
                        val song = entity.toSong()
                        Column(
                            modifier = Modifier
                                .width(120.dp)
                                .clickable {
                                    playerController.playSong(song, favoriteEntities.map { it.toSong() })
                                }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(120.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (song.artworkUri != null) {
                                    AsyncImage(
                                        model = song.artworkUri,
                                        contentDescription = song.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Favorite,
                                        contentDescription = null,
                                        tint = Color(0xFFEF4444),
                                        modifier = Modifier.size(36.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = song.title,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = song.artist,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 7. Dynamic Filtered Song List
        item {
            Spacer(modifier = Modifier.height(20.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when (smartFilter) {
                        "🔥 Nghe nhiều nhất" -> "Top nghe nhiều nhất (${filteredHomeEntities.size})"
                        "⏳ Mới thêm" -> "Bài hát mới thêm (${filteredHomeEntities.size})"
                        "❤️ Yêu thích" -> "Danh sách yêu thích (${filteredHomeEntities.size})"
                        "🌙 Nhạc đêm khuya" -> "Nhạc đêm khuya (${filteredHomeEntities.size})"
                        else -> "Danh sách bài hát (${allSongsEntities.size})"
                    },
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )

                IconButton(
                    onClick = {
                        scope.launch {
                            isScanning = true
                            val c = scanner.scanStorage()
                            isScanning = false
                            Toast.makeText(context, "Đã quét: $c bài hát", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Làm mới",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            if (filteredHomeEntities.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .padding(18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (smartFilter == "🌙 Nhạc đêm khuya") {
                            "Chưa có bài hát đêm khuya. Nhấn giữ bài hát để gán danh mục 🌙 Ngủ sâu hoặc 💙 Thư giãn."
                        } else {
                            "Chưa có bài hát trong mục này."
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                val queueSongs = remember(filteredHomeEntities) { filteredHomeEntities.map { it.toSong() } }
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    queueSongs.take(30).forEachIndexed { index, song ->
                        SongListItemRow(
                            song = song,
                            index = index + 1,
                            onSongClick = {
                                playerController.playSong(song, queueSongs)
                            },
                            onLongClick = { quickActionSong = song },
                            onAddToPlaylist = { addToPlaylistSong = song },
                            onToggleFavorite = { playerController.toggleFavorite(song) }
                        )
                    }
                }
            }
        }

        // 8. Real Personal Statistics Charts (Zero Fake Data!)
        item {
            Spacer(modifier = Modifier.height(24.dp))
            PersonalStatsSection(
                totalHours = totalHours,
                totalPlays = totalPlaysAll,
                losslessCount = losslessCount,
                weeklyStats = weeklyStats
            )
        }
    }

    // Real Music Wrapped Dialog
    if (showWrappedDialog && wrappedData != null) {
        MusicWrappedDialog(
            data = wrappedData!!,
            onDismiss = { showWrappedDialog = false }
        )
    }

    if (addToPlaylistSong != null) {
        AddToPlaylistDialog(
            song = addToPlaylistSong!!,
            playerController = playerController,
            onDismiss = { addToPlaylistSong = null }
        )
    }

    if (quickActionSong != null) {
        SongQuickActionSheet(
            song = quickActionSong!!,
            playerController = playerController,
            onDismiss = { quickActionSong = null },
            onOpenTagEditor = { tagEditorSong = it },
            onOpenAddToPlaylist = { addToPlaylistSong = it },
            onOpenDeleteSong = { deleteSongTarget = it }
        )
    }

    if (tagEditorSong != null) {
        TagEditorDialog(
            song = tagEditorSong!!,
            playerController = playerController,
            onDismiss = { tagEditorSong = null }
        )
    }

    if (deleteSongTarget != null) {
        DeleteSongDialog(
            song = deleteSongTarget,
            playerController = playerController,
            onDismiss = { deleteSongTarget = null }
        )
    }
}

private fun computeWeeklyListeningStats(
    history: List<PlaybackHistoryEntity>,
    startDayMidnightMs: Long
): List<DailyPlayStat> {
    val dayMillis = 24L * 60L * 60L * 1000L
    val counts = IntArray(7)

    history.forEach { item ->
        val dayIndex = ((item.playedAt - startDayMidnightMs) / dayMillis).toInt()
        if (dayIndex in 0..6) {
            counts[dayIndex]++
        }
    }

    return (0..6).map { offset ->
        val cal = Calendar.getInstance().apply {
            timeInMillis = startDayMidnightMs + offset * dayMillis
        }
        val label = when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> "T2"
            Calendar.TUESDAY -> "T3"
            Calendar.WEDNESDAY -> "T4"
            Calendar.THURSDAY -> "T5"
            Calendar.FRIDAY -> "T6"
            Calendar.SATURDAY -> "T7"
            else -> "CN"
        }
        DailyPlayStat(label = label, playCount = counts[offset])
    }
}

@Composable
private fun DashboardMetricCard(
    title: String,
    value: String,
    icon: ImageVector,
    iconTint: Color? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(14.dp)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint ?: MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SongListItemRow(
    song: Song,
    index: Int,
    onSongClick: () -> Unit,
    onLongClick: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .combinedClickable(
                onClick = onSongClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$index",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.width(24.dp)
        )

        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (song.artworkUri != null) {
                AsyncImage(
                    model = song.artworkUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (song.isPinned) {
                    Icon(
                        imageVector = Icons.Default.PushPin,
                        contentDescription = "Đã ghim",
                        tint = GoldChampagne,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Text(
                    text = song.title,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "${song.format.label} • ${song.artist}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        IconButton(
            onClick = onAddToPlaylist,
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = Icons.Default.PlaylistAdd,
                contentDescription = "Thêm vào Playlist",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }

        IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = if (song.isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = "Yêu thích",
                tint = if (song.isFavorite) Color(0xFFFF4D6D) else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun PersonalStatsSection(
    totalHours: String,
    totalPlays: Int,
    losslessCount: Int,
    weeklyStats: List<DailyPlayStat>
) {
    val maxDayPlays = remember(weeklyStats) { weeklyStats.maxOfOrNull { it.playCount } ?: 0 }
    val weeklyTotal = remember(weeklyStats) { weeklyStats.sumOf { it.playCount } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
            .padding(18.dp)
    ) {
        Text(
            text = "Thống kê cá nhân (Listening Insights)",
            color = MaterialTheme.colorScheme.primary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        )
        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(text = "Tổng giờ nghe", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                Text(text = "${totalHours} Giờ", color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            Column {
                Text(text = "Lượt nghe", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                Text(text = "$totalPlays lượt", color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            Column {
                Text(text = "Lossless / Hi-Res", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                Text(text = "$losslessCount bài", color = GoldChampagne, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "7 ngày gần nhất",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp
            )
            Text(
                text = if (weeklyTotal > 0) "$weeklyTotal lượt nghe" else "Chưa có dữ liệu nghe tuần này",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(74.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            weeklyStats.forEach { stat ->
                val barHeightDp = if (maxDayPlays > 0 && stat.playCount > 0) {
                    (8f + (stat.playCount.toFloat() / maxDayPlays.toFloat()) * 38f).dp
                } else {
                    4.dp
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                    modifier = Modifier.weight(1f)
                ) {
                    if (stat.playCount > 0) {
                        Text(
                            text = "${stat.playCount}",
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                    }
                    Box(
                        modifier = Modifier
                            .width(20.dp)
                            .height(barHeightDp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                if (stat.playCount > 0) {
                                    Brush.verticalGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.primary,
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                                        )
                                    )
                                } else {
                                    Brush.verticalGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.surfaceVariant,
                                            MaterialTheme.colorScheme.surfaceVariant
                                        )
                                    )
                                }
                            )
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stat.label,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp
                    )
                }
            }
        }
    }
}
