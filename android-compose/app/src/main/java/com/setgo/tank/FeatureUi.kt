package com.setgo.tank

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.setgo.tank.ui.LocalSuiteTopInset
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardColors
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.TabRowDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TextFieldDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Close3
import top.yukonga.miuix.kmp.icon.symbol.Document
import top.yukonga.miuix.kmp.icon.symbol.Error1
import top.yukonga.miuix.kmp.icon.symbol.Folder
import top.yukonga.miuix.kmp.icon.symbol.Hide
import top.yukonga.miuix.kmp.icon.symbol.Image
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Lock
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Replace
import top.yukonga.miuix.kmp.icon.symbol.Share
import top.yukonga.miuix.kmp.icon.symbol.Show
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter

/** 二级功能页统一版式令牌：更松的卡片圆角、统一的步骤标题、miuix TabRow 分段。 */
internal object FeatureUi {
    val ScreenH = 16.dp
    val CardRadius = 22.dp
    val SectionRadius = 20.dp
    val ModeBarHeight = 68.dp
}

/** 吸顶在玻璃顶栏下方的 miuix 分段模式条（选中态 = 主题主色实心胶囊，未选中 = 浅中性底）。 */
@Composable
internal fun FeatureModeBar(tabs: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    FeatureSegmented(
        options = tabs,
        selected = selected,
        onSelect = onSelect,
        modifier = Modifier.padding(start = FeatureUi.ScreenH, end = FeatureUi.ScreenH, top = 4.dp, bottom = 10.dp),
        height = 46.dp
    )
}

/**
 * 嵌入 / 提取双模式切换时的统一行为：切换后自动回到页面顶部。
 * 之前两个模式共用一个滚动位置，在「嵌入」滑到底再切「提取」会直接落在提取页的半腰或页尾，
 * 像进了另一个软件；现在切换即回顶，两个模式都从 Hero 开始读。
 */
@Composable
internal fun rememberFeatureModeScrollReset(mode: Any, scrollState: androidx.compose.foundation.ScrollState) {
    var last by remember { mutableStateOf(mode) }
    LaunchedEffect(mode) {
        if (last != mode) {
            last = mode
            scrollState.scrollTo(0)
        }
    }
}

/**
 * 嵌入 / 提取面板的统一切换过渡：淡入淡出，不做高度插值（避免两套内容高度差把整页顶得跳一下）。
 */
@Composable
internal fun FeatureModeContent(
    mode: Any,
    modifier: Modifier = Modifier,
    content: @Composable (Any) -> Unit
) {
    AnimatedContent(
        targetState = mode,
        modifier = modifier.fillMaxWidth(),
        transitionSpec = {
            (fadeIn(animationSpec = tween(200)) togetherWith fadeOut(animationSpec = tween(120))).using(null)
        },
        label = "feature-mode-content"
    ) { m -> content(m) }
}

/** 功能页统一滚动容器：让出大标题 + 可选吸顶模式条，底部留出悬浮导航栏空间。 */
@Composable
internal fun FeatureColumn(
    scrollState: androidx.compose.foundation.ScrollState,
    topExtra: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(
                top = LocalSuiteTopInset.current + topExtra + 6.dp,
                bottom = 112.dp + navBottom
            )
            .padding(horizontal = FeatureUi.ScreenH),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        content = content
    )
}

@Composable
internal fun FeatureBadge(
    text: String,
    color: Color = MiuixTheme.colorScheme.primary,
    solid: Boolean = false
) {
    val c = if (color.isLight()) SuTitle else color
    Box(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (solid) c else c.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text,
            style = TextStyle(
                color = if (solid) (if (c.isLight()) SuTitle else Color.White) else c,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.2.sp
            )
        )
    }
}

/** 页首 Hero：主题色晕染 + 图标 + 一句话玩法 + 规格胶囊。取代旧的“原理文字卡”。 */
@Composable
internal fun FeatureHero(
    headline: String,
    body: String,
    icon: VariableSymbol,
    tint: Color = SuBlue,
    badges: List<String> = emptyList()
) {
    // 统一跟随全局主题色：所有二级页的 Hero 与分段/按钮同色系，换主题时整页一起变
    val base = MiuixTheme.colorScheme.primary
    val onTint = MiuixTheme.colorScheme.onPrimary
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = FeatureUi.CardRadius,
        insideMargin = PaddingValues(0.dp),
        colors = CardColors(MiuixTheme.colorScheme.surface, MiuixTheme.colorScheme.onSurface)
    ) {
        Box(Modifier.fillMaxWidth()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                base.copy(alpha = 0.22f),
                                base.copy(alpha = 0.06f),
                                MiuixTheme.colorScheme.surface
                            )
                        )
                    )
            )
            Box(
                Modifier
                    .size(128.dp)
                    .offset(x = 240.dp, y = (-46).dp)
                    .clip(CircleShape)
                    .background(base.copy(alpha = 0.10f))
            )
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .background(base)
                            .border(1.dp, onTint.copy(alpha = 0.18f), RoundedCornerShape(15.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = rememberSymbolPainter(icon),
                            contentDescription = null,
                            tint = onTint,
                            modifier = Modifier.size(25.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            headline,
                            style = TextStyle(
                                color = SuTitle,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 22.sp
                            )
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            body,
                            style = TextStyle(color = SuSub, fontSize = 12.sp, lineHeight = 17.sp),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (badges.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        badges.take(3).forEach { FeatureBadge(it, base) }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeatureSectionHeader(title: String, subtitle: String?, icon: VariableSymbol?) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                painter = rememberSymbolPainter(icon),
                contentDescription = null,
                tint = MiuixTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            title,
            style = TextStyle(color = SuTitle, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold),
            modifier = Modifier.weight(1f)
        )
        if (subtitle != null) {
            Text(
                subtitle,
                style = TextStyle(color = SuSub, fontSize = 11.sp),
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** 统一分组卡：标题在卡外，卡内由调用方组织 miuix 组件；白底上带 1dp 细描边保持边界。 */
@Composable
internal fun FeatureSection(
    title: String,
    subtitle: String? = null,
    icon: VariableSymbol? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FeatureSectionHeader(title, subtitle, icon)
        Card(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = FeatureUi.SectionRadius,
            insideMargin = PaddingValues(0.dp),
            colors = CardColors(MiuixTheme.colorScheme.surface, MiuixTheme.colorScheme.onSurface)
        ) {
            Column(Modifier.fillMaxWidth(), content = content)
        }
    }
}

@Composable
internal fun FeatureDivider(inset: Dp = 16.dp) {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = inset),
        thickness = 0.5.dp,
        color = SuTitle.copy(alpha = 0.07f)
    )
}

@Composable
internal fun FeatureIconTile(icon: VariableSymbol, tint: Color, size: Dp = 34.dp) {
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.31f))
            .background(tint.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = rememberSymbolPainter(icon),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size * 0.52f)
        )
    }
}

/** miuix BasicComponent 列表行，可选图标、说明与右侧内容。 */
@Composable
internal fun FeatureRow(
    title: String,
    subtitle: String? = null,
    icon: VariableSymbol? = null,
    iconTint: Color = MiuixTheme.colorScheme.primary,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    BasicComponent(
        title = title,
        summary = subtitle,
        startAction = if (icon != null) ({ FeatureIconTile(icon, iconTint) }) else null,
        endActions = trailing?.let { t -> { t() } },
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 13.dp),
        onClick = onClick
    )
}

/** miuix 文本输入框，统一圆角与底色；密码框带 Show / Hide 图标切换。 */
@Composable
internal fun FeatureTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minHeight: Dp = 48.dp,
    password: Boolean = false,
    enabled: Boolean = true,
    textSize: Int = 14
) {
    var visible by remember { mutableStateOf(false) }
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth().heightIn(min = minHeight),
        insideMargin = DpSize(14.dp, 12.dp),
        cornerRadius = 13.dp,
        label = placeholder,
        useLabelAsPlaceholder = true,
        enabled = enabled,
        textStyle = TextStyle(
            color = if (enabled) SuTitle else SuSub,
            fontSize = textSize.sp,
            lineHeight = (textSize + 6).sp
        ),
        singleLine = singleLine,
        visualTransformation = if (password && !visible) PasswordVisualTransformation() else VisualTransformation.None,
        colors = TextFieldDefaults.textFieldColors(
            backgroundColor = MiuixTheme.colorScheme.surfaceVariant,
            labelColor = SuSub.copy(alpha = if (enabled) 0.8f else 0.45f),
            borderColor = MiuixTheme.colorScheme.primary
        ),
        trailingIcon = if (password && enabled) {
            {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { visible = !visible }
                        .padding(4.dp)
                ) {
                    Icon(
                        painter = rememberSymbolPainter(if (visible) MiuixIcons.Symbol.Hide else MiuixIcons.Symbol.Show),
                        contentDescription = if (visible) t("隐藏密码", "隱藏密碼", "Hide") else t("显示密码", "顯示密碼", "Show"),
                        tint = SuSub,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        } else null
    )
}

/** 一键填入上次成功使用过的密码（保险箱由 Android Keystore 加密保存）。 */
@Composable
internal fun FeatureRememberedPasswordChip(
    onUse: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var saved by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        saved = if (com.setgo.tank.core.PasswordVault.isEnabled(context))
            runCatching { com.setgo.tank.core.PasswordVault.load(context) }.getOrNull() else null
    }
    val savedPwd = saved
    if (!savedPwd.isNullOrBlank()) {
        FeatureMiniAction(
            text = t("填入上次密码", "填入上次密碼", "Use last password"),
            icon = MiuixIcons.Symbol.Lock,
            modifier = modifier,
            onClick = { onUse(savedPwd) }
        )
    }
}

/** 卡内带小标题的输入区。 */
@Composable
internal fun FeatureFieldBlock(
    label: String,
    hint: String? = null,
    icon: VariableSymbol? = null,
    content: @Composable () -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) FeatureIconTile(icon, MiuixTheme.colorScheme.primary, 28.dp)
            if (icon != null) Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text(label, style = TextStyle(color = SuTitle, fontSize = 14.sp, fontWeight = FontWeight.Medium))
                if (hint != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(hint, style = TextStyle(color = SuSub, fontSize = 11.5.sp, lineHeight = 16.sp))
                }
            }
        }
        Spacer(Modifier.height(11.dp))
        content()
    }
}

/** 二进制 miuix TabRow（选中实心主色、未选中中性灰底），全宽等分。 */
@Composable
internal fun FeatureSegmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 46.dp
) {
    val safeSelected = selected.coerceIn(0, (options.size - 1).coerceAtLeast(0))
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(MiuixTheme.colorScheme.surfaceVariant)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEachIndexed { index, label ->
            val isSelected = index == safeSelected
            Button(
                onClick = { onSelect(index) },
                modifier = Modifier.weight(1f).height(height),
                cornerRadius = 12.dp,
                minWidth = 0.dp,
                minHeight = height,
                insideMargin = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                colors = if (isSelected) {
                    ButtonDefaults.buttonColors(
                        color = MiuixTheme.colorScheme.primary,
                        contentColor = MiuixTheme.colorScheme.onPrimary
                    )
                } else {
                    ButtonDefaults.buttonColors(
                        color = Color.Transparent,
                        contentColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
            ) {
                Text(
                    text = label,
                    style = TextStyle(
                        fontSize = 14.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** 多选项网格：每项是 miuix Button，选中 = 主色实心，未选中 = 浅中性底，保证白底主题对比度。 */
@Composable
internal fun FeatureChoiceGrid(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    columns: Int = 2,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.chunked(columns).forEachIndexed { rowIndex, row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEachIndexed { colIndex, label ->
                    val index = rowIndex * columns + colIndex
                    val isSelected = index == selected
                    Button(
                        onClick = { onSelect(index) },
                        modifier = Modifier.weight(1f).height(42.dp),
                        cornerRadius = 12.dp,
                        minWidth = 0.dp,
                        minHeight = 42.dp,
                        insideMargin = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        colors = if (isSelected) {
                            ButtonDefaults.buttonColors(
                                color = MiuixTheme.colorScheme.primary,
                                contentColor = MiuixTheme.colorScheme.onPrimary
                            )
                        } else {
                            ButtonDefaults.buttonColors(
                                color = MiuixTheme.colorScheme.surfaceVariant,
                                contentColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    ) {
                        Text(
                            label,
                            style = TextStyle(fontSize = 13.sp, fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** 卡内带标签与数值胶囊的 miuix Slider 参数行。 */
@Composable
internal fun FeatureSlider(
    label: String,
    value: Int,
    min: Int,
    max: Int,
    hint: String? = null,
    onChange: (Int) -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                style = TextStyle(color = SuTitle, fontSize = 13.5.sp, fontWeight = FontWeight.Medium),
                modifier = Modifier.weight(1f)
            )
            Box(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(MiuixTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 9.dp, vertical = 3.dp)
            ) {
                Text(
                    value.toString(),
                    style = TextStyle(color = SuTitle, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                )
            }
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toInt().coerceIn(min, max)) },
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            valueRange = min.toFloat()..max.toFloat()
        )
        if (hint != null) {
            Text(hint, style = TextStyle(color = SuSub, fontSize = 11.sp, lineHeight = 15.sp))
        }
    }
}

/** miuix BasicComponent + Switch 的开关行。 */
@Composable
internal fun FeatureSwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    BasicComponent(
        title = title,
        summary = subtitle,
        endActions = { Switch(checked = checked, onCheckedChange = onChange) },
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 11.dp),
        holdDownState = checked,
        onClick = { onChange(!checked) }
    )
}

/** 大号实心主操作按钮（miuix Button · primary 容器）。 */
@Composable
internal fun FeaturePrimaryButton(
    text: String,
    icon: VariableSymbol? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(52.dp),
        enabled = enabled && !loading,
        cornerRadius = 16.dp,
        minWidth = 0.dp,
        minHeight = 52.dp,
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        colors = ButtonDefaults.buttonColors(
            color = MiuixTheme.colorScheme.primary,
            contentColor = MiuixTheme.colorScheme.onPrimary,
            disabledColor = SuTitle.copy(alpha = 0.08f),
            disabledContentColor = SuSub.copy(alpha = 0.62f)
        )
    ) {
        if (icon != null && !loading) {
            Icon(
                painter = rememberSymbolPainter(icon),
                contentDescription = null,
                modifier = Modifier.size(19.dp)
            )
            Spacer(Modifier.width(7.dp))
        }
        Text(
            if (loading) t("处理中…", "處理中…", "Working…") else text,
            style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        )
    }
}

/** 次级操作按钮（miuix Button · 浅中性底），danger 时红字浅红底。 */
@Composable
internal fun FeatureSecondaryButton(
    text: String,
    icon: VariableSymbol? = null,
    enabled: Boolean = true,
    danger: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fg = if (danger) SuDanger else SuTitle
    val bg = if (danger) SuDanger.copy(alpha = 0.11f) else MiuixTheme.colorScheme.surfaceVariant
    Button(
        onClick = onClick,
        modifier = modifier.height(44.dp),
        enabled = enabled,
        cornerRadius = 14.dp,
        minWidth = 0.dp,
        minHeight = 44.dp,
        insideMargin = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        colors = ButtonDefaults.buttonColors(
            color = bg,
            contentColor = fg,
            disabledColor = SuTitle.copy(alpha = 0.05f),
            disabledContentColor = SuSub.copy(alpha = 0.45f)
        )
    ) {
        if (icon != null) {
            Icon(
                painter = rememberSymbolPainter(icon),
                contentDescription = null,
                modifier = Modifier.size(17.dp)
            )
            Spacer(Modifier.width(5.dp))
        }
        Text(
            text,
            style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** 轻量胶囊操作按钮，用于“交换 / 清除”等辅助动作。 */
@Composable
internal fun FeatureMiniAction(
    text: String,
    icon: VariableSymbol? = null,
    tint: Color = MiuixTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val c = if (tint.isLight()) SuTitle else tint
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(c.copy(alpha = 0.11f))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                painter = rememberSymbolPainter(icon),
                contentDescription = null,
                tint = c,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(4.dp))
        }
        Text(text, style = TextStyle(color = c, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold))
    }
}

/** 状态提示条：成功绿 / 错误红 / 进行中主色。 */
@Composable
internal fun FeatureStatus(
    text: String,
    modifier: Modifier = Modifier,
    error: Boolean = text.contains("失败") || text.contains("失敗") || text.contains("错误") ||
        text.contains("錯誤") || text.contains("无法") || text.contains("無法") ||
        text.contains("不存在") || text.startsWith("✗"),
    loading: Boolean = false,
    success: Boolean = !error && (text.contains("成功") || text.contains("完成") || text.contains("已生成") ||
        text.contains("已保存") || text.contains("已嵌入") || text.contains("已提取") || text.startsWith("✓"))
) {
    if (text.isBlank()) return
    val tone = when {
        error -> SuDanger
        loading -> MiuixTheme.colorScheme.primary
        success -> SuSuccess
        else -> MiuixTheme.colorScheme.primary
    }
    val icon = when {
        error -> MiuixIcons.Symbol.Error1
        success -> MiuixIcons.Symbol.Ok
        else -> MiuixIcons.Symbol.Info
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(tone.copy(alpha = 0.09f))
            .border(1.dp, tone.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
            .padding(horizontal = 13.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = rememberSymbolPainter(icon),
            contentDescription = null,
            tint = if (tone.isLight()) SuTitle else tone,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(9.dp))
        Text(
            text,
            style = TextStyle(color = SuTitle, fontSize = 12.5.sp, lineHeight = 18.sp),
            modifier = Modifier.weight(1f)
        )
    }
}

/** miuix 线性进度条（嵌入 / 上传等确定进度）。 */
@Composable
internal fun FeatureProgressBar(progress: Float, modifier: Modifier = Modifier) {
    LinearProgressIndicator(
        progress = { progress.coerceIn(0f, 1f) },
        modifier = modifier.fillMaxWidth(),
        colors = ProgressIndicatorDefaults.progressIndicatorColors(
            foregroundColor = MiuixTheme.colorScheme.primary,
            backgroundColor = MiuixTheme.colorScheme.surfaceVariant
        ),
        height = 6.dp
    )
}

/** 小号提示注记（不上传 / 转发原图 / 参数说明等）。 */
@Composable
internal fun FeatureNote(
    text: String,
    icon: VariableSymbol = MiuixIcons.Symbol.Info,
    tint: Color = MiuixTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    val c = if (tint.isLight()) SuSub else tint
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(c.copy(alpha = 0.075f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            painter = rememberSymbolPainter(icon),
            contentDescription = null,
            tint = c,
            modifier = Modifier.padding(top = 1.dp).size(15.dp)
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text,
            style = TextStyle(color = SuSub, fontSize = 11.5.sp, lineHeight = 17.sp),
            modifier = Modifier.weight(1f)
        )
    }
}

/** 大图选择舞台：空态是主题色晕染的邀请卡；已选图是带底部渐变信息条的可点击预览。 */
@Composable
internal fun FeatureStage(
    label: String,
    bmp: Bitmap?,
    placeholderTitle: String,
    placeholderHint: String,
    onPick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: VariableSymbol = MiuixIcons.Symbol.Image,
    accent: Color = MiuixTheme.colorScheme.primary,
    required: Boolean = false,
    onClear: (() -> Unit)? = null,
    ratio: Float = 16f / 10f
) {
    val base = if (accent.isLight()) MiuixTheme.colorScheme.primary else accent
    val shape = RoundedCornerShape(FeatureUi.CardRadius)
    Card(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, SuTitle.copy(alpha = 0.06f), shape)
            .clip(shape)
            .clickable(onClick = onPick),
        cornerRadius = FeatureUi.CardRadius,
        insideMargin = PaddingValues(0.dp),
        colors = CardColors(MiuixTheme.colorScheme.surface, MiuixTheme.colorScheme.onSurface)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(ratio)
                .background(MiuixTheme.colorScheme.surfaceVariant)
        ) {
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(84.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.62f))
                            )
                        )
                )
                Column(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 84.dp, bottom = 12.dp)
                ) {
                    Text(
                        label,
                        style = TextStyle(color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    )
                    Text(
                        t("点击更换图片", "點擊更換圖片", "Tap to replace"),
                        style = TextStyle(color = Color.White.copy(alpha = 0.78f), fontSize = 11.sp)
                    )
                }
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 10.dp, end = if (onClear != null) 54.dp else 10.dp)
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.46f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Replace),
                        contentDescription = t("更换", "更換", "Replace"),
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (onClear != null) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 10.dp, end = 10.dp)
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.46f))
                            .clickable(onClick = onClear),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Close3),
                            contentDescription = t("清除图片", "清除圖片", "Clear"),
                            tint = Color.White,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
                Box(Modifier.align(Alignment.TopStart).padding(10.dp)) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.Black.copy(alpha = 0.48f))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            label,
                            style = TextStyle(color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    base.copy(alpha = 0.16f),
                                    MiuixTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                                    base.copy(alpha = 0.05f)
                                )
                            )
                        )
                )
                Box(
                    Modifier
                        .size(150.dp)
                        .align(Alignment.TopEnd)
                        .offset(x = 46.dp, y = (-54).dp)
                        .clip(CircleShape)
                        .background(base.copy(alpha = 0.10f))
                )
                Column(
                    Modifier.align(Alignment.Center).padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        Modifier
                            .size(58.dp)
                            .clip(RoundedCornerShape(19.dp))
                            .background(base.copy(alpha = 0.15f))
                            .border(1.dp, base.copy(alpha = 0.24f), RoundedCornerShape(19.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = rememberSymbolPainter(icon),
                            contentDescription = null,
                            tint = if (base.isLight()) SuTitle else base,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(Modifier.height(11.dp))
                    Text(
                        placeholderTitle,
                        style = TextStyle(color = SuTitle, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        placeholderHint,
                        style = TextStyle(color = SuSub, fontSize = 11.5.sp, lineHeight = 16.sp),
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(11.dp))
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(base.copy(alpha = 0.12f))
                            .padding(horizontal = 13.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Add),
                            contentDescription = null,
                            tint = if (base.isLight()) SuTitle else base,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            t("选择图片", "選擇圖片", "Choose image"),
                            style = TextStyle(
                                color = if (base.isLight()) SuTitle else base,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
                Box(Modifier.align(Alignment.TopStart).padding(10.dp)) {
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.82f))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            label,
                            style = TextStyle(color = SuTitle, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        )
                        if (required) {
                            Spacer(Modifier.width(4.dp))
                            Text("· " + t("必选", "必選", "Required"), style = TextStyle(color = SuSub, fontSize = 10.5.sp))
                        }
                    }
                }
            }
        }
    }
}

/** 并排双图选择器（表图 / 里图、封面 / 秘密）：两张 3:4 舞台同排，取代旧版上下堆叠。 */
@Composable
internal fun FeatureDualPicker(
    title: String,
    subtitle: String? = null,
    leftLabel: String,
    leftTitle: String,
    leftHint: String,
    leftBmp: Bitmap?,
    leftAccent: Color,
    onPickLeft: () -> Unit,
    rightLabel: String,
    rightTitle: String,
    rightHint: String,
    rightBmp: Bitmap?,
    rightAccent: Color,
    onPickRight: () -> Unit,
    onSwap: (() -> Unit)? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = TextStyle(color = SuTitle, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold))
                if (subtitle != null) {
                    Text(subtitle, style = TextStyle(color = SuSub, fontSize = 11.sp))
                }
            }
            if (onSwap != null) {
                FeatureMiniAction(
                    text = t("交换", "交換", "Swap"),
                    icon = MiuixIcons.Symbol.Replace,
                    onClick = onSwap
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FeatureStage(
                label = leftLabel,
                bmp = leftBmp,
                placeholderTitle = leftTitle,
                placeholderHint = leftHint,
                onPick = onPickLeft,
                modifier = Modifier.weight(1f),
                accent = leftAccent,
                ratio = 0.78f
            )
            FeatureStage(
                label = rightLabel,
                bmp = rightBmp,
                placeholderTitle = rightTitle,
                placeholderHint = rightHint,
                onPick = onPickRight,
                modifier = Modifier.weight(1f),
                accent = rightAccent,
                ratio = 0.78f
            )
        }
    }
}

/** 文件选择/拖入行：用 miuix Button 做明确入口，文件名与大小在行内展示。 */
@Composable
internal fun FeatureFilePickerRow(
    title: String,
    selectedName: String?,
    selectedSize: String?,
    buttonText: String,
    icon: VariableSymbol = MiuixIcons.Symbol.Document,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        Modifier.fillMaxWidth().padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FeatureIconTile(icon, MiuixTheme.colorScheme.primary, 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                selectedName ?: title,
                style = TextStyle(color = SuTitle, fontSize = 13.5.sp, fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                selectedSize ?: t("尚未选择", "尚未選擇", "Nothing selected"),
                style = TextStyle(color = SuSub, fontSize = 11.5.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(10.dp))
        if (trailing != null) trailing() else FeatureSecondaryButton(
            text = buttonText,
            icon = MiuixIcons.Symbol.Folder,
            onClick = onClick,
            modifier = Modifier.width(96.dp)
        )
    }
}

/** 结果卡：标题栏 + 大图预览 + 自定义底部操作区，统一圆角与描边。 */
@Composable
internal fun FeatureResultCard(
    title: String,
    bmp: Bitmap?,
    subtitle: String? = null,
    badge: String? = null,
    onImageClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit = {}
) {
    val shape = RoundedCornerShape(FeatureUi.SectionRadius)
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = FeatureUi.SectionRadius,
        insideMargin = PaddingValues(14.dp),
        colors = CardColors(MiuixTheme.colorScheme.surface, MiuixTheme.colorScheme.onSurface)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = TextStyle(color = SuTitle, fontSize = 14.sp, fontWeight = FontWeight.SemiBold))
                if (subtitle != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(subtitle, style = TextStyle(color = SuSub, fontSize = 11.5.sp))
                }
            }
            if (badge != null) FeatureBadge(badge, SuSuccess)
        }
        if (bmp != null) {
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF111113))
                    .then(if (onImageClick != null) Modifier.clickable(onClick = onImageClick) else Modifier),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(4.dp)
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        content()
    }
}

/** 结果页操作区：主操作全宽 + 次级操作等宽一行。 */
@Composable
internal fun FeatureResultActions(
    primaryText: String,
    primaryIcon: VariableSymbol?,
    onPrimary: () -> Unit,
    secondary: List<Triple<String, VariableSymbol?, () -> Unit>>,
    primaryEnabled: Boolean = true,
    onShare: (() -> Unit)? = null
) {
    FeaturePrimaryButton(text = primaryText, icon = primaryIcon, enabled = primaryEnabled, onClick = onPrimary)
    val items = if (onShare != null) {
        listOf(Triple(t("分享", "分享", "Share"), MiuixIcons.Symbol.Share, onShare)) + secondary
    } else secondary
    if (items.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEach { (label, icon, action) ->
                FeatureSecondaryButton(
                    text = label,
                    icon = icon,
                    danger = label.contains("重置") || label.contains("清空") || label.contains("删除") ||
                        label.contains("重設") || label.contains("刪除") || label.contains("Reset", ignoreCase = true),
                    onClick = action,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/** 检测页指标小卡（2 列网格用）。 */
@Composable
internal fun FeatureMetricCard(
    label: String,
    value: String,
    hint: String? = null,
    tint: Color = MiuixTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    val c = if (tint.isLight()) SuTitle else tint
    Card(
        modifier = modifier,
        cornerRadius = 16.dp,
        insideMargin = PaddingValues(horizontal = 13.dp, vertical = 11.dp),
        colors = CardColors(MiuixTheme.colorScheme.surface, MiuixTheme.colorScheme.onSurface)
    ) {
        Text(label, style = TextStyle(color = SuSub, fontSize = 11.sp))
        Spacer(Modifier.height(3.dp))
        Text(value, style = TextStyle(color = c, fontSize = 15.sp, fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (hint != null) {
            Spacer(Modifier.height(2.dp))
            Text(hint, style = TextStyle(color = SuSub.copy(alpha = 0.82f), fontSize = 10.5.sp, lineHeight = 14.sp), maxLines = 2)
        }
    }
}

/** 简单可展开文本（提取结果正文）：miuix Card 内等宽阅读区。 */
@Composable
internal fun FeatureOutputText(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MiuixTheme.colorScheme.surfaceVariant)
            .padding(14.dp)
    ) {
        Text(
            text,
            style = TextStyle(color = SuTitle, fontSize = 13.5.sp, lineHeight = 21.sp)
        )
    }
}