package com.setgo.tank

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpC
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.graphics.Bitmap
import com.setgo.tank.ui.LocalSuiteTopInset
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardColors
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SliderDefaults
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.TabRowDefaults
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TextFieldDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter

// ===================== 全局主题状态 =====================

/** 明暗（运行时由 AppTheme 根据 suiteThemeMode 与系统深浅计算写入） */
var suiteDark by mutableStateOf(false)

/** 主题明暗模式（用户可选三档，持久化到 SharedPreferences） */
enum class SuiteThemeMode { Light, Dark, System }
var suiteThemeMode by mutableStateOf(SuiteThemeMode.Light)

/**
 * 当前渲染的强调色（v1.0.29 起是「动画值」）：
 * 用户选色写 [suiteAccentSeed]，AppTheme 里 animateColorAsState(tween 480) 逐帧写回这里，
 * 于是 SuBg / SuCardBg / SuBlue 等旧令牌和 MiuixTheme 的整套色板一起 480ms「化」过去。
 */
var suiteAccent by mutableStateOf(SuiteAccentPresets.DEFAULT_SEED)

/** 用户目标的强调色种子（持久化用这个） */
var suiteAccentSeed by mutableStateOf(SuiteAccentPresets.DEFAULT_SEED)

/** 染色强度 0..1：0 = v1.0.28 原样淡染；越大背景/卡片越明显染上主题色 */
var suiteTint by mutableFloatStateOf(0f)

/** 莫奈取色：跟随系统壁纸动态色（设置页选项） */
var suiteMonet by mutableStateOf(false)

/** 主题色语义 */
internal val SuBlue get() = suiteAccent

/** 语言设置 */
enum class SuiteLang(val label: String) {
    Simplified("简体中文"), Traditional("繁體中文"), English("English")
}
var suiteLang by mutableStateOf(SuiteLang.Simplified)

/** 三语翻译：简体 / 繁体 / 英文 */
internal fun t(zh: String, zhTw: String, en: String): String = when (suiteLang) {
    SuiteLang.Simplified -> zh
    SuiteLang.Traditional -> zhTw
    SuiteLang.English -> en
}

/** 二级页是否用左右滑动过渡（设置项，默认开启） */
var suiteBackGesture by mutableStateOf(true)

/** 调色板样式（Material You 取色风格） */
enum class SuitePaletteStyle(val label: String) {
    TonalSpot("Tonal Spot"), Vibrant("Vibrant"), Expressive("Expressive"),
    Rainbow("Rainbow"), FruitSalad("Fruit Salad"), Monochrome("Monochrome");

    /** Miuix / Material 仅这些样式实现了 Spec 2025，其它样式会自动回退到 Spec 2021。 */
    val supportsSpec2025: Boolean
        get() = this == TonalSpot || this == Vibrant || this == Expressive
}
var suitePaletteStyle by mutableStateOf(SuitePaletteStyle.TonalSpot)

/** 颜色规格（Material 取色规格） */
enum class SuiteColorSpec(val label: String) {
    Spec2021("Spec 2021"), Spec2025("Spec 2025")
}
var suiteColorSpec by mutableStateOf(SuiteColorSpec.Spec2025)

// ===================== 配色令牌 =====================

/** 背景色（含染色强度）：tint=0 时与 v1.0.28 一致；tint 越大越接近 REmusic 的 stained 底 */
internal fun suiteBackgroundOf(seed: Color, tint: Float, dark: Boolean): Color {
    val amount = tint.coerceIn(0f, 1f)
    if (dark) return blendColors(Color(0xFF17171A), seed, 0.04f + amount * 0.14f)
    val t = 0.35f * amount + 0.27f * amount * amount
    // 默认纯白主题：干净的白瓷底，染色强度只压灰、不凭空染色
    if (SuiteAccent.isNeutralWhite(seed)) {
        val base = Color(0xFFF5F5F7)
        return if (t <= 0.001f) base else lerpC(base, Color(0xFFD9D9DE), t)
    }
    val base = blendColors(Color(0xFFF7F7F8), seed, 0.035f)
    if (t <= 0.001f) return base
    val hsl = SuiteAccent.colorToHsl(seed)
    val stain = if (hsl[1] < 0.08f) SuiteAccent.hslToColor(0f, 0f, 0.80f)
    else SuiteAccent.hslToColor(hsl[0], hsl[1].coerceIn(0.45f, 0.85f), 0.80f)
    return lerpC(base, stain, t)
}

/** 卡片底色（含染色强度） */
internal fun suiteCardOf(seed: Color, tint: Float, dark: Boolean): Color {
    val amount = tint.coerceIn(0f, 1f)
    if (dark) return blendColors(Color(0xFF232326), seed, 0.30f + amount * 0.2f)
    val t = 0.35f * amount + 0.27f * amount * amount
    if (SuiteAccent.isNeutralWhite(seed)) {
        return if (t <= 0.001f) Color.White else lerpC(Color.White, Color(0xFFEDEDF0), t)
    }
    val base = blendColors(Color.White, seed, 0.10f)
    if (t <= 0.001f) return base
    val bg = suiteBackgroundOf(seed, tint, false)
    return lerpC(base, lerpC(bg, Color.White, 0.55f), t)
}

/** 高一层卡片（按钮底、浮起块） */
internal fun suiteCardHighOf(seed: Color, tint: Float, dark: Boolean): Color {
    val amount = tint.coerceIn(0f, 1f)
    if (dark) return blendColors(Color(0xFF2C2C30), seed, 0.26f + amount * 0.2f)
    val t = 0.35f * amount + 0.27f * amount * amount
    if (SuiteAccent.isNeutralWhite(seed)) {
        val base = Color(0xFFF2F2F5)
        return if (t <= 0.001f) base else lerpC(base, Color(0xFFE4E4E8), t)
    }
    val base = blendColors(Color.White, seed, 0.16f + amount * 0.1f)
    if (t <= 0.001f) return base
    val bg = suiteBackgroundOf(seed, tint, false)
    return lerpC(base, lerpC(bg, Color.White, 0.36f), t)
}

/** 分段控件底色 */
internal fun suiteSegOf(seed: Color, tint: Float, dark: Boolean): Color {
    if (dark) return blendColors(Color(0xFF2C2C30), seed, 0.06f + tint * 0.08f)
    if (SuiteAccent.isNeutralWhite(seed)) return lerpC(Color(0xFFEFEFF2), Color(0xFFE2E2E6), tint.coerceIn(0f, 1f))
    return blendColors(Color(0xFFF0F0F3), seed, 0.04f + tint * 0.08f)
}

internal val SuBg: Color get() = suiteBackgroundOf(suiteAccent, suiteTint, suiteDark)
internal val SuTitle: Color get() = if (suiteDark) Color(0xFFF2F2F4) else Color(0xFF141417)
internal val SuSub: Color get() = if (suiteDark) Color(0xFF9A9AA0) else Color(0xFF7C7C82)
internal val SuSegBg: Color get() = suiteSegOf(suiteAccent, suiteTint, suiteDark)
internal val SuCardBg: Color get() = suiteCardOf(suiteAccent, suiteTint, suiteDark)
internal val SuCardTint: Color get() = SuCardBg

/** 颜色是否为浅色（相对亮度 > 0.55）：用于主题色过浅时保证前景文字对比度 */
internal fun Color.isLight(): Boolean {
    val lum = 0.299f * red + 0.587f * green + 0.114f * blue
    return lum > 0.55f
}

/** 语义色：错误 / 危险操作 */
internal val SuDanger = Color(0xFFE5484D)
/** 语义色：成功 / 通过 */
internal val SuSuccess = Color(0xFF00B96B)
/** 警告/疑似：暖橙色，用于提示需人工确认的中间态。 */
internal val SuWarn = Color(0xFFFF9500)

/** 主题色用作「前景文字/图标」时的安全色：主题色过浅（如瓷白）时退化到深色文字 */
internal val SuAccentFg: Color get() = if (suiteAccent.isLight()) SuTitle else suiteAccent

/** 主题色用作「背景」时其上文字的安全色：主题色过浅时用深色文字，否则用白色 */
internal fun Color.onAccentFg(): Color = if (isLight()) SuTitle else Color.White

/** 颜色混合：a 与 b 按 t(0..1) 线性插值 */
internal fun blendColors(a: Color, b: Color, t: Float): Color {
    val ta = a.toArgb(); val tb = b.toArgb()
    fun ch(sh: Int): Int {
        val ca = (ta shr sh) and 0xFF
        val cb = (tb shr sh) and 0xFF
        return (ca * (1f - t) + cb * t).toInt().coerceIn(0, 255)
    }
    return Color(ch(16), ch(8), ch(0))
}

// ===================== 通用控件 =====================

/** 双 tab 切换（嵌入/提取、混淆/还原）：miuix 风格分段控件，选中态为高对比实心主题药丸 */
@Composable
internal fun SuiteModeSwitch(
    mode: Boolean,
    onMode: (Boolean) -> Unit,
    leftLabel: String,
    rightLabel: String
) {
    // 兼容旧调用：mode=true 选右侧
    SuiteSegmentedSwitch(
        leftLabel = leftLabel,
        rightLabel = rightLabel,
        leftSelected = !mode,
        onSelectLeft = { onMode(false) },
        onSelectRight = { onMode(true) }
    )
}

/**
 * 分段切换条：直接使用 miuix 官方 TabRowWithContour（自带 200ms 平滑滑动选中块与外轮廓胶囊）。
 */
@Composable
internal fun SuiteSegmentedSwitch(
    leftLabel: String,
    rightLabel: String,
    leftSelected: Boolean,
    onSelectLeft: () -> Unit,
    onSelectRight: () -> Unit
) {
    val darkPill = !suiteDark && suiteAccent.isLight()
    val selectedBg = if (darkPill) SuTitle else suiteAccent
    val selectedFg = if (darkPill) Color.White else suiteAccent.onAccentFg()
    TabRowWithContour(
        tabs = listOf(leftLabel, rightLabel),
        selectedTabIndex = if (leftSelected) 0 else 1,
        onTabSelected = { idx -> if (idx == 0) onSelectLeft() else onSelectRight() },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        colors = TabRowDefaults.tabRowColors(
            backgroundColor = SuSegBg,
            contentColor = SuSub,
            selectedBackgroundColor = selectedBg,
            selectedContentColor = selectedFg
        ),
        minWidth = 0.dp,
        maxWidth = Dp.Infinity,
        height = 56.dp,
        itemSpacing = 4.dp
    )
}

/** 磁贴行：标题 + 副标题 + 尾部 */
@Composable
internal fun SuiteTileRow(title: String, subtitle: String, trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = TextStyle(color = SuTitle, fontSize = 15.sp, fontWeight = FontWeight.SemiBold))
            if (subtitle.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = TextStyle(color = SuSub, fontSize = 12.sp, lineHeight = 17.sp))
            }
        }
        trailing?.invoke()
    }
}

/** 卡片容器 */
@Composable
internal fun SuiteCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardColors(SuCardBg, SuTitle)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) { content() }
    }
}

/**
 * 二级页统一滚动容器：全屏 + 顶部玻璃留白 + 16dp 边距 + 12dp 卡间距 + 底部安全留白。
 * 需要吸顶分段条的页面传 topExtra = 70.dp（与 SuiteSegmentedSwitch 高度对齐）。
 */
@Composable
internal fun SuitePageColumn(
    scrollState: androidx.compose.foundation.ScrollState = rememberScrollState(),
    topExtra: Dp = 0.dp,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(top = LocalSuiteTopInset.current + topExtra),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = {
            content()
            Spacer(Modifier.height(84.dp))
        }
    )
}

/** 密码星号掩码（新版 TextField API 用 OutputTransformation 替代废弃的 PasswordVisualTransformation） */
internal val PasswordMaskOutputTransformation = OutputTransformation {
    if (length > 0) replace(0, length, "•".repeat(length))
}

/** 将外部受控 value 与 miuix 新版 TextFieldState 双向同步，方便外部清空/填入密码等操作保持不变。 */
@Composable
internal fun rememberSyncedTextFieldState(
    value: String,
    onValueChange: (String) -> Unit,
): TextFieldState {
    val state = rememberTextFieldState(initialText = value)
    val currentOnChange by rememberUpdatedState(onValueChange)
    val externalValue = remember { mutableStateOf(value) }
    externalValue.value = value
    LaunchedEffect(value) {
        if (state.text.toString() != value) {
            state.edit { replace(0, length, value) }
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.collect { text ->
            if (text == externalValue.value) return@collect
            currentOnChange(text)
            // 等下一帧重组完成后再读外部最新值：外部若做了过滤/截断/拒绝输入，统一在此回写对齐
            withFrameNanos { }
            val latest = externalValue.value
            if (state.text.toString() != latest) {
                state.edit { replace(0, length, latest) }
            }
        }
    }
    return state
}

/** 统一文本输入框：圆角浅底、14sp 正文、密码可切换显示（miuix TextField TextFieldState 重载） */
@Composable
internal fun SuiteTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minHeight: Dp = 48.dp,
    password: Boolean = false,
    enabled: Boolean = true
) {
    var visible by remember { mutableStateOf(false) }
    val state = rememberSyncedTextFieldState(value, onValueChange)
    TextField(
        state = state,
        modifier = modifier.fillMaxWidth().heightIn(min = minHeight),
        insideMargin = DpSize(16.dp, 12.dp),
        cornerRadius = 14.dp,
        label = placeholder,
        useLabelAsPlaceholder = true,
        enabled = enabled,
        textStyle = TextStyle(color = if (enabled) SuTitle else SuSub, fontSize = 14.sp, lineHeight = 20.sp),
        lineLimits = if (singleLine) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(),
        outputTransformation = if (password && !visible) PasswordMaskOutputTransformation else null,
        colors = TextFieldDefaults.textFieldColors(
            backgroundColor = if (enabled) SuSegBg else SuSegBg.copy(alpha = 0.45f),
            labelColor = SuSub.copy(alpha = if (enabled) 0.78f else 0.45f),
            borderColor = suiteAccent
        ),
        trailingIcon = if (password && enabled) {
            {
                Text(
                    if (visible) t("隐藏", "隱藏", "Hide") else t("显示", "顯示", "Show"),
                    style = TextStyle(color = SuAccentFg, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { visible = !visible }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
        } else null
    )
}

/** 小胶囊操作按钮：浅色主题底 + 主题色字，用于卡片内的次要动作 */
@Composable
internal fun SuitePillButton(
    text: String,
    color: Color = SuBlue,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val fg = if (color.isLight()) SuTitle else color
    Text(
        text,
        style = TextStyle(color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    )
}

/** 顶栏右侧胶囊操作按钮（主题色浅底）：二级页统一入口（历史记录等） */
@Composable
internal fun SuiteTopAction(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(
        text,
        style = TextStyle(color = SuAccentFg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(suiteAccent.copy(alpha = 0.13f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    )
}

/** 统一状态提示行：13sp，成功/中性用主题色，错误用语义红 */
@Composable
internal fun SuiteStatusText(text: String, isError: Boolean = false, modifier: Modifier = Modifier) {
    if (text.isEmpty()) return
    Text(
        text,
        style = TextStyle(
            color = if (isError) SuDanger else SuAccentFg,
            fontSize = 13.sp,
            lineHeight = 18.sp
        ),
        modifier = modifier
    )
}

/** 主按钮（主题色实心）：miuix 原生 Button，禁用态走主题 disabled 色 */
@Composable
internal fun SuiteMainButton(
    text: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 16.dp,
        minHeight = 48.dp,
        insideMargin = PaddingValues(vertical = 13.dp, horizontal = 16.dp),
        colors = ButtonDefaults.buttonColors(
            color = SuBlue,
            contentColor = suiteAccent.onAccentFg(),
            // 禁用态也保证可读：浅灰底 + 中灰字，不再用白字落在浅灰底上
            disabledColor = SuTitle.copy(alpha = 0.10f),
            disabledContentColor = SuSub
        )
    ) {
        Text(
            text = text,
            style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        )
    }
}

/** 幽灵按钮（主题色淡底 + 主题色字）：miuix 原生 TextButton，白底主题下也有清晰边界 */
@Composable
internal fun SuiteGhostButton(text: String, accent: Color, onClick: () -> Unit) {
    val fg = if (accent.isLight()) SuTitle else accent
    TextButton(
        text = text,
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, fg.copy(alpha = 0.16f), RoundedCornerShape(14.dp)),
        cornerRadius = 14.dp,
        minHeight = 44.dp,
        colors = ButtonDefaults.textButtonColors(
            color = fg.copy(alpha = 0.10f),
            textColor = fg
        ),
        textStyle = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium)
    )
}

/** 选图卡：16:9 长条，主题色淡染卡面 + 描边，白底主题下也一眼可见 */
@Composable
internal fun SuitePickCard(
    title: String,
    hint: String,
    color: Color,
    bmp: Bitmap?,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardColors(SuCardTint, SuTitle)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .padding(1.dp)
                .clip(RoundedCornerShape(15.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val glyph = if (color.isLight()) SuTitle else color
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(15.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    glyph.copy(alpha = 0.11f),
                                    glyph.copy(alpha = 0.045f)
                                )
                            )
                        )
                        .border(1.dp, glyph.copy(alpha = 0.26f), RoundedCornerShape(15.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(17.dp))
                                .background(glyph.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Add),
                                contentDescription = null,
                                tint = glyph,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(title, style = TextStyle(color = SuTitle, fontSize = 15.sp, fontWeight = FontWeight.Medium))
                        Spacer(Modifier.height(3.dp))
                        Text(hint, style = TextStyle(color = SuSub, fontSize = 12.sp))
                    }
                }
            }
        }
    }
}

/** 结果展示卡 */
@Composable
internal fun SuiteResultCard(title: String, bmp: Bitmap?, emptyHint: String) {
    SuiteCard {
        SuiteTileRow(title, "") { }
        Spacer(Modifier.height(10.dp))
        if (bmp != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SuCardBg),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SuSegBg),
                contentAlignment = Alignment.Center
            ) {
                Text(emptyHint, style = TextStyle(color = SuSub, fontSize = 13.sp))
            }
        }
    }
}

/** 参数滑条行（miuix 官方 Slider，细版） */
@Composable
internal fun SuiteParamSlider(label: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = TextStyle(color = SuSub, fontSize = 12.sp), modifier = Modifier.weight(1f))
        Text("$value", style = TextStyle(color = SuTitle, fontSize = 12.sp, fontWeight = FontWeight.Medium))
    }
    Slider(
        value = value.toFloat(),
        onValueChange = { onChange(it.toInt()) },
        valueRange = min.toFloat()..max.toFloat(),
        height = 20.dp,
        colors = SliderDefaults.sliderColors(
            foregroundColor = SuBlue,
            backgroundColor = SuSegBg,
            thumbColor = Color.White
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

/** 看图：全屏黑底预览，支持双指缩放 / 拖动平移 / 双击放大还原；未缩放时单击任意处关闭。 */
@Composable
internal fun SuiteImageViewer(bmp: Bitmap?, onDismiss: () -> Unit) {
    if (bmp == null) return
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE6000000))
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { if (scale <= 1.001f) onDismiss() },
                    onDoubleTap = { tap ->
                        if (scale > 1.001f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            val target = 2.5f
                            scale = target
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val maxX = size.width * (target - 1f) / 2f
                            val maxY = size.height * (target - 1f) / 2f
                            offset = Offset(
                                ((cx - tap.x) * (target - 1f)).coerceIn(-maxX, maxX),
                                ((cy - tap.y) * (target - 1f)).coerceIn(-maxY, maxY),
                            )
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(1f, 5f)
                    if (newScale <= 1.001f) {
                        scale = 1f
                        offset = Offset.Zero
                    } else {
                        val maxX = size.width * (newScale - 1f) / 2f
                        val maxY = size.height * (newScale - 1f) / 2f
                        scale = newScale
                        offset = Offset(
                            (offset.x + pan.x).coerceIn(-maxX, maxX),
                            (offset.y + pan.y).coerceIn(-maxY, maxY),
                        )
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                }
        )
    }
}

/** 分段选择按钮；调用处需处于 Row 内并传 Modifier.weight */
@Composable
internal fun SuiteSegButton(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val selBg by animateColorAsState(if (selected) suiteAccent.copy(alpha = 0.14f) else SuSegBg, tween(240), label = "segBg")
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(selBg)
            .then(
                if (selected) Modifier.border(1.dp, suiteAccent.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                else Modifier
            )
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = TextStyle(
                color = if (selected) SuAccentFg else SuSub,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            )
        )
    }
}

/** 开关：直接使用 miuix 原生 Switch（澎湃OS 滑块、folme 弹簧与无障碍语义） */
@Composable
internal fun SuiteSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Switch(checked = checked, onCheckedChange = onCheckedChange)
}

// ---------- 主题状态持久化（SharedPreferences，重启恢复） ----------

private const val THEME_PREFS = "tuyin_theme"

internal fun loadThemePrefs(context: android.content.Context) {
    val sp = context.getSharedPreferences(THEME_PREFS, android.content.Context.MODE_PRIVATE)
    suiteMonet = sp.getBoolean("monet", false)
    val rawAccent = sp.getInt("accent", SuiteAccentPresets.DEFAULT_SEED.toArgb())
    // 旧版默认是澎湃蓝，且启动即落盘：升级到「默认纯白」后一次性把未迁移的旧默认蓝换成白色，
    // 用户主动选过的其它颜色保持不变。
    val whiteMigrated = sp.getBoolean("defaultWhiteV1", false)
    val accent = if (!whiteMigrated && (rawAccent and 0xFFFFFF) == 0xFF3482FF.toInt()) {
        SuiteAccentPresets.DEFAULT_SEED
    } else Color(rawAccent)
    suiteAccentSeed = accent
    suiteAccent = accent
    suiteTint = sp.getFloat("tint", 0f).coerceIn(0f, 1f)
    suitePaletteStyle = when (sp.getString("palette", "TonalSpot")) {
        "Vibrant" -> SuitePaletteStyle.Vibrant
        "Expressive" -> SuitePaletteStyle.Expressive
        "Rainbow" -> SuitePaletteStyle.Rainbow
        "FruitSalad" -> SuitePaletteStyle.FruitSalad
        "Monochrome" -> SuitePaletteStyle.Monochrome
        else -> SuitePaletteStyle.TonalSpot
    }
    suiteColorSpec = if (sp.getBoolean("spec2025", true)) SuiteColorSpec.Spec2025 else SuiteColorSpec.Spec2021
    suiteLang = when (sp.getString("lang", "Simplified")) {
        "Traditional" -> SuiteLang.Traditional
        "English" -> SuiteLang.English
        else -> SuiteLang.Simplified
    }
    suiteBackGesture = sp.getBoolean("backGesture", true)
    suiteThemeMode = when (sp.getString("themeMode", "Light")) {
        "Dark" -> SuiteThemeMode.Dark
        "System" -> SuiteThemeMode.System
        else -> SuiteThemeMode.Light
    }
}

internal fun saveThemePrefs(context: android.content.Context) {
    val sp = context.getSharedPreferences(THEME_PREFS, android.content.Context.MODE_PRIVATE)
    sp.edit()
        .putBoolean("monet", suiteMonet)
        .putInt("accent", suiteAccentSeed.toArgb())
        .putFloat("tint", suiteTint)
        .putString("palette", suitePaletteStyle.name)
        .putBoolean("spec2025", suiteColorSpec == SuiteColorSpec.Spec2025)
        .putString("lang", suiteLang.name)
        .putBoolean("backGesture", suiteBackGesture)
        .putString("themeMode", suiteThemeMode.name)
        .putBoolean("defaultWhiteV1", true)
        .apply()
}