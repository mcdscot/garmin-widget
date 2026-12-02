package com.garminwidget.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

object WidgetChartRenderer {

    fun renderProgressBar(
        progress: Float,
        fillColor: Int,
        trackColor: Int = 0xFF1E293B.toInt(),
        widthPx: Int = 200,
        heightPx: Int = 12,
    ): Bitmap {
        val clamped = progress.coerceIn(0f, 1f)
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val radius = heightPx / 2f

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = trackColor }
        canvas.drawRoundRect(RectF(0f, 0f, widthPx.toFloat(), heightPx.toFloat()), radius, radius, trackPaint)

        val fillWidth = (widthPx * clamped).coerceAtLeast(if (clamped > 0f) heightPx.toFloat() else 0f)
        if (fillWidth > 0f) {
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fillColor }
            canvas.drawRoundRect(RectF(0f, 0f, fillWidth, heightPx.toFloat()), radius, radius, fillPaint)
        }
        return bitmap
    }

    fun renderSleepStagesBar(
        deepSeconds: Int,
        lightSeconds: Int,
        remSeconds: Int,
        awakeSeconds: Int,
        widthPx: Int = 240,
        heightPx: Int = 14,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val total = (deepSeconds + lightSeconds + remSeconds + awakeSeconds).coerceAtLeast(1)
        val radius = heightPx / 2f

        val clipPath = Path().apply {
            addRoundRect(RectF(0f, 0f, widthPx.toFloat(), heightPx.toFloat()), radius, radius, Path.Direction.CW)
        }
        canvas.clipPath(clipPath)

        val segments = listOf(
            deepSeconds to 0xFF38BDF8.toInt(),  // Deep - Sky Blue
            lightSeconds to 0xFF818CF8.toInt(), // Light - Indigo
            remSeconds to 0xFFC084FC.toInt(),   // REM - Purple
            awakeSeconds to 0xFFF59E0B.toInt(), // Awake - Amber
        )

        var x = 0f
        val gap = 4f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        segments.forEach { (seconds, color) ->
            if (seconds <= 0) return@forEach
            val w = (seconds.toFloat() / total) * widthPx
            paint.color = color
            canvas.drawRect(x, 0f, (x + w - gap).coerceAtLeast(x + 2f), heightPx.toFloat(), paint)
            x += w
        }
        return bitmap
    }

    fun renderBodyBatterySparkline(
        points: List<Int>,
        strokeColor: Int = 0xFF38BDF8.toInt(),
        widthPx: Int = 180,
        heightPx: Int = 60,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (points.size < 2) return bitmap

        val padX = 8f
        val padY = 8f
        val drawW = widthPx - padX * 2
        val drawH = heightPx - padY * 2
        val stepX = drawW / (points.size - 1)

        val path = Path()
        var lastX = padX
        var lastY = padY + drawH / 2f

        points.forEachIndexed { idx, value ->
            val clamped = value.coerceIn(0, 100)
            val x = padX + idx * stepX
            val y = padY + drawH * (1f - clamped / 100f)
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            lastX = x
            lastY = y
        }

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = strokeColor
            style = Paint.Style.STROKE
            strokeWidth = 4.5f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(path, linePaint)

        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = strokeColor
            style = Paint.Style.FILL
        }
        canvas.drawCircle(lastX, lastY, 6f, dotPaint)
        return bitmap
    }
}
