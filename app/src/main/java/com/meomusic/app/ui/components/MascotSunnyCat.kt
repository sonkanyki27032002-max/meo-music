package com.meomusic.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.meomusic.app.ui.theme.XperiaPurple
import com.meomusic.app.ui.theme.XperiaPurpleLight

/**
 * Mascot "Mèo Sunny" - chú mèo tai cụp đeo tai nghe Sony cao cấp.
 * Xuất hiện nhỏ ở góc trên phải, tạo cảm giác thân thiện, ấm áp mà không làm rối UI.
 */
@Composable
fun MascotSunnyCat(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Color(0xFF262135))
            .border(1.5.dp, XperiaPurpleLight.copy(alpha = 0.6f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.85f)) {
            val w = this.size.width
            val h = this.size.height

            // 1. Cat Head (cream / warm orange tone)
            val headColor = Color(0xFFFFDAB9)
            val earInnerColor = Color(0xFFFFB6C1)

            // Cat Ears
            val leftEar = Path().apply {
                moveTo(w * 0.22f, h * 0.42f)
                lineTo(w * 0.15f, h * 0.16f)
                lineTo(w * 0.40f, h * 0.28f)
                close()
            }
            val rightEar = Path().apply {
                moveTo(w * 0.78f, h * 0.42f)
                lineTo(w * 0.85f, h * 0.16f)
                lineTo(w * 0.60f, h * 0.28f)
                close()
            }
            drawPath(leftEar, headColor)
            drawPath(rightEar, headColor)
            drawPath(leftEar, earInnerColor)
            drawPath(rightEar, earInnerColor)

            // Head circle
            drawCircle(
                color = headColor,
                radius = w * 0.36f,
                center = Offset(w * 0.5f, h * 0.54f)
            )

            // 2. Sony Headphone Headband (Sleek dark purple & silver)
            val headbandPath = Path().apply {
                moveTo(w * 0.12f, h * 0.48f)
                cubicTo(
                    w * 0.12f, h * 0.08f,
                    w * 0.88f, h * 0.08f,
                    w * 0.88f, h * 0.48f
                )
            }
            drawPath(
                path = headbandPath,
                color = Color(0xFF1E1A2B),
                style = Stroke(width = w * 0.10f)
            )
            drawPath(
                path = headbandPath,
                color = XperiaPurpleLight,
                style = Stroke(width = w * 0.03f)
            )

            // 3. Sony Headphone Earcups (over ears)
            val cupColor = Color(0xFF1A1724)
            val cupRim = XperiaPurple
            // Left Earcup
            drawOval(
                color = cupColor,
                topLeft = Offset(w * 0.04f, h * 0.36f),
                size = Size(w * 0.22f, h * 0.36f)
            )
            drawOval(
                color = cupRim,
                topLeft = Offset(w * 0.04f, h * 0.36f),
                size = Size(w * 0.22f, h * 0.36f),
                style = Stroke(width = 2.dp.toPx())
            )
            // Right Earcup
            drawOval(
                color = cupColor,
                topLeft = Offset(w * 0.74f, h * 0.36f),
                size = Size(w * 0.22f, h * 0.36f)
            )
            drawOval(
                color = cupRim,
                topLeft = Offset(w * 0.74f, h * 0.36f),
                size = Size(w * 0.22f, h * 0.36f),
                style = Stroke(width = 2.dp.toPx())
            )

            // 4. Cat Eyes (closed happy chill eyes or shining dark eyes)
            val eyeColor = Color(0xFF2C243B)
            // Happy curved eyes "^ ^"
            val leftEye = Path().apply {
                moveTo(w * 0.34f, h * 0.52f)
                cubicTo(w * 0.38f, h * 0.47f, w * 0.44f, h * 0.47f, w * 0.46f, h * 0.52f)
            }
            val rightEye = Path().apply {
                moveTo(w * 0.54f, h * 0.52f)
                cubicTo(w * 0.56f, h * 0.47f, w * 0.62f, h * 0.47f, w * 0.66f, h * 0.52f)
            }
            drawPath(leftEye, eyeColor, style = Stroke(width = 2.dp.toPx()))
            drawPath(rightEye, eyeColor, style = Stroke(width = 2.dp.toPx()))

            // Nose
            drawCircle(
                color = Color(0xFFFF9999),
                radius = w * 0.035f,
                center = Offset(w * 0.5f, h * 0.58f)
            )

            // Cute Blush
            drawCircle(
                color = Color(0x66FF8A80),
                radius = w * 0.06f,
                center = Offset(w * 0.30f, h * 0.58f)
            )
            drawCircle(
                color = Color(0x66FF8A80),
                radius = w * 0.06f,
                center = Offset(w * 0.70f, h * 0.58f)
            )
        }
    }
}
