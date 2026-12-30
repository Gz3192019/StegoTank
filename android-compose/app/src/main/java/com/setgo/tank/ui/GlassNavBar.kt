package com.setgo.tank.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.setgo.tank.suiteDark
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.anim.folmeSpring
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurColors
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.roundToInt

/** 玻璃底栏一项；badge=true 时图标右上角显示红点（如「关于」有新版本）。 */
data class SuiteNavItem(val label: String, val icon: VariableSymbol, val badge: Boolean = false)

/** 指示块前缘弹簧（damping 0.7 / response 0.4s），照 miuix-glass GlassMotion。 */
private fun <T> leadingSpring(): SpringSpec<T> = folmeSpring(damping = 0.7f, response = 0.4f)

/** 后缘更慢（0.75 / 0.5s）：移动时后缘拖着走，胶囊被拉长，到位后先到的边等后缘 → 「液态来回走」观感。 */
private fun <T> trailingSpring(): SpringSpec<T> = folmeSpring(damping = 0.75f, response = 0.5f)
private fun <T> dragFollowSpring(): SpringSpec<T> = folmeSpring(damping = 1f, response = 0.15f)

/**
 * 玻璃底板栏（v1.0.29，移植 REmusic 的 GlassNavBar）：
 *
 * - 材质：`textureBlur`（默认 25dp 半径 + surface 44% 染色 + 0.5dp 细描边），采样层来自内容盒的
 *   `Modifier.layerBackdrop(backdrop)`；Android 13 以下或关闭玻璃时退回半透明白胶囊 + 描边；
 * - 指示块：左右两条边各带一条弹簧，且按移动方向互换快慢（向右时右边是前缘快、左边后缘慢）；
 * - 手势：按下指示块落在手指所在项，按住横拖逐格跟随并带 60px 上限拖尾，抬手才提交 onSelect。
 */
@Composable
fun SuiteGlassNavBar(
    items: List<SuiteNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val colors = MiuixTheme.colorScheme
    val dark = suiteDark
    val density = LocalDensity.current

    val contentStart = with(density) { SuiteGlassBarMetrics.contentPaddingHorizontal.toPx() }
    val overhang = with(density) { SuiteGlassBarMetrics.indicatorOverhang.toPx() }

    var barWidth by remember { mutableIntStateOf(0) }
    var pressedIndex by remember { mutableIntStateOf(-1) }
    var dragging by remember { mutableStateOf(false) }
    var settleGeneration by remember { mutableIntStateOf(0) }

    val count = items.size
    val slotWidth = ((barWidth - contentStart * 2) / count).coerceAtLeast(0f)
    val hasSlots = barWidth > contentStart * 2

    val left = remember { Animatable(0f) }
    val right = remember { Animatable(0f) }

    fun restingLeft(index: Int) = contentStart - overhang + index * slotWidth
    fun restingRight(index: Int) = contentStart + overhang + (index + 1) * slotWidth

    val onSelectState by rememberUpdatedState(onSelect)
    val compScope = rememberCoroutineScope()

    fun animateIndicator(newLeft: Float, newRight: Float, movingRight: Boolean, follow: Boolean = false) {
        if (left.targetValue == newLeft && right.targetValue == newRight) return
        // 共享弹簧：目标变了也不取消，速度被下一段动画继承，连点不跳；两条边各自独立启动
        compScope.launch {
            left.animateTo(
                targetValue = newLeft,
                animationSpec = if (follow) dragFollowSpring()
                else if (!movingRight) leadingSpring() else trailingSpring(),
            )
        }
        compScope.launch {
            right.animateTo(
                targetValue = newRight,
                animationSpec = if (follow) dragFollowSpring()
                else if (movingRight) leadingSpring() else trailingSpring(),
            )
        }
    }

    LaunchedEffect(selectedIndex, settleGeneration, hasSlots, barWidth) {
        if (dragging) return@LaunchedEffect
        if (!hasSlots) return@LaunchedEffect
        val tl = restingLeft(selectedIndex)
        val tr = restingRight(selectedIndex)
        if (right.value <= left.value) {
            left.snapTo(tl)
            right.snapTo(tr)
        } else {
            animateIndicator(tl, tr, movingRight = tl >= left.value)
        }
    }

    val restingColor = if (dark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f)
    val pressedColor = if (dark) Color.White.copy(alpha = 0.26f) else Color.Black.copy(alpha = 0.16f)
    val indicatorFill by animateColorAsState(
        targetValue = if (pressedIndex >= 0) pressedColor else restingColor,
        animationSpec = if (pressedIndex >= 0) folmeSpring(1f, 0.2f) else folmeSpring(0.95f, 0.35f),
        label = "navIndicatorFill",
    )

    val glassOn = GlassPrefs.enabledValue
    val navBlurRadius = GlassPrefs.radius(25f)
    val navBlendAlpha = GlassPrefs.alpha(0.44f)
    // 胶囊本体的实色兜底；blur 可用时染色直接进 BlurColors，不再额外叠 background
    val fill = if (dark) Color.White.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.5f)
    val stroke = if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)
    val blurColors = remember(colors.surface, navBlendAlpha) {
        BlurColors(blendColors = listOf(BlendColorEntry(color = colors.surface.copy(alpha = navBlendAlpha))))
    }
    val shape: Shape = CircleShape

    val surfaceModifier = if (glassOn && backdrop != null) {
        Modifier.textureBlur(
            backdrop = backdrop,
            shape = shape,
            blurRadius = navBlurRadius,
            colors = blurColors,
        )
    } else {
        Modifier.background(fill, shape)
    }

    Box(
        modifier
            .fillMaxWidth()
            .height(SuiteGlassBarMetrics.height)
            .clip(shape)
            .then(surfaceModifier)
            .then(Modifier.border(0.5.dp, stroke, shape))
            .onSizeChanged { barWidth = it.width }
            .pointerInput(count, contentStart, overhang) {
                if (!hasSlots) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val width = size.width.toFloat()
                    if (width <= contentStart * 2) return@awaitEachGesture
                    val dragSlot = ((width - contentStart * 2) / count)
                    fun indexAt(x: Float): Int =
                        ((x - contentStart) / dragSlot).toInt().coerceIn(0, count - 1)

                    val chipW = dragSlot + overhang * 2
                    val travelStart = 0f
                    val maxLeft = (width - chipW).coerceAtLeast(travelStart)

                    var selectionX = down.position.x
                    var current = indexAt(selectionX)
                    pressedIndex = current
                    dragging = true
                    val pressedLeft = contentStart - overhang + current * dragSlot
                    animateIndicator(
                        newLeft = pressedLeft,
                        newRight = pressedLeft + chipW,
                        movingRight = false,
                        follow = true,
                    )
                    var grabOffset = Float.NaN
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.isConsumed) break
                            if (!change.pressed) {
                                onSelectState(indexAt(selectionX))
                                break
                            }
                            val pointerDelta = change.position.x - change.previousPosition.x
                            selectionX += pointerDelta
                            if (grabOffset.isNaN()) {
                                if (abs(selectionX - down.position.x) < viewConfiguration.touchSlop) {
                                    pressedIndex = indexAt(selectionX)
                                    continue
                                }
                                grabOffset = down.position.x - pressedLeft
                            }
                            val chipLeft = (change.position.x - grabOffset).coerceIn(travelStart, maxLeft)
                            val next = indexAt(selectionX)
                            val changedItem = next != current
                            current = next
                            pressedIndex = next

                            // 同项内拖动带拖尾（delta 4 倍、60px 封顶），跨项时不拖尾
                            val trail = if (changedItem) 0f else (abs(pointerDelta) * 4f).coerceAtMost(60f)
                            val targetLeft = when {
                                pointerDelta > 0f && chipLeft + chipW < width -> chipLeft - trail
                                else -> chipLeft
                            }
                            val targetRight = when {
                                pointerDelta < 0f && chipLeft > 0f -> chipLeft + chipW + trail
                                else -> chipLeft + chipW
                            }
                            animateIndicator(
                                newLeft = targetLeft,
                                newRight = targetRight,
                                movingRight = pointerDelta > 0f,
                            )
                        }
                    } finally {
                        pressedIndex = -1
                        dragging = false
                        settleGeneration++
                    }
                }
            },
    ) {
        // 指示块：layout 阶段按像素夹边落位，不触发重组
        val indicatorHeight = SuiteGlassBarMetrics.height - SuiteGlassBarMetrics.indicatorPaddingVertical * 2
        val pressScale = with(density) {
            val h = indicatorHeight.toPx()
            if (h <= 0f) 1f else ((h - 10f * density.density) / h).coerceAtLeast(0.9f)
        }
        Box(
            Modifier
                .matchParentSize()
                .padding(vertical = SuiteGlassBarMetrics.indicatorPaddingVertical)
                .layout { measurable, constraints ->
                    val max = constraints.maxWidth.toFloat()
                    val s = left.value.coerceIn(0f, max)
                    val e = right.value.coerceIn(s, max)
                    val w = (e - s).roundToInt().coerceAtLeast(0)
                    val placeable = measurable.measure(constraints.copy(minWidth = w, maxWidth = w))
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        placeable.placeRelative(IntOffset(s.roundToInt(), 0))
                    }
                }
                .graphicsLayer {
                    val s = if (pressedIndex >= 0) pressScale else 1f
                    scaleX = s
                    scaleY = s
                },
        ) {
            Box(Modifier.fillMaxSize().clip(CircleShape).background(indicatorFill))
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SuiteGlassBarMetrics.contentPaddingHorizontal),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { index, item ->
                val selected = index == selectedIndex
                val pressAlpha by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (index == pressedIndex) SuiteGlassBarMetrics.pressedAlpha else 1f,
                    animationSpec = folmeSpring(0.99f, 0.3f),
                    label = "navContentAlpha",
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .alpha(pressAlpha),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box {
                        Icon(
                            painter = rememberSymbolPainter(item.icon),
                            contentDescription = item.label,
                            modifier = Modifier.size(SuiteGlassBarMetrics.iconSize),
                            tint = if (selected) colors.primary else colors.onBackground,
                        )
                        if (item.badge) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 3.dp, y = (-1).dp)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFF3B30)),
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = item.label,
                        fontSize = SuiteGlassBarMetrics.labelSpSize.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) colors.primary else colors.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                    )
                }
            }
        }
    }
}