package com.setgo.tank.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

// 预测性返回动画参数与几何（还原 SetGo / CrossActivityPredictive 的跟手手感）。
//
// 卡片跟着手势缩放 + 沿手势方向推开，松手后滑行到站、尾部才淡出。
// 抽成纯函数：不碰 Compose 状态、也不碰 Android API，方便单测与复用。

/** push 页进出弹簧：参考系统的侧滑手感，略带回弹但不拖沓。 */
internal val suitePushSpring = spring<Float>(dampingRatio = 0.9f, stiffness = 380f)

/**
 * 官方 FastOutExtraSlowIn：快启动、极慢收尾（分段三次贝塞尔，节点在 (1/6, 0.4)）。
 * 松手后页面是「滑行到站」而不是「嗖」一下到位。
 */
internal val FastOutExtraSlowIn: Easing = run {
    val knotX = 0.166666f
    val knotY = 0.4f
    val first = CubicBezierEasing(0.05f / knotX, 0f, 0.133333f / knotX, 0.06f / knotY)
    val second = CubicBezierEasing(
        (0.208333f - knotX) / (1f - knotX),
        (0.82f - knotY) / (1f - knotY),
        (0.25f - knotX) / (1f - knotX),
        (1f - knotY) / (1f - knotY),
    )
    Easing { fraction ->
        if (fraction < knotX) knotY * first.transform(fraction / knotX)
        else knotY + (1f - knotY) * second.transform((fraction - knotX) / (1f - knotX))
    }
}

/** 跟手到底时卡片的最小缩放。 */
internal const val BACK_MIN_SCALE = 0.68f

/** 跟手到底时卡片沿手势方向的推开量（占屏宽比例）。 */
internal const val BACK_FOLLOW_WIDTH_RATIO = 0.26f

/** 松手提交的滑出时长（毫秒），与 [FastOutExtraSlowIn] 配合。 */
internal const val BACK_COMMIT_MS = 380

/** 松手提交时二次加速滑出的终点（占屏宽比例）。 */
internal const val BACK_SLIDE_WIDTH_RATIO = 0.8f

/** 垂直跟手时卡片与屏幕边缘至少留出的空隙。 */
internal val BACK_EDGE_MARGIN = 8.dp

/**
 * 系统手势进度（0..1）→ 卡片「被推开」的程度（0..1）。线性，拉多少走多少。
 *
 * **方向别搞反**：内部 progress 是「顶层页剩余可见度」，而 Android 的
 * `BackEvent.progress` 是「返回进度」（0=刚摸到边缘，1=拉到底），两者互补。
 * 这里不做额外 easing 整形，避免卡片明显落后手指。
 */
internal fun backSpread(progress: Float): Float = progress.coerceIn(0f, 1f)

/** scale 吸附到整像素，防子像素模糊。 */
internal fun snapScaleToPixel(scale: Float, extent: Float): Float =
    if (extent <= 0f) scale else scale.times(extent).roundToInt() / extent

/** 左边缘吸附到整像素（translation 相应微调）。 */
internal fun snapTranslationToPixel(translation: Float, scale: Float, extent: Float): Float {
    if (extent <= 0f) return translation
    val half = extent * (1f - scale) / 2f
    return (half + translation).roundToInt() - half
}

/**
 * 垂直跟手：页面跟随手指上下轻微漂移。
 * 位移量受「缩小后多出来的空隙」限制，所以不会飘出屏幕，也不会跟着手指抖。
 */
internal fun backVerticalShift(rawDelta: Float, height: Float, scale: Float, marginPx: Float): Float {
    if (height <= 0f) return 0f
    val half = height / 2f
    val ratio = min(half, abs(rawDelta)) / half
    // 1 - (1-r)² 缓出：导数 2(1-r)，起手最快、越拉越迟钝，拉过半屏高后 r 钳在 1 不再动。
    val damped = 1f - (1f - ratio) * (1f - ratio)
    val maxShift = ((height - height * scale) / 2f - marginPx).coerceAtLeast(0f)
    return maxShift * damped * (if (rawDelta < 0f) -1f else 1f)
}