package com.setgo.tank

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.setgo.tank.ui.GlassMath
import com.setgo.tank.ui.GlassPrefs
import com.setgo.tank.ui.LocalSuiteTopInset
import com.setgo.tank.ui.SuiteGlassTopBar
import com.setgo.tank.ui.SuiteImmersivePage
import com.setgo.tank.ui.SuiteGroup
import com.setgo.tank.ui.SuiteNavRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardColors
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TextFieldDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

/**
 * 设置页（v1.0.29 重写）：沉浸玻璃顶栏 + REmusic 式主题交互。
 *
 * - 主题摘要卡：实时显示当前动画中的主题色、HEX、染色强度与四个派生色块（颜色随 480ms 过渡一起变）；
 * - 色板：莫奈取色 + 9 个固定色，选中态有圆环 / 缩放 / 对勾动画；
 * - 自定义颜色：SV 取色面板 + 色相条 + HEX 输入，拖动即 480ms「化」过去；
 * - 染色强度 / 取色算法（paletteStyle + colorSpec）；
 * - 玻璃与材质：玻璃模糊开关、模糊度、通透度（全局作用于顶栏与悬浮底栏）；
 * - 交互：页面滑动过渡；语言、历史记录、诊断日志沿用原功能。
 */
@Composable
fun SettingsScreen(onBack: () -> Unit, onOpenHistory: () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var capturing by remember { mutableStateOf(false) }
    var logStatus by remember { mutableStateOf<String?>(null) }
    val colors = MiuixTheme.colorScheme

    SuiteImmersivePage(
        title = t("设置", "設定", "Settings"),
        onBack = onBack,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
                .padding(top = LocalSuiteTopInset.current)
                .padding(bottom = 84.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            // ===== 主题摘要卡（颜色随动画实时更新） =====
            ThemeSummaryCard()

            // ===== 主题色 =====
            SuiteGroup(t("主题颜色", "主題顏色", "Accent color")) {
                Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 6.dp)) {
                    // 第一行：莫奈 + 默认（纯白）+ 4 个固定色（共 6 枚）
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        MonetSwatch(selected = suiteMonet) { suiteMonet = true }
                        SuiteAccentPresets.all.take(5).forEach { preset ->
                            ThemeSwatch(
                                color = preset.seed,
                                selected = !suiteMonet && suiteAccentSeed == preset.seed,
                                onClick = { suiteMonet = false; suiteAccentSeed = preset.seed },
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    // 第二行：剩余 5 个固定色
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        SuiteAccentPresets.all.drop(5).forEach { preset ->
                            ThemeSwatch(
                                color = preset.seed,
                                selected = !suiteMonet && suiteAccentSeed == preset.seed,
                                onClick = { suiteMonet = false; suiteAccentSeed = preset.seed },
                            )
                        }
                    }
                }

                HorizontalDivider(Modifier.padding(start = 16.dp))

                // 自定义颜色（展开色轮）
                var pickerOpen by remember { mutableStateOf(false) }
                BasicComponent(
                    title = t("自定义颜色", "自訂顏色", "Custom color"),
                    summary = if (suiteMonet) t("当前为莫奈取色，点按可手动取色", "目前為莫奈取色，點按可手動取色", "Monet active; tap to pick manually")
                    else "#%06X · %s".format(suiteAccentSeed.toArgb() and 0xFFFFFF, t("点按展开色轮", "點按展開色輪", "tap to open wheel")),
                    endActions = { ExpandChevron(pickerOpen) },
                    onClick = { pickerOpen = !pickerOpen },
                )
                AnimatedVisibility(
                    visible = pickerOpen,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    Column {
                        HorizontalDivider(Modifier.padding(start = 16.dp))
                        ColorPickerPanel()
                    }
                }

                HorizontalDivider(Modifier.padding(start = 16.dp))

                // 染色强度
                SettingSliderBlock(
                    label = t("染色强度", "染色強度", "Tint strength"),
                    valueText = "${(suiteTint * 100).roundToInt()}%",
                    value = suiteTint,
                    range = 0f..1f,
                    summary = t(
                        "控制背景与卡片染上主题色的程度；0% 为原版淡染",
                        "控制背景與卡片染上主題色的程度；0% 為原版淡染",
                        "How strongly background and cards pick up the accent; 0% is the classic subtle wash",
                    ),
                    onChange = { suiteTint = it },
                )

                HorizontalDivider(Modifier.padding(start = 16.dp))

                // 取色算法（paletteStyle + colorSpec）
                val effectiveSpec = if (
                    suiteColorSpec == SuiteColorSpec.Spec2025 &&
                    !suitePaletteStyle.supportsSpec2025
                ) "Spec 2021" else suiteColorSpec.label
                var algoOpen by remember { mutableStateOf(false) }
                BasicComponent(
                    title = t("取色算法", "取色演算法", "Color algorithm"),
                    summary = suitePaletteStyle.label + " · " + effectiveSpec,
                    endActions = { ExpandChevron(algoOpen) },
                    onClick = { algoOpen = !algoOpen },
                )
                AnimatedVisibility(
                    visible = algoOpen,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                        HorizontalDivider(Modifier.padding(bottom = 10.dp))
                        Text(
                            t("调色板样式", "調色板樣式", "Palette style"),
                            style = TextStyle(color = SuSub, fontSize = 12.sp),
                        )
                        Spacer(Modifier.height(6.dp))
                        val styles = SuitePaletteStyle.entries
                        styles.chunked(3).forEach { rowItems ->
                            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                rowItems.forEach { style ->
                                    SuiteSegButton(
                                        text = style.label,
                                        selected = suitePaletteStyle == style,
                                        onClick = { suitePaletteStyle = style },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                        Text(
                            t("颜色规格", "顏色規格", "Color spec"),
                            style = TextStyle(color = SuSub, fontSize = 12.sp),
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SuiteColorSpec.entries.forEach { spec ->
                                SuiteSegButton(
                                    text = spec.label,
                                    selected = suiteColorSpec == spec,
                                    onClick = { suiteColorSpec = spec },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        if (suiteColorSpec == SuiteColorSpec.Spec2025 && !suitePaletteStyle.supportsSpec2025) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                t(
                                    "该样式不支持 Spec 2025，当前自动使用 Spec 2021",
                                    "該樣式不支援 Spec 2025，目前自動使用 Spec 2021",
                                    "This style does not support Spec 2025; using Spec 2021 instead",
                                ),
                                style = TextStyle(color = SuSub, fontSize = 11.sp),
                            )
                        }
                    }
                }
            }

            // ===== 玻璃与材质 =====
            SuiteGroup(t("玻璃与材质", "玻璃與材質", "Glass & material")) {
                BasicComponent(
                    title = t("玻璃模糊", "玻璃模糊", "Glass blur"),
                    summary = t(
                        "顶栏渐进模糊 + 悬浮底栏真采样（Android 13+）",
                        "頂欄漸進模糊 + 懸浮底欄真採樣（Android 13+）",
                        "Progressive top bar + real backdrop-sampled floating bar (Android 13+)",
                    ),
                    endActions = {
                        SuiteSwitch(checked = GlassPrefs.enabledValue, onCheckedChange = { GlassPrefs.setEnabled(it) })
                    },
                )
                AnimatedVisibility(
                    visible = GlassPrefs.enabledValue,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    Column {
                        HorizontalDivider(Modifier.padding(start = 16.dp))
                        SettingSliderBlock(
                            label = t("模糊度", "模糊度", "Blur radius"),
                            valueText = "%.0f dp".format(GlassPrefs.blurValue),
                            value = GlassPrefs.blurValue,
                            range = 0f..GlassMath.MAX_BLUR,
                            summary = t("25 dp 为澎湃OS 基准手感", "25 dp 為澎湃OS 基準手感", "25 dp matches the HyperOS baseline"),
                            onChange = { GlassPrefs.setBlur(it) },
                        )
                        HorizontalDivider(Modifier.padding(start = 16.dp))
                        SettingSliderBlock(
                            label = t("通透度", "通透度", "Transparency"),
                            valueText = "${(GlassMath.transparencyOf(GlassPrefs.opacityValue) * 100).roundToInt()}%",
                            value = GlassMath.transparencyOf(GlassPrefs.opacityValue),
                            range = 0f..1f,
                            summary = t(
                                "越高越能透出下方内容；0% 接近实色",
                                "越高越能透出下方內容；0% 接近實色",
                                "Higher lets more content show through; 0% is nearly solid",
                            ),
                            onChange = { GlassPrefs.setTransparency(it) },
                        )
                    }
                }
                HorizontalDivider(Modifier.padding(start = 16.dp))
                Text(
                    text = if (com.setgo.tank.ui.isGlassSupported()) {
                        t(
                            "本机支持真玻璃采样；关闭后顶栏退回实色羽化带，底栏退回半透明胶囊。",
                            "本機支援真玻璃採樣；關閉後頂欄退回實色羽化帶，底欄退回半透明膠囊。",
                            "This device supports real glass sampling; when off, the top bar falls back to a solid feathered band and the bar to a translucent capsule.",
                        )
                    } else {
                        t(
                            "当前系统低于 Android 13，真采样不可用，已自动使用实色羽化兜底。",
                            "目前系統低於 Android 13，真採樣不可用，已自動使用實色羽化兜底。",
                            "Below Android 13: real sampling is unavailable, using the solid fade fallback.",
                        )
                    },
                    style = TextStyle(color = SuSub, fontSize = 11.sp, lineHeight = 16.sp),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }

            // ===== 交互 =====
            SuiteGroup(t("交互", "互動", "Interaction")) {
                BasicComponent(
                    title = t("页面滑动过渡", "頁面滑動過渡", "Slide transition"),
                    summary = t(
                        "二级页左右滑动进出；关闭则改为淡入淡出",
                        "二級頁左右滑動進出；關閉則改為淡入淡出",
                        "Push/pop slides horizontally; off = cross-fade",
                    ),
                    endActions = {
                        SuiteSwitch(checked = suiteBackGesture, onCheckedChange = { suiteBackGesture = it })
                    },
                )
            }

            // ===== 语言 =====
            var langExpanded by remember { mutableStateOf(false) }
            SuiteGroup(t("语言", "語言", "Language")) {
                BasicComponent(
                    title = t("界面语言", "介面語言", "App language"),
                    summary = suiteLang.label,
                    endActions = { ExpandChevron(langExpanded) },
                    onClick = { langExpanded = !langExpanded },
                )
                AnimatedVisibility(
                    visible = langExpanded,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    Column {
                        HorizontalDivider(Modifier.padding(start = 16.dp))
                        SuiteLang.entries.forEach { lang ->
                            BasicComponent(
                                title = lang.label,
                                endActions = {
                                    if (suiteLang == lang) {
                                        Text(
                                            text = "✓",
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.primary,
                                        )
                                    }
                                },
                                onClick = { suiteLang = lang; langExpanded = false },
                            )
                        }
                    }
                }
            }

            // ===== 历史记录 =====
            SuiteGroup(t("记录", "記錄", "Records")) {
                SuiteNavRow(
                    title = t("历史记录", "歷史記錄", "History"),
                    summary = t(
                        "LSB / RAC / 幻影 / 光棱 / 混淆的操作记录，点击可跳转",
                        "LSB / RAC / 幻影 / 光稜 / 混淆的操作記錄，點擊可跳轉",
                        "Records from LSB / RAC / Phantom / Prism / Scramble; tap to jump",
                    ),
                    onClick = onOpenHistory,
                )
            }

            // ===== 隐私与缓存 =====
            var vaultEnabled by remember { mutableStateOf(com.setgo.tank.core.PasswordVault.isEnabled(ctx)) }
            var vaultMsg by remember { mutableStateOf<String?>(null) }
            var cacheMsg by remember { mutableStateOf<String?>(null) }
            var clearingCache by remember { mutableStateOf(false) }
            SuiteGroup(t("隐私与缓存", "隱私與緩存", "Privacy & cache")) {
                BasicComponent(
                    title = t("记住上次密码", "記住上次密碼", "Remember last password"),
                    summary = t(
                        "用系统密钥库加密保存最近一次密码；关闭会立即清除已存密码",
                        "用系統金鑰庫加密儲存最近一次密碼；關閉會立即清除已存密碼",
                        "Stores last password encrypted with Android Keystore; turning off clears it",
                    ),
                    endActions = {
                        SuiteSwitch(
                            checked = vaultEnabled,
                            onCheckedChange = { on ->
                                com.setgo.tank.core.PasswordVault.setEnabled(ctx, on)
                                vaultEnabled = on
                                vaultMsg = if (on) null else t("已关闭密码记忆并清除已存密码", "已關閉密碼記憶並清除已存密碼", "Password memory disabled and cleared")
                            }
                        )
                    }
                )
                HorizontalDivider(Modifier.padding(start = 16.dp))
                BasicComponent(
                    title = t("清除已记住的密码", "清除已記住的密碼", "Clear saved password"),
                    summary = t("删除密码保险箱中的所有记录", "刪除密碼保險箱中的所有記錄", "Remove all entries in the password vault"),
                    endActions = {
                        Text(
                            t("清除", "清除", "Clear"),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.primary,
                            modifier = Modifier.clickable {
                                com.setgo.tank.core.PasswordVault.clear(ctx)
                                vaultMsg = t("已清除记住的密码", "已清除記住的密碼", "Saved password cleared")
                            }.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    },
                    onClick = {
                        com.setgo.tank.core.PasswordVault.clear(ctx)
                        vaultMsg = t("已清除记住的密码", "已清除記住的密碼", "Saved password cleared")
                    }
                )
                HorizontalDivider(Modifier.padding(start = 16.dp))
                BasicComponent(
                    title = t("清理临时结果缓存", "清理臨時結果緩存", "Clear temp result cache"),
                    summary = t("清理批量队列与系统分享产生的临时文件，不影响相册", "清理批次佇列與系統分享產生的臨時檔案，不影響相簿", "Clears batch and share temp files; gallery files are untouched"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SuiteMainButton(
                        text = if (clearingCache) t("清理中…", "清理中…", "Clearing…") else t("立即清理", "立即清理", "Clear now"),
                        enabled = !clearingCache,
                        modifier = Modifier.weight(1f),
                    ) {
                        clearingCache = true
                        scope.launch(Dispatchers.IO) {
                            var freed = 0L
                            listOf("batch_out", "shared_out").forEach { name ->
                                val dir = java.io.File(ctx.cacheDir, name)
                                dir.listFiles()?.forEach { f ->
                                    val len = f.length()
                                    if (runCatching { f.delete() }.getOrDefault(false)) freed += len
                                }
                            }
                            val mb = String.format(java.util.Locale.US, "%.2f", freed / 1024.0 / 1024.0)
                            withContext(Dispatchers.Main) {
                                clearingCache = false
                                cacheMsg = t("已释放 ", "已釋放 ", "Freed ") + "${mb} MB"
                            }
                        }
                    }
                }
                vaultMsg?.let {
                    SuiteStatusText(text = it, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                }
                cacheMsg?.let {
                    SuiteStatusText(text = it, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                }
            }

            // ===== 诊断日志 =====
            SuiteGroup(t("诊断", "診斷", "Diagnostics")) {
                BasicComponent(
                    title = t("捕捉日志", "捕捉日誌", "Capture log"),
                    summary = t(
                        "导出崩溃堆栈与运行日志到下载目录",
                        "匯出崩潰堆疊與執行日誌到下載目錄",
                        "Export crash stack and runtime log to Downloads",
                    ),
                )
                HorizontalDivider(Modifier.padding(start = 16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SuiteMainButton(
                        text = if (capturing) t("导出中…", "匯出中…", "Exporting…")
                        else t("导出日志", "匯出日誌", "Export"),
                        enabled = !capturing,
                        modifier = Modifier.weight(1f),
                    ) {
                        capturing = true
                        logStatus = null
                        scope.launch(Dispatchers.IO) {
                            val r = com.setgo.tank.core.LogCapture.capture(ctx)
                            withContext(Dispatchers.Main) {
                                capturing = false
                                logStatus = if (r.error == null) {
                                    t("已保存到 ${r.savedPath}", "已儲存到 ${r.savedPath}", "Saved to ${r.savedPath}")
                                } else {
                                    t("导出失败：${r.error}", "匯出失敗：${r.error}", "Export failed: ${r.error}")
                                }
                            }
                        }
                    }
                }
                logStatus?.let {
                    SuiteStatusText(
                        text = it,
                        isError = it.contains("失败") || it.contains("失敗") || it.contains("failed"),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

// ===================== 主题摘要卡 =====================

@Composable
private fun ThemeSummaryCard() {
    // suiteAccent 是 AppTheme 的动画值：换色/染色时这张卡会跟着逐帧「化」过去
    val seed = suiteAccent
    val accent = SuiteAccent.fromSeed(seed, dark = false)
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 16.dp,
        insideMargin = PaddingValues(16.dp),
        colors = CardColors(SuCardBg, SuTitle),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.linearGradient(listOf(accent.deep, accent.primary)))
                    .border(0.5.dp, Color.Black.copy(alpha = 0.06f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "Aa",
                    style = TextStyle(color = accent.onPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    when {
                        suiteMonet -> t("莫奈取色", "莫奈取色", "Monet palette")
                        SuiteAccent.isNeutralWhite(seed) -> t("默认主题", "預設主題", "Default theme")
                        else -> t("固定色板", "固定色板", "Fixed palette")
                    },
                    style = TextStyle(color = SuTitle, fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "#%06X  ·  %s%d%%".format(
                        seed.toArgb() and 0xFFFFFF,
                        t("染色 ", "染色 ", "tint "),
                        (suiteTint * 100).roundToInt(),
                    ),
                    style = TextStyle(color = SuSub, fontSize = 12.sp),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        // 四个派生色块：primary / soft / wash / deep
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(accent.primary, accent.soft, accent.wash, accent.deep).forEach { c ->
                Box(
                    Modifier
                        .weight(1f)
                        .height(24.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(c)
                        .border(0.5.dp, Color.Black.copy(alpha = 0.05f), RoundedCornerShape(8.dp)),
                )
            }
        }
    }
}

// ===================== 色块 =====================

private val MonetSweep = Brush.sweepGradient(
    listOf(
        Color(0xFF34C759), Color(0xFF007AFF), Color(0xFFAF52DE),
        Color(0xFFFF9500), Color(0xFF34C759),
    )
)

@Composable
private fun MonetSwatch(selected: Boolean, onClick: () -> Unit) {
    val ring by animateColorAsState(if (selected) MiuixTheme.colorScheme.primary else Color.Transparent, tween(240), label = "monetRing")
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .border(2.dp, ring, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(MonetSweep),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "莫",
                style = TextStyle(color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold),
            )
        }
    }
}

@Composable
private fun ExpandChevron(expanded: Boolean) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 520f),
        label = "expandChevron",
    )
    Icon(
        painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronForward),
        contentDescription = null,
        tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
        modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = rotation },
    )
}

@Composable
private fun ThemeSwatch(color: Color, selected: Boolean, onClick: () -> Unit) {
    val ringColor = if (color.isLight()) SuTitle else color
    val ring by animateColorAsState(if (selected) ringColor else Color.Transparent, tween(240), label = "swatchRing")
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (selected) 1.08f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 500f),
        label = "swatchScale",
    )
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .border(2.dp, ring, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(CircleShape)
                .background(color)
                .border(1.dp, Color.Black.copy(alpha = 0.10f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Text(
                    "✓",
                    style = TextStyle(color = color.onAccentFg(), fontSize = 14.sp, fontWeight = FontWeight.Bold),
                )
            }
        }
    }
}

// ===================== 滑杆块 =====================

@Composable
private fun SettingSliderBlock(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    summary: String,
    onChange: (Float) -> Unit,
) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = TextStyle(color = SuTitle, fontSize = 14.sp, fontWeight = FontWeight.Medium))
            Spacer(Modifier.weight(1f))
            Text(valueText, style = TextStyle(color = SuAccentFg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold))
        }
        Spacer(Modifier.height(4.dp))
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.fillMaxWidth(),
            height = 24.dp,
        )
        Text(summary, style = TextStyle(color = SuSub, fontSize = 11.sp, lineHeight = 16.sp))
    }
}

// ===================== 自定义色轮（REmusic ColorPickerCard 简化移植） =====================

private fun colorToHsv(c: Color): FloatArray {
    val r = c.red; val g = c.green; val b = c.blue
    val mx = maxOf(r, g, b)
    val mn = minOf(r, g, b)
    val d = mx - mn
    val h = when {
        d < 1e-6f -> 0f
        mx == r -> (((g - b) / d) % 6f + 6f) % 6f * 60f
        mx == g -> ((b - r) / d + 2f) * 60f
        else -> ((r - g) / d + 4f) * 60f
    }
    val s = if (mx < 1e-6f) 0f else d / mx
    return floatArrayOf(((h % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), mx.coerceIn(0f, 1f))
}

private fun hsvToColor(hDeg: Float, s: Float, v: Float): Color {
    val h = ((hDeg % 360f) + 360f) % 360f
    val ss = s.coerceIn(0f, 1f)
    val vv = v.coerceIn(0f, 1f)
    val c = vv * ss
    val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
    val m = vv - c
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

@Composable
private fun ColorPickerPanel() {
    val density = LocalDensity.current
    var hue by remember { mutableFloatStateOf(0f) }
    var sat by remember { mutableFloatStateOf(0f) }
    var bri by remember { mutableFloatStateOf(0f) }
    var hexText by remember { mutableStateOf("") }

    fun apply(h: Float, s: Float, v: Float) {
        hue = ((h % 360f) + 360f) % 360f
        sat = s.coerceIn(0f, 1f)
        bri = v.coerceIn(0f, 1f)
        val c = hsvToColor(hue, sat, bri)
        hexText = "%06X".format(c.toArgb() and 0xFFFFFF)
        suiteMonet = false
        suiteAccentSeed = c
    }

    // 首次展开时从当前种子色起步
    LaunchedEffect(Unit) {
        val hsv = colorToHsv(suiteAccentSeed)
        hue = hsv[0]; sat = hsv[1]; bri = hsv[2]
        hexText = "%06X".format(suiteAccentSeed.toArgb() and 0xFFFFFF)
    }

    var panelW by remember { mutableIntStateOf(0) }
    var panelH by remember { mutableIntStateOf(0) }
    var hueW by remember { mutableIntStateOf(0) }
    val thumbPx = with(density) { 22.dp.toPx() }

    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp)) {
        // SV 面板：横轴饱和度、纵轴明度；纯色相打底，上叠白→透明与透明→黑
        val hueColor = hsvToColor(hue, 1f, 1f)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.horizontalGradient(listOf(Color.White, hueColor)))
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                .onSizeChanged { panelW = it.width; panelH = it.height }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        fun update(p: Offset) {
                            apply(
                                hue,
                                (p.x / size.width).coerceIn(0f, 1f),
                                (1f - p.y / size.height).coerceIn(0f, 1f),
                            )
                        }
                        update(down.position)
                        drag(down.id) { change ->
                            update(change.position)
                            change.consume()
                        }
                    }
                },
        ) {
            if (panelW > 0 && panelH > 0) {
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (sat * panelW - thumbPx / 2f).roundToInt(),
                                ((1f - bri) * panelH - thumbPx / 2f).roundToInt(),
                            )
                        }
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(hsvToColor(hue, sat, bri))
                        .border(2.dp, Color.White, CircleShape)
                        .border(3.dp, Color.Black.copy(alpha = 0.2f), CircleShape),
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // 色相条
        val rainbow = listOf(
            Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(Brush.horizontalGradient(rainbow))
                .onSizeChanged { hueW = it.width }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        fun update(p: Offset) {
                            apply((p.x / size.width).coerceIn(0f, 1f) * 360f, sat, bri)
                        }
                        update(down.position)
                        drag(down.id) { change ->
                            update(change.position)
                            change.consume()
                        }
                    }
                },
        ) {
            if (hueW > 0) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset((hue / 360f * hueW - thumbPx / 2f).roundToInt(), (with(density) { 11.dp.toPx() } - thumbPx / 2f).roundToInt()) }
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(2.dp, Color.Black.copy(alpha = 0.25f), CircleShape),
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // HEX 输入
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("#", style = TextStyle(color = SuSub, fontSize = 14.sp, fontWeight = FontWeight.Medium))
            Spacer(Modifier.width(6.dp))
            TextField(
                value = hexText,
                onValueChange = { raw ->
                    val clean = raw.filter { it.isDigit() || it.lowercaseChar() in 'a'..'f' }.uppercase().take(6)
                    hexText = clean
                    if (clean.length == 6) {
                        clean.toLongOrNull(16)?.let { v ->
                            val c = Color(0xFF000000L.toInt() or v.toInt())
                            val hsv = colorToHsv(c)
                            hue = hsv[0]; sat = hsv[1]; bri = hsv[2]
                            suiteMonet = false
                            suiteAccentSeed = c
                        }
                    }
                },
                singleLine = true,
                label = "3482FF",
                useLabelAsPlaceholder = true,
                textStyle = TextStyle(color = SuTitle, fontSize = 14.sp, fontWeight = FontWeight.Medium),
                insideMargin = DpSize(12.dp, 12.dp),
                cornerRadius = 12.dp,
                colors = TextFieldDefaults.textFieldColors(
                    backgroundColor = SuSegBg,
                    labelColor = SuSub,
                    borderColor = suiteAccent
                ),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(hsvToColor(hue, sat, bri))
                    .border(0.5.dp, Color.Black.copy(alpha = 0.08f), RoundedCornerShape(10.dp)),
            )
        }
    }
}