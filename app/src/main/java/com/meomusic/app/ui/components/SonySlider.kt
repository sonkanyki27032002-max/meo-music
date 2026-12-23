package com.meomusic.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

@Composable
fun SonySlider(
    value: Float, // 0.0f to 1.0f
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    progressColor: Color = MaterialTheme.colorScheme.primary,
    thumbColor: Color = MaterialTheme.colorScheme.primary
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragRatio by remember { mutableStateOf(value.coerceIn(0f, 1f)) }
    val latestOnValueChange by rememberUpdatedState(onValueChange)

    val effectiveRatio = (if (isDragging) dragRatio else value).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(24.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val ratio = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    latestOnValueChange(ratio)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        dragRatio = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        isDragging = false
                        latestOnValueChange(dragRatio)
                    },
                    onDragCancel = {
                        isDragging = false
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        dragRatio = (dragRatio + dragAmount / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val y = size.height / 2f
            val trackHeight = 4.dp.toPx()
            val thumbRadius = 6.dp.toPx()
            val activeWidth = size.width * effectiveRatio

            // Track background
            drawLine(
                color = trackColor,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = trackHeight,
                cap = StrokeCap.Round
            )

            // Active progress
            if (activeWidth > 0f) {
                drawLine(
                    color = progressColor,
                    start = Offset(0f, y),
                    end = Offset(activeWidth, y),
                    strokeWidth = trackHeight,
                    cap = StrokeCap.Round
                )
            }

            // Glow around thumb
            drawCircle(
                color = progressColor.copy(alpha = 0.32f),
                radius = thumbRadius * 1.8f,
                center = Offset(activeWidth, y)
            )

            // Sony Solid Thumb
            drawCircle(
                color = thumbColor,
                radius = thumbRadius,
                center = Offset(activeWidth, y)
            )
        }
    }
}
