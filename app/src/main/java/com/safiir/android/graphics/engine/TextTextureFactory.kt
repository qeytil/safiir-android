package com.safiir.android.graphics.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import com.safiir.android.graphics.document.TextAlign
import com.safiir.android.graphics.document.TextSpec
import com.safiir.android.graphics.document.TextWeight

object TextTextureFactory {

    fun render(spec: TextSpec): Bitmap {
        val lines = spec.text.split('\n')
        val baseSize = spec.sizeSp.coerceIn(8f, 512f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = baseSize * 2f
            typeface = typefaceFor(spec.weight)
            textAlign = Paint.Align.LEFT
            letterSpacing = if (baseSize > 0f) spec.tracking / baseSize else 0f
        }
        val metrics = paint.fontMetrics
        val lineHeight = (metrics.descent - metrics.ascent) * spec.lineHeight.coerceIn(0.5f, 4f)
        val widths = lines.map { paint.measureText(it) }
        val maxWidth = (widths.maxOrNull() ?: 1f)
        val width = maxWidth.toInt().coerceAtLeast(1) + 8
        val height = (lineHeight * lines.size).toInt().coerceAtLeast(1) + 8
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        var y = -metrics.ascent + 4f
        for ((index, line) in lines.withIndex()) {
            val x = when (spec.align) {
                TextAlign.LEFT -> 4f
                TextAlign.CENTER -> (width - widths[index]) / 2f
                TextAlign.RIGHT -> width - widths[index] - 4f
            }
            canvas.drawText(line, x, y, paint)
            y += lineHeight
        }
        return bitmap
    }

    private fun typefaceFor(weight: TextWeight): Typeface = when (weight) {
        TextWeight.NORMAL -> Typeface.SANS_SERIF
        TextWeight.MEDIUM -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
        TextWeight.BOLD -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
}
