package com.setgo.tank

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Extract
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Layers
import top.yukonga.miuix.kmp.icon.symbol.MagicClone
import top.yukonga.miuix.kmp.icon.symbol.Photos
import top.yukonga.miuix.kmp.icon.symbol.Reset
import top.yukonga.miuix.kmp.icon.symbol.Save
import top.yukonga.miuix.kmp.icon.symbol.Tune
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.setgo.tank.core.SuiteEngines
import com.setgo.tank.core.SuiteEngines.CoverProcess
import com.setgo.tank.core.SuiteEngines.PrismMethod
import com.setgo.tank.core.TuyinImages
import com.setgo.tank.core.UnifiedHistory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.setgo.tank.ui.SuiteImmersivePage
import com.setgo.tank.ui.LocalSuiteTopInset

/** 光棱坦克二级页：原版算法（Uyanide/Mirage_Decode）——生成（棋盘穿插）+ 显影（阈值放大）。 */
@Composable
fun PrismTankScreen(onBack: () -> Unit, onOpenHistory: () -> Unit = {}, loadPath: String? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    var mode by remember { mutableStateOf(false) } // false=生成, true=显影
    var frontBmp by remember { mutableStateOf<Bitmap?>(null) }
    var backBmp by remember { mutableStateOf<Bitmap?>(null) }
    var stegoBmp by remember { mutableStateOf<Bitmap?>(null) }
    var resultBmp by remember { mutableStateOf<Bitmap?>(null) }
    var previewBmp by remember { mutableStateOf<Bitmap?>(null) }
    var fullBmp by remember { mutableStateOf<Bitmap?>(null) }
    var method by remember {
        mutableStateOf(
            runCatching { PrismMethod.valueOf(com.setgo.tank.core.ModulePrefs.getString("prism_method", "")) }
                .getOrDefault(PrismMethod.Chess)
        )
    }
    var coverGray by remember { mutableStateOf(com.setgo.tank.core.ModulePrefs.getBoolean("prism_cover_gray", true)) }
    var innerTh by remember { mutableIntStateOf(40) }
    var coverTh by remember { mutableIntStateOf(60) }
    var encodeRev by remember { mutableStateOf(false) }
    var revealTh by remember { mutableIntStateOf(120) }
    var coverProc by remember {
        mutableStateOf(
            runCatching { CoverProcess.valueOf(com.setgo.tank.core.ModulePrefs.getString("prism_cover_proc", "")) }
                .getOrDefault(CoverProcess.LuAvg)
        )
    }
    var decodeRev by remember { mutableStateOf(false) }
    LaunchedEffect(method) { com.setgo.tank.core.ModulePrefs.setString("prism_method", method.name) }
    LaunchedEffect(coverGray) { com.setgo.tank.core.ModulePrefs.setBoolean("prism_cover_gray", coverGray) }
    LaunchedEffect(coverProc) { com.setgo.tank.core.ModulePrefs.setString("prism_cover_proc", coverProc.name) }
    var status by remember { mutableStateOf("") }
    var previewJob by remember { mutableStateOf<Job?>(null) }

    // 历史记录跳转加载：把历史缩略图作为表图载入（可继续生成）
    LaunchedEffect(loadPath) {
        val p = loadPath
        if (p != null) {
            try {
                val bmp = withContext(Dispatchers.Default) { TuyinImages.decodeFileScaled(p, 2048) }
                if (bmp != null) {
                    mode = false
                    frontBmp = bmp
                    status = t("已加载历史图片作为表图", "已載入歷史圖片作為表圖", "History image loaded as cover")
                } else {
                    status = t("历史图片读取失败", "歷史圖片讀取失敗", "Failed to load history image")
                }
            } catch (e: Exception) { status = t("读取图片失败：", "讀取圖片失敗：", "Failed to read image: ") + e.message }
        }
    }

    var pendingSave by remember { mutableStateOf<(() -> Unit)?>(null) }
    val writePermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) pendingSave?.invoke()
    }
    fun requestSave(bmp: Bitmap?, name: String) {
        if (bmp == null) { status = t("还没有可保存的图片", "還沒有可保存的圖片", "Nothing to save yet"); return }
        val doSave: () -> Unit = { scope.launch {
            val ok = withContext(Dispatchers.Default) { TuyinImages.saveBitmapToGallery(context, bmp, name, "image/png", 100) }
            if (ok) UnifiedHistory.add(context, "prism", "save", bmp)
            status = if (ok) t("已保存到相册", "已保存到相冊", "Saved to gallery") else t("保存失败", "保存失敗", "Save failed")
        } }
        if (Build.VERSION.SDK_INT <= 28 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            pendingSave = doSave
            writePermLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        doSave()
    }

    val pickFront = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch {
            try {
                val data = withContext(Dispatchers.Default) { TuyinImages.decodeUri(context, uri, 2048) }
                frontBmp = TuyinImages.imageDataToBitmap(data)
            } catch (e: Exception) { status = t("读取表图失败：", "讀取表圖失敗：", "Failed to read cover: ") + e.message }
        }
    }
    val pickBack = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch {
            try {
                val data = withContext(Dispatchers.Default) { TuyinImages.decodeUri(context, uri, 2048) }
                backBmp = TuyinImages.imageDataToBitmap(data)
            } catch (e: Exception) { status = t("读取里图失败：", "讀取裡圖失敗：", "Failed to read inner: ") + e.message }
        }
    }
    val pickStego = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch {
            try {
                val data = withContext(Dispatchers.Default) { TuyinImages.decodeUri(context, uri, 2048) }
                stegoBmp = TuyinImages.imageDataToBitmap(data)
            } catch (e: Exception) { status = t("读取光棱图失败：", "讀取光稜圖失敗：", "Failed to read prism image: ") + e.message }
        }
    }

    fun runEncode() {
        val f = frontBmp; val b = backBmp
        if (f == null || b == null) { status = t("请先选择表图和里图", "請先選擇表圖和裡圖", "Pick cover & inner first"); return }
        scope.launch {
            status = t("正在生成…", "正在生成…", "Generating…")
            try {
                val out = withContext(Dispatchers.Default) {
                    SuiteEngines.prismTank(f, b, innerTh, coverTh, method, coverGray, encodeRev)
                }
                resultBmp = out
                UnifiedHistory.add(context, "prism", "encode", out)
                previewBmp = withContext(Dispatchers.Default) {
                    SuiteEngines.prismReveal(out, revealTh, decodeRev, coverProc)
                }
                status = t("生成完成，用显影页按相同参数显现里图", "生成完成，用顯影頁按相同參數顯現裡圖", "Done. Reveal in the Reveal tab with the same params")
            } catch (e: Exception) { status = t("生成失败：", "生成失敗：", "Failed: ") + e.message }
        }
    }

    fun runReveal() {
        val s = stegoBmp
        if (s == null) { status = t("请先选择光棱坦克图", "請先選擇光稜坦克圖", "Pick the prism image first"); return }
        scope.launch {
            status = t("正在显影…", "正在顯影…", "Revealing…")
            try {
                resultBmp = withContext(Dispatchers.Default) {
                    SuiteEngines.prismReveal(s, revealTh, decodeRev, coverProc)
                }
                status = t("显影完成（阈值需与生成时匹配）", "顯影完成（閾值需與生成時匹配）", "Revealed (threshold should match encoding)")
            } catch (e: Exception) { status = t("显影失败：", "顯影失敗：", "Failed: ") + e.message }
        }
    }

    // 生成后实时显影预览（参数变化防抖重算）
    fun autoRevealPreview() {
        val r = resultBmp ?: return
        previewJob?.cancel()
        previewJob = scope.launch {
            delay(250)
            try {
                previewBmp = withContext(Dispatchers.Default) {
                    // 预览降采样（最长边 480），计算量降 ~16 倍；最终显影仍走全分辨率
                    SuiteEngines.prismReveal(SuiteEngines.previewOf(r), revealTh, decodeRev, coverProc)
                }
            } catch (_: Exception) { }
        }
    }

SuiteImmersivePage(
        title = t("光棱坦克", "光稜坦克", "Prism Tank"),
        onBack = onBack,
        trailing = {
            SuiteTopAction(
                text = t("历史", "歷史", "History"),
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 14.dp),
                onClick = onOpenHistory,
            )
        },
        belowBar = {
            FeatureModeBar(
                tabs = listOf(t("生成", "生成", "Encode"), t("显影", "顯影", "Reveal")),
                selected = if (mode) 1 else 0,
                onSelect = { mode = it == 1 }
            )
        },
    ) {
        FeatureColumn(scrollState = scrollState, topExtra = FeatureUi.ModeBarHeight) {
            FeatureHero(
                headline = t("正常看是风景，调阈值才见里图", "正常看是風景，調閾值才見裡圖", "A normal cover — until you reveal it"),
                body = t("原版 Mirage_Decode 算法：里图按棋盘/间隔穿插进表图并压暗，显影时用阈值放大显现。", "原版 Mirage_Decode 演算法：裡圖按棋盤/間隔穿插進表圖並壓暗，顯影時用閾值放大顯現。", "Original Mirage_Decode: inner pixels interleave into the cover and reveal under a threshold."),
                icon = MiuixIcons.Symbol.Layers,
                tint = Color(0xFF06B6D4),
                badges = listOf(t("原版算法", "原版演算法", "Original algo"), t("6 种摆放", "6 種擺放", "6 layouts"), t("阈值显影", "閾值顯影", "Threshold reveal"))
            )

            if (!mode) {
                FeatureDualPicker(
                    title = t("选择表图与里图", "選擇表圖與裡圖", "Pick cover & inner"),
                    subtitle = t("表图正常显示，里图显影后出现", "表圖正常顯示，裡圖顯影後出現", "Cover shows normally; inner appears on reveal"),
                    leftLabel = t("表图", "表圖", "Cover"),
                    leftTitle = t("正常显示", "正常顯示", "Normal view"),
                    leftHint = t("底色更干净", "底色更乾淨", "Keep it clean"),
                    leftBmp = frontBmp,
                    leftAccent = SuBlue,
                    onPickLeft = { pickFront.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    rightLabel = t("里图", "裡圖", "Inner"),
                    rightTitle = t("显影后显示", "顯影後顯示", "Revealed inner"),
                    rightHint = t("对比越强越清晰", "對比越強越清晰", "Higher contrast = clearer"),
                    rightBmp = backBmp,
                    rightAccent = Color(0xFF7C3AED),
                    onPickRight = { pickBack.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    onSwap = {
                        val tmp = frontBmp; frontBmp = backBmp; backBmp = tmp
                    }
                )

                val methods = listOf(
                    PrismMethod.Chess, PrismMethod.Gap2, PrismMethod.Gap3,
                    PrismMethod.Gap5, PrismMethod.Col1, PrismMethod.Row1
                )
                FeatureSection(
                    title = t("像素摆放", "像素擺放", "Pixel layout"),
                    subtitle = methodLabel(method),
                    icon = MiuixIcons.Symbol.GridView
                ) {
                    Column(Modifier.padding(14.dp)) {
                        FeatureChoiceGrid(
                            options = methods.map { methodLabel(it) },
                            selected = methods.indexOf(method),
                            onSelect = { method = methods[it] },
                            columns = 3
                        )
                        Spacer(Modifier.height(11.dp))
                        FeatureNote(
                            text = methodLabel(method) + " · " + methodHint(method),
                            icon = MiuixIcons.Symbol.Info,
                            tint = Color(0xFF06B6D4)
                        )
                    }
                }

                FeatureSection(
                    title = t("取色与方向", "取色與方向", "Color & direction"),
                    subtitle = t("影响表图观感", "影響表圖觀感", "Affects the cover look"),
                    icon = MiuixIcons.Symbol.Tune
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text(t("表图取色", "表圖取色", "Cover color"), style = TextStyle(color = SuTitle, fontSize = 12.5.sp, fontWeight = FontWeight.Medium))
                        Spacer(Modifier.height(7.dp))
                        FeatureSegmented(
                            options = listOf(t("灰度（更干净）", "灰度（更乾淨）", "Gray (cleaner)"), t("彩色（保留颜色）", "彩色（保留顏色）", "Color (keep hues)")),
                            selected = if (coverGray) 0 else 1,
                            onSelect = { coverGray = it == 0 }
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(t("里图方向", "裡圖方向", "Inner order"), style = TextStyle(color = SuTitle, fontSize = 12.5.sp, fontWeight = FontWeight.Medium))
                        Spacer(Modifier.height(7.dp))
                        FeatureSegmented(
                            options = listOf(t("正向", "正向", "Forward"), t("反向", "反向", "Reverse")),
                            selected = if (encodeRev) 1 else 0,
                            onSelect = { encodeRev = it == 1 }
                        )
                    }
                }

                FeatureSection(
                    title = t("生成阈值", "生成閾值", "Thresholds"),
                    subtitle = t("压暗程度与亮度偏移", "壓暗程度與亮度偏移", "Darkness & offset"),
                    icon = MiuixIcons.Symbol.Tune
                ) {
                    FeatureSlider(t("里图阈值", "裡圖閾值", "Inner threshold"), innerTh, 10, 120) { innerTh = it }
                    FeatureDivider()
                    FeatureSlider(t("表图阈值", "表圖閾值", "Cover threshold"), coverTh, 20, 200) { coverTh = it }
                }

                FeatureStatus(status, loading = status.startsWith("正在"))
                FeaturePrimaryButton(
                    text = t("生成光棱坦克", "生成光稜坦克", "Generate Prism Tank"),
                    icon = MiuixIcons.Symbol.MagicClone,
                    enabled = frontBmp != null && backBmp != null,
                    loading = status.startsWith("正在"),
                    onClick = { runEncode() }
                )

                if (resultBmp != null) {
                    FeatureSection(
                        title = t("生成结果", "生成結果", "Result"),
                        subtitle = t("上：正常显示 · 下：阈值显影预览", "上：正常顯示 · 下：閾值顯影預覽", "Top: normal · bottom: revealed"),
                        icon = MiuixIcons.Symbol.Photos
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.White)
                                    .clickable { fullBmp = resultBmp },
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    bitmap = remember(resultBmp) { resultBmp!!.asImageBitmap() },
                                    contentDescription = t("光棱坦克原图", "光稜坦克原圖", "Prism Tank image"),
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize().padding(4.dp)
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            FeatureSlider(t("显影阈值预览", "顯影閾值預覽", "Reveal preview threshold"), revealTh, 30, 255) {
                                revealTh = it; autoRevealPreview()
                            }
                            FeatureSegmented(
                                options = listOf(t("正向显影", "正向顯影", "Forward"), t("反向显影", "反向顯影", "Reverse")),
                                selected = if (decodeRev) 1 else 0,
                                onSelect = { decodeRev = it == 1; autoRevealPreview() }
                            )
                            if (previewBmp != null) {
                                Spacer(Modifier.height(10.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Color.Black),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Image(
                                        bitmap = remember(previewBmp) { previewBmp!!.asImageBitmap() },
                                        contentDescription = t("显影预览", "顯影預覽", "Reveal preview"),
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize().padding(4.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            FeatureResultActions(
                                primaryText = t("保存原图", "保存原圖", "Save original"),
                                primaryIcon = MiuixIcons.Symbol.Save,
                                onPrimary = { requestSave(resultBmp, "prism_tank.png") },
                                onShare = { com.setgo.tank.core.ShareImage.shareBitmap(context, resultBmp, "prism_tank.png") },
                                secondary = listOf(
                                    Triple(t("重置", "重置", "Reset"), MiuixIcons.Symbol.Reset) {
                                        resultBmp = null; previewBmp = null; frontBmp = null; backBmp = null; status = ""
                                    }
                                )
                            )
                        }
                    }
                }
            } else {
                FeatureStage(
                    label = t("光棱坦克图", "光稜坦克圖", "Prism Tank image"),
                    bmp = stegoBmp,
                    placeholderTitle = t("选择要显影的光棱图", "選擇要顯影的光稜圖", "Choose a Prism Tank image"),
                    placeholderHint = t("普通图片不会显现里图；需按生成时的摆放与阈值", "普通圖片不會顯現裡圖；需按生成時的擺放與閾值", "Needs the same layout/threshold used to encode"),
                    onPick = { pickStego.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    accent = Color(0xFF06B6D4),
                    required = true,
                    onClear = { stegoBmp = null; resultBmp = null; status = "" }
                )

                FeatureSection(
                    title = t("显影参数", "顯影參數", "Reveal params"),
                    subtitle = t("低于或高于阈值放大显现", "低於或高於閾值放大顯現", "Amplify below/above threshold"),
                    icon = MiuixIcons.Symbol.Tune
                ) {
                    FeatureSlider(t("显影阈值", "顯影閾值", "Threshold"), revealTh, 30, 255) { revealTh = it }
                    FeatureDivider()
                    Column(Modifier.padding(14.dp)) {
                        FeatureSegmented(
                            options = listOf(t("正向显影", "正向顯影", "Forward"), t("反向显影", "反向顯影", "Reverse")),
                            selected = if (decodeRev) 1 else 0,
                            onSelect = { decodeRev = it == 1 }
                        )
                    }
                }

                val coverProcs = listOf(
                    CoverProcess.LuAvg, CoverProcess.LCopy, CoverProcess.UCopy,
                    CoverProcess.Trans, CoverProcess.Black, CoverProcess.White
                )
                FeatureSection(
                    title = t("表图区域处理", "表圖區域處理", "Cover fill"),
                    subtitle = coverLabel(coverProc),
                    icon = MiuixIcons.Symbol.GridView
                ) {
                    Column(Modifier.padding(14.dp)) {
                        FeatureChoiceGrid(
                            options = coverProcs.map { coverLabel(it) },
                            selected = coverProcs.indexOf(coverProc),
                            onSelect = { coverProc = coverProcs[it] },
                            columns = 3
                        )
                        Spacer(Modifier.height(11.dp))
                        FeatureNote(
                            text = coverLabel(coverProc) + " · " + coverHint(coverProc),
                            icon = MiuixIcons.Symbol.Info,
                            tint = Color(0xFF06B6D4)
                        )
                    }
                }

                FeatureStatus(status, loading = status.startsWith("正在"))
                FeaturePrimaryButton(
                    text = t("开始显影", "開始顯影", "Reveal image"),
                    icon = MiuixIcons.Symbol.Extract,
                    enabled = stegoBmp != null,
                    loading = status.startsWith("正在"),
                    onClick = { runReveal() }
                )

                if (resultBmp != null) {
                    FeatureResultCard(
                        title = t("显影结果", "顯影結果", "Revealed result"),
                        bmp = resultBmp,
                        subtitle = t("点击图片全屏查看", "點擊圖片全屏查看", "Tap image for full screen"),
                        badge = t("已完成", "已完成", "Done"),
                        onImageClick = { fullBmp = resultBmp }
                    ) {
                        FeatureResultActions(
                            primaryText = t("保存到相册", "保存到相冊", "Save to gallery"),
                            primaryIcon = MiuixIcons.Symbol.Save,
                            onPrimary = { requestSave(resultBmp, "prism_reveal.png") },
                            onShare = { com.setgo.tank.core.ShareImage.shareBitmap(context, resultBmp, "prism_reveal.png") },
                            secondary = listOf(
                                Triple(t("重置", "重置", "Reset"), MiuixIcons.Symbol.Reset) {
                                    resultBmp = null; stegoBmp = null; status = ""
                                }
                            )
                        )
                    }
                }
            }
        }
    }
    SuiteImageViewer(bmp = fullBmp, onDismiss = { fullBmp = null })
}

/** 摆放方式名三语映射（数据结构的 label/hint 为中文，显示层翻译） */
@Composable
private fun methodLabel(m: PrismMethod): String = when (m) {
    PrismMethod.Chess -> t("棋盘格", "棋盤格", "Chess")
    PrismMethod.Gap2 -> t("隔 2", "隔 2", "Gap 2")
    PrismMethod.Gap3 -> t("隔 3", "隔 3", "Gap 3")
    PrismMethod.Gap5 -> t("隔 5", "隔 5", "Gap 5")
    PrismMethod.Col1 -> t("奇偶列", "奇偶列", "Col parity")
    PrismMethod.Row1 -> t("奇偶行", "奇偶行", "Row parity")
}

@Composable
private fun methodHint(m: PrismMethod): String = when (m) {
    PrismMethod.Chess -> t("斜线棋盘，隔一像素放里图", "斜線棋盤，隔一像素放裡圖", "Diagonal chessboard; inner every other pixel")
    PrismMethod.Gap2 -> t("斜线隔 2 像素放里图", "斜線隔 2 像素放裡圖", "Diagonal; inner every 2 pixels")
    PrismMethod.Gap3 -> t("斜线隔 3 像素放里图", "斜線隔 3 像素放裡圖", "Diagonal; inner every 3 pixels")
    PrismMethod.Gap5 -> t("斜线隔 5 像素放里图", "斜線隔 5 像素放裡圖", "Diagonal; inner every 5 pixels")
    PrismMethod.Col1 -> t("按列交替放里图", "按列交替放裡圖", "Inner on alternating columns")
    PrismMethod.Row1 -> t("按行交替放里图", "按行交替放裡圖", "Inner on alternating rows")
}

@Composable
private fun coverLabel(c: CoverProcess): String = when (c) {
    CoverProcess.LuAvg -> t("左上平均", "左上平均", "Avg top-left")
    CoverProcess.LCopy -> t("复制左侧", "複製左側", "Copy left")
    CoverProcess.UCopy -> t("复制上方", "複製上方", "Copy top")
    CoverProcess.Trans -> t("透明", "透明", "Transparent")
    CoverProcess.Black -> t("黑色", "黑色", "Black")
    CoverProcess.White -> t("白色", "白色", "White")
}

@Composable
private fun coverHint(c: CoverProcess): String = when (c) {
    CoverProcess.LuAvg -> t("用左上邻居均值填充", "用左上鄰居均值填充", "Fill with top-left neighbor average")
    CoverProcess.LCopy -> t("复制左边像素", "複製左邊像素", "Copy left pixel")
    CoverProcess.UCopy -> t("复制上方像素", "複製上方像素", "Copy pixel above")
    CoverProcess.Trans -> t("置为透明（保留原图）", "置為透明（保留原圖）", "Make transparent (keep original)")
    CoverProcess.Black -> t("置为黑色", "置為黑色", "Fill black")
    CoverProcess.White -> t("置为白色", "置為白色", "Fill white")
}
