package com.setgo.tank

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp as lerpC
import androidx.compose.ui.graphics.toArgb
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 全局强调色引擎（v1.0.29，移植自 REmusic 的 ui/design/Accent.kt）。
 *
 * 种子色不直接当主色用，而是「保留色相 + 夹紧亮度/饱和度」派生出语义色：
 * 深色种子不会糊成灰，纯红不会像警告弹窗；无彩色（白/灰/黑）走中性路径，不凭空造红。
 * 纯 Kotlin 算法，不引第三方取色库。
 */
data class SuiteAccent(
    val seed: Color,
    val primary: Color,
    val onPrimary: Color,
    val soft: Color,
    val glow: Color,
    val wash: Color,
    val deep: Color,
) {
    companion object {
        /** 品牌色：取 Miuix 的 primary（#3482FF），澎湃OS 那一支蓝。 */
        val BRAND_SEED = Color(0xFF3482FF)
        private val BRAND_LIGHT = Color(0xFF3482FF)
        private val BRAND_DARK = Color(0xFF277AF7)
        private val ON_DARK = Color(0xFF0B0B0C)

        /**
         * @param palettePrimary 由 Miuix Monet 引擎按「调色板样式 + 颜色规格」算出的主色。
         *   它携带了风格带来的色相偏移（Expressive / Rainbow / FruitSalad）、
         *   饱和度差异（Vibrant / Monochrome）与规格差异（Spec 2021 / 2025）；
         *   这里沿用其色相/饱和度，只把亮度夹到浅色 UI 的安全区间，避免深色种子糊成灰。
         */
        fun fromSeed(
            seed: Color,
            dark: Boolean = false,
            palettePrimary: Color? = null,
            paletteStyle: SuitePaletteStyle = SuitePaletteStyle.TonalSpot,
        ): SuiteAccent {
            val sourceHsl = colorToHsl(seed)
            // 默认「澎湃蓝 + Tonal Spot」保留品牌原色；其它算法/手动选色走 Monet 主色派生
            if (isBrand(seed) && paletteStyle == SuitePaletteStyle.TonalSpot) {
                return fromPrimary(if (dark) BRAND_DARK else BRAND_LIGHT, sourceHsl, dark)
            }
            val hsl = palettePrimary?.let { colorToHsl(it) } ?: sourceHsl
            if (hsl[1] < 0.08f || paletteStyle == SuitePaletteStyle.Monochrome) {
                // 「默认」纯白主题：白底 + 墨黑主色（HyperOS 原生中性观感），
                // 不再退化成 44% 中灰导致按钮发灰、对比不足。
                if (isNeutralWhite(seed)) {
                    val ink = if (dark) Color(0xFFEAEAEE) else Color(0xFF1B1B1E)
                    return fromPrimary(ink, hsl, dark, 0f)
                }
                val g = if (dark) 0.66f else 0.44f
                return fromPrimary(Color(g, g, g), hsl, dark, 0f)
            }
            val maxSat = when (paletteStyle) {
                SuitePaletteStyle.Vibrant, SuitePaletteStyle.Rainbow -> 0.92f
                SuitePaletteStyle.Expressive -> 0.86f
                SuitePaletteStyle.FruitSalad -> 0.80f
                SuitePaletteStyle.TonalSpot -> 0.72f
                SuitePaletteStyle.Monochrome -> 0f
            }
            val sat = hsl[1].coerceIn(if (dark) 0.30f else 0.40f, maxSat)
            val light = if (dark) 0.63f else 0.42f
            return fromPrimary(hslToColor(hsl[0], sat, light), hsl, dark, sat)
        }

        private fun fromPrimary(
            primary: Color,
            hsl: FloatArray,
            dark: Boolean,
            saturation: Float? = null,
        ): SuiteAccent {
            val sat = saturation ?: hsl[1].coerceIn(0.30f, 0.72f)
            val onPrimary = if (relativeLuminance(primary) > 0.55f) ON_DARK else Color.White
            return SuiteAccent(
                seed = hslToColor(hsl[0], sat, hsl[2]),
                primary = primary,
                onPrimary = onPrimary,
                soft = primary.copy(alpha = if (dark) 0.16f else 0.12f),
                glow = primary.copy(alpha = if (dark) 0.32f else 0.20f),
                wash = hslToColor(hsl[0], sat * 0.9f, if (dark) 0.22f else 0.86f),
                deep = hslToColor(hsl[0], sat * 0.7f, if (dark) 0.07f else 0.94f),
            )
        }

        fun lerp(a: SuiteAccent, b: SuiteAccent, t: Float): SuiteAccent = SuiteAccent(
            seed = lerpC(a.seed, b.seed, t),
            primary = lerpC(a.primary, b.primary, t),
            onPrimary = lerpC(a.onPrimary, b.onPrimary, t),
            soft = lerpC(a.soft, b.soft, t),
            glow = lerpC(a.glow, b.glow, t),
            wash = lerpC(a.wash, b.wash, t),
            deep = lerpC(a.deep, b.deep, t),
        )

        /** 纯白 / 极浅中性种子：用于识别「默认」白色主题，走独立的中性墨色分支。 */
        fun isNeutralWhite(c: Color): Boolean {
            val hsl = colorToHsl(c)
            return hsl[1] < 0.04f && hsl[2] > 0.90f
        }

        private fun isBrand(c: Color): Boolean =
            (c.toArgb() and 0xFFFFFF) == (BRAND_SEED.toArgb() and 0xFFFFFF)

        /** sRGB 相对亮度（线性化），用于自动选黑/白前景。 */
        private fun relativeLuminance(c: Color): Float {
            fun linear(v: Float) = if (v <= 0.03928f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)
            return 0.2126f * linear(c.red) + 0.7152f * linear(c.green) + 0.0722f * linear(c.blue)
        }

        /** RGB(0..1) → HSL：h 单位度 [0,360)，s/l 单位 [0,1]。选色 UI 读写 HSL 用。 */
        fun colorToHsl(c: Color): FloatArray {
            val r = c.red
            val g = c.green
            val b = c.blue
            val mx = max(r, max(g, b))
            val mn = min(r, min(g, b))
            val d = mx - mn
            val l = (mx + mn) / 2f
            if (d < 1e-6f) return floatArrayOf(0f, 0f, l)
            val denom = (1f - abs(2f * l - 1f)).let { if (it < 1e-6f) 1e-6f else it }
            val s = d / denom
            val h = when (mx) {
                r -> ((g - b) / d) % 6f
                g -> (b - r) / d + 2f
                else -> (r - g) / d + 4f
            }.let { ((it * 60f) + 360f) % 360f }
            return floatArrayOf(h, s.coerceIn(0f, 1f), l)
        }

        fun hslToColor(hDeg: Float, s: Float, l: Float): Color {
            val h = ((hDeg % 360f) + 360f) % 360f
            val ll = l.coerceIn(0f, 1f)
            val ss = s.coerceIn(0f, 1f)
            if (ll >= 0.999f) return Color(1f, 1f, 1f)
            if (ll <= 0.001f) return Color(0f, 0f, 0f)
            val c = (1f - abs(2f * ll - 1f)) * ss
            val x = c * (1f - abs((h / 60f) % 2f - 1f))
            val m = ll - c / 2f
            val (r, g, b) = when ((h / 60f).toInt() % 6) {
                0 -> Triple(c, x, 0f)
                1 -> Triple(x, c, 0f)
                2 -> Triple(0f, c, x)
                3 -> Triple(0f, x, c)
                4 -> Triple(x, 0f, c)
                else -> Triple(c, 0f, x)
            }
            return Color((r + m).coerceIn(0f, 1f), (g + m).coerceIn(0f, 1f), (b + m).coerceIn(0f, 1f))
        }

        private fun Float.pow(n: Float): Float = Math.pow(this.toDouble(), n.toDouble()).toFloat()
    }
}

/** 固定强调色种子（照搬 REmusic 的 AccentPresets）。 */
data class SuiteAccentPreset(val id: String, val label: String, val seed: Color)

object SuiteAccentPresets {
    const val DEFAULT_ID = "default"
    val DEFAULT_SEED = Color(0xFFFFFFFF)
    val all = listOf(
        SuiteAccentPreset("default", "默认", DEFAULT_SEED),
        SuiteAccentPreset("miuix", "澎湃蓝", Color(0xFF3482FF)),
        SuiteAccentPreset("red", "绯红", Color(0xFFE5484D)),
        SuiteAccentPreset("blue", "晴空蓝", Color(0xFF3B82F6)),
        SuiteAccentPreset("green", "青竹", Color(0xFF30A46C)),
        SuiteAccentPreset("cyan", "青瓷", Color(0xFF00A6A6)),
        SuiteAccentPreset("violet", "薰衣草", Color(0xFF8E4EC6)),
        SuiteAccentPreset("amber", "琥珀", Color(0xFFE0A458)),
        SuiteAccentPreset("pink", "樱粉", Color(0xFFFB7299)),
        SuiteAccentPreset("coral", "陶土", Color(0xFFD9746A)),
    )

    fun byId(id: String?): SuiteAccentPreset = all.firstOrNull { it.id == id } ?: all.first()
}