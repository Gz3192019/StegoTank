package com.setgo.tank.ui

import android.content.Context
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop

/**
 * 真玻璃采样基础设施（v1.0.29，移植自 REmusic 的 ui/shell/Glass.kt + ui/design/GlassPrefs.kt）。
 *
 * 依赖 miuix-blur（Miuix 0.9.5）：Android 13+ 的 AGSL RuntimeShader 做渐进模糊 / 纹理模糊；
 * 低版本返回 null，所有玻璃表面自动退回「实色羽化带 / 实色胶囊」。
 */
const val BLUR_MIN_SDK = 33

fun isGlassSupported(): Boolean = Build.VERSION.SDK_INT >= BLUR_MIN_SDK

/**
 * 采样用的背景层：挂在内容容器上（`Modifier.layerBackdrop(backdrop)`），
 * 顶栏 / 底栏用 `progressiveTextureBlur` / `textureBlur` 去采样它。
 *
 * 注意：采样层只能包内容；顶栏、底栏必须画在采样层之外，否则会把自己录进去（自采样循环）。
 */
@Composable
fun rememberGlassBackdrop(baseColor: Color): LayerBackdrop? {
    if (Build.VERSION.SDK_INT < BLUR_MIN_SDK) return null
    return rememberLayerBackdrop(backgroundColor = baseColor)
}

/** 全局玻璃参数换算：以 25dp 模糊 / 0.44 不透明度为基准倍率。 */
object GlassMath {
    const val DEFAULT_BLUR = 25f
    const val MAX_BLUR = 40f
    const val MAX_RADIUS = 100f
    const val DEFAULT_OPACITY = 0.44f

    fun blurScale(blur: Float): Float = blur.coerceIn(0f, MAX_BLUR) / DEFAULT_BLUR

    fun blurOf(base: Float, blur: Float): Float = (base * blurScale(blur)).coerceIn(0f, MAX_RADIUS)

    /** 基准底色 alpha 按全局不透明度换算：默认 0.44 原样，1 完全实心，0 完全透明。 */
    fun fillAlpha(base: Float, opacity: Float): Float {
        val b = base.coerceIn(0f, 1f)
        val o = opacity.coerceIn(0f, 1f)
        val v = if (o >= DEFAULT_OPACITY) {
            b + (1f - b) * ((o - DEFAULT_OPACITY) / (1f - DEFAULT_OPACITY))
        } else {
            b * (o / DEFAULT_OPACITY)
        }
        return v.coerceIn(0f, 1f)
    }

    /** 界面上的「通透度」0..1：0 = 完全实色，1 = 完全通透。 */
    fun transparencyOf(opacity: Float): Float = 1f - opacity.coerceIn(0f, 1f)
    fun opacityOf(transparency: Float): Float = 1f - transparency.coerceIn(0f, 1f)
}

/**
 * 全局玻璃偏好（开关 / 模糊度 / 不透明度），一处改动全站生效：
 * 顶栏玻璃带、首页悬浮底栏、二级页沉浸顶栏都读这一份状态，同时写回 SharedPreferences。
 */
object GlassPrefs {
    var enabledValue by mutableStateOf(true)

    /** 全局模糊度 0..40dp（默认 25）。 */
    var blurValue by mutableFloatStateOf(GlassMath.DEFAULT_BLUR)

    /** 全局底色不透明度 0..1（默认 0.44）。 */
    var opacityValue by mutableFloatStateOf(GlassMath.DEFAULT_OPACITY)

    private const val PREFS = "tuyin_glass"
    private var appContext: Context? = null

    fun load(context: Context) {
        val app = context.applicationContext
        appContext = app
        val sp = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        enabledValue = sp.getBoolean("enabled", true)
        blurValue = sp.getFloat("blur", GlassMath.DEFAULT_BLUR).coerceIn(0f, GlassMath.MAX_BLUR)
        opacityValue = sp.getFloat("opacity", GlassMath.DEFAULT_OPACITY).coerceIn(0f, 1f)
    }

    private fun persist() {
        val ctx = appContext ?: return
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("enabled", enabledValue)
            .putFloat("blur", blurValue)
            .putFloat("opacity", opacityValue)
            .apply()
    }

    fun setEnabled(value: Boolean) {
        enabledValue = value
        persist()
    }

    fun setBlur(value: Float) {
        blurValue = value.coerceIn(0f, GlassMath.MAX_BLUR)
        persist()
    }

    fun setOpacity(value: Float) {
        opacityValue = value.coerceIn(0f, 1f)
        persist()
    }

    fun setTransparency(value: Float) = setOpacity(GlassMath.opacityOf(value))

    fun radius(base: Float): Float = GlassMath.blurOf(base, blurValue)
    fun alpha(base: Float): Float = GlassMath.fillAlpha(base, opacityValue)
}

/**
 * 澎湃OS 顶栏数值，照 miuix `GlassTopAppBarDefaults` / REmusic `TopBarMetrics`：
 * 折叠高 52、羽化带外扩 28、渐晕半径 80（逐帧渐进模糊上限）、大标题 32sp / 折叠小标题 20sp。
 */
object SuiteTopBarMetrics {
    val collapsedHeight: Dp = 52.dp
    val bandOverhang: Dp = 28.dp
    val bandFadeHeight: Dp = 40.dp

    /** 顶部时玻璃带完全透明，滚过这段距离才到满强度。 */
    val rampDistance: Dp = 32.dp

    /** 大标题随折叠的位移行程与模糊半径。 */
    val titleTravel: Dp = 28.dp
    val largeTitleBlurRadius: Dp = 12.dp
    val smallTitleOffset: Dp = 20.dp

    /** 顶栏里为大标题 + 副标题预留的高度。 */
    val largeTitleArea: Dp = 64.dp

    /** 顶栏渐进模糊满强度半径（照 GlassTopAppBarDefaults.ProgressiveBlurRadius）。 */
    const val progressiveBlurRadius = 80f
}

/** 澎湃OS 玻璃底栏数值，照 miuix `GlassNavigationBarDefaults`：高 54、图标 25、标签 11sp。 */
object SuiteGlassBarMetrics {
    val height: Dp = 54.dp
    val iconSize: Dp = 25.dp
    const val labelSpSize = 11f
    val contentPaddingHorizontal: Dp = 8.dp
    val indicatorPaddingVertical: Dp = 3.dp
    val indicatorOverhang: Dp = 5.dp
    const val pressedAlpha = 0.6f
}