package com.apexinvest.app.ui.widgets

import android.graphics.*
import android.graphics.Paint.Style
import androidx.compose.ui.graphics.toArgb
import com.apexinvest.app.ui.theme.*

object WidgetUtils {

    /**
     * Renders a premium doughnut chart for the widget.
     */
    fun drawDoughnutChart(
        width: Int,
        height: Int,
        values: List<Double>,
        isDark: Boolean
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val strokeWidth = width * 0.15f
        
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Style.STROKE
            this.strokeWidth = strokeWidth
            strokeCap = Paint.Cap.BUTT
        }

        val rect = RectF(
            strokeWidth / 2 + 2,
            strokeWidth / 2 + 2,
            width - strokeWidth / 2 - 2,
            height - strokeWidth / 2 - 2
        )

        val total = values.sum().coerceAtLeast(1.0)
        var currentAngle = -90f

        val colors = listOf(
            BrandPurple.toArgb(),
            TrendGreen.toArgb(),
            TrendBlue.toArgb(),
            TrendOrange.toArgb(),
            TrendRed.toArgb()
        )

        values.forEachIndexed { index, value ->
            val sweepAngle = ((value / total) * 360f).toFloat()
            paint.color = colors[index % colors.size]
            canvas.drawArc(rect, currentAngle, sweepAngle - 2f, false, paint)
            currentAngle += sweepAngle
        }

        return bitmap
    }

    /**
     * Renders a DNA sentiment gauge for the widget.
     */
    fun drawDnaGauge(
        width: Int,
        height: Int,
        score: Double, // -1.0 to 1.0
        isDark: Boolean
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val strokeWidth = width * 0.12f
        
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Style.STROKE
            this.strokeWidth = strokeWidth
            strokeCap = Paint.Cap.ROUND
        }

        val rect = RectF(
            strokeWidth / 2 + 4,
            strokeWidth / 2 + 4,
            width - strokeWidth / 2 - 4,
            height - strokeWidth / 2 - 4
        )

        // Background track
        paint.color = if (isDark) 0x22FFFFFF else 0x11000000
        canvas.drawArc(rect, 140f, 260f, false, paint)

        // Sentiment color
        val progress = ((score + 1.0) / 2.0).coerceIn(0.0, 1.0)
        paint.color = when {
            progress < 0.4 -> TrendRed.toArgb()
            progress > 0.6 -> TrendGreen.toArgb()
            else -> 0xFFFFB300.toInt()
        }

        canvas.drawArc(rect, 140f, (260f * progress).toFloat(), false, paint)

        return bitmap
    }
}
