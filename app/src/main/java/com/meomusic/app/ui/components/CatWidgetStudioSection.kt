package com.meomusic.app.ui.components

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.palette.graphics.Palette
import coil.compose.AsyncImage
import com.meomusic.app.data.model.Song
import com.meomusic.app.playback.MusicPlayerController
import com.meomusic.app.widget.CatWidgetRenderer
import com.meomusic.app.widget.CatWidgetTheme
import com.meomusic.app.widget.VietnameseLunarCalendar
import com.meomusic.app.widget.WidgetAccentOption
import com.meomusic.app.widget.WidgetConfig
import com.meomusic.app.widget.WidgetDisplayMode
import com.meomusic.app.widget.WidgetFontScale
import com.meomusic.app.widget.WidgetPreferences
import com.meomusic.app.widget.XperiaMusicWidgetReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun CatWidgetStudioSection(
    playerController: MusicPlayerController? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val currentSong by (playerController?.currentSong ?: remember { MutableStateFlow<Song?>(null) }).collectAsState()
    val isPlaying by (playerController?.isPlaying ?: remember { MutableStateFlow(false) }).collectAsState()
    val playbackPositionMs by (playerController?.playbackPositionMs ?: remember { MutableStateFlow(0L) }).collectAsState()
    val durationMs by (playerController?.durationMs ?: remember { MutableStateFlow(0L) }).collectAsState()

    var placedIds by remember { mutableStateOf(WidgetPreferences.getPlacedWidgetIds(context)) }
    var selectedWidgetId by remember { mutableIntStateOf(AppWidgetManager.INVALID_APPWIDGET_ID) }
    var draftConfig by remember {
        mutableStateOf(
            WidgetPreferences.getConfigForWidget(context, AppWidgetManager.INVALID_APPWIDGET_ID)
        )
    }
    var savedBaseline by remember { mutableStateOf(draftConfig) }

    // Live clock ticker for Clock & Calendar preview modes
    var clockMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            clockMillis = System.currentTimeMillis()
            delay(15_000L)
        }
    }

    // Real dominant color extraction from current song album artwork when Dynamic Album Color is ON
    var albumAccentHex by remember { mutableLongStateOf(0L) }
    val artworkUri = currentSong?.artworkUri
    LaunchedEffect(artworkUri, draftConfig.dynamicAlbumColorEnabled) {
        if (!draftConfig.dynamicAlbumColorEnabled || artworkUri.isNullOrBlank()) {
            albumAccentHex = 0L
            return@LaunchedEffect
        }
        albumAccentHex = withContext(Dispatchers.IO) {
            extractDominantColorHex(context, artworkUri)
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.surface
    val outlineColor = MaterialTheme.colorScheme.outline
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    val hasUnsavedChanges = draftConfig != savedBaseline
    val effectiveAccentColor = remember(draftConfig, albumAccentHex) {
        if (draftConfig.dynamicAlbumColorEnabled && albumAccentHex != 0L) {
            albumAccentHex.toOpaqueColor()
        } else {
            draftConfig.borderColorHex.toOpaqueColor()
        }
    }

    val playbackProgress = remember(playbackPositionMs, durationMs) {
        if (durationMs > 0L) {
            (playbackPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Section Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Pets,
                    contentDescription = null,
                    tint = primaryColor,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Cat Widget Studio • Tùy biến Mèo 3D",
                    color = primaryColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            IconButton(
                onClick = {
                    val refreshed = WidgetPreferences.getPlacedWidgetIds(context)
                    placedIds = refreshed
                    if (selectedWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID && selectedWidgetId !in refreshed) {
                        selectedWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
                        val reloaded = WidgetPreferences.getConfigForWidget(context, selectedWidgetId)
                        draftConfig = reloaded
                        savedBaseline = reloaded
                    }
                    val countText = if (refreshed.isEmpty()) {
                        "Chưa phát hiện Widget nào trên màn hình chính"
                    } else {
                        "Đã tìm thấy ${refreshed.size} Widget trên màn hình chính"
                    }
                    Toast.makeText(context, countText, Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Làm mới danh sách Widget",
                    tint = primaryColor,
                    modifier = Modifier.size(17.dp)
                )
            }
        }

        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            backgroundColor = surfaceColor,
            borderColor = outlineColor
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                // =====================================================
                // 1. Per-Widget Instance Selector
                // =====================================================
                WidgetInstanceSelector(
                    placedIds = placedIds,
                    selectedWidgetId = selectedWidgetId,
                    primaryColor = primaryColor,
                    onSurfaceVariant = onSurfaceVariant,
                    outlineColor = outlineColor,
                    onSelectWidget = { widgetId ->
                        selectedWidgetId = widgetId
                        val loaded = WidgetPreferences.getConfigForWidget(context, widgetId)
                        draftConfig = loaded
                        savedBaseline = loaded
                    }
                )

                Spacer(modifier = Modifier.height(14.dp))

                // =====================================================
                // 2. Live High-Fidelity Interactive Preview
                // =====================================================
                CatWidgetLivePreview(
                    config = draftConfig,
                    albumAccentHex = albumAccentHex,
                    clockMillis = clockMillis,
                    currentSong = currentSong,
                    isPlaying = isPlaying,
                    progress = playbackProgress
                )

                Spacer(modifier = Modifier.height(18.dp))

                // =====================================================
                // 3. Widget Display Mode Selector (3 Modes)
                // =====================================================
                StudioSubHeader(
                    title = "Chế độ hiển thị Widget",
                    trailingText = draftConfig.displayMode.label,
                    accentColor = primaryColor
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WidgetDisplayMode.values().forEach { mode ->
                        val isSelected = draftConfig.displayMode == mode
                        val icon: ImageVector = when (mode) {
                            WidgetDisplayMode.MUSIC_CAT -> Icons.Default.MusicNote
                            WidgetDisplayMode.CLOCK_CALENDAR -> Icons.Default.CalendarMonth
                            WidgetDisplayMode.COMBINED -> Icons.Default.Dashboard
                        }
                        ModePillCard(
                            icon = icon,
                            title = mode.label,
                            subtitle = mode.subtitle,
                            selected = isSelected,
                            accentColor = primaryColor,
                            outlineColor = outlineColor,
                            onSurface = onSurface,
                            onSurfaceVariant = onSurfaceVariant,
                            onClick = {
                                draftConfig = draftConfig.copy(displayMode = mode)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // =====================================================
                // 4. 6 Premium Cat Theme Gallery (LazyRow)
                // =====================================================
                StudioSubHeader(
                    title = "Bộ sưu tập Mèo 3D (6 Chủ đề)",
                    trailingText = draftConfig.catTheme.displayName,
                    accentColor = primaryColor
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp)
                ) {
                    items(CatWidgetTheme.values().toList()) { theme ->
                        CatThemeGalleryCard(
                            theme = theme,
                            selected = draftConfig.catTheme == theme,
                            onClick = {
                                draftConfig = draftConfig.copy(
                                    catTheme = theme,
                                    borderColorHex = theme.defaultBorderHex,
                                    backgroundColorHex = theme.defaultBgHex,
                                    accentColorHex = theme.defaultBorderHex
                                )
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))
                HorizontalDivider(color = outlineColor)
                Spacer(modifier = Modifier.height(14.dp))

                // =====================================================
                // 5. All 10 Customization Controls
                // =====================================================

                // Control 1: Border Color Swatches
                val selectedBorderName = remember(draftConfig.borderColorHex) {
                    WidgetPreferences.BORDER_COLOR_OPTIONS
                        .firstOrNull { it.colorHex == draftConfig.borderColorHex }
                        ?.name ?: "Tùy chỉnh"
                }
                ColorSwatchRow(
                    label = "Màu viền (Border Color)",
                    selectedName = selectedBorderName,
                    options = WidgetPreferences.BORDER_COLOR_OPTIONS,
                    selectedColorHex = draftConfig.borderColorHex,
                    accentColor = primaryColor,
                    outlineColor = outlineColor,
                    onSelect = { option ->
                        draftConfig = draftConfig.copy(
                            borderColorHex = option.colorHex,
                            accentColorHex = option.colorHex
                        )
                    }
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Control 2: Background Color Swatches
                val selectedBgName = remember(draftConfig.backgroundColorHex) {
                    WidgetPreferences.BG_COLOR_OPTIONS
                        .firstOrNull { it.colorHex == draftConfig.backgroundColorHex }
                        ?.name ?: "Tùy chỉnh"
                }
                ColorSwatchRow(
                    label = "Màu nền (Background Color)",
                    selectedName = selectedBgName,
                    options = WidgetPreferences.BG_COLOR_OPTIONS,
                    selectedColorHex = draftConfig.backgroundColorHex,
                    accentColor = primaryColor,
                    outlineColor = outlineColor,
                    onSelect = { option ->
                        draftConfig = draftConfig.copy(backgroundColorHex = option.colorHex)
                    }
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Control 3: Neon Glow Switch
                StudioToggleRow(
                    title = "Hiệu ứng Neon Glow",
                    description = "Phát sáng viền & nút phát nhạc theo màu chủ đạo",
                    checked = draftConfig.neonGlowEnabled,
                    onCheckedChange = { enabled ->
                        draftConfig = draftConfig.copy(neonGlowEnabled = enabled)
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Control 4: Transparency Slider (0%..100%)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Độ trong suốt nền (Transparency)",
                        color = onSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${draftConfig.transparencyPercent}%",
                        color = primaryColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Slider(
                    value = draftConfig.transparencyPercent.toFloat(),
                    onValueChange = { pct ->
                        draftConfig = draftConfig.copy(
                            transparencyPercent = pct.toInt().coerceIn(0, 100)
                        )
                    },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = primaryColor,
                        activeTrackColor = primaryColor,
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                )

                // Control 5: Dynamic Album Color Switch
                StudioToggleRow(
                    title = "Màu động theo Album (Dynamic Album Color)",
                    description = "Tự động lấy tông màu chủ đạo từ ảnh bìa bài hát đang phát",
                    checked = draftConfig.dynamicAlbumColorEnabled,
                    onCheckedChange = { enabled ->
                        draftConfig = draftConfig.copy(dynamicAlbumColorEnabled = enabled)
                    }
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Control 6: Font Size Chips
                StudioSubHeader(
                    title = "Kích thước chữ (Font Size)",
                    trailingText = draftConfig.fontScale.label,
                    accentColor = primaryColor
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WidgetFontScale.values().forEach { scale ->
                        FilterChip(
                            selected = draftConfig.fontScale == scale,
                            onClick = {
                                draftConfig = draftConfig.copy(fontScale = scale)
                            },
                            label = {
                                Text(
                                    text = scale.label,
                                    fontSize = 12.sp,
                                    fontWeight = if (draftConfig.fontScale == scale) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = primaryColor.copy(alpha = 0.22f),
                                selectedLabelColor = primaryColor
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Control 7-9: Music Display Options (Mode 1 & Mode 3)
                val showMusicOptions = draftConfig.displayMode == WidgetDisplayMode.MUSIC_CAT ||
                    draftConfig.displayMode == WidgetDisplayMode.COMBINED

                AnimatedVisibility(
                    visible = showMusicOptions,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(
                            color = outlineColor,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                        StudioSubHeader(
                            title = "Tùy chọn hiển thị Nhạc",
                            trailingText = null,
                            accentColor = primaryColor
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        StudioToggleRow(
                            title = "Ảnh bìa Album",
                            description = "Hiển thị ảnh bìa bài hát trên Widget",
                            checked = draftConfig.showArtwork,
                            onCheckedChange = { enabled ->
                                draftConfig = draftConfig.copy(showArtwork = enabled)
                            }
                        )
                        HorizontalDivider(
                            color = outlineColor.copy(alpha = 0.5f),
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                        StudioToggleRow(
                            title = "Thanh tiến trình bài hát",
                            description = "Hiển thị tiến độ phát nhạc thực tế",
                            checked = draftConfig.showProgressBar,
                            onCheckedChange = { enabled ->
                                draftConfig = draftConfig.copy(showProgressBar = enabled)
                            }
                        )
                        HorizontalDivider(
                            color = outlineColor.copy(alpha = 0.5f),
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                        StudioToggleRow(
                            title = "Nút Yêu thích (Favorite)",
                            description = "Hiển thị nút trái tim yêu thích bài hát ngay trên Widget",
                            checked = draftConfig.showFavoriteButton,
                            onCheckedChange = { enabled ->
                                draftConfig = draftConfig.copy(showFavoriteButton = enabled)
                            }
                        )
                    }
                }

                // Control 10: Clock & Vietnamese Lunar Calendar Options (Mode 2 & Mode 3)
                val showClockCalendarOptions = draftConfig.displayMode == WidgetDisplayMode.CLOCK_CALENDAR ||
                    draftConfig.displayMode == WidgetDisplayMode.COMBINED

                AnimatedVisibility(
                    visible = showClockCalendarOptions,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(
                            color = outlineColor,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                        StudioSubHeader(
                            title = "Tùy chọn Đồng hồ & Lịch Âm Việt Nam",
                            trailingText = "UTC+7",
                            accentColor = primaryColor
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        StudioToggleRow(
                            title = "Đồng hồ số",
                            description = "Hiển thị đồng hồ thời gian thực trên Widget",
                            checked = draftConfig.showClock,
                            onCheckedChange = { enabled ->
                                draftConfig = draftConfig.copy(showClock = enabled)
                            }
                        )
                        HorizontalDivider(
                            color = outlineColor.copy(alpha = 0.5f),
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                        StudioToggleRow(
                            title = "Định dạng 24 giờ (12h / 24h)",
                            description = if (draftConfig.use24HourFormat) "Đang hiển thị 24:00" else "Đang hiển thị 12h AM/PM",
                            checked = draftConfig.use24HourFormat,
                            onCheckedChange = { enabled ->
                                draftConfig = draftConfig.copy(use24HourFormat = enabled)
                            }
                        )
                        HorizontalDivider(
                            color = outlineColor.copy(alpha = 0.5f),
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                        StudioToggleRow(
                            title = "Lịch Dương",
                            description = "Hiển thị Thứ, Ngày/Tháng/Năm dương lịch tiếng Việt",
                            checked = draftConfig.showGregorianDate,
                            onCheckedChange = { enabled ->
                                draftConfig = draftConfig.copy(showGregorianDate = enabled)
                            }
                        )
                        HorizontalDivider(
                            color = outlineColor.copy(alpha = 0.5f),
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                        StudioToggleRow(
                            title = "Lịch Âm Việt Nam",
                            description = "Tính toán thiên văn chính xác (có tháng nhuận)",
                            checked = draftConfig.showLunarDate,
                            onCheckedChange = { enabled ->
                                draftConfig = draftConfig.copy(showLunarDate = enabled)
                            }
                        )
                        HorizontalDivider(
                            color = outlineColor.copy(alpha = 0.5f),
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                        StudioToggleRow(
                            title = "Can Chi (Ngày / Tháng / Năm)",
                            description = "Hiển thị Can Chi đầy đủ theo lịch âm Việt Nam",
                            checked = draftConfig.showCanChi,
                            onCheckedChange = { enabled ->
                                draftConfig = draftConfig.copy(showCanChi = enabled)
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // =====================================================
                // 6. Prominent Glowing APPLY WIDGET Button
                // =====================================================
                val targetLabel = remember(selectedWidgetId, placedIds) {
                    if (selectedWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
                        if (placedIds.isEmpty()) "Lưu cấu hình mặc định" else "Áp dụng cho Tất cả Widget (${placedIds.size})"
                    } else {
                        val idx = placedIds.indexOf(selectedWidgetId)
                        if (idx >= 0) "Áp dụng riêng cho Widget #${idx + 1}" else "Áp dụng cho Widget đã chọn"
                    }
                }

                ApplyWidgetGlowButton(
                    accentColor = effectiveAccentColor,
                    primaryFallback = primaryColor,
                    targetLabel = targetLabel,
                    hasUnsavedChanges = hasUnsavedChanges,
                    onClick = {
                        WidgetPreferences.saveConfigForWidget(
                            context = context,
                            appWidgetId = selectedWidgetId,
                            config = draftConfig,
                            notifyWidget = true
                        )
                        XperiaMusicWidgetReceiver.requestUpdate(context)
                        val refreshedIds = WidgetPreferences.getPlacedWidgetIds(context)
                        placedIds = refreshedIds
                        savedBaseline = draftConfig

                        val toastMessage = if (refreshedIds.isEmpty()) {
                            "Đã lưu cấu hình — Ghim Meo Music Smart Widget ra màn hình chính để sử dụng"
                        } else {
                            "Đã áp dụng ${draftConfig.catTheme.displayName} cho Widget!"
                        }
                        Toast.makeText(context, toastMessage, Toast.LENGTH_LONG).show()
                    }
                )
            }
        }
    }
}

@Composable
private fun WidgetInstanceSelector(
    placedIds: IntArray,
    selectedWidgetId: Int,
    primaryColor: Color,
    onSurfaceVariant: Color,
    outlineColor: Color,
    onSelectWidget: (Int) -> Unit
) {
    if (placedIds.isEmpty()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                .border(1.dp, outlineColor, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = primaryColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Tùy chỉnh kiểu Mèo 3D bên dưới, nhấn APPLY WIDGET rồi ghim Meo Music Widget ra màn hình chính.",
                color = onSurfaceVariant,
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
        }
    } else {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Chọn Widget cần tùy biến (${placedIds.size} đang ghim)",
                color = onSurfaceVariant,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID,
                    onClick = { onSelectWidget(AppWidgetManager.INVALID_APPWIDGET_ID) },
                    label = {
                        Text(
                            text = "Tất cả Widget",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = primaryColor.copy(alpha = 0.22f),
                        selectedLabelColor = primaryColor
                    )
                )

                placedIds.forEachIndexed { index, appWidgetId ->
                    FilterChip(
                        selected = selectedWidgetId == appWidgetId,
                        onClick = { onSelectWidget(appWidgetId) },
                        label = {
                            Text(
                                text = "Widget #${index + 1}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = primaryColor.copy(alpha = 0.22f),
                            selectedLabelColor = primaryColor
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun CatWidgetLivePreview(
    config: WidgetConfig,
    albumAccentHex: Long,
    clockMillis: Long,
    currentSong: Song?,
    isPlaying: Boolean,
    progress: Float
) {
    val activeAlbumAccent = if (config.dynamicAlbumColorEnabled) albumAccentHex else 0L

    val frameBitmap = remember(config, activeAlbumAccent) {
        CatWidgetRenderer.renderFrameBitmap(
            config = config,
            widthPx = 640,
            heightPx = 260,
            albumAccentHex = activeAlbumAccent
        )
    }

    val playButtonBitmap = remember(config) {
        CatWidgetRenderer.renderPlayButtonBitmap(config = config, sizePx = 112)
    }

    val calendar = remember(clockMillis) {
        Calendar.getInstance().apply { timeInMillis = clockMillis }
    }
    val lunarDate = remember(clockMillis) { VietnameseLunarCalendar.today() }
    val gregorianText = remember(clockMillis) {
        VietnameseLunarCalendar.formatGregorianVietnamese(calendar)
    }
    val lunarText = remember(clockMillis) {
        VietnameseLunarCalendar.formatLunarShort(lunarDate)
    }
    val canChiText = remember(clockMillis) {
        VietnameseLunarCalendar.formatCanChi(lunarDate)
    }
    val timeText = remember(clockMillis, config.use24HourFormat) {
        val pattern = if (config.use24HourFormat) "HH:mm" else "hh:mm a"
        SimpleDateFormat(pattern, Locale.getDefault()).format(Date(clockMillis))
    }

    val effectiveAccent = remember(config, activeAlbumAccent) {
        if (activeAlbumAccent != 0L) activeAlbumAccent.toOpaqueColor()
        else config.borderColorHex.toOpaqueColor()
    }

    val isLightBg = remember(config.backgroundColorHex, config.transparencyPercent, config.catTheme) {
        !config.catTheme.isWooden &&
            config.transparencyPercent < 55 &&
            isLightHex(config.backgroundColorHex)
    }

    val primaryTextColor = if (isLightBg) Color(0xFF14181F) else Color(0xFFF9FAFB)
    val secondaryTextColor = if (isLightBg) Color(0xFF475569) else Color(0xFFCBD5E1)
    val fontScale = config.fontScale.scale

    val frameHeight = when (config.displayMode) {
        WidgetDisplayMode.COMBINED -> 178.dp
        WidgetDisplayMode.CLOCK_CALENDAR -> 146.dp
        WidgetDisplayMode.MUSIC_CAT -> 148.dp
    }

    // Lush dark-forest gradient wallpaper backdrop so Neon Glow & Transparency look realistic
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF071612),
                        Color(0xFF0E2620),
                        Color(0xFF132F2A),
                        Color(0xFF091721)
                    )
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(22.dp))
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        // Soft forest bokeh ambient glow behind widget
        Canvas(modifier = Modifier.matchParentSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF2DD4BF).copy(alpha = 0.15f), Color.Transparent),
                    center = Offset(size.width * 0.18f, size.height * 0.22f),
                    radius = size.width * 0.42f
                ),
                center = Offset(size.width * 0.18f, size.height * 0.22f),
                radius = size.width * 0.42f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(effectiveAccent.copy(alpha = if (config.neonGlowEnabled) 0.20f else 0.08f), Color.Transparent),
                    center = Offset(size.width * 0.82f, size.height * 0.78f),
                    radius = size.width * 0.48f
                ),
                center = Offset(size.width * 0.82f, size.height * 0.78f),
                radius = size.width * 0.48f
            )
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            // Subtle preview top badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "LIVE PREVIEW • ${config.catTheme.displayName.uppercase(Locale.getDefault())}",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (config.neonGlowEnabled) {
                    Text(
                        text = "NEON GLOW",
                        color = effectiveAccent,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.6.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Widget Container with Top Headroom for 3D Cat perched on frame border
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
            ) {
                // Actual rendered widget frame bitmap
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 28.dp)
                        .height(frameHeight)
                ) {
                    Image(
                        bitmap = frameBitmap.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize()
                    )

                    // Inner Widget Content matching selected DisplayMode
                    when (config.displayMode) {
                        WidgetDisplayMode.MUSIC_CAT -> {
                            MusicCatPreviewContent(
                                config = config,
                                currentSong = currentSong,
                                isPlaying = isPlaying,
                                progress = progress,
                                playButtonBitmap = playButtonBitmap,
                                primaryTextColor = primaryTextColor,
                                secondaryTextColor = secondaryTextColor,
                                accentColor = effectiveAccent,
                                fontScale = fontScale,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 14.dp)
                            )
                        }

                        WidgetDisplayMode.CLOCK_CALENDAR -> {
                            ClockCalendarPreviewContent(
                                config = config,
                                timeText = timeText,
                                gregorianText = gregorianText,
                                lunarText = lunarText,
                                canChiText = canChiText,
                                primaryTextColor = primaryTextColor,
                                secondaryTextColor = secondaryTextColor,
                                accentColor = effectiveAccent,
                                fontScale = fontScale,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 14.dp)
                            )
                        }

                        WidgetDisplayMode.COMBINED -> {
                            CombinedPreviewContent(
                                config = config,
                                timeText = timeText,
                                gregorianText = gregorianText,
                                lunarText = lunarText,
                                canChiText = canChiText,
                                currentSong = currentSong,
                                isPlaying = isPlaying,
                                progress = progress,
                                playButtonBitmap = playButtonBitmap,
                                primaryTextColor = primaryTextColor,
                                secondaryTextColor = secondaryTextColor,
                                accentColor = effectiveAccent,
                                fontScale = fontScale,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 12.dp)
                            )
                        }
                    }
                }

                // Transparent 3D Cat overlay perched right on top of the frame border
                val catAlignment = when (config.catTheme) {
                    CatWidgetTheme.PEEKING_CAT,
                    CatWidgetTheme.SLEEPY_CAT -> Alignment.TopCenter
                    else -> Alignment.TopEnd
                }
                val catOffsetX = when (config.catTheme) {
                    CatWidgetTheme.PEEKING_CAT,
                    CatWidgetTheme.SLEEPY_CAT -> 0.dp
                    CatWidgetTheme.CAT_EARS_PLAYER -> (-14).dp
                    else -> (-10).dp
                }
                val catHeight = when (config.catTheme) {
                    CatWidgetTheme.CAT_EARS_PLAYER -> 52.dp
                    CatWidgetTheme.PEEKING_CAT -> 56.dp
                    else -> 62.dp
                }

                Image(
                    painter = painterResource(id = config.catTheme.catDrawableRes),
                    contentDescription = config.catTheme.displayName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .align(catAlignment)
                        .offset(x = catOffsetX, y = (-2).dp)
                        .height(catHeight)
                )
            }
        }
    }
}

@Composable
private fun MusicCatPreviewContent(
    config: WidgetConfig,
    currentSong: Song?,
    isPlaying: Boolean,
    progress: Float,
    playButtonBitmap: android.graphics.Bitmap,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    accentColor: Color,
    fontScale: Float,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (config.showArtwork) {
                PreviewAlbumArtwork(
                    artworkUri = currentSong?.artworkUri,
                    accentColor = accentColor,
                    sizeDp = 50
                )
                Spacer(modifier = Modifier.width(11.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = currentSong?.title?.takeIf { it.isNotBlank() } ?: "Chạm để nghe nhạc",
                        color = primaryTextColor,
                        fontSize = (13.5f * fontScale).sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (config.catTheme.hasPawDecor) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.Pets,
                            contentDescription = null,
                            tint = accentColor.copy(alpha = 0.85f),
                            modifier = Modifier.size(12.dp)
                        )
                    } else if (config.catTheme.hasEqDecor) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = null,
                            tint = accentColor.copy(alpha = 0.85f),
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = currentSong?.artist?.takeIf { it.isNotBlank() } ?: "Meo Music Offline",
                    color = secondaryTextColor,
                    fontSize = (10.5f * fontScale).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (config.showFavoriteButton) {
                Spacer(modifier = Modifier.width(6.dp))
                val isFav = currentSong?.isFavorite == true
                Icon(
                    imageVector = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = "Yêu thích",
                    tint = if (isFav) Color(0xFFFF5C8A) else secondaryTextColor,
                    modifier = Modifier.size(19.dp)
                )
            }
        }

        if (config.showProgressBar) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = accentColor,
                trackColor = primaryTextColor.copy(alpha = 0.16f)
            )
        }

        // Playback Controls Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.SkipPrevious,
                contentDescription = null,
                tint = primaryTextColor.copy(alpha = 0.85f),
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(18.dp))
            Box(
                modifier = Modifier.size(36.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = playButtonBitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
                Icon(
                    imageVector = if (isPlaying && currentSong != null) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(modifier = Modifier.width(18.dp))
            Icon(
                imageVector = Icons.Default.SkipNext,
                contentDescription = null,
                tint = primaryTextColor.copy(alpha = 0.85f),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun ClockCalendarPreviewContent(
    config: WidgetConfig,
    timeText: String,
    gregorianText: String,
    lunarText: String,
    canChiText: String,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    accentColor: Color,
    fontScale: Float,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start
    ) {
        if (config.showClock) {
            Text(
                text = timeText,
                color = primaryTextColor,
                fontSize = (28f * fontScale).sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1
            )
        }
        if (config.showGregorianDate) {
            Text(
                text = gregorianText,
                color = secondaryTextColor,
                fontSize = (11.5f * fontScale).sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (config.showLunarDate) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = lunarText,
                color = accentColor,
                fontSize = (11.5f * fontScale).sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (config.showCanChi) {
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = canChiText,
                color = secondaryTextColor.copy(alpha = 0.88f),
                fontSize = (9.5f * fontScale).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CombinedPreviewContent(
    config: WidgetConfig,
    timeText: String,
    gregorianText: String,
    lunarText: String,
    canChiText: String,
    currentSong: Song?,
    isPlaying: Boolean,
    progress: Float,
    playButtonBitmap: android.graphics.Bitmap,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    accentColor: Color,
    fontScale: Float,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top Clock + Calendar strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (config.showClock) {
                Text(
                    text = timeText,
                    color = primaryTextColor,
                    fontSize = (20f * fontScale).sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.width(10.dp))
            }

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = if (config.showClock) Alignment.End else Alignment.Start
            ) {
                if (config.showGregorianDate) {
                    Text(
                        text = gregorianText,
                        color = secondaryTextColor,
                        fontSize = (9.5f * fontScale).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (config.showLunarDate) {
                    Text(
                        text = lunarText,
                        color = accentColor,
                        fontSize = (9.5f * fontScale).sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (config.showCanChi) {
                    Text(
                        text = canChiText,
                        color = secondaryTextColor.copy(alpha = 0.85f),
                        fontSize = (8.5f * fontScale).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        HorizontalDivider(
            color = accentColor.copy(alpha = 0.28f),
            modifier = Modifier.padding(vertical = 4.dp)
        )

        // Bottom Music strip
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (config.showArtwork) {
                    PreviewAlbumArtwork(
                        artworkUri = currentSong?.artworkUri,
                        accentColor = accentColor,
                        sizeDp = 38
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentSong?.title?.takeIf { it.isNotBlank() } ?: "Chạm để nghe nhạc",
                        color = primaryTextColor,
                        fontSize = (11.5f * fontScale).sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = currentSong?.artist?.takeIf { it.isNotBlank() } ?: "Meo Music Offline",
                        color = secondaryTextColor,
                        fontSize = (9.5f * fontScale).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (config.showFavoriteButton) {
                    val isFav = currentSong?.isFavorite == true
                    Icon(
                        imageVector = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = null,
                        tint = if (isFav) Color(0xFFFF5C8A) else secondaryTextColor,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(16.dp)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipPrevious,
                        contentDescription = null,
                        tint = primaryTextColor.copy(alpha = 0.85f),
                        modifier = Modifier.size(17.dp)
                    )
                    Box(
                        modifier = Modifier.size(28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = playButtonBitmap.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                        Icon(
                            imageVector = if (isPlaying && currentSong != null) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = null,
                        tint = primaryTextColor.copy(alpha = 0.85f),
                        modifier = Modifier.size(17.dp)
                    )
                }
            }

            if (config.showProgressBar) {
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = accentColor,
                    trackColor = primaryTextColor.copy(alpha = 0.16f)
                )
            }
        }
    }
}

@Composable
private fun PreviewAlbumArtwork(
    artworkUri: String?,
    accentColor: Color,
    sizeDp: Int
) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(accentColor.copy(alpha = 0.22f))
            .border(1.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.MusicNote,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size((sizeDp * 0.48f).dp)
        )
        if (!artworkUri.isNullOrBlank()) {
            AsyncImage(
                model = artworkUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun ModePillCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    accentColor: Color,
    outlineColor: Color,
    onSurface: Color,
    onSurfaceVariant: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (selected) accentColor.copy(alpha = 0.16f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            )
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) accentColor else outlineColor,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) accentColor else onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = title,
            color = if (selected) accentColor else onSurface,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = subtitle,
            color = onSurfaceVariant,
            fontSize = 9.5.sp,
            textAlign = TextAlign.Center,
            lineHeight = 12.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CatThemeGalleryCard(
    theme: CatWidgetTheme,
    selected: Boolean,
    onClick: () -> Unit
) {
    val borderAccent = theme.defaultBorderHex.toOpaqueColor()
    val bgTint = theme.defaultBgHex.toOpaqueColor()

    Box(
        modifier = Modifier
            .width(122.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        bgTint.copy(alpha = 0.85f),
                        Color(0xFF10131A).copy(alpha = 0.92f)
                    )
                )
            )
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) borderAccent else borderAccent.copy(alpha = 0.35f),
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
            .padding(10.dp)
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(borderAccent),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Đang chọn",
                    tint = if (isLightHex(theme.defaultBorderHex)) Color.Black else Color.White,
                    modifier = Modifier.size(13.dp)
                )
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(id = theme.catDrawableRes),
                contentDescription = theme.displayName,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(64.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = theme.displayName,
                color = Color.White,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = theme.subtitle,
                color = Color(0xFFCBD5E1),
                fontSize = 9.5.sp,
                textAlign = TextAlign.Center,
                lineHeight = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ColorSwatchRow(
    label: String,
    selectedName: String,
    options: List<WidgetAccentOption>,
    selectedColorHex: Long,
    accentColor: Color,
    outlineColor: Color,
    onSelect: (WidgetAccentOption) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        StudioSubHeader(
            title = label,
            trailingText = selectedName,
            accentColor = accentColor
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            options.forEach { option ->
                val swatchColor = option.colorHex.toOpaqueColor()
                val isSelected = option.colorHex == selectedColorHex
                val checkTint = if (isLightHex(option.colorHex)) Color.Black else Color.White

                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(swatchColor)
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) Color.White else outlineColor,
                            shape = CircleShape
                        )
                        .clickable { onSelect(option) },
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = option.name,
                            tint = checkTint,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ApplyWidgetGlowButton(
    accentColor: Color,
    primaryFallback: Color,
    targetLabel: String,
    hasUnsavedChanges: Boolean,
    onClick: () -> Unit
) {
    val buttonStart = accentColor
    val buttonEnd = primaryFallback
    val textColor = if (isLightColor(buttonStart)) Color(0xFF0D1117) else Color.White

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 14.dp,
                    shape = RoundedCornerShape(14.dp),
                    ambientColor = buttonStart.copy(alpha = 0.7f),
                    spotColor = buttonStart.copy(alpha = 0.85f)
                )
                .clip(RoundedCornerShape(14.dp))
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(buttonStart, buttonEnd)
                    )
                )
                .border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(14.dp)
                )
                .clickable(onClick = onClick)
                .padding(vertical = 14.dp, horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = textColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "APPLY WIDGET",
                    color = textColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.1.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (hasUnsavedChanges) "$targetLabel • Có thay đổi chưa áp dụng" else targetLabel,
            color = if (hasUnsavedChanges) primaryFallback else MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 10.5.sp,
            fontWeight = if (hasUnsavedChanges) FontWeight.SemiBold else FontWeight.Normal,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun StudioSubHeader(
    title: String,
    trailingText: String?,
    accentColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        if (!trailingText.isNullOrBlank()) {
            Text(
                text = trailingText,
                color = accentColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StudioToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        )
    }
}

private fun Long.toOpaqueColor(): Color = Color(this or 0xFF000000L)

private fun isLightHex(colorHex: Long): Boolean {
    val r = ((colorHex shr 16) and 0xFFL).toInt()
    val g = ((colorHex shr 8) and 0xFFL).toInt()
    val b = (colorHex and 0xFFL).toInt()
    val luminance = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
    return luminance > 0.62
}

private fun isLightColor(color: Color): Boolean {
    val luminance = 0.299 * color.red + 0.587 * color.green + 0.114 * color.blue
    return luminance > 0.62
}

private fun extractDominantColorHex(context: Context, uriString: String): Long {
    return runCatching {
        val uri = Uri.parse(uriString)
        val isFilePath = uri.scheme.isNullOrBlank()
        val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
        val bitmap = if (isFilePath) {
            val file = File(uriString)
            if (!file.exists()) return@runCatching 0L
            BitmapFactory.decodeFile(file.absolutePath, opts)
        } else {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
        } ?: return@runCatching 0L

        try {
            val palette = Palette.from(bitmap).generate()
            val rgb = palette.vibrantSwatch?.rgb
                ?: palette.lightVibrantSwatch?.rgb
                ?: palette.dominantSwatch?.rgb
                ?: return@runCatching 0L
            (rgb.toLong() and 0xFFFFFFFFL) or 0xFF000000L
        } finally {
            bitmap.recycle()
        }
    }.getOrDefault(0L)
}
