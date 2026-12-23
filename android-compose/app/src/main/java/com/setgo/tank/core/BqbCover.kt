package com.setgo.tank.core

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface

/**
 * 封面合成（纯本地）。参数对照站点 showBaseImage / addWatermarkToCanvas：
 * 600×600 画布，底图铺满；左上白色圆角标签 + 灰描边 + 黑色水印文字（大写）。
 */
internal object BqbCover {

    /**
     * @param base 底图（固定底图或自选自定义底图）
     * @param watermark 水印文字（内部转大写）
     * @param size 画布边长，站点固定 600
     */
    fun compose(base: Bitmap, watermark: String, size: Int = BqbConstants.COVER_SIZE): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        val scaled = Bitmap.createScaledBitmap(base, size, size, true)
        canvas.drawBitmap(scaled, 0f, 0f, null)
        if (scaled != base) scaled.recycle()
        if (watermark.isNotBlank()) {
            addWatermark(canvas, size, size, watermark.uppercase(), 24)
        }
        return out
    }

    private fun addWatermark(canvas: Canvas, w: Int, h: Int, text: String, fontSize: Int) {
        val inset = 12
        val originX = 20
        val originY = 40
        val radius = 8

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.DEFAULT_BOLD
            textSize = fontSize.toFloat()
            textAlign = Paint.Align.LEFT
        }
        val textWidth = textPaint.measureText(text)
        val boxW = textWidth + inset * 2
        val boxH = fontSize + inset * 2

        val path = roundedRectPath(
            originX.toFloat(), originY.toFloat(), boxW, boxH.toFloat(), radius.toFloat()
        )

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#999999")
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        canvas.drawPath(path, fillPaint)
        canvas.drawPath(path, strokePaint)

        // 站点 textBaseline="top"：文字顶部落在 originY+inset；Android 需用 ascent 换算 baseline
        val baseline = (originY + inset).toFloat() - textPaint.ascent()
        canvas.drawText(text, (originX + inset).toFloat(), baseline, textPaint)
    }

    private fun roundedRectPath(x: Float, y: Float, w: Float, h: Float, r: Float): Path {
        val path = Path()
        path.moveTo(x + r, y)
        path.lineTo(x + w - r, y)
        path.quadTo(x + w, y, x + w, y + r)
        path.lineTo(x + w, y + h - r)
        path.quadTo(x + w, y + h, x + w - r, y + h)
        path.lineTo(x + r, y + h)
        path.quadTo(x, y + h, x, y + h - r)
        path.lineTo(x, y + r)
        path.quadTo(x, y, x + r, y)
        path.close()
        return path
    }
}
