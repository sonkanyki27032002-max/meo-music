package com.meomusic.app.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin

private val OverloadRed = Color(0xFFEF4444)
private val VuDialDark = Color(0xFF0A0A0D)
private val VuDialInner = Color(0xFF131216)

private data class VuScaleMark(
    val fraction: Float,
    val label: String,
    val isOverload: Boolean
)

private val VU_SCALE_MARKS = listOf(
    VuScaleMark(0.00f, "-20", false),
    VuScaleMark(0.28f, "-10", false),
    VuScaleMark(0.55f, "-5", false),
    VuScaleMark(0.82f, "0", false),
    VuScaleMark(1.00f, "+3", true)
)

private val SPECTRUM_AXIS_LABELS = listOf("32", "64", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")

/**
 * Dual-channel Sony Walkman Signature / Retro Hi-Fi analog needle VU Meter (L & R)
 * driven 100% by real-time PCM RMS levels from [com.meomusic.app.playback.audiophile.PcmAudioProcessor].
 */
@Composable
fun AnalogVuMeterPanel(
    leftLevel: Float,
    rightLevel: Float,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val targetLeft = if (isPlaying) leftLevel.coerceIn(0f, 1f) else 0f
    val targetRight = if (isPlaying) rightLevel.coerceIn(0f, 1f) else 0f

    val animatedLeft by animateFloatAsState(
        targetValue = targetLeft,
        animationSpec = if (isPlaying) {
            spring(dampingRatio = 0.76f, stiffness = Spring.StiffnessMediumLow)
        } else {
            tween(durationMillis = 360)
        },
        label = "vuNeedleLeft"
    )
    val animatedRight by animateFloatAsState(
        targetValue = targetRight,
        animationSpec = if (isPlaying) {
            spring(dampingRatio = 0.76f, stiffness = Spring.StiffnessMediumLow)
        } else {
            tween(durationMillis = 360)
        },
        label = "vuNeedleRight"
    )

    val primaryColor = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.surface
    val outlineColor = MaterialTheme.colorScheme.outline
    val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(surfaceColor)
            .border(1.dp, outlineColor, RoundedCornerShape(18.dp))
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "ANALOG VU METER • REAL-TIME PCM",
                color = primaryColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.2.sp,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = if (isPlaying) "LIVE" else "STANDBY",
                color = if (isPlaying) primaryColor else secondaryText,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(primaryColor.copy(alpha = if (isPlaying) 0.16f else 0.06f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SingleAnalogVuDial(
                channelLabel = "CH-L",
                level = animatedLeft,
                accentColor = primaryColor,
                borderColor = outlineColor,
                mutedTextColor = secondaryText,
                modifier = Modifier
                    .weight(1f)
                    .height(116.dp)
            )
            SingleAnalogVuDial(
                channelLabel = "CH-R",
                level = animatedRight,
                accentColor = primaryColor,
                borderColor = outlineColor,
                mutedTextColor = secondaryText,
                modifier = Modifier
                    .weight(1f)
                    .height(116.dp)
            )
        }
    }
}

@Composable
private fun SingleAnalogVuDial(
    channelLabel: String,
    level: Float,
    accentColor: Color,
    borderColor: Color,
    mutedTextColor: Color,
    modifier: Modifier = Modifier
) {
    val dbLabel = remember(level) {
        if (level <= 0.002f) {
            "-∞ dB"
        } else {
            val db = (20.0 * log10(level.toDouble())).coerceIn(-40.0, 3.0)
            String.format(Locale.US, "%+.1f dB", db)
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(VuDialInner, VuDialDark)
                )
            )
            .border(1.dp, borderColor.copy(alpha = 0.85f), RoundedCornerShape(14.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val pivot = Offset(w / 2f, h * 0.94f)
            val arcRadius = minOf(w * 0.44f, h * 0.72f)

            // Subtle warm dial backlight glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.14f),
                        accentColor.copy(alpha = 0.03f),
                        Color.Transparent
                    ),
                    center = Offset(w / 2f, h * 0.56f),
                    radius = w * 0.56f
                ),
                radius = w * 0.56f,
                center = Offset(w / 2f, h * 0.56f)
            )

            // Sweep from -52° to +52° around vertical (-90°)
            val startDeg = -142f
            val totalSweep = 104f
            val overloadStartFraction = 0.85f
            val normalSweep = totalSweep * overloadStartFraction
            val overloadSweep = totalSweep * (1f - overloadStartFraction)

            val arcTopLeft = Offset(pivot.x - arcRadius, pivot.y - arcRadius)
            val arcSize = Size(arcRadius * 2f, arcRadius * 2f)

            // Normal scale arc (Champagne Gold / Theme Primary)
            drawArc(
                color = accentColor.copy(alpha = 0.55f),
                startAngle = startDeg,
                sweepAngle = normalSweep,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )

            // Red overload zone arc (> 0.85)
            drawArc(
                color = OverloadRed,
                startAngle = startDeg + normalSweep,
                sweepAngle = overloadSweep,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
            )

            // Fine minor ticks
            val minorSteps = 20
            for (i in 0..minorSteps) {
                val frac = i.toFloat() / minorSteps.toFloat()
                val angleRad = ((startDeg + totalSweep * frac) * PI / 180.0).toFloat()
                val isOver = frac >= overloadStartFraction
                val innerR = arcRadius - if (i % 5 == 0) 6.dp.toPx() else 3.5.dp.toPx()
                val outerR = arcRadius + 1.dp.toPx()
                drawLine(
                    color = if (isOver) OverloadRed else accentColor.copy(alpha = 0.45f),
                    start = Offset(
                        pivot.x + cos(angleRad) * innerR,
                        pivot.y + sin(angleRad) * innerR
                    ),
                    end = Offset(
                        pivot.x + cos(angleRad) * outerR,
                        pivot.y + sin(angleRad) * outerR
                    ),
                    strokeWidth = if (i % 5 == 0) 1.5.dp.toPx() else 1.dp.toPx()
                )
            }

            // Major dB scale labels (-20, -10, -5, 0, +3)
            val labelPaint = Paint().apply {
                isAntiAlias = true
                textAlign = Paint.Align.CENTER
                textSize = 8.sp.toPx()
                typeface = Typeface.MONOSPACE
            }
            val labelRadius = arcRadius + 10.dp.toPx()
            drawIntoCanvas { canvas ->
                VU_SCALE_MARKS.forEach { mark ->
                    val angleRad = ((startDeg + totalSweep * mark.fraction) * PI / 180.0).toFloat()
                    val lx = pivot.x + cos(angleRad) * labelRadius
                    val ly = pivot.y + sin(angleRad) * labelRadius + 3.dp.toPx()
                    labelPaint.color = if (mark.isOverload) {
                        OverloadRed.toArgb()
                    } else {
                        accentColor.copy(alpha = 0.85f).toArgb()
                    }
                    canvas.nativeCanvas.drawText(mark.label, lx, ly, labelPaint)
                }

                // Subtle "VU" center watermark
                labelPaint.textSize = 9.sp.toPx()
                labelPaint.color = mutedTextColor.copy(alpha = 0.55f).toArgb()
                canvas.nativeCanvas.drawText("VU", pivot.x, h * 0.62f, labelPaint)
            }

            // Needle position driven by real level
            val clamped = level.coerceIn(0f, 1f)
            val needleAngleRad = ((startDeg + totalSweep * clamped) * PI / 180.0).toFloat()
            val needleLen = arcRadius + 2.dp.toPx()
            val tip = Offset(
                pivot.x + cos(needleAngleRad) * needleLen,
                pivot.y + sin(needleAngleRad) * needleLen
            )
            val isOverloadNow = clamped >= overloadStartFraction
            val needleColor = if (isOverloadNow) OverloadRed else accentColor

            // Needle soft shadow
            drawLine(
                color = Color.Black.copy(alpha = 0.55f),
                start = Offset(pivot.x + 1.5.dp.toPx(), pivot.y + 1.dp.toPx()),
                end = Offset(tip.x + 1.5.dp.toPx(), tip.y + 1.dp.toPx()),
                strokeWidth = 2.6.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Needle glow
            drawLine(
                color = needleColor.copy(alpha = 0.30f),
                start = pivot,
                end = tip,
                strokeWidth = 4.5.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Needle core
            drawLine(
                color = needleColor,
                start = pivot,
                end = tip,
                strokeWidth = 1.9.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Metallic center pivot cap
            drawCircle(
                color = Color(0xFF27272E),
                radius = 7.dp.toPx(),
                center = pivot
            )
            drawCircle(
                color = accentColor.copy(alpha = 0.85f),
                radius = 3.2.dp.toPx(),
                center = pivot
            )
        }

        // Channel badge top-left & real dB readout top-right
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = channelLabel,
                color = accentColor,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = dbLabel,
                color = if (level >= 0.85f) OverloadRed else mutedTextColor,
                fontSize = 8.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

/**
 * 16-band real-time PCM FFT spectrum visualizer with smooth falling peak caps,
 * driven 100% by real FFT bands from [com.meomusic.app.playback.audiophile.PcmAudioProcessor].
 */
@Composable
fun SpectrumVisualizerPanel(
    bands: List<Float>,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val bandCount = 16
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val surfaceColor = MaterialTheme.colorScheme.surface
    val outlineColor = MaterialTheme.colorScheme.outline
    val mutedText = MaterialTheme.colorScheme.onSurfaceVariant

    val peakCaps = remember { mutableStateListOf<Float>().apply { repeat(bandCount) { add(0f) } } }
    val normalizedBands = remember(bands, isPlaying) {
        List(bandCount) { idx ->
            if (isPlaying) bands.getOrElse(idx) { 0f }.coerceIn(0f, 1f) else 0f
        }
    }

    LaunchedEffect(normalizedBands, isPlaying) {
        for (i in 0 until bandCount) {
            val current = normalizedBands[i]
            val prevPeak = peakCaps[i]
            peakCaps[i] = if (current >= prevPeak) {
                current
            } else {
                (prevPeak - if (isPlaying) 0.035f else 0.06f).coerceAtLeast(current)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(surfaceColor)
            .border(1.dp, outlineColor, RoundedCornerShape(18.dp))
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "16-BAND SPECTRUM • REAL FFT",
                color = primaryColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.2.sp,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = "31Hz — 16kHz",
                color = mutedText,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(VuDialDark)
                .border(1.dp, outlineColor.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                // Subtle horizontal reference grid lines
                for (row in 1..3) {
                    val gy = h * (row / 4f)
                    drawLine(
                        color = Color.White.copy(alpha = 0.06f),
                        start = Offset(0f, gy),
                        end = Offset(w, gy),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                val gap = 4.dp.toPx()
                val totalGap = gap * (bandCount - 1)
                val barWidth = ((w - totalGap) / bandCount).coerceAtLeast(3.dp.toPx())
                val corner = CornerRadius(3.dp.toPx(), 3.dp.toPx())

                for (i in 0 until bandCount) {
                    val x = i * (barWidth + gap)
                    val level = normalizedBands[i]
                    val peak = peakCaps[i].coerceIn(0f, 1f)

                    // Faint inactive bar guide
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.04f),
                        topLeft = Offset(x, 0f),
                        size = Size(barWidth, h),
                        cornerRadius = corner
                    )

                    // Active bar height
                    val barHeight = (h * level).coerceAtLeast(if (level > 0.01f) 2.dp.toPx() else 0f)
                    if (barHeight > 0f) {
                        val barTop = h - barHeight
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    if (level > 0.88f) OverloadRed else secondaryColor,
                                    primaryColor,
                                    primaryColor.copy(alpha = 0.35f)
                                ),
                                startY = barTop,
                                endY = h
                            ),
                            topLeft = Offset(x, barTop),
                            size = Size(barWidth, barHeight),
                            cornerRadius = corner
                        )
                    }

                    // Peak-hold cap
                    if (peak > 0.02f) {
                        val capHeight = 2.5.dp.toPx()
                        val capY = (h - h * peak - capHeight).coerceIn(0f, h - capHeight)
                        drawRoundRect(
                            color = if (peak > 0.88f) OverloadRed else primaryColor,
                            topLeft = Offset(x, capY),
                            size = Size(barWidth, capHeight),
                            cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SPECTRUM_AXIS_LABELS.forEach { freq ->
                Text(
                    text = freq,
                    color = mutedText.copy(alpha = 0.75f),
                    fontSize = 8.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}
