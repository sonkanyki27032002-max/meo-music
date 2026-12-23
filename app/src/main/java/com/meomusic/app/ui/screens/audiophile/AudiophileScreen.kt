package com.meomusic.app.ui.screens.audiophile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meomusic.app.data.model.EqPreset
import com.meomusic.app.data.model.formatSampleRate
import com.meomusic.app.playback.MusicPlayerController
import com.meomusic.app.ui.components.AnalogVuMeterPanel
import com.meomusic.app.ui.components.BandVerticalSlider
import com.meomusic.app.ui.components.EQ_FREQ_LABELS
import com.meomusic.app.ui.components.EqualizerCurveDisplay
import com.meomusic.app.ui.components.GlassCard
import com.meomusic.app.ui.components.MascotSunnyCat
import com.meomusic.app.ui.components.SpectrumVisualizerPanel
import com.meomusic.app.ui.theme.XperiaGoldHiRes
import com.meomusic.app.ui.theme.XperiaGoldHiResGlow
import java.util.Locale

private val SPEED_CHOICES = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudiophileScreen(
    playerController: MusicPlayerController,
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val audioInfo by playerController.codecDetector.deviceAudioInfo.collectAsState()
    val isPlaying by playerController.isPlaying.collectAsState()
    val vuLevels by playerController.audiophileEngine.vuLevels.collectAsState()
    val spectrumBands by playerController.audiophileEngine.spectrumBands.collectAsState()

    val isEqEnabled by playerController.audiophileEngine.isEqEnabled.collectAsState()
    val currentPreset by playerController.audiophileEngine.currentPreset.collectAsState()
    val currentBands by playerController.audiophileEngine.currentBands.collectAsState()
    val bassBoostStrength by playerController.audiophileEngine.bassBoostStrength.collectAsState()
    val isPureAudioMode by playerController.audiophileEngine.isPureAudioMode.collectAsState()
    val eqBackendLabel by playerController.audiophileEngine.eqBackendLabel.collectAsState()

    val playbackSpeed by playerController.playbackSpeed.collectAsState()
    val crossfadeSec by playerController.crossfadeSeconds.collectAsState()
    val replayGain by playerController.replayGainMode.collectAsState()
    val isGapless by playerController.isGapless.collectAsState()
    val isSmartShuffle by playerController.isSmartShuffle.collectAsState()

    val presets = remember { EqPreset.DEFAULT_PRESETS }
    val primaryColor = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.surface
    val surfaceVariantColor = MaterialTheme.colorScheme.surfaceVariant
    val outlineColor = MaterialTheme.colorScheme.outline
    val onBackground = MaterialTheme.colorScheme.onBackground
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 110.dp)
    ) {
        // 1. Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Audiophile DSP",
                            color = onBackground,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (audioInfo.isTrackHiRes) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .background(XperiaGoldHiResGlow, RoundedCornerShape(6.dp))
                                    .border(1.dp, XperiaGoldHiRes, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Hi-Res AUDIO",
                                    color = XperiaGoldHiRes,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                    Text(
                        text = "Giám sát tín hiệu thực Media3 & Bộ xử lý EQ phần cứng",
                        color = onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }

                MascotSunnyCat(size = 36.dp)
            }
        }

        // 2. Real Audio Output & Active Track Card
        item {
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val deviceIcon = when {
                                audioInfo.isUsbAudio -> Icons.Default.Usb
                                audioInfo.isBluetooth -> Icons.Default.BluetoothAudio
                                audioInfo.isWiredHeadset -> Icons.Default.Headphones
                                else -> Icons.Default.Speaker
                            }
                            Icon(
                                imageVector = deviceIcon,
                                contentDescription = null,
                                tint = primaryColor,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = audioInfo.connectedDeviceName,
                                    color = onSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = audioInfo.deviceTypeLabel,
                                    color = primaryColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        IconButton(
                            onClick = { playerController.codecDetector.updateAudioRouting() }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Làm mới thiết bị phát",
                                tint = primaryColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    HorizontalDivider(
                        color = outlineColor,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )

                    // Verified Active Track Specs Grid
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        SpecItem(
                            label = "Codec",
                            value = audioInfo.activeTrackCodec.ifBlank { "—" }
                        )
                        SpecItem(
                            label = "Sample Rate",
                            value = if (audioInfo.activeSampleRateHz > 0) {
                                formatSampleRate(audioInfo.activeSampleRateHz)
                            } else {
                                "—"
                            }
                        )
                        SpecItem(
                            label = "Bit Depth",
                            value = if (audioInfo.activeBitDepth > 0) {
                                "${audioInfo.activeBitDepth}-bit"
                            } else {
                                "—"
                            }
                        )
                        SpecItem(
                            label = "Bitrate",
                            value = if (audioInfo.activeBitrateKbps > 0) {
                                "${audioInfo.activeBitrateKbps} kbps"
                            } else {
                                "—"
                            }
                        )
                    }

                    HorizontalDivider(
                        color = outlineColor,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )

                    // Real Device Capabilities from Android AudioManager
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        CapabilityRow(
                            label = "Tần số thiết bị hỗ trợ",
                            value = audioInfo.supportedSampleRates
                        )
                        CapabilityRow(
                            label = "Định dạng đầu ra hỗ trợ",
                            value = audioInfo.supportedEncodings
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "Thông số hiển thị lấy trực tiếp từ luồng giải mã Media3 và Android AudioManager (không giả lập LDAC/Bit-Perfect khi hệ điều hành không cung cấp API xác minh).",
                        color = onSurfaceVariant,
                        fontSize = 10.sp,
                        lineHeight = 14.sp
                    )
                }
            }
            Spacer(modifier = Modifier.height(18.dp))
        }

        // 3. Live Analog VU Meter & 16-Band Spectrum Visualizer
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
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
            Spacer(modifier = Modifier.height(20.dp))
        }

        // 4. Pure Audio Mode Card
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                backgroundColor = surfaceColor,
                borderColor = if (isPureAudioMode) primaryColor else outlineColor
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    FeatureSwitchRow(
                        title = "Pure Audio Mode (Bỏ qua xử lý DSP)",
                        subtitle = "Tắt tạm thời Equalizer, BassBoost và ReplayGain để phát tín hiệu nguyên bản không can thiệp hiệu ứng.",
                        checked = isPureAudioMode,
                        onCheckedChange = { playerController.setPureAudioMode(it) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }

        // 5. Real 10-Band Equalizer & Bass Boost Section
        item {
            val eqInteractive = !isPureAudioMode
            val eqEffectivelyActive = isEqEnabled && !isPureAudioMode

            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Bộ cân bằng âm sắc 10-Band",
                            color = onBackground,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = eqBackendLabel,
                            color = primaryColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(primaryColor.copy(alpha = 0.14f))
                                .border(1.dp, primaryColor.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }

                    Switch(
                        checked = isEqEnabled && !isPureAudioMode,
                        enabled = eqInteractive,
                        onCheckedChange = { playerController.setEqEnabled(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = primaryColor,
                            uncheckedThumbColor = onSurfaceVariant,
                            uncheckedTrackColor = surfaceVariantColor
                        )
                    )
                }

                if (isPureAudioMode) {
                    Text(
                        text = "Pure Audio Mode đang bật — tắt Pure Audio để tùy chỉnh EQ và Bass Boost.",
                        color = primaryColor,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // EQ Presets Horizontal Chips
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (eqInteractive) 1f else 0.5f),
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(presets) { preset ->
                        val isSelected = currentPreset.id == preset.id
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (isSelected) primaryColor else surfaceColor)
                                .border(
                                    1.dp,
                                    if (isSelected) primaryColor else outlineColor,
                                    RoundedCornerShape(16.dp)
                                )
                                .clickable(enabled = eqInteractive) {
                                    playerController.applyEqPreset(preset)
                                }
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = preset.name,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else onSurfaceVariant,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Frequency Response Curve
                Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                    EqualizerCurveDisplay(
                        bands = currentBands,
                        enabled = eqEffectivelyActive
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 10-Band Vertical Sliders
                val scrollState = rememberScrollState()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(scrollState)
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EQ_FREQ_LABELS.forEachIndexed { index, label ->
                        val gain = currentBands.getOrElse(index) { 0f }
                        BandVerticalSlider(
                            freqLabel = label,
                            gainDb = gain,
                            enabled = eqInteractive,
                            onGainChange = { newGain ->
                                playerController.setEqBandGain(index, newGain)
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Hardware Bass Boost Card
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .alpha(if (eqInteractive) 1f else 0.55f),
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
                                    text = "Hardware Bass Boost",
                                    color = onSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Tăng cường dải trầm qua Android AudioFX BassBoost",
                                    color = onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                            Text(
                                text = "${bassBoostStrength / 10}%",
                                color = primaryColor,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Slider(
                            value = bassBoostStrength.toFloat(),
                            onValueChange = { playerController.setBassBoost(it.toInt()) },
                            valueRange = 0f..1000f,
                            enabled = eqInteractive,
                            colors = SliderDefaults.colors(
                                thumbColor = primaryColor,
                                activeTrackColor = primaryColor,
                                inactiveTrackColor = surfaceVariantColor
                            )
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(22.dp))
        }

        // 6. Playback Tuning Card (Speed, Crossfade, ReplayGain, Gapless, Smart Shuffle)
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                backgroundColor = surfaceColor,
                borderColor = outlineColor
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Tinh chỉnh phát nhạc (Playback Tuning)",
                        color = onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    // Playback Speed
                    Text(
                        text = "Tốc độ phát: ${formatSpeedLabel(playbackSpeed)}x",
                        color = onSurfaceVariant,
                        fontSize = 12.sp
                    )
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SPEED_CHOICES.forEach { spd ->
                            val selected = kotlin.math.abs(playbackSpeed - spd) < 0.01f
                            FilterChip(
                                selected = selected,
                                onClick = { playerController.setPlaybackSpeed(spd) },
                                label = {
                                    Text(
                                        text = "${formatSpeedLabel(spd)}x",
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = primaryColor.copy(alpha = 0.22f),
                                    selectedLabelColor = primaryColor
                                )
                            )
                        }
                    }

                    HorizontalDivider(color = outlineColor, modifier = Modifier.padding(vertical = 8.dp))

                    // Crossfade
                    Text(
                        text = "Crossfade chuyển bài: ${crossfadeSec}s",
                        color = onSurfaceVariant,
                        fontSize = 12.sp
                    )
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(0, 1, 2, 3, 5, 10).forEach { sec ->
                            FilterChip(
                                selected = crossfadeSec == sec,
                                onClick = { playerController.setCrossfadeSeconds(sec) },
                                label = { Text("${sec}s", fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = primaryColor.copy(alpha = 0.22f),
                                    selectedLabelColor = primaryColor
                                )
                            )
                        }
                    }

                    HorizontalDivider(color = outlineColor, modifier = Modifier.padding(vertical = 8.dp))

                    // ReplayGain
                    Text(
                        text = "Cân bằng âm lượng (ReplayGain): $replayGain",
                        color = onSurfaceVariant,
                        fontSize = 12.sp
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("Track", "Album", "Tắt").forEach { mode ->
                            FilterChip(
                                selected = replayGain == mode,
                                onClick = { playerController.setReplayGainMode(mode) },
                                label = { Text(mode, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = primaryColor.copy(alpha = 0.22f),
                                    selectedLabelColor = primaryColor
                                )
                            )
                        }
                    }

                    HorizontalDivider(color = outlineColor, modifier = Modifier.padding(vertical = 8.dp))

                    FeatureSwitchRow(
                        title = "Gapless Playback (Phát liền mạch)",
                        subtitle = "Chuyển bài liền mạch cho album live hoặc giao hưởng",
                        checked = isGapless,
                        onCheckedChange = { playerController.setGapless(it) }
                    )

                    HorizontalDivider(color = outlineColor, modifier = Modifier.padding(vertical = 6.dp))

                    FeatureSwitchRow(
                        title = "Smart Shuffle (Trộn thông minh)",
                        subtitle = "Hạn chế phát liên tiếp cùng một ca sĩ hoặc cùng album",
                        checked = isSmartShuffle,
                        onCheckedChange = { playerController.setSmartShuffle(it) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SpecItem(label: String, value: String) {
    Column {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 10.sp
        )
        Spacer(modifier = Modifier.height(2.dp))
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
private fun CapabilityRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
            modifier = Modifier.width(142.dp)
        )
        Text(
            text = value,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun FeatureSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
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
                text = subtitle,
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

private fun formatSpeedLabel(speed: Float): String {
    return if (speed % 1f == 0f || (speed * 10f) % 1f == 0f) {
        String.format(Locale.US, "%.1f", speed)
    } else {
        String.format(Locale.US, "%.2f", speed)
    }
}
