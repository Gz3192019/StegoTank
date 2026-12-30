package com.setgo.tank.ui

import android.os.Build
import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.setgo.tank.BuildConfig
import com.setgo.tank.ChatScreen
import com.setgo.tank.ChatWebActivity
import com.setgo.tank.FeatureScreen
import com.setgo.tank.HistoryScreen
import com.setgo.tank.MainTab
import com.setgo.tank.SettingsScreen
import com.setgo.tank.ShareIntake
import com.setgo.tank.core.CrashLog
import com.setgo.tank.core.UpdateCenter
import com.setgo.tank.features
import com.setgo.tank.navigation.Route
import com.setgo.tank.navigation.decodeRoute
import com.setgo.tank.navigation.encodeRoute
import com.setgo.tank.t
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.HomeButton
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 应用外壳（v1.0.38 预测性返回重写）：
 * - 自建轻量返回栈（SnapshotStateList + rememberSaveable 字符串恢复），页面状态用
 *   SaveableStateHolder 按栈条目 id 保存；
 * - 每次转场只保留「底层返回目标页 + 顶层当前页」两层，顶层是唯一带几何变换的卡片；
 * - 预测性返回（Android 14+）完整复刻 REmusic / SetGo 的跟手几何：缩放 0.68、沿手势
 *   方向推开 26% 屏宽、上下随手指缓出漂移；松手后 FastOutExtraSlowIn 滑行到站、尾部
 *   才淡出，中途取消弹性回弹；跟手时底层就是真正的上一页；
 * - 主页为「功能 / 关于」双 tab，底栏是悬浮玻璃胶囊 [SuiteGlassNavBar]，挂在主页图层内，
 *   返回时随主页一起被露出 / 覆盖。
 */
@Composable
fun SuiteAppShell() {
    val stack = rememberSaveable(
        saver = listSaver<SnapshotStateList<NavEntry>, String>(
            save = { list -> list.map { "${it.id}\t${encodeRoute(it.route)}" } },
            restore = { saved ->
                mutableStateListOf<NavEntry>().apply {
                    var fallbackId = 1L
                    saved.forEach { raw ->
                        val sep = raw.indexOf('\t')
                        if (sep > 0) {
                            val id = raw.substring(0, sep).toLongOrNull() ?: fallbackId
                            add(NavEntry(id, decodeRoute(raw.substring(sep + 1))))
                            if (id >= fallbackId) fallbackId = id + 1
                        } else {
                            add(NavEntry(fallbackId++, decodeRoute(raw)))
                        }
                    }
                    if (isEmpty()) add(NavEntry(0L, Route.Main))
                }
            },
        )
    ) { mutableStateListOf<NavEntry>(NavEntry(0L, Route.Main)) }
    var nextEntryId by rememberSaveable { mutableStateOf(1L) }
    val appContext = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableStateOf(MainTab.Features) }
    // 按栈条目保存可保存状态（滚动位置、列表位置、输入内容等）：二级页返回后上一页位置不重置
    val stateHolder = rememberSaveableStateHolder()

    val colors = MiuixTheme.colorScheme
    val rawBackdrop = rememberGlassBackdrop(colors.background)
    val backdrop = if (GlassPrefs.enabledValue) rawBackdrop else null

    val navItems = listOf(
        SuiteNavItem(t("功能", "功能", "Features"), MiuixIcons.Symbol.HomeButton),
        SuiteNavItem(t("关于", "關於", "About"), MiuixIcons.Symbol.Info, badge = UpdateCenter.hasUpdate),
    )
    val onNavSelect: (Int) -> Unit = { index ->
        tab = if (index == 0) MainTab.Features else MainTab.About
    }
    val tabIndex = if (tab == MainTab.Features) 0 else 1

    // ---- 页面栈与转场图层 ----
    // 底层返回目标页：只在进场 / 退场 / 手势期间存在，落位后撤掉。
    var underEntry by remember { mutableStateOf<NavEntry?>(null) }
    // 正常进退进度（0=顶层页在右侧屏外，1=顶层页完全落位）；弹簧驱动。
    val pushProgress = remember { Animatable(1f) }
    var animating by remember { mutableStateOf(false) }
    val backCorner = RoundedCornerShape(22.dp)

    // 预测性返回跟手状态（Android 14+）：gestureProgress>=0 表示正在跟手（0..1 为系统进度），
    // -1 表示当前没有手势。必须包在 remember 里：直接 by mutableStateOf 每次重组都新建
    // state，手势途中一有重组就会把进度冲掉（卡片卡半空 / 突然弹回）。
    var gestureProgress by remember { mutableStateOf(-1f) }
    var gestureStartY by remember { mutableStateOf(0f) }
    var gestureTouchY by remember { mutableStateOf(0f) }
    var gestureEdge by remember { mutableStateOf(BackEventCompat.EDGE_LEFT) }
    // 松手提交阶段：committing=true 时几何走「滑行到站」分支，commit 是线性时间比 0..1，
    // commitStartRemain 记住松手瞬间的页面剩余度，保证接续处不跳。
    var gestureCommitting by remember { mutableStateOf(false) }
    var commitStartRemain by remember { mutableStateOf(1f) }
    var gestureCommit by remember { mutableStateOf(0f) }

    fun resetGesture() {
        gestureProgress = -1f
        gestureCommitting = false
        commitStartRemain = 1f
        gestureCommit = 0f
        gestureStartY = 0f
        gestureTouchY = 0f
    }

    fun finishPop() {
        if (stack.size > 1) {
            val popped = stack.removeAt(stack.lastIndex)
            stateHolder.removeState("route-${popped.id}")
        }
        underEntry = null
    }

    val canPop = stack.size > 1

    val push: (Route) -> Unit = { route ->
        if (!animating && gestureProgress < 0f) {
            val prev = stack.lastOrNull()
            underEntry = prev
            animating = true
            scope.launch {
                pushProgress.snapTo(0f)
                stack.add(NavEntry(nextEntryId++, route))
                pushProgress.animateTo(1f, suitePushSpring)
                underEntry = null
                animating = false
            }
        }
    }

    val pop: () -> Unit = {
        if (canPop && !animating && gestureProgress < 0f) {
            underEntry = stack[stack.size - 2]
            animating = true
            scope.launch {
                pushProgress.animateTo(0f, suitePushSpring)
                finishPop()
                animating = false
            }
        }
    }

    // 启动静默检查更新（设置可关）：发现新版本时关于页红点 + 自动弹一次更新弹窗
    LaunchedEffect(Unit) {
        if (UpdateCenter.autoCheck) {
            runCatching { UpdateCenter.check(BuildConfig.VERSION_NAME, startup = true) }
        }
    }

    // 外部分享接图 / 快捷方式深链：等转场空闲后推入对应页面并清空待办
    LaunchedEffect(ShareIntake.pendingPath, animating) {
        val p = ShareIntake.pendingPath ?: return@LaunchedEffect
        if (animating || gestureProgress >= 0f) return@LaunchedEffect
        ShareIntake.pendingPath = null
        push(Route.Feature("detect", loadPath = p, autoExtract = true))
    }
    LaunchedEffect(ShareIntake.pendingFeature, animating) {
        val id = ShareIntake.pendingFeature ?: return@LaunchedEffect
        if (animating || gestureProgress >= 0f) return@LaunchedEffect
        ShareIntake.pendingFeature = null
        if (features.any { it.id == id }) push(Route.Feature(id))
    }

    // 返回键：Android 14+ 用预测性返回进度流；低版本退回普通 BackHandler。
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        PredictiveBackHandler(enabled = canPop && !animating) { backEvents ->
            var primed = false
            try {
                backEvents.collect { ev ->
                    if (!primed) {
                        primed = true
                        gestureStartY = ev.touchY
                        gestureEdge = ev.swipeEdge
                        // 跟手开始就把返回目标页放到底层，缩小时透出的正是上一页
                        underEntry = if (stack.size > 1) stack[stack.size - 2] else null
                    }
                    gestureProgress = ev.progress.coerceIn(0f, 1f)
                    gestureTouchY = ev.touchY
                }
                // collect 正常结束 = 松手提交（或拉到头由系统直接判定返回）：接着滑出去
                commitStartRemain = 1f - backSpread(gestureProgress.coerceAtLeast(0f))
                gestureCommitting = true
                gestureCommit = 0f
                // 线性时间比：加速感由几何层 t² 负责，缓动不能叠两次。
                // 时长按剩余行程自适应：拉到头 190ms 就走掉，轻轻扫一下才给足 380ms。
                val commitMs = (BACK_COMMIT_MS * (0.5f + 0.5f * commitStartRemain)).toInt()
                    .coerceIn(190, BACK_COMMIT_MS)
                Animatable(0f).animateTo(1f, tween(commitMs, easing = LinearEasing)) {
                    gestureCommit = value
                }
                // 顺序很重要：先切页再清手势状态，反之会先渲染一帧全屏不透明的旧页。
                finishPop()
                resetGesture()
            } catch (e: CancellationException) {
                // 中途取消：进度与垂直偏移一起弹性回弹，底层目标页直接撤掉（栈未变）
                gestureCommitting = false
                gestureCommit = 0f
                val startP = gestureProgress.coerceAtLeast(0f)
                val startY = gestureStartY
                val endY = gestureTouchY
                Animatable(0f).animateTo(1f, spring(stiffness = 1500f, dampingRatio = 1f)) {
                    val k = 1f - value
                    gestureProgress = startP * k
                    gestureTouchY = startY + (endY - startY) * k
                }
                underEntry = null
                resetGesture()
            }
        }
    } else {
        BackHandler(enabled = canPop && !animating) { pop() }
    }

    // 主页 tab 内返回：在「关于」页按返回先回「功能」页，而不是直接退出应用
    BackHandler(enabled = stack.size == 1 && tab == MainTab.About) {
        tab = MainTab.Features
    }

    // ---- 渲染：整条路由栈保持组合（切页不丢输入/选图/预览/滚动位置），
    // 只让顶层与转场中的返回目标页参与绘制（其它页 alpha=0 仅保留状态与效果）。 ----
    val topEntry = stack.last()
    val under = underEntry?.takeIf { it.id != topEntry.id }
    val layers = stack.toList()
    val mainLayerVisible = topEntry.route == Route.Main || under?.route == Route.Main


    Box(Modifier.fillMaxSize().background(colors.background)) {
        layers.forEachIndexed { index, entry ->
            val isTop = index == layers.lastIndex
            val isUnder = entry.id == under?.id

            key(entry.id) {
                Box(
                    Modifier
                        .fillMaxSize()
                        // 挡「点穿」：两层页面是兄弟节点，顶层空白处若没有 pointerInput，
                        // 命中测试会继续命中底层的控件。这里只观察 Final pass、从不消费，
                        // 子节点滚动/点击完全不受影响。
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent(PointerEventPass.Final)
                                }
                            }
                        }
                        .then(
                            if (isTop) {
                                Modifier.graphicsLayer {
                                    val w = size.width
                                    val h = size.height
                                    val sign =
                                        if (gestureEdge == BackEventCompat.EDGE_RIGHT) -1f else 1f
                                    when {
                                        // ---- 松手提交：滑行到站 ----
                                        // scale 随进度继续缩，位移先接续松手位置、再 t² 加速滑出，
                                        // 淡出只占最后 35%，所以“缩小 + 滑出”全程可见。
                                        gestureCommitting -> {
                                            val t = gestureCommit.coerceIn(0f, 1f)
                                            // remain = 页面“剩余度”，松手值 → 0；FastOutExtraSlowIn 让它
                                            // 快启动、极慢收尾，缩小迅速到底、滑出慢慢“到站”。
                                            val remain = commitStartRemain *
                                                (1f - FastOutExtraSlowIn.transform(t))
                                            val base = BACK_MIN_SCALE +
                                                (1f - BACK_MIN_SCALE) * remain
                                            val settleShrink = 1f - 0.08f * (1f - remain)
                                            val s = snapScaleToPixel(base * settleShrink, w)
                                            scaleX = s
                                            scaleY = s
                                            // 位移接续松手位置（remain=commitStartRemain 时与跟手完全一致），
                                            // 再叠加 t² 二次加速滑出
                                            val followPx = sign * (1f - remain) * w *
                                                BACK_FOLLOW_WIDTH_RATIO
                                            val slide = sign * t * t * w *
                                                BACK_SLIDE_WIDTH_RATIO
                                            translationX = snapTranslationToPixel(
                                                followPx + slide, s, w,
                                            )
                                            // 垂直偏移随提交线性归零，避免松手瞬间卡片往中间“弹”一下
                                            translationY = backVerticalShift(
                                                rawDelta = gestureTouchY - gestureStartY,
                                                height = h,
                                                scale = s,
                                                marginPx = BACK_EDGE_MARGIN.toPx(),
                                            ) * (1f - t)
                                            alpha = ((1f - t) / 0.35f).coerceIn(0f, 1f)
                                            shape = backCorner
                                            clip = true
                                        }
                                        // ---- 跟手：拉多少走多少（spread 0→1 线性映射到缩放与推开量）----
                                        gestureProgress >= 0f -> {
                                            val spread = backSpread(gestureProgress)
                                            val s = snapScaleToPixel(
                                                1f - (1f - BACK_MIN_SCALE) * spread,
                                                w,
                                            )
                                            scaleX = s
                                            scaleY = s
                                            translationX = snapTranslationToPixel(
                                                sign * spread * w * BACK_FOLLOW_WIDTH_RATIO,
                                                s,
                                                w,
                                            )
                                            translationY = backVerticalShift(
                                                rawDelta = gestureTouchY - gestureStartY,
                                                height = h,
                                                scale = s,
                                                marginPx = BACK_EDGE_MARGIN.toPx(),
                                            )
                                            // 跟手期间恒不透明，避免卡片还没滑出去就变透明像闪
                                            alpha = 1f
                                            clip = spread > 0.001f
                                            if (clip) shape = backCorner
                                        }
                                        // ---- 静止 / 程序化进退 ----
                                        else -> {
                                            val p = pushProgress.value.coerceIn(0f, 1f)
                                            if (under != null && p < 0.9999f) {
                                                if (com.setgo.tank.suiteBackGesture) {
                                                    // 新页从右滑入 / 旧页向右滑出
                                                    translationX = w * (1f - p)
                                                    translationY = 0f
                                                    scaleX = 1f
                                                    scaleY = 1f
                                                    alpha = 1f
                                                    clip = p > 0.001f
                                                    if (clip) shape = backCorner
                                                } else {
                                                    // 设置项关闭滑动：改为淡入淡出
                                                    translationX = 0f
                                                    translationY = 0f
                                                    scaleX = 1f
                                                    scaleY = 1f
                                                    alpha = p
                                                    clip = false
                                                }
                                            } else {
                                                translationX = 0f
                                                translationY = 0f
                                                scaleX = 1f
                                                scaleY = 1f
                                                alpha = 1f
                                                clip = false
                                            }
                                        }
                                    }
                                }
                            } else {
                                // 下层页面保持组合但不在静止时绘制：返回 / 预测性手势时
                                // 上一页原样（含选中的图、输入内容、列表位置）直接露出来。
                                Modifier.graphicsLayer {
                                    alpha = if (isUnder) 1f else 0f
                                }
                            }
                        ),
                ) {
                    stateHolder.SaveableStateProvider(key = "route-${entry.id}") {
                        when (val route = entry.route) {
                            Route.Main -> Box(Modifier.fillMaxSize()) {
                                Crossfade(
                                    targetState = tab,
                                    animationSpec = tween(260),
                                    label = "suiteTab",
                                ) { currentTab ->
                                    val active = currentTab == tab && mainLayerVisible
                                    stateHolder.SaveableStateProvider(
                                        key = "main-tab-${currentTab.name}"
                                    ) {
                                        when (currentTab) {
                                            MainTab.Features -> SuiteHomeScreen(
                                                onOpenFeature = { push(Route.Feature(it.id)) },
                                                onOpenSettings = { push(Route.Settings) },
                                                backdrop = backdrop,
                                                active = active,
                                            )
                                            MainTab.About -> SuiteAboutScreen(
                                                backdrop = backdrop,
                                                active = active,
                                            )
                                        }
                                    }
                                }
                                // 悬浮玻璃底栏挂在主页图层内：推入二级页时被上层页滑入覆盖，
                                // 预测性返回缩小时随主页一起透出，不再脱离页面单独闪烁。
                                Box(
                                    Modifier
                                        .align(Alignment.BottomCenter)
                                        .navigationBarsPadding()
                                        .padding(horizontal = 22.dp)
                                        .padding(bottom = 10.dp),
                                ) {
                                    SuiteGlassNavBar(
                                        items = navItems,
                                        selectedIndex = tabIndex,
                                        onSelect = onNavSelect,
                                        backdrop = backdrop,
                                    )
                                }
                            }
                            is Route.Feature -> {
                                val item = features.firstOrNull { it.id == route.id }
                                if (item != null) {
                                    FeatureScreen(
                                        item = item,
                                        onBack = pop,
                                        onOpenHistory = { push(Route.History) },
                                        onOpenChat = { push(Route.Chat) },
                                        loadPath = route.loadPath,
                                        autoExtract = route.autoExtract,
                                        onOpenExtract = { mod, src ->
                                            push(Route.Feature(mod, loadPath = src, autoExtract = true))
                                        },
                                    )
                                }
                            }
                            Route.Chat -> {
                                ChatScreen(
                                    onBack = pop,
                                    onEnter = { url ->
                                        CrashLog.log(appContext, "nav", "start ChatWebActivity url=$url")
                                        val intent = android.content.Intent(
                                            appContext, ChatWebActivity::class.java
                                        ).putExtra(ChatWebActivity.EXTRA_URL, url)
                                        appContext.startActivity(intent)
                                    }
                                )
                            }
                            Route.Settings -> {
                                SettingsScreen(
                                    onBack = pop,
                                    onOpenHistory = { push(Route.History) }
                                )
                            }
                            Route.History -> {
                                HistoryScreen(
                                    onBack = pop,
                                    onOpenModule = { module, path ->
                                        push(Route.Feature(module, path))
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class NavEntry(val id: Long, val route: Route)