package com.meomusic.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val EQ_FREQ_LABELS = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")

@Composable
fun EqualizerCurveDisplay(
    bands: List<Float>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val surfaceColor = MaterialTheme.colorScheme.surface
    val outlineColor = MaterialTheme.colorScheme.outline
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface

    val activeLineColor = if (enabled) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant
    val activeFillTop = if (enabled) primaryColor.copy(alpha = 0.28f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.20f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(130.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(surfaceColor)
            .border(1.dp, outlineColor, RoundedCornerShape(20.dp))
            .alpha(if (enabled) 1f else 0.55f)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val midY = h / 2f

            // Reference dB grid lines
            drawLine(
                color = onSurfaceColor.copy(alpha = 0.16f),
                start = Offset(0f, midY),
                end = Offset(w, midY),
                strokeWidth = 1.dp.toPx()
            )
            drawLine(
                color = onSurfaceColor.copy(alpha = 0.08f),
                start = Offset(0f, midY - h * 0.35f),
                end = Offset(w, midY - h * 0.35f),
                strokeWidth = 1.dp.toPx()
            )
            drawLine(
                color = onSurfaceColor.copy(alpha = 0.08f),
                start = Offset(0f, midY + h * 0.35f),
                end = Offset(w, midY + h * 0.35f),
                strokeWidth = 1.dp.toPx()
            )

            if (bands.size < 10) return@Canvas

            val stepX = w / 9f
            val points = bands.take(10).mapIndexed { idx, gain ->
                val x = idx * stepX
                // Gain from -10 to +10 dB
                val normalized = -(gain / 10f).coerceIn(-1f, 1f)
                val y = midY + normalized * (h * 0.40f)
                Offset(x, y)
            }

            // Smooth cubic bezier spline
            val path = Path()
            val fillPath = Path()

            path.moveTo(points[0].x, points[0].y)
            fillPath.moveTo(points[0].x, points[0].y)

            for (i in 0 until points.size - 1) {
                val p0 = points[i]
                val p1 = points[i + 1]
                val controlX = (p0.x + p1.x) / 2f
                path.cubicTo(controlX, p0.y, controlX, p1.y, p1.x, p1.y)
                fillPath.cubicTo(controlX, p0.y, controlX, p1.y, p1.x, p1.y)
            }

            fillPath.lineTo(w, h)
            fillPath.lineTo(0f, h)
            fillPath.close()

            // Fill gradient under curve
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(activeFillTop, Color.Transparent)
                )
            )

            // Frequency response curve
            drawPath(
                path = path,
                color = activeLineColor,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            )

            // Control points
            points.forEach { pt ->
                drawCircle(
                    color = if (enabled) secondaryColor else onSurfaceColor.copy(alpha = 0.6f),
                    radius = 3.2.dp.toPx(),
                    center = pt
                )
            }
        }
    }
}

@Composable
fun BandVerticalSlider(
    freqLabel: String,
    gainDb: Float, // -10.0f to +10.0f
    onGainChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val mutedText = MaterialTheme.colorScheme.onSurfaceVariant

    val latestGain by rememberUpdatedState(gainDb)
    val latestOnGainChange by rememberUpdatedState(onGainChange)

    val activeColor = if (enabled) primaryColor else mutedText

    Column(
        modifier = modifier
            .width(34.dp)
            .alpha(if (enabled) 1f else 0.5f),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "${if (gainDb > 0f) "+" else ""}${gainDb.toInt()}dB",
            fontSize = 9.sp,
            color = if (gainDb != 0f && enabled) primaryColor else mutedText,
            fontWeight = FontWeight.Medium
        )

        Spacer(modifier = Modifier.height(4.dp))

        // Slider track
        Box(
            modifier = Modifier
                .width(28.dp)
                .height(130.dp)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectVerticalDragGestures { change, dragAmount ->
                        change.consume()
                        val deltaDb = -(dragAmount / size.height.coerceAtLeast(1)) * 20f
                        val newGain = (latestGain + deltaDb).coerceIn(-10f, 10f)
                        latestOnGainChange(newGain)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val midX = size.width / 2f
                val h = size.height
                val midY = h / 2f

                // Track
                drawLine(
                    color = trackColor,
                    start = Offset(midX, 8.dp.toPx()),
                    end = Offset(midX, h - 8.dp.toPx()),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // 0dB center indicator tick
                drawLine(
                    color = mutedText.copy(alpha = 0.45f),
                    start = Offset(midX - 6.dp.toPx(), midY),
                    end = Offset(midX + 6.dp.toPx(), midY),
                    strokeWidth = 1.dp.toPx()
                )

                // Thumb position
                val normalized = -(gainDb / 10f).coerceIn(-1f, 1f)
                val thumbY = midY + normalized * (h / 2f - 10.dp.toPx())

                // Active line from center
                drawLine(
                    color = activeColor,
                    start = Offset(midX, midY),
                    end = Offset(midX, thumbY),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Thumb glow & circle
                drawCircle(
                    color = activeColor.copy(alpha = 0.34f),
                    radius = 8.dp.toPx(),
                    center = Offset(midX, thumbY)
                )
                drawCircle(
                    color = if (enabled) secondaryColor else mutedText,
                    radius = 5.dp.toPx(),
                    center = Offset(midX, thumbY)
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = freqLabel,
            fontSize = 10.sp,
            color = mutedText,
            fontWeight = FontWeight.Normal
        )
    }
}
