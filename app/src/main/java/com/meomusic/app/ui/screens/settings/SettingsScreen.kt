package com.meomusic.app.ui.screens.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meomusic.app.BuildConfig
import com.meomusic.app.data.model.Song
import com.meomusic.app.data.preferences.UserSettings
import com.meomusic.app.playback.AppThemeMode
import com.meomusic.app.playback.MusicPlayerController
import com.meomusic.app.ui.components.GlassCard
import com.meomusic.app.ui.components.MascotSunnyCat
import com.meomusic.app.update.UpdateStatus
import com.meomusic.app.widget.VietnameseLunarCalendar
import com.meomusic.app.widget.WidgetConfig
import com.meomusic.app.widget.WidgetFontScale
import com.meomusic.app.widget.WidgetPreferences
import com.meomusic.app.widget.WidgetStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    playerController: MusicPlayerController? = null,
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val currentTheme by (playerController?.themeMode ?: remember { MutableStateFlow(AppThemeMode.SIGNATURE_WM1ZM2) }).collectAsState()
    val currentSong by (playerController?.currentSong ?: remember { MutableStateFlow<Song?>(null) }).collectAsState()
    val sleepTimerSecs by (playerController?.sleepTimerRemainingSeconds ?: remember { MutableStateFlow<Long?>(null) }).collectAsState()
    val isSleepFade by (playerController?.isSleepFadeEnabled ?: remember { MutableStateFlow(true) }).collectAsState()
    val showLockScreenArtwork by (playerController?.showLockScreenArtwork ?: remember { MutableStateFlow(true) }).collectAsState()
    val userSettings by (playerController?.preferences?.settingsFlow ?: remember { flowOf(UserSettings()) }).collectAsState(initial = UserSettings())
    val updateStatus by (playerController?.updateManager?.status ?: remember { MutableStateFlow<UpdateStatus>(UpdateStatus.Idle) }).collectAsState()
    val widgetConfig by remember(context) { WidgetPreferences.observeConfig(context) }.collectAsState()

    var showManifestUrlDialog by remember { mutableStateOf(false) }
    var manifestUrlInput by remember { mutableStateOf("") }
    var showAddExcludedFolderDialog by remember { mutableStateOf(false) }
    var excludedFolderInput by remember { mutableStateOf("") }
    var isScanningLibrary by remember { mutableStateOf(false) }
    var isBackupBusy by remember { mutableStateOf(false) }

    // Live clock tick for Smart Widget preview
    var clockMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            clockMillis = System.currentTimeMillis()
            delay(30_000L)
        }
    }

    val lastUpdateCheckMs = remember(updateStatus, userSettings.lastUpdateCheckMs) {
        maxOf(
            playerController?.updateManager?.getLastUpdateCheckMs() ?: 0L,
            userSettings.lastUpdateCheckMs
        )
    }

    // Real JSON Backup Export (SAF CreateDocument)
    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null || playerController == null) return@rememberLauncherForActivityResult
        scope.launch {
            isBackupBusy = true
            val result = runCatching {
                val json = playerController.exportBackupJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } ?: error("Không thể mở tệp để ghi dữ liệu")
                }
            }
            isBackupBusy = false
            if (result.isSuccess) {
                Toast.makeText(context, "Đã xuất bản sao lưu JSON thành công!", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(
                    context,
                    "Xuất sao lưu thất bại: ${result.exceptionOrNull()?.localizedMessage ?: "Lỗi ghi tệp"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // Real JSON Backup Import (SAF OpenDocument)
    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null || playerController == null) return@rememberLauncherForActivityResult
        scope.launch {
            isBackupBusy = true
            val jsonResult = runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                        it.readText()
                    } ?: error("Không thể đọc tệp JSON")
                }
            }
            if (jsonResult.isFailure) {
                isBackupBusy = false
                Toast.makeText(
                    context,
                    "Không đọc được tệp: ${jsonResult.exceptionOrNull()?.localizedMessage ?: "Lỗi"}",
                    Toast.LENGTH_LONG
                ).show()
                return@launch
            }
            val restoreRes = playerController.importBackupJson(jsonResult.getOrThrow())
            isBackupBusy = false
            restoreRes.onSuccess { res ->
                Toast.makeText(
                    context,
                    "Khôi phục xong: ${res.playlistsRestored} playlist, ${res.favoritesRestored} yêu thích, ${res.historyRestored} lịch sử, ${res.eqPresetsRestored} EQ",
                    Toast.LENGTH_LONG
                ).show()
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    "Khôi phục thất bại: ${err.localizedMessage ?: "JSON không hợp lệ"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.surface
    val outlineColor = MaterialTheme.colorScheme.outline
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(top = 12.dp, bottom = 110.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Cài đặt & Cá nhân hóa",
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Meo Music v${BuildConfig.VERSION_NAME} • Offline Audiophile",
                        color = primaryColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                MascotSunnyCat(size = 36.dp)
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        // ==========================================
        // 1. Signature & Themes
        // ==========================================
        item {
            SectionHeader(title = "Giao diện Signature & Chủ đề")
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                backgroundColor = surfaceColor,
                borderColor = outlineColor
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AppThemeMode.values().forEach { mode ->
                        val isSelected = currentTheme == mode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                                .border(
                                    1.dp,
                                    if (isSelected) primaryColor else outlineColor,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { playerController?.setThemeMode(mode) }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = { playerController?.setThemeMode(mode) },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = primaryColor,
                                    unselectedColor = onSurfaceVariant
                                )
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mode.displayName,
                                    color = onSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = mode.description,
                                    color = onSurfaceVariant,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(22.dp))
        }

        // ==========================================
        // 2. Native Lock Screen & Android Notification
        // ==========================================
        item {
            SectionHeader(title = "Màn hình khóa & Thông báo Android")
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                backgroundColor = surfaceColor,
                borderColor = outlineColor
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Tích hợp gốc Android Media3 MediaSession & MediaStyle",
                        color = onSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Meo Music đồng bộ trực tiếp với trình điều khiển hệ thống Android trên Màn hình khóa, Bluetooth và Always-On Display được nhà sản xuất hỗ trợ — không dùng lớp phủ giả lập hay giữ sáng màn hình gây hao pin.",
                        color = onSurfaceVariant,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )

                    HorizontalDivider(color = outlineColor, modifier = Modifier.padding(vertical = 12.dp))

                    SettingToggleRow(
                        title = "Hiển thị ảnh bìa Album trên màn hình khóa",
                        desc = "Gửi ảnh bìa bài hát vào MediaSession và thông báo hệ thống",
                        checked = showLockScreenArtwork,
                        onCheckedChange = { playerController?.setShowLockScreenArtwork(it) }
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedButton(
                        onClick = {
                            val opened = runCatching {
                                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                }
                                context.startActivity(intent)
                            }.isSuccess
                            if (!opened) {
                                runCatching {
                                    val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                        data = Uri.fromParts("package", context.packageName, null)
                                    }
                                    context.startActivity(fallback)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Notifications, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Mở cài đặt thông báo hệ thống", fontSize = 13.sp)
                    }
                }
            }
            Spacer(modifier = Modifier.height(22.dp))
        }

        // ==========================================
        // 3. Smart Widget (Clock + Solar/Lunar Calendar + Music)
        // ==========================================
        item {
            SectionHeader(title = "Smart Widget (Đồng hồ • Lịch Âm/Dương • Nhạc)")
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                backgroundColor = surfaceColor,
                borderColor = outlineColor
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    // Live Mini-Preview Card
                    SmartWidgetMiniPreview(
                        config = widgetConfig,
                        clockMillis = clockMillis,
                        trackTitle = currentSong?.title,
                        trackArtist = currentSong?.artist
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Style Selector
                    Text(text = "Phong cách Widget", color = onSurfaceVariant, fontSize = 12.sp)
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        WidgetStyle.values().forEach { style ->
                            FilterChip(
                                selected = widgetConfig.style == style,
                                onClick = {
                                    WidgetPreferences.updateConfig(context) { it.copy(style = style) }
                                },
                                label = { Text(style.label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = primaryColor.copy(alpha = 0.22f),
                                    selectedLabelColor = primaryColor
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Accent Color Swatches
                    Text(text = "Màu nhấn (Accent)", color = onSurfaceVariant, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WidgetPreferences.ACCENT_OPTIONS.forEach { option ->
                            val swatchColor = Color(option.colorHex)
                            val selected = widgetConfig.accentColorHex == option.colorHex
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) Color.White else outlineColor,
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        WidgetPreferences.updateConfig(context) {
                                            it.copy(accentColorHex = option.colorHex)
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = option.name,
                                        tint = Color.Black,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Transparency Slider (0% - 100%)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = "Độ trong suốt nền", color = onSurfaceVariant, fontSize = 12.sp)
                        Text(
                            text = "${widgetConfig.transparencyPercent}%",
                            color = primaryColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    Slider(
                        value = widgetConfig.transparencyPercent.toFloat(),
                        onValueChange = { pct ->
                            WidgetPreferences.updateConfig(context) {
                                it.copy(transparencyPercent = pct.toInt().coerceIn(0, 100))
                            }
                        },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = primaryColor,
                            activeTrackColor = primaryColor,
                            inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    )

                    // Font Scale Chips
                    Text(text = "Cỡ chữ Widget", color = onSurfaceVariant, fontSize = 12.sp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WidgetFontScale.values().forEach { scale ->
                            FilterChip(
                                selected = widgetConfig.fontScale == scale,
                                onClick = {
                                    WidgetPreferences.updateConfig(context) { it.copy(fontScale = scale) }
                                },
                                label = { Text(scale.label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = primaryColor.copy(alpha = 0.22f),
                                    selectedLabelColor = primaryColor
                                )
                            )
                        }
                    }

                    HorizontalDivider(color = outlineColor, modifier = Modifier.padding(vertical = 8.dp))

                    SettingToggleRow(
                        title = "Đồng hồ số",
                        desc = "Hiển thị đồng hồ thời gian thực trên Widget",
                        checked = widgetConfig.showClock,
                        onCheckedChange = { enabled ->
                            WidgetPreferences.updateConfig(context) { it.copy(showClock = enabled) }
                        }
                    )
                    HorizontalDivider(color = outlineColor, modifier = Modifier.padding(vertical = 6.dp))
                    SettingToggleRow(
                        title = "Định dạng 24 giờ (12h / 24h)",
                        desc = if (widgetConfig.use24HourFormat) "Đang dùng 24:00" else "Đang dùng 12h AM/PM",
                        checked = widgetConfig.use24HourFormat,
                        onCheckedChange = { use24 ->
                            WidgetPreferences.updateConfig(context) { it.copy(use24HourFormat = use24) }
                        }
                    )
                    HorizontalDivider(color = outlineColor, modifier = Modifier.padding(vertical = 6.dp))
                    SettingToggleRow(
                        title = "Lịch dương",
                        desc = "Hiển thị Thứ, Ngày/Tháng/Năm dương lịch",
                        checked = widgetConfig.showGregorianDate,
                        onCheckedChange = { enabled ->
                            WidgetPreferences.updateConfig(context) { it.copy(showGregorianDate = enabled) }
                        }
                    )
                    HorizontalDivider(color = outlineColor, modifier = Modifier.padding(vertical = 6.dp))
                    SettingToggleRow(
                        title = "Lịch âm Việt Nam",
                        desc = "Tính toán thiên văn chính xác (múi giờ UTC+7, có tháng nhuận)",
                        checked = widgetConfig.showLunarDate,
                        onCheckedChange = { enabled ->
                            WidgetPreferences.updateConfig(context) { it.copy(showLunarDate = enabled) }
                        }
                    )
                    HorizontalDivider(color = outlineColor, modifier = Modifier.padding(vertical = 6.dp))
                    SettingToggleRow(
                        title = "Can Chi (Ngày / Tháng / Năm)",
                        desc = "Hiển thị thông tin Can Chi theo lịch âm Việt Nam",
                        checked = widgetConfig.showCanChi,
                        onCheckedChange = { enabled ->
                            WidgetPreferences.updateConfig(context) { it.copy(showCanChi = enabled) }
                        }
                    )
                    HorizontalDivider(color = outlineColor, modifier = Modifier.padding(vertical = 6.dp))
                    SettingToggleRow(
                        title = "Ảnh bìa Album",
                        desc = "Hiển thị ảnh bìa bài hát đang phát trên Widget",
                        checked = widgetConfig.showArtwork,
                        onCheckedChange = { enabled ->
                            WidgetPreferences.updateConfig(context) { it.copy(showArtwork = enabled) }
                        }
                    )
                }
            }
            Spacer(modifier = Modifier.height(22.dp))
        }

        // ==========================================
        // 4. App Update (GitHub Releases)
        // ==========================================
        item {
            SectionHeader(title = "Cập nhật ứng dụng (GitHub Releases)")
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                backgroundColor = surfaceColor,
                borderColor = outlineColor
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    val latestVersionLabel = when (val st = updateStatus) {
                        is UpdateStatus.UpdateAvailable -> "v${st.manifest.versionName} (code ${st.manifest.versionCode})"
                        is UpdateStatus.Downloading -> "v${st.manifest.versionName} (code ${st.manifest.versionCode})"
                        is UpdateStatus.Verifying -> "v${st.manifest.versionName} (code ${st.manifest.versionCode})"
                        is UpdateStatus.ReadyToInstall -> "v${st.manifest.versionName} (code ${st.manifest.versionCode})"
                        is UpdateStatus.UpToDate -> "v${st.currentVersionName} (Mới nhất)"
                        else -> "—"
                    }

                    InfoKeyValueRow(
                        label = "Phiên bản hiện tại",
                        value = "v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})"
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    InfoKeyValueRow(
                        label = "Phiên bản mới nhất",
                        value = latestVersionLabel
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    InfoKeyValueRow(
                        label = "Kiểm tra lần cuối",
                        value = formatTimestamp(lastUpdateCheckMs)
                    )

                    HorizontalDivider(color = outlineColor, modifier = Modifier.padding(vertical = 12.dp))

                    // Status Display per UpdateStatus sealed branch
                    when (val st = updateStatus) {
                        is UpdateStatus.Idle -> {
                            Text(
                                text = "Trạng thái: Sẵn sàng kiểm tra bản cập nhật mới từ GitHub Releases.",
                                color = onSurfaceVariant,
                                fontSize = 12.sp
                            )
                        }

                        is UpdateStatus.Checking -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = primaryColor,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Đang kiểm tra bản cập nhật...",
                                    color = onSurface,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        is UpdateStatus.UpToDate -> {
                            Text(
                                text = "Bạn đang sử dụng phiên bản mới nhất (v${st.currentVersionName}).",
                                color = Color(0xFF34D399),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        is UpdateStatus.UpdateAvailable -> {
                            Text(
                                text = "Có bản cập nhật mới: v${st.manifest.versionName}",
                                color = primaryColor,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (st.manifest.releaseDate.isNotBlank()) {
                                Text(
                                    text = "Ngày phát hành: ${st.manifest.releaseDate}",
                                    color = onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                            if (st.manifest.releaseNotes.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = st.manifest.releaseNotes,
                                        color = onSurface,
                                        fontSize = 11.sp,
                                        lineHeight = 16.sp
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    scope.launch {
                                        playerController?.updateManager?.downloadAndVerifyApk(st.manifest)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Tải bản cập nhật", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        is UpdateStatus.Downloading -> {
                            val mbDownloaded = st.downloadedBytes / (1024f * 1024f)
                            val sizeLabel = if (st.totalBytes > 0L) {
                                val mbTotal = st.totalBytes / (1024f * 1024f)
                                String.format(Locale.US, "%.1f / %.1f MB (%d%%)", mbDownloaded, mbTotal, st.progressPercent)
                            } else {
                                String.format(Locale.US, "%.1f MB", mbDownloaded)
                            }
                            Text(
                                text = "Đang tải v${st.manifest.versionName} • $sizeLabel",
                                color = primaryColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = FontFamily.Monospace
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            if (st.totalBytes > 0L) {
                                LinearProgressIndicator(
                                    progress = { (st.progressPercent / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = primaryColor,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = primaryColor,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                            }
                        }

                        is UpdateStatus.Verifying -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = primaryColor,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Đang xác thực SHA-256 và chữ ký số APK...",
                                    color = primaryColor,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        is UpdateStatus.ReadyToInstall -> {
                            Text(
                                text = "Đã xác thực xong bản v${st.manifest.versionName}. Sẵn sàng cài đặt!",
                                color = Color(0xFF34D399),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    installVerifiedApk(
                                        context = context,
                                        apkFile = st.apkFile,
                                        createIntent = { file ->
                                            playerController?.updateManager?.createInstallIntent(file)
                                        }
                                    )
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.InstallMobile, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Cài đặt ngay", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        is UpdateStatus.PrivateRepoAuthRequired -> {
                            Text(
                                text = st.message,
                                color = Color(0xFFF59E0B),
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(st.repoUrl)))
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("Mở GitHub Releases", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(
                                    onClick = {
                                        manifestUrlInput = playerController?.updateManager?.getCustomManifestUrl().orEmpty()
                                        showManifestUrlDialog = true
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("Nhập URL Manifest", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }

                        is UpdateStatus.Error -> {
                            Text(
                                text = st.message,
                                color = Color(0xFFEF4444),
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val customUrl = playerController?.updateManager?.getCustomManifestUrl().orEmpty()
                                        playerController?.updateManager?.checkForUpdates(customUrl)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Thử lại", fontSize = 13.sp)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    val isUpdateBusy = updateStatus is UpdateStatus.Checking ||
                        updateStatus is UpdateStatus.Downloading ||
                        updateStatus is UpdateStatus.Verifying

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                scope.launch {
                                    val customUrl = playerController?.updateManager?.getCustomManifestUrl().orEmpty()
                                    playerController?.updateManager?.checkForUpdates(customUrl)
                                }
                            },
                            enabled = !isUpdateBusy && playerController != null,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Kiểm tra bản cập nhật", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        IconButton(
                            onClick = {
                                manifestUrlInput = playerController?.updateManager?.getCustomManifestUrl().orEmpty()
                                showManifestUrlDialog = true
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Link,
                                contentDescription = "Cấu hình URL Manifest tùy chỉnh",
                                tint = primaryColor
                            )
                        }
                    }

                    HorizontalDivider(color = outlineColor, modifier = Modifier.padding(vertical = 12.dp))

                    SettingToggleRow(
                        title = "Tự động kiểm tra cập nhật",
                        desc = "Kiểm tra nền tối đa mỗi 12 giờ khi có kết nối Internet",
                        checked = userSettings.autoCheckUpdates,
                        onCheckedChange = { enabled ->
                            scope.launch { playerController?.preferences?.setAutoCheckUpdates(enabled) }
                        }
                    )
                }
            }
            Spacer(modifier = Modifier.height(22.dp))
        }

        // ==========================================
        // 5. Excluded Folders & Library Rescan
        // ==========================================
        item {
            SectionHeader(title = "Quản lý thư mục nhạc (Loại trừ)")
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                backgroundColor = surfaceColor,
                borderColor = outlineColor
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    val excludedList = remember(userSettings.excludedFolders) {
                        userSettings.excludedFolders.sorted()
                    }

                    if (excludedList.isEmpty()) {
                        Text(
                            text = "Chưa có thư mục nào bị loại trừ. Tất cả thư mục âm thanh trên bộ nhớ sẽ được quét vào thư viện.",
                            color = onSurfaceVariant,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            excludedList.forEach { folderPath ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.FolderOff,
                                        contentDescription = null,
                                        tint = primaryColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = folderPath,
                                        color = onSurface,
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                playerController?.preferences?.removeExcludedFolder(folderPath)
                                                Toast.makeText(context, "Đã gỡ thư mục khỏi danh sách loại trừ", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Gỡ loại trừ",
                                            tint = onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                excludedFolderInput = ""
                                showAddExcludedFolderDialog = true
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Thêm thư mục", fontSize = 12.sp)
                        }

                        Button(
                            onClick = {
                                if (playerController == null || isScanningLibrary) return@Button
                                scope.launch {
                                    isScanningLibrary = true
                                    val count = playerController.scanner.scanStorage()
                                    isScanningLibrary = false
                                    Toast.makeText(context, "Đã quét xong $count bài hát!", Toast.LENGTH_SHORT).show()
                                }
                            },
                            enabled = !isScanningLibrary && playerController != null,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            if (isScanningLibrary) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(15.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Quét lại thư viện ngay", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(22.dp))
        }

        // ==========================================
        // 6. Sleep Timer & Sleep Fade
        // ==========================================
        item {
            SectionHeader(title = "Ngủ cùng nhạc (Sleep Mode)")
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                backgroundColor = surfaceColor,
                borderColor = outlineColor
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Hẹn giờ dừng phát tự động",
                                color = onSurface,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (sleepTimerSecs != null) {
                                    val m = sleepTimerSecs!! / 60
                                    val s = sleepTimerSecs!! % 60
                                    "Đang đếm ngược: %02d:%02d".format(m, s)
                                } else {
                                    "Chưa hẹn giờ"
                                },
                                color = if (sleepTimerSecs != null) primaryColor else onSurfaceVariant,
                                fontSize = 12.sp,
                                fontWeight = if (sleepTimerSecs != null) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                        if (sleepTimerSecs != null) {
                            TextButton(onClick = { playerController?.cancelSleepTimer() }) {
                                Text("Hủy", color = Color(0xFFEF4444), fontSize = 12.sp)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(15, 30, 60, 90).forEach { mins ->
                            OutlinedButton(
                                onClick = {
                                    playerController?.setSleepTimerMinutes(mins)
                                    Toast.makeText(context, "Đã hẹn giờ $mins phút", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("${mins}p", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = {
                            playerController?.setSleepTimerEndOfSong()
                            Toast.makeText(context, "Sẽ dừng khi hết bài hát hiện tại", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Dừng khi kết thúc bài hát hiện tại", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }

                    HorizontalDivider(color = outlineColor, modifier = Modifier.padding(vertical = 10.dp))

                    SettingToggleRow(
                        title = "Sleep Fade (Giảm âm lượng 100% -> 0%)",
                        desc = "Giảm dần âm lượng trong 2 giây trước khi tắt hẳn",
                        checked = isSleepFade,
                        onCheckedChange = { playerController?.setSleepFadeEnabled(it) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(22.dp))
        }

        // ==========================================
        // 7. Real JSON Backup & Restore (SAF + Clipboard)
        // ==========================================
        item {
            SectionHeader(title = "Sao lưu & Khôi phục dữ liệu (JSON)")
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                backgroundColor = surfaceColor,
                borderColor = outlineColor
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    ActionRowItem(
                        icon = Icons.Default.FileDownload,
                        title = "Xuất bản sao lưu ra tệp (.json)",
                        desc = "Lưu toàn bộ Playlist, Yêu thích, Lịch sử, EQ & Cài đặt ra bộ nhớ máy",
                        isLoading = isBackupBusy,
                        onClick = {
                            val dateTag = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                            exportBackupLauncher.launch("meo-music-backup-$dateTag.json")
                        }
                    )

                    HorizontalDivider(color = outlineColor, modifier = Modifier.padding(vertical = 10.dp))

                    ActionRowItem(
                        icon = Icons.Default.FileUpload,
                        title = "Khôi phục từ tệp sao lưu (.json)",
                        desc = "Chọn tệp JSON để hợp nhất Playlist, Yêu thích, Lịch sử & Cài đặt (không xóa dữ liệu hiện có)",
                        isLoading = isBackupBusy,
                        onClick = {
                            importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        }
                    )

                    HorizontalDivider(color = outlineColor, modifier = Modifier.padding(vertical = 10.dp))

                    ActionRowItem(
                        icon = Icons.Default.ContentPaste,
                        title = "Dán JSON từ Clipboard để khôi phục nhanh",
                        desc = "Khôi phục trực tiếp từ nội dung JSON đang sao chép trong bộ nhớ tạm",
                        isLoading = isBackupBusy,
                        onClick = {
                            val rawText = clipboardManager.getText()?.text?.trim().orEmpty()
                            if (rawText.isBlank()) {
                                Toast.makeText(context, "Clipboard đang trống", Toast.LENGTH_SHORT).show()
                                return@ActionRowItem
                            }
                            if (playerController == null) return@ActionRowItem
                            scope.launch {
                                isBackupBusy = true
                                val res = playerController.importBackupJson(rawText)
                                isBackupBusy = false
                                res.onSuccess { info ->
                                    Toast.makeText(
                                        context,
                                        "Khôi phục xong: ${info.playlistsRestored} playlist, ${info.favoritesRestored} yêu thích, ${info.historyRestored} lịch sử, ${info.eqPresetsRestored} EQ",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }.onFailure { err ->
                                    Toast.makeText(
                                        context,
                                        "Dữ liệu Clipboard không phải JSON hợp lệ: ${err.localizedMessage ?: "Lỗi định dạng"}",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        }
                    )
                }
            }
            Spacer(modifier = Modifier.height(22.dp))
        }

        // ==========================================
        // 8. About Meo Music
        // ==========================================
        item {
            SectionHeader(title = "Về Meo Music")
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                backgroundColor = surfaceColor,
                borderColor = outlineColor
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Meo Music — Offline Audiophile Player",
                        color = onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    InfoKeyValueRow(label = "Phiên bản", value = "v${BuildConfig.VERSION_NAME}")
                    Spacer(modifier = Modifier.height(3.dp))
                    InfoKeyValueRow(label = "Mã bản dựng", value = "${BuildConfig.VERSION_CODE}")
                    Spacer(modifier = Modifier.height(3.dp))
                    InfoKeyValueRow(label = "Mã gói (App ID)", value = BuildConfig.APPLICATION_ID)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Trình phát nhạc Offline 100% xây dựng trên Jetpack Compose, Media3 ExoPlayer & Room SQLite. Không theo dõi, không quảng cáo, minh bạch mọi thông số âm thanh.",
                        color = onSurfaceVariant,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )
                }
            }
        }
    }

    // Custom Manifest URL Dialog
    if (showManifestUrlDialog) {
        AlertDialog(
            onDismissRequest = { showManifestUrlDialog = false },
            containerColor = surfaceColor,
            title = {
                Text(
                    text = "URL update-manifest.json tùy chỉnh",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        text = "Nhập đường dẫn https:// đến tệp update-manifest.json (để trống để dùng mặc định GitHub Releases).",
                        fontSize = 12.sp,
                        color = onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = manifestUrlInput,
                        onValueChange = { manifestUrlInput = it },
                        placeholder = { Text("https://.../update-manifest.json") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleaned = manifestUrlInput.trim()
                        playerController?.updateManager?.saveCustomManifestUrl(cleaned)
                        scope.launch {
                            playerController?.preferences?.setCustomManifestUrl(cleaned)
                            playerController?.updateManager?.checkForUpdates(cleaned)
                        }
                        showManifestUrlDialog = false
                    }
                ) {
                    Text("Lưu & Kiểm tra")
                }
            },
            dismissButton = {
                TextButton(onClick = { showManifestUrlDialog = false }) {
                    Text("Hủy")
                }
            }
        )
    }

    // Add Excluded Folder Dialog
    if (showAddExcludedFolderDialog) {
        AlertDialog(
            onDismissRequest = { showAddExcludedFolderDialog = false },
            containerColor = surfaceColor,
            title = {
                Text(
                    text = "Thêm thư mục loại trừ",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        text = "Nhập đường dẫn thư mục không muốn quét nhạc (ví dụ: /storage/emulated/0/Recordings).",
                        fontSize = 12.sp,
                        color = onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = excludedFolderInput,
                        onValueChange = { excludedFolderInput = it },
                        placeholder = { Text("/storage/emulated/0/Recordings") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val path = excludedFolderInput.trim()
                        if (path.isNotBlank()) {
                            scope.launch {
                                playerController?.preferences?.addExcludedFolder(path)
                                Toast.makeText(context, "Đã thêm vào danh sách loại trừ", Toast.LENGTH_SHORT).show()
                            }
                        }
                        showAddExcludedFolderDialog = false
                    }
                ) {
                    Text("Thêm")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddExcludedFolderDialog = false }) {
                    Text("Hủy")
                }
            }
        )
    }
}

@Composable
private fun SmartWidgetMiniPreview(
    config: WidgetConfig,
    clockMillis: Long,
    trackTitle: String?,
    trackArtist: String?
) {
    val calendar = remember(clockMillis) { Calendar.getInstance().apply { timeInMillis = clockMillis } }
    val lunarDate = remember(clockMillis) { VietnameseLunarCalendar.today() }
    val gregorianText = remember(clockMillis) { VietnameseLunarCalendar.formatGregorianVietnamese(calendar) }
    val lunarText = remember(clockMillis) { VietnameseLunarCalendar.formatLunarShort(lunarDate) }
    val canChiText = remember(clockMillis) { VietnameseLunarCalendar.formatCanChi(lunarDate) }

    val timeText = remember(clockMillis, config.use24HourFormat) {
        val pattern = if (config.use24HourFormat) "HH:mm" else "hh:mm a"
        SimpleDateFormat(pattern, Locale.getDefault()).format(Date(clockMillis))
    }

    val accent = Color(config.accentColorHex)
    val opacity = ((100 - config.transparencyPercent).coerceIn(10, 100)) / 100f
    val isLightStyle = config.style == WidgetStyle.LIGHT_FROST
    val cardBg = when (config.style) {
        WidgetStyle.SIGNATURE_GOLD -> Color(0xFF101014).copy(alpha = opacity)
        WidgetStyle.TRANSPARENT_GLASS -> Color(0xFF181A22).copy(alpha = opacity * 0.85f)
        WidgetStyle.MIDNIGHT_DARK -> Color(0xFF000000).copy(alpha = opacity)
        WidgetStyle.LIGHT_FROST -> Color(0xFFF3F4F6).copy(alpha = opacity)
    }
    val titleColor = if (isLightStyle) Color(0xFF111827) else Color(0xFFF9FAFB)
    val subColor = if (isLightStyle) Color(0xFF4B5563) else Color(0xFF9CA3AF)
    val scale = config.fontScale.scale

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF1A1F2B))
            .padding(10.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(cardBg)
                .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                .padding(12.dp)
        ) {
            if (config.showClock) {
                Text(
                    text = timeText,
                    color = titleColor,
                    fontSize = (24f * scale).sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
            if (config.showGregorianDate) {
                Text(
                    text = gregorianText,
                    color = subColor,
                    fontSize = (11f * scale).sp,
                    fontWeight = FontWeight.Medium
                )
            }
            if (config.showLunarDate) {
                Text(
                    text = lunarText,
                    color = accent,
                    fontSize = (11f * scale).sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (config.showCanChi) {
                Text(
                    text = canChiText,
                    color = subColor,
                    fontSize = (9.5f * scale).sp
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (config.showArtwork) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(accent.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = trackTitle ?: "Meo Music",
                        color = titleColor,
                        fontSize = (12f * scale).sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = trackArtist ?: "Sẵn sàng phát nhạc offline",
                        color = subColor,
                        fontSize = (10f * scale).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = null, tint = subColor, modifier = Modifier.size(18.dp))
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(accent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                    }
                    Icon(Icons.Default.SkipNext, contentDescription = null, tint = subColor, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

private fun installVerifiedApk(
    context: android.content.Context,
    apkFile: File,
    createIntent: (File) -> Intent?
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
        Toast.makeText(
            context,
            "Vui lòng cấp quyền 'Cài đặt ứng dụng không xác định' cho Meo Music rồi nhấn Cài đặt lại.",
            Toast.LENGTH_LONG
        ).show()
        runCatching {
            val permIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(permIntent)
        }
        return
    }

    val intent = createIntent(apkFile)
    if (intent != null) {
        runCatching {
            context.startActivity(intent)
        }.onFailure { err ->
            Toast.makeText(
                context,
                "Không thể mở trình cài đặt APK: ${err.localizedMessage ?: "Lỗi hệ thống"}",
                Toast.LENGTH_LONG
            ).show()
        }
    }
}

private fun formatTimestamp(timestampMs: Long): String {
    if (timestampMs <= 0L) return "Chưa kiểm tra"
    return SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(timestampMs))
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        color = MaterialTheme.colorScheme.primary,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
    )
}

@Composable
private fun InfoKeyValueRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp
        )
        Text(
            text = value,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    desc: String,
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
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = desc,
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

@Composable
private fun ActionRowItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    desc: String,
    isLoading: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isLoading) { onClick() }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(23.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = desc,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
        }
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 2.dp
            )
        } else {
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
