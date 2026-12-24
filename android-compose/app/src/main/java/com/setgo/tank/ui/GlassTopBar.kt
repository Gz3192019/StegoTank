package com.setgo.tank.ui

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.setgo.tank.t
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.ProgressiveBlur
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.progressiveTextureBlur
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlinx.coroutines.launch
import androidx.compose.runtime.MutableState

/**
 * 顶栏（v1.0.29，移植 REmusic 的 GlassTopBar）：
 *
 * - 大标题 32sp Bold 属于顶栏，随折叠上移 28dp + 淡出 + RenderEffect 虚化（Android 12+）；
 * - 折叠态小标题 20sp ExtraBold 居中，collapse 过 85% 才进场；
 * - 玻璃带对齐澎湃OS GlassTopAppBar：有 shader（Android 13+）时 `progressiveTextureBlur`，
 *   80dp 满强度、沿 Top 梯度（curve 0.5）衰减到下边缘 0，再叠 surface 30% 透明色；
 *   无 shader / 关闭玻璃时退回 surface 实色 17 停点 smootherstep 羽化带；
 * - 带高只到「状态栏 + 折叠高 + 外扩 28」，不铺满整条顶栏（铺满会出硬边色块）。
 */
@Composable
fun SuiteGlassTopBar(
    title: String,
    collapse: () -> Float,
    bandAlpha: () -> Float,
    backdrop: LayerBackdrop?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    trailing: (@Composable BoxScope.() -> Unit)? = null,
) {
    val colors = MiuixTheme.colorScheme
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val barHeight = statusTop + SuiteTopBarMetrics.collapsedHeight
    val bandHeight = barHeight + SuiteTopBarMetrics.bandOverhang
    val bandColor = colors.surface

    val glassOn = GlassPrefs.enabledValue
    val blurRadius = GlassPrefs.radius(SuiteTopBarMetrics.progressiveBlurRadius)
    val blendAlpha = GlassPrefs.alpha(0.3f)

    Box(modifier.fillMaxWidth().height(barHeight + SuiteTopBarMetrics.largeTitleArea)) {
        // 玻璃带
        Box(
            Modifier
                .fillMaxWidth()
                .height(bandHeight)
                .graphicsLayer { alpha = bandAlpha() }
                .then(
                    if (glassOn && backdrop != null) {
                        val blend = listOf(BlendColorEntry(color = bandColor.copy(alpha = blendAlpha)))
                        val blurColors = BlurDefaults.blurColors(blendColors = blend)
                        Modifier.progressiveTextureBlur(
                            backdrop = backdrop,
                            shape = RectangleShape,
                            blurRadius = blurRadius,
                            gradient = ProgressiveBlur.Top.copy(curve = 0.5f),
                            colors = blurColors,
                        )
                    } else {
                        Modifier.drawBehind {
                            val fadeHeightPx = SuiteTopBarMetrics.bandFadeHeight.toPx()
                            val fadeStart = (size.height - fadeHeightPx).coerceAtLeast(0f)
                            val brush = Brush.verticalGradient(
                                colorStops = Array(17) { i ->
                                    val t = i / 16f
                                    val opacity = 1f - smootherstep(t)
                                    t to bandColor.copy(alpha = bandColor.alpha * opacity)
                                },
                                startY = fadeStart,
                                endY = size.height,
                            )
                            drawRect(brush = brush)
                        }
                    },
                ),
        )

        // 大标题：随 collapse 上移 + 虚化 + 淡出，行程 28dp 走完
        Column(
            Modifier
                .fillMaxWidth()
                .padding(top = barHeight)
                .padding(horizontal = 20.dp)
                .graphicsLayer {
                    val p = collapse().coerceIn(0f, 1f)
                    translationY = -SuiteTopBarMetrics.titleTravel.toPx() * p
                    alpha = 1f - p
                    val radiusPx = SuiteTopBarMetrics.largeTitleBlurRadius.toPx() * p
                    // 每次显式赋值（含 0），否则图层会留着上一次的模糊
                    renderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && radiusPx > 0.1f) {
                        AndroidRenderEffect.createBlurEffect(
                            radiusPx,
                            radiusPx,
                            Shader.TileMode.DECAL,
                        ).asComposeRenderEffect()
                    } else {
                        null
                    }
                },
        ) {
            Text(
                text = title,
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                color = colors.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                androidx.compose.foundation.layout.Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    fontSize = 13.sp,
                    color = colors.onBackgroundVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // 折叠态标题行：小标题居中（collapse 过 85% 才显现）+ 右侧 trailing
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight)
                .padding(top = statusTop),
        ) {
            Text(
                text = title,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = colors.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 64.dp)
                    .graphicsLayer {
                        val a = ((collapse() - 0.85f) / 0.15f).coerceIn(0f, 1f)
                        alpha = a
                        translationY = SuiteTopBarMetrics.smallTitleOffset.toPx() * (1f - a)
                    },
            )
            trailing?.invoke(this)
        }

        // 返回键：澎湃OS 圆形按钮，浮在折叠标题行左侧
        if (onBack != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = statusTop + 6.dp, start = 12.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceContainerHigh.copy(alpha = 0.92f))
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Back),
                    contentDescription = t("返回", "返回", "Back"),
                    tint = colors.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/** smootherstep：两端一阶、二阶导都为 0，羽化边界看不出折点。 */
private fun smootherstep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * x * (x * (x * 6f - 15f) + 10f)
}

/** 顶栏总高（状态栏 + 折叠高 + 大标题区 + 呼吸留白）：页面内容靠它做顶部留白，让内容能从标题后面滚过。 */
val LocalSuiteTopInset = compositionLocalOf { 0.dp }

/**
 * 顶栏折叠控制器（所有带大标题顶栏的页面共用）：
 *
 * - 用 `onPostScroll` 累计**真实被内容消费的滚动位移**，不再拿手指原始位移硬算，
 *   到顶 / 到底的过冲与回弹不会误触发折叠；
 * - 带滞回：内容离开顶部超过 18dp 立刻收起；只有真正回到顶部（<= 2dp）才展开，
 *   中途往回滑一点不会出现「还没到顶，大标题就先弹出来」的闪烁感；
 * - 折叠 / 玻璃带强度用动画过渡，而不是跟着每一帧滚动抖。
 */
@Stable
class SuiteCollapseState internal constructor(
    private val collapsedState: MutableState<Boolean>,
    private val offsetState: MutableState<Float>,
    private val collapseAnim: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    private val bandAnim: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    private val collapseThresholdPx: Float,
    private val expandThresholdPx: Float,
) {
    val collapsed: Boolean get() = collapsedState.value
    val collapse: () -> Float = { collapseAnim.value }
    val band: () -> Float = { bandAnim.value }
    val collapseValue: Float get() = collapseAnim.value

    val connection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            val current = offsetState.value
            val next = (current - consumed.y).coerceAtLeast(0f)
            if (next != current) {
                offsetState.value = next
                if (!collapsedState.value && next > collapseThresholdPx) {
                    collapsedState.value = true
                } else if (collapsedState.value && next <= expandThresholdPx) {
                    collapsedState.value = false
                }
            }
            return Offset.Zero
        }
    }
}

@Composable
fun rememberSuiteCollapseState(): SuiteCollapseState {
    val density = LocalDensity.current
    val collapsePx = with(density) { 18.dp.toPx() }
    val expandPx = with(density) { 2.dp.toPx() }
    val collapsedState = rememberSaveable { mutableStateOf(false) }
    val offsetState = rememberSaveable { mutableStateOf(0f) }
    val collapseAnim = remember { Animatable(if (collapsedState.value) 1f else 0f) }
    val bandAnim = remember { Animatable(if (collapsedState.value) 1f else 0f) }
    val state = remember(collapsePx, expandPx) {
        SuiteCollapseState(collapsedState, offsetState, collapseAnim, bandAnim, collapsePx, expandPx)
    }
    val collapsed = state.collapsed
    LaunchedEffect(collapsed) {
        val target = if (collapsed) 1f else 0f
        launch { collapseAnim.animateTo(target, tween(durationMillis = 220, easing = FastOutSlowInEasing)) }
        launch { bandAnim.animateTo(target, tween(durationMillis = 260, easing = FastOutSlowInEasing)) }
    }
    return state
}

/**
 * 二级页沉浸壳（移植 REmusic 的 ImmersiveSubPage）：
 *
 * 1. 采样层只包内容（`Modifier.layerBackdrop`），顶栏/底栏画在采样层外面，避免自采样；
 * 2. 折叠进度用外层 `nestedScroll` 累加滚动位移，零侵入页面内部任何滚动容器；
 * 3. 顶部留白只走 [LocalSuiteTopInset]（内容全屏、padding 顶部留白），
 *    这样列表 / 滚动列才能真正滚到玻璃带后面，被顶栏采样成真模糊。
 */
@Composable
fun SuiteImmersivePage(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable BoxScope.() -> Unit)? = null,
    /** 固定钉在顶栏下方的附加条（如 RAC 的嵌入/提取分段），不随内容滚动。 */
    belowBar: @Composable BoxScope.() -> Unit = {},
    /** 悬浮在内容之上的底部控件。 */
    bottomBar: @Composable BoxScope.() -> Unit = {},
    content: @Composable () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val topInset = statusTop + SuiteTopBarMetrics.collapsedHeight + SuiteTopBarMetrics.largeTitleArea + 8.dp

    val rawBackdrop = rememberGlassBackdrop(colors.background)
    val backdrop: LayerBackdrop? = if (GlassPrefs.enabledValue) rawBackdrop else null

    val collapseState = rememberSuiteCollapseState()

    Box(
        modifier
            .fillMaxSize()
            .background(colors.background)
            .pointerInput(Unit) {
                // 挡点击穿透：命中测试落到本页后不再去找下层兄弟，Final pass 不消费事件
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Final)
                    }
                }
            },
    ) {
        // 内容全屏，顶部留白交给各页用 LocalSuiteTopInset 做 padding
        Column(
            Modifier
                .fillMaxSize()
                // 软键盘弹出时收缩内容区：滚动容器里的输入框 / 按钮都能滚到键盘上方，
                // 顶栏与吸顶分段条仍固定在原位，不被顶上去。
                .imePadding()
                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
                .nestedScroll(collapseState.connection),
        ) {
            CompositionLocalProvider(LocalSuiteTopInset provides topInset) {
                content()
            }
        }

        SuiteGlassTopBar(
            title = title,
            subtitle = subtitle,
            collapse = collapseState.collapse,
            bandAlpha = collapseState.band,
            backdrop = backdrop,
            onBack = onBack,
            trailing = trailing,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        // 固定钉在顶栏下沿的附加条：静止时让出大标题区，随折叠进度上移到折叠栏下方。
        // 用 graphicsLayer 位移读取动画值，避免折叠动画每帧重组整页内容。
        val expandedBelowTop = statusTop + SuiteTopBarMetrics.collapsedHeight + SuiteTopBarMetrics.largeTitleArea + 6.dp
        val belowTravel = SuiteTopBarMetrics.largeTitleArea + 6.dp
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .graphicsLayer { translationY = -belowTravel.toPx() * collapseState.collapse().coerceIn(0f, 1f) }
                .padding(top = expandedBelowTop)
                // 折叠时给吸顶分段条铺半透明底 + 下沿羽化：挡住从分段条缝隙/下沿滚过的内容，
                // 未折叠（c=0）时完全透明，不遮挡大标题区。
                .drawBehind {
                    val c = collapseState.collapse().coerceIn(0f, 1f)
                    if (c > 0.01f) {
                        val fadePx = 14.dp.toPx()
                        val solidH = (size.height - fadePx).coerceAtLeast(0f)
                        drawRect(color = colors.surface.copy(alpha = 0.88f * c), size = androidx.compose.ui.geometry.Size(size.width, solidH))
                        drawRect(
                            brush = Brush.verticalGradient(
                                listOf(colors.surface.copy(alpha = 0.88f * c), colors.surface.copy(alpha = 0f)),
                                startY = solidH,
                                endY = size.height,
                            ),
                            topLeft = Offset(0f, solidH),
                            size = androidx.compose.ui.geometry.Size(size.width, size.height - solidH),
                        )
                    }
                },
        ) {
            belowBar(this)
        }

        // 悬浮底栏最后画：盖在内容之上，但不参与 Column 布局
        bottomBar()
    }
}