package com.meomusic.app.ui.components

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.meomusic.app.data.local.AppDatabase
import com.meomusic.app.data.model.SmartFavoriteCategory
import com.meomusic.app.data.model.Song
import com.meomusic.app.playback.MusicPlayerController
import com.meomusic.app.ui.theme.GoldChampagne
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongQuickActionSheet(
    song: Song,
    playerController: MusicPlayerController,
    onDismiss: () -> Unit,
    onOpenTagEditor: (Song) -> Unit,
    onOpenAddToPlaylist: (Song) -> Unit,
    onOpenDeleteSong: ((Song) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showSmartFavoritePicker by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF141418),
        scrimColor = Color.Black.copy(alpha = 0.65f),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .navigationBarsPadding()
        ) {
            // Header: Song artwork & Info
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF202026))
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
                            tint = GoldChampagne,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${song.artist} • ${song.album}",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (song.isPinned) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(GoldChampagne.copy(alpha = 0.15f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "ĐÃ GHIM",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = GoldChampagne
                        )
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
            Spacer(modifier = Modifier.height(8.dp))

            if (!showSmartFavoritePicker) {
                // Action 1: Add to Playlist
                QuickActionRow(
                    icon = Icons.Default.PlaylistAdd,
                    title = "Thêm vào Playlist",
                    subtitle = "Chọn hoặc tạo mới playlist cho bài hát này",
                    tint = GoldChampagne,
                    onClick = {
                        onDismiss()
                        onOpenAddToPlaylist(song)
                    }
                )

                // Action 2: Add to Smart Favorite
                QuickActionRow(
                    icon = if (song.isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                    title = if (song.isFavorite) "Thay đổi mức độ Yêu thích" else "Thêm vào Yêu thích",
                    subtitle = "❤️ Love, 💛 Rất thích, 🔥 Tập luyện, 🌙 Ngủ sâu, 💙 Thư giãn",
                    tint = if (song.isFavorite) Color(0xFFFF4D6D) else Color.White,
                    onClick = { showSmartFavoritePicker = true }
                )

                // Action 3: Pin Song to Top
                QuickActionRow(
                    icon = Icons.Default.PushPin,
                    title = if (song.isPinned) "Bỏ ghim bài hát" else "Ghim bài hát lên đầu",
                    subtitle = "Ưu tiên bài hát xuất hiện đầu danh sách thư viện",
                    tint = if (song.isPinned) GoldChampagne else Color.White,
                    onClick = {
                        playerController.togglePinSong(song)
                        onDismiss()
                    }
                )

                // Action 4: Play Next
                QuickActionRow(
                    icon = Icons.Default.SkipNext,
                    title = "Phát tiếp theo",
                    subtitle = "Chèn bài hát này phát ngay sau bài hiện tại",
                    tint = Color(0xFF64B5F6),
                    onClick = {
                        playerController.playNextSong(song)
                        onDismiss()
                    }
                )

                // Action 5: Add to Queue
                QuickActionRow(
                    icon = Icons.Default.QueueMusic,
                    title = "Thêm vào hàng đợi",
                    subtitle = "Xếp bài hát vào cuối danh sách đang chờ phát",
                    tint = Color(0xFFAED581),
                    onClick = {
                        playerController.addToQueue(song)
                        onDismiss()
                    }
                )

                // Action 6: Edit Tag
                QuickActionRow(
                    icon = Icons.Default.Edit,
                    title = "Sửa thông tin thẻ (Tag Editor)",
                    subtitle = "Tên bài hát, Nghệ sĩ, Album, Thể loại, Năm",
                    tint = Color(0xFFFFB74D),
                    onClick = {
                        onDismiss()
                        onOpenTagEditor(song)
                    }
                )

                // Action 7: Share Audio File
                QuickActionRow(
                    icon = Icons.Default.Share,
                    title = "Chia sẻ bài hát",
                    subtitle = "Gửi tệp nhạc qua ứng dụng khác",
                    tint = Color.White,
                    onClick = {
                        onDismiss()
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "audio/*"
                            putExtra(Intent.EXTRA_SUBJECT, song.title)
                            putExtra(Intent.EXTRA_TEXT, "Đang nghe \"${song.title}\" - ${song.artist} trên Meo Music Signature Player 🎵")
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Chia sẻ bài hát qua"))
                    }
                )

                // Action 8: Auto Fix Mojibake / Chinese font error
                if (com.meomusic.app.data.scanner.VietnameseMetadataCleaner.hasCjkOrMojibake(song.title) ||
                    com.meomusic.app.data.scanner.VietnameseMetadataCleaner.hasCjkOrMojibake(song.artist)
                ) {
                    QuickActionRow(
                        icon = Icons.Default.AutoFixHigh,
                        title = "Sửa lỗi font / Tiếng Trung",
                        subtitle = "Tự động khôi phục tên tiếng Việt chính xác",
                        tint = Color(0xFF69F0AE),
                        onClick = {
                            val fixedTitle = com.meomusic.app.data.scanner.VietnameseMetadataCleaner.cleanMetadata(song.title, song.path, false)
                            val fixedArtist = com.meomusic.app.data.scanner.VietnameseMetadataCleaner.cleanMetadata(song.artist, song.path, true)
                            playerController.updateSongTags(song.id, fixedTitle, fixedArtist, song.album, song.genre, song.year)
                            onDismiss()
                            android.widget.Toast.makeText(context, "Đã khôi phục tên: $fixedTitle", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    )
                }

                // Action 9: Delete Song
                QuickActionRow(
                    icon = Icons.Default.DeleteForever,
                    title = "Xóa bài hát",
                    subtitle = "Xóa khỏi thư viện hoặc xóa vĩnh viễn tệp trong máy",
                    tint = Color(0xFFFF5252),
                    onClick = {
                        onDismiss()
                        onOpenDeleteSong?.invoke(song)
                    }
                )
            } else {
                // Smart Favorite Picker view
                Text(
                    text = "CHỌN DANH MỤC SMART FAVORITE",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = GoldChampagne,
                    letterSpacing = 1.2.sp,
                    modifier = Modifier.padding(vertical = 8.dp)
                )

                SmartFavoriteCategory.values().forEach { category ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                playerController.setFavoriteWithCategory(song, category)
                                onDismiss()
                            }
                            .padding(vertical = 12.dp, horizontal = 4.dp)
                    ) {
                        Text(text = category.emoji, fontSize = 22.sp)
                        Spacer(modifier = Modifier.width(14.dp))
                        Column {
                            Text(
                                text = category.label,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                fontSize = 15.sp
                            )
                            Text(
                                text = "Phân loại vào Smart Playlist ${category.emoji} ${category.label}",
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.5f)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    onClick = { showSmartFavoritePicker = false },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("Quay lại", color = GoldChampagne)
                }
            }
        }
    }
}

@Composable
private fun QuickActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 10.dp, horizontal = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = title, tint = tint, modifier = Modifier.size(20.dp))
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                fontSize = 15.sp
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.5f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
