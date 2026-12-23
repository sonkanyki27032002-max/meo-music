package com.meomusic.app.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

object CatWidgetRenderer {

    fun resolveCatMood(snapshot: WidgetPlaybackSnapshot): CatMoodState {
        return when {
            !snapshot.title.isNullOrBlank() && snapshot.isFavorite -> CatMoodState.HAPPY
            snapshot.isPlaying -> CatMoodState.LISTENING
            else -> CatMoodState.SLEEPING
        }
    }

    fun renderFrameBitmap(
        config: WidgetConfig,
        widthPx: Int = 680,
        heightPx: Int = 270,
        albumAccentHex: Long = 0L
    ): Bitmap {
        val w = widthPx.coerceIn(240, 720)
        val h = heightPx.coerceIn(120, 360)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val opacityFraction = (100 - config.transparencyPercent.coerceIn(0, 100)) / 100f
        val bgAlpha = (opacityFraction * 245f).roundToInt().coerceIn(22, 245)

        val rawBg = (config.backgroundColorHex or 0xFF000000L).toInt()
        val rawBorder = (config.borderColorHex or 0xFF000000L).toInt()

        val shouldBlendAlbum = config.dynamicAlbumColorEnabled &&
            albumAccentHex != 0L &&
            !config.catTheme.isWooden
        val albumColor = (albumAccentHex or 0xFF000000L).toInt()

        val effectiveBg = if (shouldBlendAlbum) blendColors(rawBg, albumColor, 0.22f) else rawBg
        val effectiveBorder = if (shouldBlendAlbum) blendColors(rawBorder, albumColor, 0.22f) else rawBorder

        when {
            config.catTheme.isWooden -> drawWoodenFrame(
                canvas = canvas,
                w = w.toFloat(),
                h = h.toFloat(),
                bgColor = effectiveBg,
                borderColor = effectiveBorder,
                bgAlpha = bgAlpha,
                neonGlow = config.neonGlowEnabled,
                hasPawDecor = config.catTheme.hasPawDecor
            )

            config.catTheme.isCatEarsFrame -> drawCatEarsFrame(
                canvas = canvas,
                w = w.toFloat(),
                h = h.toFloat(),
                bgColor = effectiveBg,
                borderColor = effectiveBorder,
                bgAlpha = bgAlpha,
                neonGlow = config.neonGlowEnabled,
                hasPawDecor = config.catTheme.hasPawDecor
            )

            else -> drawFrostedNeonFrame(
                canvas = canvas,
                w = w.toFloat(),
                h = h.toFloat(),
                bgColor = effectiveBg,
                borderColor = effectiveBorder,
                bgAlpha = bgAlpha,
                neonGlow = config.neonGlowEnabled,
                hasPawDecor = config.catTheme.hasPawDecor,
                hasEqDecor = config.catTheme.hasEqDecor
            )
        }

        return bitmap
    }

    fun renderPlayButtonBitmap(
        config: WidgetConfig,
        sizePx: Int = 112
    ): Bitmap {
        val size = sizePx.coerceIn(48, 160)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val cx = size / 2f
        val cy = size / 2f
        val radius = size * 0.37f
        val borderColor = (config.borderColorHex or 0xFF000000L).toInt()

        if (config.catTheme.isWooden) {
            // Cozy carved circular wooden button disc
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.argb(95, 25, 10, 2)
            }
            canvas.drawCircle(cx, cy + size * 0.03f, radius + 3f, shadowPaint)

            val discPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                shader = RadialGradient(
                    cx - radius * 0.25f,
                    cy - radius * 0.25f,
                    radius * 1.45f,
                    intArrayOf(
                        Color.rgb(180, 108, 46),
                        Color.rgb(122, 66, 26),
                        Color.rgb(74, 38, 14)
                    ),
                    floatArrayOf(0f, 0.58f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(cx, cy, radius, discPaint)

            // Subtle wood grain curves inside button
            canvas.save()
            val clipPath = Path().apply { addCircle(cx, cy, radius - 2f, Path.Direction.CW) }
            canvas.clipPath(clipPath)
            val grainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.4f
                color = Color.argb(46, 48, 22, 6)
            }
            for (i in -2..2) {
                val yOffset = cy + i * (radius * 0.34f)
                val p = Path().apply {
                    moveTo(cx - radius, yOffset)
                    quadTo(cx, yOffset + (if (i % 2 == 0) 4f else -4f), cx + radius, yOffset)
                }
                canvas.drawPath(p, grainPaint)
            }
            canvas.restore()

            // Golden bevel rim
            val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = size * 0.035f
                color = lightenColor(borderColor, 0.2f)
            }
            canvas.drawCircle(cx, cy, radius, rimPaint)
            return bitmap
        }

        // Neon ring frosted disc
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                cx,
                cy - radius * 0.25f,
                radius * 1.35f,
                intArrayOf(
                    withAlpha(lightenColor(borderColor, 0.1f), 58),
                    Color.argb(175, 10, 22, 16),
                    Color.argb(215, 6, 14, 10)
                ),
                floatArrayOf(0f, 0.65f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, radius, fillPaint)

        // Multi-layer glowing neon ring
        if (config.neonGlowEnabled) {
            val glowLayers = listOf(
                Pair(size * 0.14f, 34),
                Pair(size * 0.09f, 75),
                Pair(size * 0.052f, 155)
            )
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
            }
            for ((stroke, alpha) in glowLayers) {
                glowPaint.strokeWidth = stroke
                glowPaint.color = withAlpha(borderColor, alpha)
                canvas.drawCircle(cx, cy, radius, glowPaint)
            }
        }

        // Crisp neon core ring
        val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (size * 0.032f).coerceAtLeast(2.2f)
            color = withAlpha(lightenColor(borderColor, 0.18f), 250)
        }
        canvas.drawCircle(cx, cy, radius, corePaint)

        // Subtle glass specular arc on top
        val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
            strokeCap = Paint.Cap.ROUND
            color = Color.argb(120, 255, 255, 255)
        }
        val arcRect = RectF(cx - radius * 0.82f, cy - radius * 0.82f, cx + radius * 0.82f, cy + radius * 0.82f)
        canvas.drawArc(arcRect, 215f, 110f, false, highlightPaint)

        return bitmap
    }

    fun renderMoodBadgeBitmap(
        mood: CatMoodState,
        borderColorHex: Long,
        neonGlow: Boolean,
        sizeW: Int = 120,
        sizeH: Int = 72
    ): Bitmap {
        val w = sizeW.coerceIn(48, 200)
        val h = sizeH.coerceIn(32, 120)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val baseColor = (borderColorHex or 0xFF000000L).toInt()

        when (mood) {
            CatMoodState.SLEEPING -> drawSleepingZzz(canvas, w.toFloat(), h.toFloat(), baseColor, neonGlow)
            CatMoodState.LISTENING -> drawMusicNotes(canvas, w.toFloat(), h.toFloat(), baseColor, neonGlow)
            CatMoodState.HAPPY -> drawHappyHeart(canvas, w.toFloat(), h.toFloat(), neonGlow)
        }
        return bitmap
    }

    private fun drawFrostedNeonFrame(
        canvas: Canvas,
        w: Float,
        h: Float,
        bgColor: Int,
        borderColor: Int,
        bgAlpha: Int,
        neonGlow: Boolean,
        hasPawDecor: Boolean,
        hasEqDecor: Boolean
    ) {
        val inset = 14f
        val rect = RectF(inset, inset, w - inset, h - inset)
        val radius = min(rect.width(), rect.height()) * 0.145f

        // Soft drop shadow
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb((bgAlpha * 0.28f).roundToInt().coerceIn(0, 85), 0, 0, 0)
        }
        canvas.drawRoundRect(
            RectF(rect.left, rect.top + 4f, rect.right, rect.bottom + 5f),
            radius,
            radius,
            shadowPaint
        )

        // Frosted glass gradient fill
        val topTint = withAlpha(lightenColor(bgColor, 0.16f), bgAlpha)
        val midTint = withAlpha(bgColor, bgAlpha)
        val bottomTint = withAlpha(darkenColor(bgColor, 0.78f), (bgAlpha + 14).coerceAtMost(250))

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                0f, rect.top, 0f, rect.bottom,
                intArrayOf(topTint, midTint, bottomTint),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(rect, radius, radius, fillPaint)

        // Glass sheen & interior decorations clipped to card
        canvas.save()
        val clipPath = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        canvas.clipPath(clipPath)

        val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                0f, rect.top, 0f, rect.top + rect.height() * 0.42f,
                intArrayOf(Color.argb(46, 255, 255, 255), Color.argb(0, 255, 255, 255)),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(rect.left, rect.top, rect.right, rect.top + rect.height() * 0.45f, sheenPaint)

        // Subtle radial accent glow near top-center where the cat rests
        val ambientPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                w * 0.5f, rect.top + 8f, rect.width() * 0.36f,
                intArrayOf(withAlpha(borderColor, if (neonGlow) 44 else 18), Color.TRANSPARENT),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(rect, ambientPaint)

        // Decorative mini equalizer bars (for Headphone Cat)
        if (hasEqDecor) {
            drawEqDecor(canvas, rect.right - 56f, rect.top + 18f, borderColor)
        }

        // Cute corner cat paw prints (for Peeking / Playful Cat)
        if (hasPawDecor) {
            val pawColor = withAlpha(lightenColor(borderColor, 0.55f), 85)
            drawCatPawPrint(canvas, rect.left + 26f, rect.bottom - 22f, 10f, -18f, pawColor)
            drawCatPawPrint(canvas, rect.right - 26f, rect.bottom - 22f, 10f, 18f, pawColor)
        }

        canvas.restore()

        // Outer & inner Neon Glow border
        drawNeonBorderPath(canvas, clipPath, borderColor, neonGlow)
    }

    private fun drawWoodenFrame(
        canvas: Canvas,
        w: Float,
        h: Float,
        bgColor: Int,
        borderColor: Int,
        bgAlpha: Int,
        neonGlow: Boolean,
        hasPawDecor: Boolean
    ) {
        val rightMargin = 26f // Extra room on right edge for the hanging wooden cat-paw tag
        val inset = 13f
        val rect = RectF(inset, inset, w - rightMargin, h - inset)
        val radius = min(rect.width(), rect.height()) * 0.14f

        // Drop shadow
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb((bgAlpha * 0.34f).roundToInt().coerceIn(0, 95), 18, 8, 2)
        }
        canvas.drawRoundRect(
            RectF(rect.left, rect.top + 5f, rect.right, rect.bottom + 6f),
            radius,
            radius,
            shadowPaint
        )

        // Cozy warm walnut/amber wood gradient
        val warmTop = withAlpha(lightenColor(bgColor, 0.28f), bgAlpha)
        val warmMid = withAlpha(bgColor, bgAlpha)
        val warmBottom = withAlpha(darkenColor(bgColor, 0.68f), (bgAlpha + 16).coerceAtMost(252))

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                intArrayOf(warmTop, warmMid, warmBottom),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(rect, radius, radius, fillPaint)

        // Clipped wood plank seams, grain curves, and inner shadow
        canvas.save()
        val clipPath = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        canvas.clipPath(clipPath)

        // Horizontal plank seam lines
        val seamDark = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.2f
            color = Color.argb((bgAlpha * 0.32f).roundToInt(), 32, 14, 4)
        }
        val seamLight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
            color = Color.argb((bgAlpha * 0.22f).roundToInt(), 255, 214, 153)
        }
        val plankCount = 3
        for (i in 1 until plankCount) {
            val py = rect.top + rect.height() * (i.toFloat() / plankCount)
            canvas.drawLine(rect.left, py, rect.right, py, seamDark)
            canvas.drawLine(rect.left, py + 2f, rect.right, py + 2f, seamLight)
        }

        // Organic curved wood grain lines
        val grainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
            color = Color.argb((bgAlpha * 0.16f).roundToInt(), 35, 16, 4)
        }
        val grainStep = rect.height() / 11f
        for (i in 1..10) {
            val y0 = rect.top + i * grainStep
            val wave = if (i % 2 == 0) 6f else -5f
            val path = Path().apply {
                moveTo(rect.left, y0)
                cubicTo(
                    rect.left + rect.width() * 0.30f, y0 + wave,
                    rect.left + rect.width() * 0.68f, y0 - wave * 0.8f,
                    rect.right, y0 + wave * 0.3f
                )
            }
            canvas.drawPath(path, grainPaint)
        }

        // Warm top bevel highlight
        val innerHighlight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            color = Color.argb(42, 255, 224, 178)
        }
        canvas.drawRoundRect(
            RectF(rect.left + 3f, rect.top + 3f, rect.right - 3f, rect.bottom - 3f),
            (radius - 3f).coerceAtLeast(4f),
            (radius - 3f).coerceAtLeast(4f),
            innerHighlight
        )

        if (hasPawDecor) {
            drawCatPawPrint(
                canvas,
                rect.left + 26f,
                rect.bottom - 22f,
                10f,
                -15f,
                Color.argb(80, 255, 218, 165)
            )
        }
        canvas.restore()

        // Warm amber bevel border (+ subtle glow if enabled)
        if (neonGlow) {
            val warmGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 9f
                color = withAlpha(borderColor, 55)
            }
            canvas.drawRoundRect(rect, radius, radius, warmGlow)
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.2f
            color = withAlpha(lightenColor(borderColor, 0.14f), 240)
        }
        canvas.drawRoundRect(rect, radius, radius, borderPaint)

        // Hanging cute wooden cat-paw tag on the right edge
        val tagCx = rect.right + 7f
        val tagCy = rect.top + rect.height() * 0.36f
        val cordPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.2f
            color = Color.argb(210, 217, 155, 76)
        }
        canvas.drawLine(rect.right - 1f, tagCy - 18f, tagCx, tagCy - 9f, cordPaint)

        val tagRect = RectF(tagCx - 11f, tagCy - 10f, tagCx + 11f, tagCy + 14f)
        val tagFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb((bgAlpha + 10).coerceAtMost(245), 146, 84, 34)
        }
        val tagStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = withAlpha(lightenColor(borderColor, 0.2f), 235)
        }
        canvas.drawRoundRect(tagRect, 8f, 8f, tagFill)
        canvas.drawRoundRect(tagRect, 8f, 8f, tagStroke)
        drawCatPawPrint(canvas, tagCx, tagCy + 3f, 5.2f, 0f, Color.argb(200, 255, 232, 195))
    }

    private fun drawCatEarsFrame(
        canvas: Canvas,
        w: Float,
        h: Float,
        bgColor: Int,
        borderColor: Int,
        bgAlpha: Int,
        neonGlow: Boolean,
        hasPawDecor: Boolean
    ) {
        val sideInset = 24f // Room for cute glowing whiskers on both sides
        val bottomInset = 14f
        val earHeight = (h * 0.16f).coerceIn(22f, 44f)
        val bodyTop = 10f + earHeight
        val bodyRect = RectF(sideInset, bodyTop, w - sideInset, h - bottomInset)
        val radius = min(bodyRect.width(), bodyRect.height()) * 0.15f

        val earSpan = (bodyRect.width() * 0.16f).coerceIn(36f, 82f)
        val leftEarStart = bodyRect.left + radius * 0.45f
        val leftEarPeakX = leftEarStart + earSpan * 0.38f
        val leftEarPeakY = 10f
        val leftEarEnd = leftEarStart + earSpan

        val rightEarEnd = bodyRect.right - radius * 0.45f
        val rightEarPeakX = rightEarEnd - earSpan * 0.38f
        val rightEarPeakY = 10f
        val rightEarStart = rightEarEnd - earSpan

        // Single unified continuous Cat-Ears card Path
        val framePath = Path().apply {
            moveTo(bodyRect.left + radius, bodyRect.bottom)
            lineTo(bodyRect.right - radius, bodyRect.bottom)
            quadTo(bodyRect.right, bodyRect.bottom, bodyRect.right, bodyRect.bottom - radius)
            lineTo(bodyRect.right, bodyRect.top + radius)
            quadTo(bodyRect.right, bodyRect.top, rightEarEnd, bodyRect.top)
            // Right ear smooth rounded peak
            cubicTo(
                rightEarEnd - earSpan * 0.05f, rightEarPeakY + earHeight * 0.18f,
                rightEarPeakX + earSpan * 0.14f, rightEarPeakY - 2f,
                rightEarPeakX, rightEarPeakY
            )
            cubicTo(
                rightEarPeakX - earSpan * 0.18f, rightEarPeakY + 2f,
                rightEarStart + earSpan * 0.14f, bodyRect.top - earHeight * 0.28f,
                rightEarStart, bodyRect.top
            )
            // Flat top bridge between ears
            lineTo(leftEarEnd, bodyRect.top)
            // Left ear smooth rounded peak
            cubicTo(
                leftEarEnd - earSpan * 0.14f, bodyRect.top - earHeight * 0.28f,
                leftEarPeakX + earSpan * 0.18f, leftEarPeakY + 2f,
                leftEarPeakX, leftEarPeakY
            )
            cubicTo(
                leftEarPeakX - earSpan * 0.14f, leftEarPeakY - 2f,
                leftEarStart + earSpan * 0.05f, leftEarPeakY + earHeight * 0.18f,
                leftEarStart, bodyRect.top
            )
            quadTo(bodyRect.left, bodyRect.top, bodyRect.left, bodyRect.top + radius)
            lineTo(bodyRect.left, bodyRect.bottom - radius)
            quadTo(bodyRect.left, bodyRect.bottom, bodyRect.left + radius, bodyRect.bottom)
            close()
        }

        // Frosted glass fill inside unified Cat-Ears path
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                0f, 10f, 0f, bodyRect.bottom,
                intArrayOf(
                    withAlpha(lightenColor(bgColor, 0.2f), bgAlpha),
                    withAlpha(bgColor, bgAlpha),
                    withAlpha(darkenColor(bgColor, 0.76f), (bgAlpha + 14).coerceAtMost(250))
                ),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(framePath, fillPaint)

        // Clipped inner details: soft pink inner ear triangles, sheen, corner paws
        canvas.save()
        canvas.clipPath(framePath)

        val innerEarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(90, 253, 164, 175)
        }
        val leftInnerEar = Path().apply {
            moveTo(leftEarStart + earSpan * 0.18f, bodyRect.top - 2f)
            lineTo(leftEarPeakX + 2f, leftEarPeakY + earHeight * 0.34f)
            lineTo(leftEarEnd - earSpan * 0.26f, bodyRect.top - 2f)
            close()
        }
        val rightInnerEar = Path().apply {
            moveTo(rightEarEnd - earSpan * 0.18f, bodyRect.top - 2f)
            lineTo(rightEarPeakX - 2f, rightEarPeakY + earHeight * 0.34f)
            lineTo(rightEarStart + earSpan * 0.26f, bodyRect.top - 2f)
            close()
        }
        canvas.drawPath(leftInnerEar, innerEarPaint)
        canvas.drawPath(rightInnerEar, innerEarPaint)

        val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                0f, bodyRect.top, 0f, bodyRect.top + bodyRect.height() * 0.42f,
                intArrayOf(Color.argb(42, 255, 255, 255), Color.TRANSPARENT),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(bodyRect.left, bodyRect.top, bodyRect.right, bodyRect.top + bodyRect.height() * 0.45f, sheenPaint)

        if (hasPawDecor) {
            val pawColor = withAlpha(lightenColor(borderColor, 0.5f), 90)
            drawCatPawPrint(canvas, bodyRect.left + 26f, bodyRect.bottom - 22f, 9.5f, -18f, pawColor)
            drawCatPawPrint(canvas, bodyRect.right - 26f, bodyRect.bottom - 22f, 9.5f, 18f, pawColor)
        }
        canvas.restore()

        // Glowing Neon border along ears + card contour
        drawNeonBorderPath(canvas, framePath, borderColor, neonGlow)

        // 3 cute glowing whiskers on left & right sides
        val midY = bodyRect.centerY()
        val whiskerOffsets = floatArrayOf(-16f, 0f, 16f)
        val whiskerAngles = floatArrayOf(-8f, 0f, 8f)

        val whiskerGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = 5.5f
            color = withAlpha(borderColor, if (neonGlow) 90 else 0)
        }
        val whiskerCore = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = 2.1f
            color = withAlpha(lightenColor(borderColor, 0.25f), 235)
        }

        for (i in whiskerOffsets.indices) {
            val wy = midY + whiskerOffsets[i]
            val dy = whiskerAngles[i]
            // Left whisker
            if (neonGlow) {
                canvas.drawLine(bodyRect.left + 2f, wy, 5f, wy + dy, whiskerGlow)
            }
            canvas.drawLine(bodyRect.left + 2f, wy, 5f, wy + dy, whiskerCore)
            // Right whisker
            if (neonGlow) {
                canvas.drawLine(bodyRect.right - 2f, wy, w - 5f, wy + dy, whiskerGlow)
            }
            canvas.drawLine(bodyRect.right - 2f, wy, w - 5f, wy + dy, whiskerCore)
        }
    }

    private fun drawNeonBorderPath(
        canvas: Canvas,
        path: Path,
        borderColor: Int,
        neonGlow: Boolean
    ) {
        if (neonGlow) {
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
            }
            val layers = listOf(
                Pair(14f, 28),
                Pair(8.5f, 68),
                Pair(4.8f, 145)
            )
            for ((stroke, alpha) in layers) {
                glowPaint.strokeWidth = stroke
                glowPaint.color = withAlpha(borderColor, alpha)
                canvas.drawPath(path, glowPaint)
            }
        }

        val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            strokeWidth = if (neonGlow) 2.4f else 2.0f
            color = withAlpha(borderColor, if (neonGlow) 248 else 205)
        }
        canvas.drawPath(path, corePaint)

        // Subtle crisp white/tinted inner specular hairline
        val hairlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeWidth = 1.0f
            color = withAlpha(lightenColor(borderColor, 0.55f), if (neonGlow) 175 else 95)
        }
        canvas.drawPath(path, hairlinePaint)
    }

    private fun drawCatPawPrint(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        scale: Float,
        rotationDeg: Float,
        color: Int
    ) {
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(rotationDeg)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            this.color = color
        }

        // Main palm pad
        canvas.drawOval(
            RectF(-scale * 0.65f, -scale * 0.15f, scale * 0.65f, scale * 0.85f),
            paint
        )

        // 4 cute toe beans arranged in an arc above palm
        val toeAngles = floatArrayOf(-50f, -18f, 18f, 50f)
        val toeRadii = floatArrayOf(scale * 0.82f, scale * 0.96f, scale * 0.96f, scale * 0.82f)
        val toeSize = scale * 0.28f
        for (i in toeAngles.indices) {
            val rad = Math.toRadians((toeAngles[i] - 90f).toDouble())
            val tx = (cos(rad) * toeRadii[i]).toFloat()
            val ty = (sin(rad) * toeRadii[i]).toFloat() + scale * 0.12f
            canvas.drawCircle(tx, ty, toeSize, paint)
        }

        canvas.restore()
    }

    private fun drawEqDecor(
        canvas: Canvas,
        startX: Float,
        topY: Float,
        borderColor: Int
    ) {
        val barHeights = floatArrayOf(10f, 18f, 13f, 22f, 9f)
        val barWidth = 4.2f
        val gap = 3.2f
        val maxH = 22f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = withAlpha(lightenColor(borderColor, 0.2f), 125)
        }
        for (i in barHeights.indices) {
            val bh = barHeights[i]
            val bx = startX + i * (barWidth + gap)
            val by = topY + (maxH - bh)
            canvas.drawRoundRect(
                RectF(bx, by, bx + barWidth, topY + maxH),
                barWidth / 2f,
                barWidth / 2f,
                paint
            )
        }
    }

    private fun drawSleepingZzz(
        canvas: Canvas,
        w: Float,
        h: Float,
        color: Int,
        neonGlow: Boolean
    ) {
        // Three crisp ascending stylized vector Z glyphs (font-independent)
        val specs = listOf(
            Triple(w * 0.16f, h * 0.62f, h * 0.24f),
            Triple(w * 0.43f, h * 0.40f, h * 0.30f),
            Triple(w * 0.72f, h * 0.16f, h * 0.38f)
        )
        val lightColor = lightenColor(color, 0.42f)

        for ((x, y, s) in specs) {
            val path = Path().apply {
                moveTo(x, y)
                lineTo(x + s * 0.85f, y)
                lineTo(x, y + s)
                lineTo(x + s * 0.88f, y + s)
            }
            if (neonGlow) {
                val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                    strokeWidth = (s * 0.34f).coerceAtLeast(4f)
                    this.color = withAlpha(color, 85)
                }
                canvas.drawPath(path, glow)
            }
            val core = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                strokeWidth = (s * 0.15f).coerceAtLeast(2.2f)
                this.color = withAlpha(lightColor, 245)
            }
            canvas.drawPath(path, core)
        }
    }

    private fun drawMusicNotes(
        canvas: Canvas,
        w: Float,
        h: Float,
        color: Int,
        neonGlow: Boolean
    ) {
        val bright = lightenColor(color, 0.35f)
        // Beamed double eighth note drawn with crisp paths
        val leftHeadX = w * 0.30f
        val leftHeadY = h * 0.74f
        val rightHeadX = w * 0.72f
        val rightHeadY = h * 0.62f
        val stemTopLeftY = h * 0.24f
        val stemTopRightY = h * 0.14f
        val headRx = w * 0.10f
        val headRy = h * 0.12f

        val stemPath = Path().apply {
            moveTo(leftHeadX + headRx * 0.7f, leftHeadY)
            lineTo(leftHeadX + headRx * 0.7f, stemTopLeftY)
            lineTo(rightHeadX + headRx * 0.7f, stemTopRightY)
            lineTo(rightHeadX + headRx * 0.7f, rightHeadY)
        }

        if (neonGlow) {
            val glowStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                strokeWidth = 9f
                this.color = withAlpha(color, 95)
            }
            val glowFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                this.color = withAlpha(color, 95)
            }
            canvas.drawPath(stemPath, glowStroke)
            canvas.drawOval(
                RectF(leftHeadX - headRx - 3f, leftHeadY - headRy - 3f, leftHeadX + headRx + 3f, leftHeadY + headRy + 3f),
                glowFill
            )
            canvas.drawOval(
                RectF(rightHeadX - headRx - 3f, rightHeadY - headRy - 3f, rightHeadX + headRx + 3f, rightHeadY + headRy + 3f),
                glowFill
            )
        }

        val coreStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = 3.8f
            this.color = withAlpha(bright, 250)
        }
        val coreFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            this.color = withAlpha(bright, 250)
        }
        canvas.drawPath(stemPath, coreStroke)
        canvas.drawOval(
            RectF(leftHeadX - headRx, leftHeadY - headRy, leftHeadX + headRx, leftHeadY + headRy),
            coreFill
        )
        canvas.drawOval(
            RectF(rightHeadX - headRx, rightHeadY - headRy, rightHeadX + headRx, rightHeadY + headRy),
            coreFill
        )
    }

    private fun drawHappyHeart(
        canvas: Canvas,
        w: Float,
        h: Float,
        neonGlow: Boolean
    ) {
        val cx = w * 0.52f
        val cy = h * 0.52f
        val size = min(w, h) * 0.42f

        val heartPath = Path().apply {
            moveTo(cx, cy + size * 0.85f)
            cubicTo(
                cx - size * 1.15f, cy + size * 0.15f,
                cx - size * 1.10f, cy - size * 0.85f,
                cx, cy - size * 0.25f
            )
            cubicTo(
                cx + size * 1.10f, cy - size * 0.85f,
                cx + size * 1.15f, cy + size * 0.15f,
                cx, cy + size * 0.85f
            )
            close()
        }

        val roseColor = Color.rgb(251, 113, 133) // #FB7185
        if (neonGlow) {
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeJoin = Paint.Join.ROUND
                strokeWidth = 9f
                color = withAlpha(roseColor, 105)
            }
            canvas.drawPath(heartPath, glowPaint)
        }

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                cx, cy - size, cx, cy + size,
                intArrayOf(Color.rgb(255, 158, 175), roseColor, Color.rgb(225, 29, 72)),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(heartPath, fillPaint)

        // Tiny glossy dot on left lobe
        val specularPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(170, 255, 255, 255)
        }
        canvas.drawCircle(cx - size * 0.34f, cy - size * 0.24f, size * 0.14f, specularPaint)
    }

    private fun blendColors(baseColor: Int, targetColor: Int, ratio: Float): Int {
        val t = ratio.coerceIn(0f, 1f)
        val inv = 1f - t
        val r = (Color.red(baseColor) * inv + Color.red(targetColor) * t).roundToInt().coerceIn(0, 255)
        val g = (Color.green(baseColor) * inv + Color.green(targetColor) * t).roundToInt().coerceIn(0, 255)
        val b = (Color.blue(baseColor) * inv + Color.blue(targetColor) * t).roundToInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun lightenColor(color: Int, factor: Float): Int {
        return blendColors(color, Color.WHITE, factor)
    }

    private fun darkenColor(color: Int, factor: Float): Int {
        val f = factor.coerceIn(0f, 1f)
        return Color.rgb(
            (Color.red(color) * f).roundToInt().coerceIn(0, 255),
            (Color.green(color) * f).roundToInt().coerceIn(0, 255),
            (Color.blue(color) * f).roundToInt().coerceIn(0, 255)
        )
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }
}
