package com.setgo.tank.core

import android.graphics.Bitmap

/**
 * LSB 痕迹可视化：对比载体与隐写图的像素差。
 * LSB 写入只改动 RGB 最低 1~2 位（差值 0..3），正常肉眼看不出；
 * 这里把差值映射成深色底 + 青色/琥珀色高亮，让被改写的像素分布一眼可见。
 */
object LsbDiff {
    const val BG_ARGB: Int = 0xFF14161C.toInt()
    private const val ONE_BIT = 0xFF27C4B8.toInt()  // 差值 1：青色
    private const val TWO_BIT = 0xFFFFB020.toInt()  // 差值 2：琥珀
    private const val THREE_BIT = 0xFFFF5A5F.toInt() // 差值 3：珊瑚红

    fun diffPixels(before: IntArray, after: IntArray): IntArray {
        require(before.size == after.size) { "pixel arrays must have same size" }
        val out = IntArray(before.size)
        for (i in before.indices) out[i] = heatColor(before[i], after[i])
        return out
    }

    fun changedCount(before: IntArray, after: IntArray): Int {
        require(before.size == after.size) { "pixel arrays must have same size" }
        var count = 0
        for (i in before.indices) if (before[i] != after[i]) count++
        return count
    }

    fun heatColor(c1: Int, c2: Int): Int {
        val dr = kotlin.math.abs(((c1 shr 16) and 0xFF) - ((c2 shr 16) and 0xFF))
        val dg = kotlin.math.abs(((c1 shr 8) and 0xFF) - ((c2 shr 8) and 0xFF))
        val db = kotlin.math.abs((c1 and 0xFF) - (c2 and 0xFF))
        return when (maxOf(dr, dg, db)) {
            0 -> BG_ARGB
            1 -> ONE_BIT
            2 -> TWO_BIT
            else -> THREE_BIT
        }
    }

    /** 生成与原图同尺寸的差值热力图，最大边限制到 maxSide 防止超大图占用内存。 */
    fun renderTrace(carrier: Bitmap?, stego: Bitmap?, maxSide: Int = 1280): Pair<Bitmap?, Float> {
        if (carrier == null || stego == null) return null to 0f
        val w = minOf(carrier.width, stego.width)
        val h = minOf(carrier.height, stego.height)
        if (w <= 0 || h <= 0) return null to 0f
        val scale = minOf(1f, maxSide.toFloat() / maxOf(w, h))
        val tw = (w * scale).toInt().coerceAtLeast(1)
        val th = (h * scale).toInt().coerceAtLeast(1)
        val a = Bitmap.createScaledBitmap(carrier, tw, th, false)
        val b = Bitmap.createScaledBitmap(stego, tw, th, false)
        val pa = IntArray(tw * th)
        val pb = IntArray(tw * th)
        a.getPixels(pa, 0, tw, 0, 0, tw, th)
        b.getPixels(pb, 0, tw, 0, 0, tw, th)
        if (a !== carrier) a.recycle()
        if (b !== stego) b.recycle()
        val ratio = if (pa.isEmpty()) 0f else changedCount(pa, pb).toFloat() / pa.size
        val out = Bitmap.createBitmap(diffPixels(pa, pb), tw, th, Bitmap.Config.ARGB_8888)
        return out to ratio
    }
}
