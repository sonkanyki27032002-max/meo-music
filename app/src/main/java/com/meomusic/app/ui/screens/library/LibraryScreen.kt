package com.meomusic.app.ui.screens.library

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.meomusic.app.data.local.AppDatabase
import com.meomusic.app.data.local.entity.AlbumEntity
import com.meomusic.app.data.local.entity.ArtistEntity
import com.meomusic.app.data.local.entity.PlaylistEntity
import com.meomusic.app.data.model.FavoriteSortOrder
import com.meomusic.app.data.model.SmartFavoriteCategory
import com.meomusic.app.data.model.Song
import com.meomusic.app.data.model.SongSortOrder
import com.meomusic.app.data.scanner.VietnameseMetadataCleaner
import com.meomusic.app.playback.MusicPlayerController
import com.meomusic.app.ui.components.AddToPlaylistDialog
import com.meomusic.app.ui.components.DeleteSongDialog
import com.meomusic.app.ui.components.SongQuickActionSheet
import com.meomusic.app.ui.components.TagEditorDialog
import com.meomusic.app.ui.theme.GoldChampagne
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    playerController: MusicPlayerController,
    initialTab: Int = 0,
    onSongClick: (Song) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val db = remember { AppDatabase.getDatabase(context) }
    val scanner = playerController.scanner

    val libraryTabs = remember {
        listOf("Bài hát", "❤️ Yêu thích", "Playlist", "Album", "Nghệ sĩ", "Thể loại", "Thư mục")
    }

    var selectedTab by rememberSaveable { mutableStateOf(initialTab.coerceIn(0, 6)) }
    LaunchedEffect(initialTab) {
        selectedTab = initialTab.coerceIn(0, 6)
    }

    // Database flows
    val songEntities by db.songDao().getAllSongs().collectAsState(initial = emptyList())
    val albumEntities by db.albumDao().getAllAlbums().collectAsState(initial = emptyList())
    val artistEntities by db.artistDao().getAllArtists().collectAsState(initial = emptyList())
    val playlists by db.playlistDao().getAllPlaylists().collectAsState(initial = emptyList())
    val genres by db.songDao().getAllGenres().collectAsState(initial = emptyList())

    // Sort states
    val songSortOrder by playerController.songSortOrder.collectAsState()
    val favSortOrder by playerController.favoriteSortOrder.collectAsState()
    val favoritesList by remember(favSortOrder) {
        when (favSortOrder) {
            FavoriteSortOrder.RECENTLY_ADDED -> db.songDao().getFavoriteSongs()
            FavoriteSortOrder.MOST_PLAYED -> db.songDao().getFavoriteSongsByPlayCount()
            FavoriteSortOrder.TITLE_A_Z -> db.songDao().getFavoriteSongsByTitle()
        }
    }.collectAsState(initial = emptyList())

    var isScanning by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    var renamePlaylistTarget by remember { mutableStateOf<PlaylistEntity?>(null) }
    var renamePlaylistText by remember { mutableStateOf("") }

    var showM3uImportDialog by remember { mutableStateOf(false) }
    var m3uImportName by remember { mutableStateOf("") }
    var m3uImportContent by remember { mutableStateOf("") }

    val m3uFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val content = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    }.getOrNull()
                }
                if (!content.isNullOrBlank()) {
                    val suggestedName = uri.lastPathSegment
                        ?.substringAfterLast('/')
                        ?.substringBeforeLast('.')
                        ?.takeIf { it.isNotBlank() }
                        ?: "Playlist M3U"
                    m3uImportName = suggestedName
                    m3uImportContent = content
                    showM3uImportDialog = true
                } else {
                    Toast.makeText(context, "Không thể đọc tệp M3U đã chọn", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    var quickActionSong by remember { mutableStateOf<Song?>(null) }
    var addToPlaylistSong by remember { mutableStateOf<Song?>(null) }
    var tagEditorSong by remember { mutableStateOf<Song?>(null) }
    var deleteSongTarget by remember { mutableStateOf<Song?>(null) }
    var selectedSmartCategory by rememberSaveable { mutableStateOf("ALL") }

    var isSelectionMode by remember { mutableStateOf(false) }
    val selectedSongIds = remember { mutableStateListOf<Long>() }
    var showBatchDeleteDialog by remember { mutableStateOf(false) }
    var showBatchAddToPlaylistDialog by remember { mutableStateOf(false) }
    var isFixingMojibake by remember { mutableStateOf(false) }

    // Stable IDs / names via rememberSaveable (fixes stale PlaylistEntity & config loss bugs!)
    var selectedPlaylistId by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedAlbumTitle by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedArtistName by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedGenre by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedSmartPlaylist by rememberSaveable { mutableStateOf<String?>(null) }

    if (selectedPlaylistId != null) {
        PlaylistDetailView(
            playlistId = selectedPlaylistId!!,
            playerController = playerController,
            onBack = { selectedPlaylistId = null },
            onSongClick = onSongClick,
            modifier = modifier
        )
        return
    }

    if (selectedAlbumTitle != null) {
        val album = albumEntities.firstOrNull { it.title == selectedAlbumTitle }
            ?: AlbumEntity(
                id = 0L,
                title = selectedAlbumTitle!!,
                artist = "",
                artworkUri = null,
                songCount = 0,
                year = 0,
                isHiRes = false
            )
        AlbumDetailView(
            album = album,
            playerController = playerController,
            onBack = { selectedAlbumTitle = null },
            onSongClick = onSongClick,
            modifier = modifier
        )
        return
    }

    if (selectedArtistName != null) {
        val artist = artistEntities.firstOrNull { it.name == selectedArtistName }
            ?: ArtistEntity(
                id = 0L,
                name = selectedArtistName!!,
                artworkUri = null,
                songCount = 0,
                albumCount = 0
            )
        ArtistDetailView(
            artist = artist,
            playerController = playerController,
            onBack = { selectedArtistName = null },
            onSongClick = onSongClick,
            modifier = modifier
        )
        return
    }

    if (selectedGenre != null) {
        GenreDetailView(
            genre = selectedGenre!!,
            playerController = playerController,
            onBack = { selectedGenre = null },
            modifier = modifier
        )
        return
    }

    if (selectedSmartPlaylist != null) {
        SmartPlaylistDetailView(
            smartKey = selectedSmartPlaylist!!,
            playerController = playerController,
            onBack = { selectedSmartPlaylist = null },
            modifier = modifier
        )
        return
    }

    val displayedFavorites = remember(favoritesList, selectedSmartCategory) {
        if (selectedSmartCategory == "ALL") {
            favoritesList
        } else {
            favoritesList.filter { it.favoriteCategory == selectedSmartCategory }
        }
    }

    val filteredSongs = remember(songEntities, searchQuery, songSortOrder) {
        val searched = if (searchQuery.isBlank()) {
            songEntities
        } else {
            songEntities.filter {
                it.title.contains(searchQuery, ignoreCase = true) ||
                    it.artist.contains(searchQuery, ignoreCase = true) ||
                    it.album.contains(searchQuery, ignoreCase = true) ||
                    it.genre.contains(searchQuery, ignoreCase = true)
            }
        }
        val comparator: Comparator<com.meomusic.app.data.local.entity.SongEntity> = when (songSortOrder) {
            SongSortOrder.RECENTLY_ADDED -> compareByDescending<com.meomusic.app.data.local.entity.SongEntity> { it.isPinned }
                .thenByDescending { it.dateAdded }
            SongSortOrder.TITLE_A_Z -> compareByDescending<com.meomusic.app.data.local.entity.SongEntity> { it.isPinned }
                .thenBy { it.title.lowercase() }
            SongSortOrder.ARTIST_A_Z -> compareByDescending<com.meomusic.app.data.local.entity.SongEntity> { it.isPinned }
                .thenBy { it.artist.lowercase() }
                .thenBy { it.title.lowercase() }
            SongSortOrder.ALBUM_A_Z -> compareByDescending<com.meomusic.app.data.local.entity.SongEntity> { it.isPinned }
                .thenBy { it.album.lowercase() }
                .thenBy { it.title.lowercase() }
            SongSortOrder.MOST_PLAYED -> compareByDescending<com.meomusic.app.data.local.entity.SongEntity> { it.isPinned }
                .thenByDescending { it.playCount }
            SongSortOrder.DURATION_DESC -> compareByDescending<com.meomusic.app.data.local.entity.SongEntity> { it.isPinned }
                .thenByDescending { it.durationMs }
        }
        searched.sortedWith(comparator)
    }

    val selectedSongsList by remember(songEntities) {
        derivedStateOf {
            val idSet = selectedSongIds.toSet()
            songEntities.filter { it.id in idSet }.map { it.toSong() }
        }
    }

    val hasMojibakeSongs = remember(songEntities) {
        songEntities.any {
            VietnameseMetadataCleaner.hasCjkOrMojibake(it.title) ||
                VietnameseMetadataCleaner.hasCjkOrMojibake(it.artist) ||
                VietnameseMetadataCleaner.hasCjkOrMojibake(it.album)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Thư viện nhạc",
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${songEntities.size} bài hát • Bộ nhớ thiết bị",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        isSelectionMode = !isSelectionMode
                        if (!isSelectionMode) selectedSongIds.clear()
                    },
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isSelectionMode) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                ) {
                    Icon(
                        imageVector = if (isSelectionMode) Icons.Default.Close else Icons.Default.Checklist,
                        contentDescription = "Chọn nhiều",
                        tint = if (isSelectionMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Button(
                    onClick = {
                        scope.launch {
                            isScanning = true
                            val count = scanner.scanStorage()
                            isScanning = false
                            Toast.makeText(context, "Đã quét xong: $count bài hát", Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = !isScanning,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.primary
                    ),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    if (isScanning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Quét lại",
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Quét lại", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Selection Mode Action Bar (Batch Add to Playlist + Batch Favorite + Batch Delete)
        if (isSelectionMode) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Đã chọn ${selectedSongIds.size} bài",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        TextButton(
                            onClick = {
                                if (selectedSongIds.size == filteredSongs.size) {
                                    selectedSongIds.clear()
                                } else {
                                    selectedSongIds.clear()
                                    selectedSongIds.addAll(filteredSongs.map { it.id })
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (selectedSongIds.size == filteredSongs.size && filteredSongs.isNotEmpty()) "Bỏ chọn" else "Chọn tất cả",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showBatchAddToPlaylistDialog = true },
                            enabled = selectedSongIds.isNotEmpty(),
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.PlaylistAdd, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Playlist", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }

                        Button(
                            onClick = {
                                if (selectedSongsList.isNotEmpty()) {
                                    playerController.setFavoriteBatch(selectedSongsList, true)
                                    Toast.makeText(
                                        context,
                                        "Đã thêm ${selectedSongsList.size} bài vào Yêu thích ❤️",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    selectedSongIds.clear()
                                    isSelectionMode = false
                                }
                            },
                            enabled = selectedSongIds.isNotEmpty(),
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = Color(0xFFFF4D6D)
                            ),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Favorite, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Yêu thích", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }

                        Button(
                            onClick = { showBatchDeleteDialog = true },
                            enabled = selectedSongIds.isNotEmpty(),
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFEF4444),
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Xóa", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        }

        // Auto-Fix Mojibake / Chinese character banner
        if (hasMojibakeSongs) {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = GoldChampagne.copy(alpha = 0.12f)),
                border = BorderStroke(1.dp, GoldChampagne.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoFixHigh,
                            contentDescription = null,
                            tint = GoldChampagne,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "Phát hiện tên bài hát bị lỗi font",
                                color = GoldChampagne,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Tự động khôi phục chữ tiếng Việt chuẩn",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp
                            )
                        }
                    }

                    Button(
                        onClick = {
                            isFixingMojibake = true
                            playerController.cleanAllMojibakeSongs { count ->
                                isFixingMojibake = false
                                Toast.makeText(context, "Đã sửa thành công $count bài hát bị lỗi font!", Toast.LENGTH_LONG).show()
                            }
                        },
                        enabled = !isFixingMojibake,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GoldChampagne,
                            contentColor = Color.Black
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        if (isFixingMojibake) {
                            CircularProgressIndicator(modifier = Modifier.size(12.dp), color = Color.Black, strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        Text("Sửa ngay", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Search Input Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = {
                Text(
                    "Tìm kiếm bài hát, album, nghệ sĩ...",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            leadingIcon = {
                Icon(
                    Icons.Default.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Xóa",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 4.dp)
        )

        // 7-Tab ScrollableTabRow
        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.primary,
            edgePadding = 20.dp,
            divider = {}
        ) {
            libraryTabs.forEachIndexed { index, tabTitle ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = {
                        Text(
                            text = tabTitle,
                            fontSize = 13.sp,
                            fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Tab Content
        Box(modifier = Modifier.fillMaxSize()) {
            when (selectedTab) {
                0 -> {
                    // TAB 0: Tất cả bài hát + Sort chips
                    Column(modifier = Modifier.fillMaxSize()) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(SongSortOrder.values().toList()) { order ->
                                SortChip(
                                    label = order.label,
                                    isSelected = songSortOrder == order,
                                    onClick = { playerController.setSongSortOrder(order) }
                                )
                            }
                        }

                        if (filteredSongs.isEmpty()) {
                            EmptyStateView(
                                title = if (searchQuery.isEmpty()) "Không tìm thấy bài hát nào" else "Không có kết quả cho '$searchQuery'",
                                desc = "Nhấn nút 'Quét lại' để quét toàn bộ thư viện thẻ nhớ và bộ nhớ trong",
                                onScanClick = {
                                    scope.launch {
                                        isScanning = true
                                        scanner.scanStorage()
                                        isScanning = false
                                    }
                                }
                            )
                        } else {
                            val queueSongs = remember(filteredSongs) { filteredSongs.map { it.toSong() } }
                            LazyColumn(
                                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 110.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(queueSongs, key = { it.id }) { song ->
                                    SongLibraryRow(
                                        song = song,
                                        isSelectionMode = isSelectionMode,
                                        isSelected = song.id in selectedSongIds,
                                        onToggleSelect = {
                                            if (song.id in selectedSongIds) selectedSongIds.remove(song.id)
                                            else selectedSongIds.add(song.id)
                                        },
                                        onSongClick = {
                                            if (isSelectionMode) {
                                                if (song.id in selectedSongIds) selectedSongIds.remove(song.id)
                                                else selectedSongIds.add(song.id)
                                            } else {
                                                playerController.playSong(song, queueSongs)
                                            }
                                        },
                                        onLongClick = {
                                            if (!isSelectionMode) quickActionSong = song
                                        },
                                        onAddToPlaylist = { addToPlaylistSong = song },
                                        onToggleFavorite = { playerController.toggleFavorite(song) },
                                        onDeleteClick = { deleteSongTarget = song }
                                    )
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // TAB 1: Yêu thích (Scrollable LazyRow for Smart Favorites so chips NEVER clip!)
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Yêu thích (${displayedFavorites.size})",
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                SortChip(
                                    label = "Mới thêm",
                                    isSelected = favSortOrder == FavoriteSortOrder.RECENTLY_ADDED,
                                    onClick = { playerController.setFavoriteSortOrder(FavoriteSortOrder.RECENTLY_ADDED) }
                                )
                                SortChip(
                                    label = "Nghe nhiều",
                                    isSelected = favSortOrder == FavoriteSortOrder.MOST_PLAYED,
                                    onClick = { playerController.setFavoriteSortOrder(FavoriteSortOrder.MOST_PLAYED) }
                                )
                                SortChip(
                                    label = "A-Z",
                                    isSelected = favSortOrder == FavoriteSortOrder.TITLE_A_Z,
                                    onClick = { playerController.setFavoriteSortOrder(FavoriteSortOrder.TITLE_A_Z) }
                                )
                            }
                        }

                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            item {
                                SortChip(
                                    label = "Tất cả",
                                    isSelected = selectedSmartCategory == "ALL",
                                    onClick = { selectedSmartCategory = "ALL" }
                                )
                            }
                            items(SmartFavoriteCategory.values().toList()) { cat ->
                                SortChip(
                                    label = "${cat.emoji} ${cat.label}",
                                    isSelected = selectedSmartCategory == cat.name,
                                    onClick = { selectedSmartCategory = cat.name }
                                )
                            }
                        }

                        if (displayedFavorites.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxSize().padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        Icons.Default.FavoriteBorder,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(48.dp)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        "Chưa có bài hát trong danh mục này",
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        "Nhấn giữ bài hát để gán phân loại Smart Favorite",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 12.sp,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        } else {
                            val favQueue = remember(displayedFavorites) { displayedFavorites.map { it.toSong() } }
                            LazyColumn(
                                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 110.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(favQueue, key = { it.id }) { song ->
                                    SongLibraryRow(
                                        song = song,
                                        onSongClick = { playerController.playSong(song, favQueue) },
                                        onLongClick = { quickActionSong = song },
                                        onAddToPlaylist = { addToPlaylistSong = song },
                                        onToggleFavorite = { playerController.toggleFavorite(song) },
                                        onDeleteClick = { deleteSongTarget = song }
                                    )
                                }
                            }
                        }
                    }
                }

                2 -> {
                    // TAB 2: Playlists + Smart Playlists + M3U Import + Rename/Duplicate/Delete
                    LazyColumn(
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 110.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        // Smart Playlists quick cards
                        item {
                            Text(
                                text = "Playlist thông minh",
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                item {
                                    SmartPlaylistQuickCard(
                                        title = "⏳ Mới thêm",
                                        subtitle = "Cập nhật mới nhất",
                                        onClick = { selectedSmartPlaylist = "RECENTLY_ADDED" }
                                    )
                                }
                                item {
                                    SmartPlaylistQuickCard(
                                        title = "🔥 Nghe nhiều nhất",
                                        subtitle = "Top yêu thích của bạn",
                                        onClick = { selectedSmartPlaylist = "MOST_PLAYED" }
                                    )
                                }
                                item {
                                    SmartPlaylistQuickCard(
                                        title = "🕒 Nghe gần đây",
                                        subtitle = "Lịch sử phát nhạc",
                                        onClick = { selectedSmartPlaylist = "RECENTLY_PLAYED" }
                                    )
                                }
                            }
                        }

                        // Action Header Row
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Danh sách phát (${playlists.size})",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            m3uFileLauncher.launch(arrayOf("*/*"))
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Nhập M3U", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    }

                                    Button(
                                        onClick = {
                                            newPlaylistName = ""
                                            showCreatePlaylistDialog = true
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Tạo Playlist", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        // Room Playlists List
                        items(playlists, key = { it.id }) { pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                                    .clickable { selectedPlaylistId = pl.id }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (pl.isFavoritePlaylist) Icons.Default.Favorite else Icons.Default.QueueMusic,
                                        contentDescription = null,
                                        tint = if (pl.isFavoritePlaylist) Color(0xFFEF4444) else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = pl.name,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (pl.isFavoritePlaylist) {
                                            "${favoritesList.size} bài hát yêu thích"
                                        } else if (pl.description.isNotEmpty()) {
                                            "${pl.songCount} bài • ${pl.description}"
                                        } else {
                                            "${pl.songCount} bài hát"
                                        },
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (!pl.isFavoritePlaylist) {
                                    IconButton(
                                        onClick = {
                                            renamePlaylistTarget = pl
                                            renamePlaylistText = pl.name
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Edit,
                                            contentDescription = "Đổi tên",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            playerController.duplicatePlaylist(pl.id)
                                            Toast.makeText(context, "Đã nhân bản \"${pl.name}\"", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.ContentCopy,
                                            contentDescription = "Nhân bản",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            playerController.deletePlaylist(pl.id)
                                            Toast.makeText(context, "Đã xóa playlist \"${pl.name}\"", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Xóa",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.ChevronRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                3 -> {
                    // TAB 3: Album
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 110.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(albumEntities, key = { it.id }) { album ->
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                                    .clickable { selectedAlbumTitle = album.title }
                                    .padding(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (album.artworkUri != null) {
                                        AsyncImage(
                                            model = album.artworkUri,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            Icons.Default.Album,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(36.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = album.title,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${album.artist} • ${album.songCount} bài",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                4 -> {
                    // TAB 4: Nghệ sĩ (Artists)
                    LazyColumn(
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 110.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(artistEntities, key = { it.id }) { artist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                                    .clickable { selectedArtistName = artist.name }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.Person,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = artist.name,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${artist.songCount} bài hát trong bộ sưu tập",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                5 -> {
                    // TAB 5: Thể loại (Genres)
                    if (genres.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    Icons.Default.Category,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    "Chưa có thông tin thể loại",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    "Các bài hát có thẻ Genre sẽ tự động xuất hiện tại đây",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 110.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(genres, key = { it.genre }) { item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surface)
                                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                                        .clickable { selectedGenre = item.genre }
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.MusicNote,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.genre,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${item.songCount} bài hát",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 11.sp
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Default.ChevronRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                6 -> {
                    // TAB 6: Thư mục (Folder Browser)
                    FolderBrowserView(
                        songs = filteredSongs,
                        playerController = playerController,
                        onSongClick = onSongClick
                    )
                }
            }
        }
    }

    // Create Playlist Dialog (with "Tạo" and "Tạo & Mở")
    if (showCreatePlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            title = { Text("Tạo danh sách phát mới", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    placeholder = { Text("Tên playlist (ví dụ: Acoustic Chiều Mưa)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        enabled = newPlaylistName.isNotBlank(),
                        onClick = {
                            val clean = newPlaylistName.trim()
                            playerController.createPlaylist(clean)
                            newPlaylistName = ""
                            showCreatePlaylistDialog = false
                            Toast.makeText(context, "Đã tạo playlist \"$clean\"", Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Text("Tạo")
                    }
                    Button(
                        enabled = newPlaylistName.isNotBlank(),
                        onClick = {
                            val clean = newPlaylistName.trim()
                            playerController.createPlaylist(clean) { newId ->
                                selectedPlaylistId = newId
                            }
                            newPlaylistName = ""
                            showCreatePlaylistDialog = false
                        }
                    ) {
                        Text("Tạo & Mở")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylistDialog = false }) {
                    Text("Hủy")
                }
            }
        )
    }

    // Rename Playlist Dialog
    if (renamePlaylistTarget != null) {
        val target = renamePlaylistTarget!!
        AlertDialog(
            onDismissRequest = { renamePlaylistTarget = null },
            title = { Text("Đổi tên playlist", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = renamePlaylistText,
                    onValueChange = { renamePlaylistText = it },
                    label = { Text("Tên playlist mới") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = renamePlaylistText.isNotBlank(),
                    onClick = {
                        playerController.renamePlaylist(target.id, renamePlaylistText.trim())
                        renamePlaylistTarget = null
                        Toast.makeText(context, "Đã đổi tên playlist", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("Lưu")
                }
            },
            dismissButton = {
                TextButton(onClick = { renamePlaylistTarget = null }) {
                    Text("Hủy")
                }
            }
        )
    }

    // M3U Import Confirm Dialog
    if (showM3uImportDialog) {
        AlertDialog(
            onDismissRequest = { showM3uImportDialog = false },
            title = { Text("Nhập Playlist từ M3U", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = m3uImportName,
                        onValueChange = { m3uImportName = it },
                        label = { Text("Tên playlist") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Ứng dụng sẽ đối chiếu các đường dẫn/tên tệp trong M3U với thư viện nhạc hiện có.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = m3uImportName.isNotBlank() && m3uImportContent.isNotBlank(),
                    onClick = {
                        val name = m3uImportName.trim()
                        val content = m3uImportContent
                        showM3uImportDialog = false
                        scope.launch {
                            val result = playerController.importPlaylistM3u(name, content)
                            result.onSuccess { matchedCount ->
                                Toast.makeText(
                                    context,
                                    "Đã nhập \"$name\" với $matchedCount bài hát khớp thư viện",
                                    Toast.LENGTH_LONG
                                ).show()
                            }.onFailure { err ->
                                Toast.makeText(
                                    context,
                                    "Nhập M3U thất bại: ${err.localizedMessage ?: "Lỗi định dạng"}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                ) {
                    Text("Nhập ngay")
                }
            },
            dismissButton = {
                TextButton(onClick = { showM3uImportDialog = false }) {
                    Text("Hủy")
                }
            }
        )
    }

    // Single Add To Playlist Dialog
    if (addToPlaylistSong != null) {
        AddToPlaylistDialog(
            song = addToPlaylistSong!!,
            playerController = playerController,
            onDismiss = { addToPlaylistSong = null }
        )
    }

    // Batch Add To Playlist Dialog
    if (showBatchAddToPlaylistDialog && selectedSongsList.isNotEmpty()) {
        AddToPlaylistDialog(
            songs = selectedSongsList,
            playerController = playerController,
            onDismiss = {
                showBatchAddToPlaylistDialog = false
                selectedSongIds.clear()
                isSelectionMode = false
            }
        )
    }

    // Song Quick Action Sheet (Long-press)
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

    // Tag Editor Dialog
    if (tagEditorSong != null) {
        TagEditorDialog(
            song = tagEditorSong!!,
            playerController = playerController,
            onDismiss = { tagEditorSong = null }
        )
    }

    // Delete Song Dialog (Single)
    if (deleteSongTarget != null) {
        DeleteSongDialog(
            song = deleteSongTarget,
            playerController = playerController,
            onDismiss = { deleteSongTarget = null }
        )
    }

    // Batch Delete Dialog
    if (showBatchDeleteDialog && selectedSongsList.isNotEmpty()) {
        DeleteSongDialog(
            selectedSongs = selectedSongsList,
            playerController = playerController,
            onDismiss = { showBatchDeleteDialog = false },
            onDeleted = {
                selectedSongIds.clear()
                isSelectionMode = false
            }
        )
    }
}

@Composable
private fun SmartPlaylistQuickCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(156.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(12.dp)
    ) {
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = subtitle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GenreDetailView(
    genre: String,
    playerController: MusicPlayerController,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val db = remember { AppDatabase.getDatabase(context) }

    BackHandler(onBack = onBack)

    val songEntities by db.songDao().getSongsByGenre(genre).collectAsState(initial = emptyList())
    val songs = remember(songEntities) { songEntities.map { it.toSong() } }

    var quickActionSong by remember { mutableStateOf<Song?>(null) }
    var addToPlaylistSong by remember { mutableStateOf<Song?>(null) }
    var tagEditorSong by remember { mutableStateOf<Song?>(null) }
    var deleteSongTarget by remember { mutableStateOf<Song?>(null) }

    SimpleCollectionDetailScaffold(
        title = genre,
        subtitle = "${songs.size} bài hát thuộc thể loại $genre",
        icon = Icons.Default.MusicNote,
        songs = songs,
        onBack = onBack,
        onPlayAll = { if (songs.isNotEmpty()) playerController.playSong(songs.first(), songs) },
        onShuffle = {
            if (songs.isNotEmpty()) {
                val shuffled = songs.shuffled()
                playerController.playSong(shuffled.first(), shuffled)
            }
        },
        onSongClick = { song -> playerController.playSong(song, songs) },
        onLongClick = { quickActionSong = it },
        onAddToPlaylist = { addToPlaylistSong = it },
        onToggleFavorite = { playerController.toggleFavorite(it) },
        modifier = modifier
    )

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
    if (addToPlaylistSong != null) {
        AddToPlaylistDialog(song = addToPlaylistSong!!, playerController = playerController, onDismiss = { addToPlaylistSong = null })
    }
    if (tagEditorSong != null) {
        TagEditorDialog(song = tagEditorSong!!, playerController = playerController, onDismiss = { tagEditorSong = null })
    }
    if (deleteSongTarget != null) {
        DeleteSongDialog(song = deleteSongTarget, playerController = playerController, onDismiss = { deleteSongTarget = null })
    }
}

@Composable
private fun SmartPlaylistDetailView(
    smartKey: String,
    playerController: MusicPlayerController,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val db = remember { AppDatabase.getDatabase(context) }

    BackHandler(onBack = onBack)

    val allSongs by db.songDao().getAllSongs().collectAsState(initial = emptyList())
    val mostPlayed by db.songDao().getMostPlayedSongs(50).collectAsState(initial = emptyList())
    val recentlyAdded by db.songDao().getRecentlyAddedSongs(50).collectAsState(initial = emptyList())
    val recentlyPlayedHistory by db.playbackHistoryDao().getRecentlyPlayed(100).collectAsState(initial = emptyList())

    val songs = remember(smartKey, allSongs, mostPlayed, recentlyAdded, recentlyPlayedHistory) {
        when (smartKey) {
            "RECENTLY_ADDED" -> recentlyAdded.map { it.toSong() }
            "MOST_PLAYED" -> mostPlayed.filter { it.playCount > 0 }.map { it.toSong() }
            "RECENTLY_PLAYED" -> {
                val mapById = allSongs.associateBy { it.id }
                recentlyPlayedHistory
                    .map { it.songId }
                    .distinct()
                    .mapNotNull { mapById[it]?.toSong() }
            }
            else -> emptyList()
        }
    }

    val (title, subtitle, icon) = when (smartKey) {
        "RECENTLY_ADDED" -> Triple("⏳ Mới thêm", "${songs.size} bài hát mới nhất", Icons.Default.Schedule)
        "MOST_PLAYED" -> Triple("🔥 Nghe nhiều nhất", "${songs.size} bài hát được phát nhiều", Icons.Default.Whatshot)
        else -> Triple("🕒 Nghe gần đây", "${songs.size} bài hát trong lịch sử nghe", Icons.Default.History)
    }

    var quickActionSong by remember { mutableStateOf<Song?>(null) }
    var addToPlaylistSong by remember { mutableStateOf<Song?>(null) }
    var tagEditorSong by remember { mutableStateOf<Song?>(null) }
    var deleteSongTarget by remember { mutableStateOf<Song?>(null) }

    SimpleCollectionDetailScaffold(
        title = title,
        subtitle = subtitle,
        icon = icon,
        songs = songs,
        onBack = onBack,
        onPlayAll = { if (songs.isNotEmpty()) playerController.playSong(songs.first(), songs) },
        onShuffle = {
            if (songs.isNotEmpty()) {
                val shuffled = songs.shuffled()
                playerController.playSong(shuffled.first(), shuffled)
            }
        },
        onSongClick = { song -> playerController.playSong(song, songs) },
        onLongClick = { quickActionSong = it },
        onAddToPlaylist = { addToPlaylistSong = it },
        onToggleFavorite = { playerController.toggleFavorite(it) },
        modifier = modifier
    )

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
    if (addToPlaylistSong != null) {
        AddToPlaylistDialog(song = addToPlaylistSong!!, playerController = playerController, onDismiss = { addToPlaylistSong = null })
    }
    if (tagEditorSong != null) {
        TagEditorDialog(song = tagEditorSong!!, playerController = playerController, onDismiss = { tagEditorSong = null })
    }
    if (deleteSongTarget != null) {
        DeleteSongDialog(song = deleteSongTarget, playerController = playerController, onDismiss = { deleteSongTarget = null })
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SimpleCollectionDetailScaffold(
    title: String,
    subtitle: String,
    icon: ImageVector,
    songs: List<Song>,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
    onSongClick: (Song) -> Unit,
    onLongClick: (Song) -> Unit,
    onAddToPlaylist: (Song) -> Unit,
    onToggleFavorite: (Song) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            ) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Quay lại", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(text = subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onPlayAll,
                        enabled = songs.isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Phát tất cả", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onShuffle,
                        enabled = songs.isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Shuffle, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Trộn", fontSize = 12.sp)
                    }
                }
            }
        }

        if (songs.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = "Chưa có bài hát trong danh sách này",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(songs, key = { it.id }) { song ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                            .combinedClickable(
                                onClick = { onSongClick(song) },
                                onLongClick = { onLongClick(song) }
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            if (song.artworkUri != null) {
                                AsyncImage(model = song.artworkUri, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            } else {
                                Icon(Icons.Default.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = song.title, color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(text = "${song.format.label} • ${song.artist}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { onAddToPlaylist(song) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.PlaylistAdd, contentDescription = "Thêm Playlist", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = { onToggleFavorite(song) }, modifier = Modifier.size(32.dp)) {
                            Icon(
                                imageVector = if (song.isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                                contentDescription = "Yêu thích",
                                tint = if (song.isFavorite) Color(0xFFFF4D6D) else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SortChip(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SongLibraryRow(
    song: Song,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onSongClick: () -> Unit,
    onLongClick: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDeleteClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                else MaterialTheme.colorScheme.surface
            )
            .border(
                1.dp,
                if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                RoundedCornerShape(12.dp)
            )
            .combinedClickable(
                onClick = onSongClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isSelectionMode) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onToggleSelect() },
                colors = CheckboxDefaults.colors(
                    checkedColor = MaterialTheme.colorScheme.primary,
                    checkmarkColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }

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
                    Icons.Default.MusicNote,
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
                text = buildString {
                    append(song.format.label)
                    append(" • ")
                    append(song.artist)
                    if (song.year > 0) append(" • ${song.year}")
                    if (song.genre.isNotBlank()) append(" • ${song.genre}")
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        IconButton(onClick = onAddToPlaylist, modifier = Modifier.size(32.dp)) {
            Icon(
                imageVector = Icons.Default.PlaylistAdd,
                contentDescription = "Thêm vào Playlist",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }

        IconButton(onClick = onToggleFavorite, modifier = Modifier.size(32.dp)) {
            Icon(
                imageVector = if (song.isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = "Yêu thích",
                tint = if (song.isFavorite) Color(0xFFFF4D6D) else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }

        IconButton(onClick = onDeleteClick, modifier = Modifier.size(32.dp)) {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = "Xóa bài hát",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun EmptyStateView(
    title: String,
    desc: String,
    onScanClick: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Default.AudioFile,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(54.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = desc,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = onScanClick,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text("Quét bộ nhớ ngay")
            }
        }
    }
}
