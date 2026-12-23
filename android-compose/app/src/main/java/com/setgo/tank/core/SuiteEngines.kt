package com.setgo.tank.core

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * 图隐套件三大图片玩法引擎：
 * - 幻影坦克 Mirage Tank：PNG Alpha 双背景显像（白底=表图，黑底=里图）
 * - 光棱坦克 Prism Tank：亮度/曝光技巧（正常亮度=表图，拉曝光=里图）
 * - 图片混淆 Arnold：双模猫映射像素置乱（尺寸不变，同参可逆）
 */
object SuiteEngines {

    // ---------- 幻影坦克 ----------

    /**
     * 合成幻影坦克图。
     * 白背景显示表图，黑背景显示里图（透明通道双显）。
     * gray=true 灰度模式（最精确）：a = (I-T)/255 + 1，输出灰度；
     * gray=false 彩色模式：逐通道 a = (Ic-Tc)/255 + 1。
     * frontBright 额外提亮表图、backDark 额外压暗里图可增强效果；scale 为输出缩放（1=原大）。
     */
    /**
     * 合成幻影坦克图（全彩参数版，参考 TankFactory/Mirage_Colored）。
     * 白背景显示表图，黑背景显示里图（透明通道双显）。
     *
     * @param backMix   里图混合权重 0~1：越大里图越保真（渐近灰度解），越小表图越保真（渐近彩色解）
     * @param frontGain 表图亮度（色阶缩放）0.2~3，1=原样
     * @param frontDesat 表图去色程度 0~1：0 全彩，1 全灰
     * @param backGain  里图亮度（色阶缩放）0.2~3，1=原样
     * @param backDesat 里图去色程度 0~1
     * @param scale     输出缩放（1=原大）
     */
    fun mirageTank(
        front: Bitmap, back: Bitmap,
        backMix: Float = 0.5f,
        frontGain: Float = 1f,
        frontDesat: Float = 0f,
        backGain: Float = 1f,
        backDesat: Float = 0f,
        scale: Float = 1f
    ): Bitmap {
        val w0 = max(front.width, back.width)
        val h0 = max(front.height, back.height)
        val sc = scale.coerceIn(0.25f, 1f)
        val w = (w0 * sc).toInt().coerceAtLeast(1)
        val h = (h0 * sc).toInt().coerceAtLeast(1)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val fScaled = scaleToContain(front, w, h)
        val bScaled = scaleToContain(back, w, h)
        val fx = (w - fScaled.width) / 2; val fy = (h - fScaled.height) / 2
        val bx = (w - bScaled.width) / 2; val by = (h - bScaled.height) / 2
        val fg = frontGain.coerceIn(0.2f, 3f)
        val bg = backGain.coerceIn(0.2f, 3f)
        val fd = frontDesat.coerceIn(0f, 1f)
        val bd = backDesat.coerceIn(0f, 1f)
        val mix = backMix.coerceIn(0f, 1f)
        val oneFd = 1f - fd; val oneBd = 1f - bd; val oneMix = 1f - mix
        // 批量读写像素 + 标量计算，消除逐像素 getPixel/setPixel 与 intArrayOf/FloatArray/intArray 分配
        val fw = fScaled.width; val fh = fScaled.height
        val bw = bScaled.width; val bh = bScaled.height
        val fPx = IntArray(fw * fh)
        val bPx = IntArray(bw * bh)
        fScaled.getPixels(fPx, 0, fw, 0, 0, fw, fh)
        bScaled.getPixels(bPx, 0, bw, 0, 0, bw, bh)
        val outPx = IntArray(w * h)
        var idx = 0
        for (y in 0 until h) {
            val finY = y >= fy && y < fy + fh
            val binY = y >= by && y < by + bh
            for (x in 0 until w) {
                val f = if (finY && x >= fx && x < fx + fw) fPx[(y - fy) * fw + (x - fx)] else 0xFFFFFFFF.toInt()
                val b = if (binY && x >= bx && x < bx + bw) bPx[(y - by) * bw + (x - bx)] else 0xFF000000.toInt()
                // 表图：增益（色阶缩放）+ 去色
                val fR0 = (((f ushr 16) and 0xFF) * fg).toInt().coerceAtMost(255)
                val fG0 = (((f ushr 8) and 0xFF) * fg).toInt().coerceAtMost(255)
                val fB0 = ((f and 0xFF) * fg).toInt().coerceAtMost(255)
                val fL = lum(fR0, fG0, fB0)
                val tR = (fR0 * oneFd + fL * fd).toInt()
                val tG = (fG0 * oneFd + fL * fd).toInt()
                val tB = (fB0 * oneFd + fL * fd).toInt()
                // 里图：增益 + 去色
                val bR0 = (((b ushr 16) and 0xFF) * bg).toInt().coerceAtMost(255)
                val bG0 = (((b ushr 8) and 0xFF) * bg).toInt().coerceAtMost(255)
                val bB0 = ((b and 0xFF) * bg).toInt().coerceAtMost(255)
                val bL = lum(bR0, bG0, bB0)
                val iR = (bR0 * oneBd + bL * bd).toInt()
                val iG = (bG0 * oneBd + bL * bd).toInt()
                val iB = (bB0 * oneBd + bL * bd).toInt()
                // 灰度解（理论精确：白底=表亮度、黑底=里亮度）
                val aG = ((bL - fL) / 255.0 + 1.0).coerceIn(0.05, 1.0)
                // 彩色逐通道解
                var acR = (iR - tR) / 255.0 + 1.0; acR = acR.coerceIn(0.05, 1.0)
                var acG = (iG - tG) / 255.0 + 1.0; acG = acG.coerceIn(0.05, 1.0)
                var acB = (iB - tB) / 255.0 + 1.0; acB = acB.coerceIn(0.05, 1.0)
                val aMin = minOf(acR, acG, acB)
                val rgbR = (iR / acR).toFloat().coerceAtMost(255f)
                val rgbG = (iG / acG).toFloat().coerceAtMost(255f)
                val rgbB = (iB / acB).toFloat().coerceAtMost(255f)
                // 混合权重：alpha 在灰度解与彩色解之间插值；RGB 同步插值
                val aEff = (aG * mix + aMin * oneMix).coerceIn(0.05, 1.0)
                val r = (rgbR * oneMix + (iR / aEff) * mix).toInt().coerceAtMost(255)
                val g = (rgbG * oneMix + (iG / aEff) * mix).toInt().coerceAtMost(255)
                val bl = (rgbB * oneMix + (iB / aEff) * mix).toInt().coerceAtMost(255)
                outPx[idx++] = ((aEff * 255).toInt() shl 24) or (r shl 16) or (g shl 8) or bl
            }
        }
        out.setPixels(outPx, 0, w, 0, 0, w, h)
        if (fScaled !== front) fScaled.recycle()
        if (bScaled !== back) bScaled.recycle()
        return out
    }

    /** 等比缩放到目标画布内（contain），不足画布时透明填充由调用方控制。 */
    /** 预览降采样：最长边缩到 maxSide，供滑块实时预览使用（全分辨率留给最终结果/保存） */
    fun previewOf(bmp: Bitmap, maxSide: Int = 480): Bitmap {
        val m = max(bmp.width, bmp.height)
        if (m <= maxSide) return bmp
        val sc = maxSide.toFloat() / m
        val w = (bmp.width * sc).toInt().coerceAtLeast(1)
        val h = (bmp.height * sc).toInt().coerceAtLeast(1)
        return scaleToContain(bmp, w, h)
    }

    private fun scaleToContain(src: Bitmap, w: Int, h: Int): Bitmap {
        if (src.width == w && src.height == h) return src
        val s = minOf(w.toFloat() / src.width, h.toFloat() / src.height)
        val nw = (src.width * s).toInt().coerceAtLeast(1)
        val nh = (src.height * s).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, nw, nh, true)
    }

    /** 把带透明通道的图叠加到指定背景色上，用于预览幻影坦克效果。 */
    fun compositeOn(bmp: Bitmap, background: Int): Bitmap {
        val w = bmp.width; val h = bmp.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val bgR = (background shr 16) and 0xFF
        val bgG = (background shr 8) and 0xFF
        val bgB = background and 0xFF
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        val outPx = IntArray(w * h)
        for (i in 0 until w * h) {
            val p = px[i]
            val a = ((p ushr 24) and 0xFF) / 255f
            val r = (((p ushr 16) and 0xFF) * a + bgR * (1 - a)).toInt().coerceIn(0, 255)
            val g = (((p ushr 8) and 0xFF) * a + bgG * (1 - a)).toInt().coerceIn(0, 255)
            val b = ((p and 0xFF) * a + bgB * (1 - a)).toInt().coerceIn(0, 255)
            outPx[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        out.setPixels(outPx, 0, w, 0, 0, w, h)
        return out
    }

    // ---------- 光棱坦克（原版算法，参考 Uyanide/Mirage_Decode） ----------

    /** 里图像素摆放方式（生成时按此模式把里图像素穿插进表图） */
    enum class PrismMethod(val label: String, val hint: String) {
        Chess("棋盘格", "斜线棋盘，隔一像素放里图"),
        Gap2("隔 2", "斜线隔 2 像素放里图"),
        Gap3("隔 3", "斜线隔 3 像素放里图"),
        Gap5("隔 5", "斜线隔 5 像素放里图"),
        Col1("奇偶列", "按列交替放里图"),
        Row1("奇偶行", "按行交替放里图")
    }

    /** 显影时表图区域像素的处理方式 */
    enum class CoverProcess(val label: String, val hint: String) {
        LuAvg("左上平均", "用左上邻居均值填充"),
        LCopy("复制左侧", "复制左边像素"),
        UCopy("复制上方", "复制上方像素"),
        Trans("透明", "置为透明（保留原图）"),
        Black("黑色", "置为黑色"),
        White("白色", "置为白色")
    }

    /**
     * 合成光棱坦克图（原版算法）。
     * 里图像素按 method 穿插到表图中：里图压缩到低亮度（×innerThreshold/255），
     * 表图压缩后加偏移（×u + coverThreshold）；反向模式两者互换偏移。
     * coverGray=true 时表图区域转灰度（原版"表图是否取灰度"）。
     */
    fun prismTank(
        front: Bitmap, back: Bitmap,
        innerThreshold: Int = 40,
        coverThreshold: Int = 60,
        method: PrismMethod = PrismMethod.Chess,
        coverGray: Boolean = true,
        reverse: Boolean = false
    ): Bitmap {
        val w = max(front.width, back.width)
        val h = max(front.height, back.height)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val fScaled = scaleToContain(front, w, h)
        val bScaled = scaleToContain(back, w, h)
        val fx = (w - fScaled.width) / 2; val fy = (h - fScaled.height) / 2
        val bx = (w - bScaled.width) / 2; val by = (h - bScaled.height) / 2
        val c = (innerThreshold / 255f).coerceIn(0f, 1f)
        val u = (1f - coverThreshold / 255f).coerceIn(0f, 1f)
        val off = (255 - innerThreshold).coerceIn(0, 255)
        val fw = fScaled.width; val fh = fScaled.height
        val bw = bScaled.width; val bh = bScaled.height
        val fPx = IntArray(fw * fh)
        val bPx = IntArray(bw * bh)
        fScaled.getPixels(fPx, 0, fw, 0, 0, fw, fh)
        bScaled.getPixels(bPx, 0, bw, 0, 0, bw, bh)
        val outPx = IntArray(w * h)
        var idx = 0
        for (y in 0 until h) {
            val finY = y >= fy && y < fy + fh
            val binY = y >= by && y < by + bh
            for (x in 0 until w) {
                val f = if (finY && x >= fx && x < fx + fw) fPx[(y - fy) * fw + (x - fx)] else 0xFFFFFFFF.toInt()
                val bk = if (binY && x >= bx && x < bx + bw) bPx[(y - by) * bw + (x - bx)] else 0xFF000000.toInt()
                val isInner = when (method) {
                    PrismMethod.Chess -> (x + y) % 2 == 0
                    PrismMethod.Gap2 -> (x + y) % 3 == 0
                    PrismMethod.Gap3 -> (x + y) % 4 == 0
                    PrismMethod.Gap5 -> (x + y) % 6 == 0
                    PrismMethod.Col1 -> x % 2 == 0
                    PrismMethod.Row1 -> y % 2 == 0
                }
                val r: Int; val g: Int; val b: Int
                if (isInner) {
                    // 里图像素：正向压缩到低亮度；反向压缩后加偏移（抬到高位）
                    val rr = (bk ushr 16) and 0xFF; val gg = (bk ushr 8) and 0xFF; val bb = bk and 0xFF
                    if (!reverse) {
                        r = (rr * c).toInt(); g = (gg * c).toInt(); b = (bb * c).toInt()
                    } else {
                        r = (rr * c).toInt() + off; g = (gg * c).toInt() + off; b = (bb * c).toInt() + off
                    }
                } else {
                    // 表图像素：正向压缩 + 偏移（保持较高亮度）；反向压缩到低亮度
                    val fr = (f ushr 16) and 0xFF; val fg0 = (f ushr 8) and 0xFF; val fb = f and 0xFF
                    val gray = lum(fr, fg0, fb)
                    val rr = if (coverGray) gray else fr
                    val gg = if (coverGray) gray else fg0
                    val bb = if (coverGray) gray else fb
                    if (!reverse) {
                        r = (rr * u).toInt() + coverThreshold
                        g = (gg * u).toInt() + coverThreshold
                        b = (bb * u).toInt() + coverThreshold
                    } else {
                        r = (rr * u).toInt(); g = (gg * u).toInt(); b = (bb * u).toInt()
                    }
                }
                outPx[idx++] = (0xFF shl 24) or
                    (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
            }
        }
        out.setPixels(outPx, 0, w, 0, 0, w, h)
        if (fScaled !== front) fScaled.recycle()
        if (bScaled !== back) bScaled.recycle()
        return out
    }

    /**
     * 光棱坦克显影（原版算法）：灰度低于（或高于）阈值视为里图区域并线性放大，
     * 其余为表图区域，按 cover 方式处理。reverse=true 时改为高于阈值放大。
     * 内部使用 IntArray 批量读写像素（替代逐像素 getPixel/setPixel），大图性能提升数倍。
     */
    fun prismReveal(
        bmp: Bitmap,
        threshold: Int = 120,
        reverse: Boolean = false,
        cover: CoverProcess = CoverProcess.LuAvg
    ): Bitmap {
        val w = bmp.width; val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        val out = IntArray(w * h)
        val th = threshold.coerceIn(1, 255)
        val e = if (reverse) 255f / (255 - th) else 255f / th
        for (y in 0 until h) {
            var idx = y * w
            for (x in 0 until w) {
                val p = px[idx]
                val pr = (p ushr 16) and 0xFF; val pg = (p ushr 8) and 0xFF; val pb = p and 0xFF
                val gray = lum(pr, pg, pb)
                val r: Int; val g: Int; val b: Int
                if (!reverse) {
                    if (gray <= th) {
                        r = (pr * e).toInt().coerceAtMost(255)
                        g = (pg * e).toInt().coerceAtMost(255)
                        b = (pb * e).toInt().coerceAtMost(255)
                    } else {
                        val c = processCoverArr(px, w, x, y, cover)
                        r = (c ushr 16) and 0xFF; g = (c ushr 8) and 0xFF; b = c and 0xFF
                    }
                } else {
                    if (gray >= th) {
                        r = ((pr - th) * e).toInt().coerceIn(0, 255)
                        g = ((pg - th) * e).toInt().coerceIn(0, 255)
                        b = ((pb - th) * e).toInt().coerceIn(0, 255)
                    } else {
                        val c = processCoverArr(px, w, x, y, cover)
                        r = (c ushr 16) and 0xFF; g = (c ushr 8) and 0xFF; b = c and 0xFF
                    }
                }
                out[idx] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                idx++
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /** IntArray 版表图区域处理（读数组，避免 native 像素访问） */
    private fun processCoverArr(px: IntArray, w: Int, x: Int, y: Int, cover: CoverProcess): Int {
        return when (cover) {
            CoverProcess.LuAvg -> {
                if (x > 0 && y > 0) {
                    val a = px[(y - 1) * w + (x - 1)]
                    val l = px[y * w + (x - 1)]
                    val u = px[(y - 1) * w + x]
                    Color.rgb(
                        (Color.red(a) + Color.red(l) + Color.red(u)) / 3,
                        (Color.green(a) + Color.green(l) + Color.green(u)) / 3,
                        (Color.blue(a) + Color.blue(l) + Color.blue(u)) / 3
                    )
                } else 0xFF000000.toInt()
            }
            CoverProcess.LCopy -> if (x > 0) px[y * w + (x - 1)] else 0xFF000000.toInt()
            CoverProcess.UCopy -> if (y > 0) px[(y - 1) * w + x] else 0xFF000000.toInt()
            CoverProcess.Trans -> 0x00000000
            CoverProcess.Black -> 0xFF000000.toInt()
            CoverProcess.White -> 0xFFFFFFFF.toInt()
        }
    }

    // ---------- 图片混淆（Arnold 猫映射，双模，尺寸不变） ----------

    /**
     * Arnold 置乱 / 还原。正向：x'=(x+y)%w, y'=(x+2y)%h；逆向：x=(2x'-y')%w, y=(-x'+y')%h。
     * reverse=false 置乱、true 还原；iterations 为迭代轮数（还原必须与置乱相同）。
     */
    fun arnold(bmp: Bitmap, iterations: Int, reverse: Boolean): Bitmap {
        val w = bmp.width; val h = bmp.height
        val n = iterations.coerceIn(1, 20)
        // IntArray 双缓冲原地轮换，替代每轮创建位图 + 逐像素 getPixel/setPixel
        var src = IntArray(w * h)
        bmp.getPixels(src, 0, w, 0, 0, w, h)
        var dst = IntArray(w * h)
        for (it in 0 until n) {
            if (reverse) {
                for (y in 0 until h) {
                    val row = y * w
                    for (x in 0 until w) {
                        val nx = mod(2 * x - y, w)
                        val ny = mod(-x + y, h)
                        dst[ny * w + nx] = src[row + x]
                    }
                }
            } else {
                for (y in 0 until h) {
                    val row = y * w
                    val y2 = 2 * y
                    for (x in 0 until w) {
                        val nx = mod(x + y, w)
                        val ny = mod(x + y2, h)
                        dst[ny * w + nx] = src[row + x]
                    }
                }
            }
            val t = src; src = dst; dst = t
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(src, 0, w, 0, 0, w, h)
        return out
    }

    private fun mod(v: Int, m: Int): Int {
        val r = v % m
        return if (r < 0) r + m else r
    }

    private fun lum(r: Int, g: Int, b: Int): Int =
        ((299 * r + 587 * g + 114 * b) / 1000).coerceIn(0, 255)

    private fun lum(c: Int): Int = lum(Color.red(c), Color.green(c), Color.blue(c))

    // ---------- 图片混淆（小番茄 + PicEncrypt / ybzj 兼容 + 其他可逆算法） ----------

    enum class ScrambleAlgo(val label: String, val needsKey: Boolean, val hint: String) {
        Tomato("小番茄", false, "Gilbert 曲线 + 黄金分割偏移，兼容在线小番茄混淆/解混淆（免密钥）"),
        Block("方块混淆", true, "PicEncrypt/ybzj 方块混淆：32×32 方块位置打乱（任意字符串密钥）"),
        RowPixel("行像素", true, "PicEncrypt/ybzj 行像素混淆：逐行像素重排（任意字符串密钥）"),
        PerPixel("全像素", true, "PicEncrypt/ybzj 全像素混淆：行列同时置乱（任意字符串密钥）"),
        PicEncryptRow("行模式", true, "PicEncrypt/ybzj 行模式混淆：逻辑斯蒂混沌置乱（小数密钥，如 0.168437）"),
        PicEncryptRowColumn("行列混淆", true, "PicEncrypt/ybzj 行列混淆：行列双重混沌置乱（小数密钥）"),
        Sort("排序", false, "按亮度稳定排序，无密钥"),
        Random("种子随机", true, "种子随机全局置乱（任意字符串）")
    }

    /**
     * 多算法图片混淆 / 还原。所有算法可逆：混淆与还原必须使用相同算法与密钥。
     * - Tomato：与网络「小番茄图片混淆」逐像素兼容（Gilbert 曲线 + 黄金分割偏移，免密钥；可选浮点倍率）。
     * - Block / RowPixel / PerPixel / PicEncryptRow / PicEncryptRowColumn：与 PicEncrypt / ybzj 五种模式兼容。
     *   Block 遇到非 32 倍数尺寸会补边到 32 的倍数（与 ybzj 一致，输出尺寸可能变大）。
     * 密钥要求：PicEncryptRow / PicEncryptRowColumn 为浮点；其余字符串算法任意字符串（按 UTF-8 取 MD5）；Sort 忽略密钥。
     */
    fun obfuscate(bmp: Bitmap, algo: ScrambleAlgo, key: String, reverse: Boolean): Bitmap {
        val w = bmp.width; val h = bmp.height
        val n = w * h
        val px = IntArray(n)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        var outW = w; var outH = h; var outPx = px
        when (algo) {
            ScrambleAlgo.Tomato -> {
                // 与 ybzj / 在线小番茄一致：offset = round((√5-1)/2 × N × key)，默认 key = 1
                val scale = key.trim().toDoubleOrNull() ?: 1.0
                val rawOff = Math.round(((Math.sqrt(5.0) - 1.0) / 2.0) * n * scale)
                val off = (((rawOff % n) + n) % n).toInt()
                val curve = gilbertCurve(w, h)
                val tmp = IntArray(n)
                if (!reverse) {
                    for (i in 0 until n) tmp[curve[(i + off) % n]] = px[curve[i]]
                } else {
                    for (i in 0 until n) tmp[curve[i]] = px[curve[(i + off) % n]]
                }
                outPx = tmp
            }
            ScrambleAlgo.Block -> {
                // PicEncrypt BlockScramble：32×32 方块位置打乱，非整倍尺寸先补边到 32 的倍数
                val xArr = md5Shuffle(32, key)
                val yArr = md5Shuffle(32, key)
                val bw = if (w % 32 > 0) w + 32 - w % 32 else w
                val bh = if (h % 32 > 0) h + 32 - h % 32 else h
                val blockW = bw / 32
                val blockH = bh / 32
                val out = IntArray(bw * bh)
                if (!reverse) {
                    for (i in 0 until bw) {
                        for (j in 0 until bh) {
                            var nn = j
                            var m = (xArr[(nn / blockH) % 32] * blockW + i) % bw
                            m = xArr[m / blockW] * blockW + m % blockW
                            nn = (yArr[(m / blockW) % 32] * blockH + nn) % bh
                            nn = yArr[nn / blockH] * blockH + nn % blockH
                            out[i + j * bw] = px[(m % w) + (nn % h) * w]
                        }
                    }
                } else {
                    for (i in 0 until bw) {
                        for (j in 0 until bh) {
                            var nn = j
                            var m = (xArr[(nn / blockH) % 32] * blockW + i) % bw
                            m = xArr[m / blockW] * blockW + m % blockW
                            nn = (yArr[(m / blockW) % 32] * blockH + nn) % bh
                            nn = yArr[nn / blockH] * blockH + nn % blockH
                            out[m + nn * bw] = px[(i % w) + (j % h) * w]
                        }
                    }
                }
                outW = bw; outH = bh; outPx = out
            }
            ScrambleAlgo.RowPixel -> {
                // PicEncrypt RowPixelScramble：xArray = MD5(key + i) Fisher-Yates，逐行像素重排
                val xArr = md5Shuffle(w, key)
                val out = IntArray(n)
                if (!reverse) {
                    for (i in 0 until w) {
                        for (j in 0 until h) {
                            val m = xArr[(xArr[j % w] + i) % w]
                            out[i + j * w] = px[m + j * w]
                        }
                    }
                } else {
                    for (i in 0 until w) {
                        for (j in 0 until h) {
                            val m = xArr[(xArr[j % w] + i) % w]
                            out[m + j * w] = px[i + j * w]
                        }
                    }
                }
                outPx = out
            }
            ScrambleAlgo.PerPixel -> {
                // PicEncrypt PerPixelScramble：行列同时按 xArray / yArray 置换（对应 ybzj「全像素混淆」）
                val xArr = md5Shuffle(w, key)
                val yArr = md5Shuffle(h, key)
                val out = IntArray(n)
                if (!reverse) {
                    for (i in 0 until w) {
                        for (j in 0 until h) {
                            val m = xArr[(xArr[j % w] + i) % w]
                            val nn = yArr[(yArr[m % h] + j) % h]
                            out[i + j * w] = px[m + nn * w]
                        }
                    }
                } else {
                    for (i in 0 until w) {
                        for (j in 0 until h) {
                            val m = xArr[(xArr[j % w] + i) % w]
                            val nn = yArr[(yArr[m % h] + j) % h]
                            out[m + nn * w] = px[i + j * w]
                        }
                    }
                }
                outPx = out
            }
            ScrambleAlgo.PicEncryptRow -> {
                // PicEncrypt RowScramble：单组逻辑斯蒂混沌序列（x1 = key）按列置换
                val k = key.trim().toDoubleOrNull() ?: 0.114514
                val positions = logisticPositions(k, w).first
                val out = IntArray(n)
                for (i in 0 until w) {
                    val m = positions[i]
                    for (j in 0 until h) {
                        val o = j * w
                        if (!reverse) out[i + o] = px[m + o] else out[m + o] = px[i + o]
                    }
                }
                outPx = out
            }
            ScrambleAlgo.PicEncryptRowColumn -> {
                // PicEncrypt RowColumnScramble：先逐行（宽度混沌）再逐列（高度混沌），密钥链式续接
                val k = key.trim().toDoubleOrNull() ?: 0.114514
                val out = px.copyOf()
                var x = k
                if (!reverse) {
                    // 第一遍：newPixels 为原图快照，逐行把像素按宽度混沌序列写回 px
                    for (j in 0 until h) {
                        val pair = logisticPositions(x, w); x = pair.second
                        val pos = pair.first
                        val o = j * w
                        for (i in 0 until w) px[i + o] = out[pos[i] + o]
                    }
                    // 第二遍：逐列按高度混沌序列写入 newPixels
                    x = k
                    for (i in 0 until w) {
                        val pair = logisticPositions(x, h); x = pair.second
                        val pos = pair.first
                        for (j in 0 until h) out[i + j * w] = px[i + pos[j] * w]
                    }
                    outPx = out
                } else {
                    val work = px.copyOf()
                    for (i in 0 until w) {
                        val pair = logisticPositions(x, h); x = pair.second
                        val pos = pair.first
                        for (j in 0 until h) px[i + pos[j] * w] = out[i + j * w]
                    }
                    x = k
                    for (j in 0 until h) {
                        val pair = logisticPositions(x, w); x = pair.second
                        val pos = pair.first
                        val o = j * w
                        for (i in 0 until w) work[pos[i] + o] = px[i + o]
                    }
                    outPx = work
                }
            }
            ScrambleAlgo.Sort -> {
                // 亮度只有 0..255：稳定计数排序 O(n)，取代 sortedBy 的 O(n log n) 装箱比较
                val lums = ByteArray(n)
                val count = IntArray(256)
                for (i in 0 until n) {
                    val p = px[i]
                    val l = lum((p ushr 16) and 0xFF, (p ushr 8) and 0xFF, p and 0xFF)
                    lums[i] = l.toByte()
                    count[l]++
                }
                var acc = 0
                for (v in 0..255) { val c = count[v]; count[v] = acc; acc += c }
                val idx = IntArray(n)
                for (i in 0 until n) {
                    val l = lums[i].toInt() and 0xFF
                    idx[count[l]++] = i
                }
                val tmp = px.copyOf()
                if (!reverse) { for (i in 0 until n) px[i] = tmp[idx[i]] }
                else { for (i in 0 until n) px[idx[i]] = tmp[i] }
            }
            ScrambleAlgo.Random -> {
                val seed = key.hashCode().toLong()
                val perm = permutation(n, seed)
                if (reverse) applyInverse(px, perm) else applyPerm(px, perm)
            }
        }
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        out.setPixels(outPx, 0, outW, 0, 0, outW, outH)
        return out
    }

    /** PicEncrypt BasePixelScramble.shuffle：MD5(key + i) 前 7 位十六进制取模做 Fisher-Yates（与 Java 版逐字节一致） */
    private fun md5Shuffle(length: Int, key: String): IntArray {
        val arr = IntArray(length) { it }
        if (length <= 1) return arr
        val md = java.security.MessageDigest.getInstance("MD5")
        val hex = CharArray(32)
        val digits = "0123456789abcdef"
        for (i in length - 1 downTo 1) {
            val d = md.digest((key + i).toByteArray(Charsets.UTF_8))
            var p = 0
            for (b in d) {
                val v = b.toInt() and 0xFF
                hex[p++] = digits[v ushr 4]
                hex[p++] = digits[v and 0x0F]
            }
            var v = 0
            for (k in 0 until 7) {
                val c = hex[k]
                v = (v shl 4) or (if (c <= '9') (c - '0') else (c - 'a' + 10))
            }
            val rand = v % (i + 1)
            val t = arr[rand]; arr[rand] = arr[i]; arr[i] = t
        }
        return arr
    }

    /**
     * PicEncrypt BasePicEncryptScramble：generateLogistic(x1, n) 生成逻辑斯蒂映射并用
     * Arrays.sort(Comparator: a[0] > b[0] ? 1 : -1) 取排序位置；返回 positions 与第 n-1 项 x（用于行/列密钥续接）。
     */
    private fun logisticPositions(x1: Double, n: Int): Pair<IntArray, Double> {
        if (n <= 0) return IntArray(0) to x1
        val arr = Array(n) { DoubleArray(2) }
        var x = x1
        arr[0][0] = x; arr[0][1] = 0.0
        for (i in 1 until n) {
            x = 3.9999999 * x * (1 - x)
            arr[i][0] = x; arr[i][1] = i.toDouble()
        }
        val lastX = x
        java.util.Arrays.sort(arr, java.util.Comparator<DoubleArray> { a, b -> if (a[0] > b[0]) 1 else -1 })
        val positions = IntArray(n) { arr[it][1].toInt() }
        return positions to lastX
    }

    private fun permutation(n: Int, seed: Long): IntArray {
        val perm = IntArray(n) { it }
        val rnd = java.util.Random(seed)
        for (i in n - 1 downTo 1) {
            val j = rnd.nextInt(i + 1)
            val t = perm[i]; perm[i] = perm[j]; perm[j] = t
        }
        return perm
    }

    private fun applyPerm(px: IntArray, perm: IntArray) {
        val tmp = px.copyOf()
        for (i in px.indices) px[i] = tmp[perm[i]]
    }

    private fun applyInverse(px: IntArray, perm: IntArray) {
        val tmp = px.copyOf()
        for (i in px.indices) px[perm[i]] = tmp[i]
    }

    // ---------- Gilbert 空间填充曲线（与 jakubcerveny/gilbert 及在线小番茄实现一致） ----------

    /**
     * 生成覆盖 w×h 图像的 Gilbert 曲线访问顺序（恰好 w*h 个点）。
     * 算法：jakubcerveny/gilbert 官方 generate2d（BSD-2-Clause）——广义 Hilbert 空间填充曲线，
     * 对任意矩形直接递归分治，无 2 的幂限制、无越界点。
     */
    private fun gilbertCurve(w: Int, h: Int): IntArray {
        val curve = IntArray(w * h)
        var count = 0
        fun rec(x: Int, y: Int, ax: Int, ay: Int, bx: Int, by: Int) {
            val cw = abs(ax + ay)
            val ch = abs(bx + by)
            val dax = if (ax > 0) 1 else if (ax < 0) -1 else 0
            val day = if (ay > 0) 1 else if (ay < 0) -1 else 0
            val dbx = if (bx > 0) 1 else if (bx < 0) -1 else 0
            val dby = if (by > 0) 1 else if (by < 0) -1 else 0
            if (ch == 1) {
                var cx = x; var cy = y
                for (i in 0 until cw) { curve[count++] = cy * w + cx; cx += dax; cy += day }
                return
            }
            if (cw == 1) {
                var cx = x; var cy = y
                for (i in 0 until ch) { curve[count++] = cy * w + cx; cx += dbx; cy += dby }
                return
            }
            var ax2 = Math.floorDiv(ax, 2); var ay2 = Math.floorDiv(ay, 2)
            var bx2 = Math.floorDiv(bx, 2); var by2 = Math.floorDiv(by, 2)
            val w2 = abs(ax2 + ay2)
            val h2 = abs(bx2 + by2)
            if (2 * cw > 3 * ch) {
                if (w2 % 2 == 1 && cw > 2) { ax2 += dax; ay2 += day }
                rec(x, y, ax2, ay2, bx, by)
                rec(x + ax2, y + ay2, ax - ax2, ay - ay2, bx, by)
            } else {
                if (h2 % 2 == 1 && ch > 2) { bx2 += dbx; by2 += dby }
                rec(x, y, bx2, by2, ax2, ay2)
                rec(x + bx2, y + by2, ax, ay, bx - bx2, by - by2)
                rec(x + (ax - dax) + (bx2 - dbx), y + (ay - day) + (by2 - dby), -bx2, -by2, -(ax - ax2), -(ay - ay2))
            }
        }
        if (w >= h) rec(0, 0, w, 0, 0, h) else rec(0, 0, 0, h, w, 0)
        return curve
    }
}