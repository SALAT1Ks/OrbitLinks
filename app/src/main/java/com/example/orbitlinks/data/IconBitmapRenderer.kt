package com.example.orbitlinks.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.ContextCompat
import com.example.orbitlinks.R
import com.example.orbitlinks.util.UrlHelper
import java.io.File
import kotlin.math.max
import kotlin.math.min

object IconBitmapRenderer {

    /**
     * Converts an arbitrary decoded icon/photo into a clean circular ARGB_8888 bitmap
     * suitable for persisting as a local PNG file.
     */
    fun createCircularPngBitmap(
        source: Bitmap,
        outputSizePx: Int = 192,
        addBackingForTransparency: Boolean = true,
    ): Bitmap {
        val out = Bitmap.createBitmap(outputSizePx, outputSizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cx = outputSizePx * 0.5f
        val cy = outputSizePx * 0.5f
        val radius = outputSizePx * 0.5f

        val needsPlate = addBackingForTransparency && hasTransparentMargin(source)
        if (needsPlate) {
            val platePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFF7F8FA.toInt()
            }
            canvas.drawCircle(cx, cy, radius, platePaint)
        }

        val inset = if (needsPlate) outputSizePx * 0.13f else 0f
        val targetDiameter = (outputSizePx - inset * 2f).coerceAtLeast(1f)
        val srcW = source.width.toFloat().coerceAtLeast(1f)
        val srcH = source.height.toFloat().coerceAtLeast(1f)
        val scale = if (needsPlate) {
            min(targetDiameter / srcW, targetDiameter / srcH)
        } else {
            max(targetDiameter / srcW, targetDiameter / srcH)
        }

        val drawnW = srcW * scale
        val drawnH = srcH * scale
        val left = (outputSizePx - drawnW) * 0.5f
        val top = (outputSizePx - drawnH) * 0.5f

        val shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(left, top)
        }
        shader.setLocalMatrix(matrix)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            this.shader = shader
            isDither = true
        }
        canvas.drawCircle(cx, cy, radius - inset * 0.35f, paint)
        return out
    }

    /**
     * Loads an existing local PNG icon as a clean circular bitmap without outer glow/border,
     * or falls back to a circular monogram bitmap if the file does not exist.
     */
    fun renderWidgetLinkBitmap(
        link: LinkItem,
        sizePx: Int,
    ): Bitmap {
        val safeSize = sizePx.coerceIn(48, 128)
        val cachedFile = link.iconPath?.let(::File)?.takeIf { it.exists() && it.isFile }
        val decoded = cachedFile?.let { file ->
            runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
        }

        if (decoded == null) {
            return renderMonogramBitmap(
                letters = UrlHelper.monogramLetters(link.title, link.url),
                accentColor = link.accentColor.toInt(),
                sizePx = safeSize,
            )
        }

        return try {
            val out = Bitmap.createBitmap(safeSize, safeSize, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val cx = safeSize * 0.5f
            val cy = safeSize * 0.5f
            val radius = safeSize * 0.5f

            val shader = BitmapShader(decoded, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            val scaleX = safeSize / decoded.width.toFloat().coerceAtLeast(1f)
            val scaleY = safeSize / decoded.height.toFloat().coerceAtLeast(1f)
            val scale = max(scaleX, scaleY)
            val matrix = Matrix().apply {
                setScale(scale, scale)
                postTranslate(
                    (safeSize - decoded.width * scale) * 0.5f,
                    (safeSize - decoded.height * scale) * 0.5f,
                )
            }
            shader.setLocalMatrix(matrix)

            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                this.shader = shader
                isDither = true
            }
            canvas.drawCircle(cx, cy, radius, fillPaint)
            out
        } finally {
            decoded.recycle()
        }
    }

    fun renderMonogramBitmap(
        letters: String,
        accentColor: Int,
        sizePx: Int,
    ): Bitmap {
        val safeSize = sizePx.coerceIn(48, 128)
        val out = Bitmap.createBitmap(safeSize, safeSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cx = safeSize * 0.5f
        val cy = safeSize * 0.5f
        val radius = safeSize * 0.5f

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
        }
        canvas.drawCircle(cx, cy, radius, bgPaint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = safeSize * (if (letters.length > 1) 0.36f else 0.44f)
        }
        val fm = textPaint.fontMetrics
        val textY = cy - (fm.ascent + fm.descent) * 0.5f
        canvas.drawText(letters, cx, textY, textPaint)
        return out
    }

    fun renderHubBitmap(
        context: Context,
        sizePx: Int,
        iconTintColor: Int,
    ): Bitmap {
        val safeSize = sizePx.coerceIn(48, 128)
        val out = Bitmap.createBitmap(safeSize, safeSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        val inset = (safeSize * 0.08f).toInt()
        ContextCompat.getDrawable(context, R.drawable.ic_orbit_hub)?.mutate()?.let { drawable ->
            drawable.setTint(iconTintColor)
            drawable.setBounds(inset, inset, safeSize - inset, safeSize - inset)
            drawable.draw(canvas)
        }
        return out
    }

    fun renderGhostSlotBitmap(
        sizePx: Int,
        fillColor: Int,
        borderColor: Int,
        plusColor: Int,
    ): Bitmap {
        val safeSize = sizePx.coerceIn(48, 128)
        val out = Bitmap.createBitmap(safeSize, safeSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cx = safeSize * 0.5f
        val cy = safeSize * 0.5f
        val strokeW = max(1.5f, safeSize * 0.024f)
        val radius = cx - strokeW

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fillColor
        }
        canvas.drawCircle(cx, cy, radius, bgPaint)

        val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            color = borderColor
            pathEffect = DashPathEffect(floatArrayOf(safeSize * 0.11f, safeSize * 0.08f), 0f)
        }
        canvas.drawCircle(cx, cy, radius, dashPaint)

        val plusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = plusColor
            strokeWidth = max(2f, safeSize * 0.055f)
            strokeCap = Paint.Cap.ROUND
        }
        val arm = safeSize * 0.16f
        canvas.drawLine(cx - arm, cy, cx + arm, cy, plusPaint)
        canvas.drawLine(cx, cy - arm, cx, cy + arm, plusPaint)
        return out
    }

    private fun hasTransparentMargin(bitmap: Bitmap): Boolean {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 4 || h <= 4) return false
        val padX = max(1, (w * 0.08f).toInt())
        val padY = max(1, (h * 0.08f).toInt())
        // If all 4 cardinal points just inside the circle boundary are opaque,
        // the icon is already a full circular/squircle badge — no white backing plate needed.
        val cardinalPoints = listOf(
            w / 2 to padY,
            w / 2 to h - 1 - padY,
            padX to h / 2,
            w - 1 - padX to h / 2,
        )
        val hasOpaqueShape = cardinalPoints.all { (x, y) ->
            Color.alpha(bitmap.getPixel(x, y)) >= 230
        }
        return !hasOpaqueShape
    }
}
