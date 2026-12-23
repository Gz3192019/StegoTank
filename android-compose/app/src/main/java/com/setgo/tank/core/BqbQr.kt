package com.setgo.tank.core

import android.graphics.Bitmap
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
 */
internal object BqbQr {

    suspend fun decode(bitmap: Bitmap): String? = withContext(Dispatchers.Default) {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return@withContext null
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val source = RGBLuminanceSource(w, h, pixels)
        val hints = mapOf(
            DecodeHintType.TRY_HARDER to true,
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)
        )
        runCatching {
            MultiFormatReader().apply { setHints(hints) }
                .decode(BinaryBitmap(HybridBinarizer(source))).text
        }.getOrNull() ?: runCatching {
            MultiFormatReader().apply { setHints(hints) }
                .decode(BinaryBitmap(GlobalHistogramBinarizer(source))).text
        }.getOrNull()
    }
}