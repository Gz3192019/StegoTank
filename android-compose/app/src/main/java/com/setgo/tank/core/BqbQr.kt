package com.setgo.tank.core

import android.graphics.Bitmap
import android.graphics.Matrix
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 表情包混淆 - 本地二维码识别。
 * 站点已下线远端 ali-esa 二维码接口，改为浏览器本地 qr-scanner-wechat；
 * 这里用本地 ZXing core 做离线解码，不依赖网络，也不额外引入原生库。
 * 除原图外，会再尝试小图放大与 90° 旋转，兼容截图留白多、横置二维码。
 */
internal object BqbQr {

    suspend fun decode(bitmap: Bitmap): String? = withContext(Dispatchers.Default) {
        decodeOnce(bitmap)?.let { return@withContext it }

        // 小图放大后再扫一次（截图里的二维码常常只有几十像素）
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest in 1 until 900) {
            val scale = 1200f / longest
            val scaled = runCatching {
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * scale).toInt().coerceAtLeast(1),
                    (bitmap.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            }.getOrNull()
            if (scaled != null && scaled !== bitmap) {
                decodeOnce(scaled)?.let {
                    scaled.recycle()
                    return@withContext it
                }
                scaled.recycle()
            }
        }

        // 横置 / 倒置截图：旋转 90°、180°、270° 再试
        if (longest <= 2600) {
            val matrix = Matrix()
            matrix.postRotate(90f)
            val rotated = runCatching {
                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            }.getOrNull()
            if (rotated != null && rotated !== bitmap) {
                val base: Bitmap = rotated
                var current: Bitmap = base
                var hit: String? = null
                for (i in 0 until 3) {
                    if (i > 0) {
                        val next: Bitmap = runCatching {
                            Bitmap.createBitmap(current, 0, 0, current.width, current.height, matrix, true)
                        }.getOrNull() ?: break
                        if (current !== base && current !== bitmap) current.recycle()
                        current = next
                    }
                    hit = decodeOnce(current)
                    if (hit != null) break
                }
                if (current !== base && current !== bitmap) current.recycle()
                base.recycle()
                if (hit != null) return@withContext hit
            }
        }
        null
    }

    private fun decodeOnce(bitmap: Bitmap): String? {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return null
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val source = RGBLuminanceSource(w, h, pixels)
        val hints = mapOf(
            DecodeHintType.TRY_HARDER to true,
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)
        )
        val reader = MultiFormatReader().apply { setHints(hints) }
        return runCatching {
            reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
        }.getOrNull() ?: runCatching {
            reader.reset()
            reader.decodeWithState(BinaryBitmap(GlobalHistogramBinarizer(source))).text
        }.getOrNull()
    }
}