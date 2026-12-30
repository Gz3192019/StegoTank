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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Layers
import top.yukonga.miuix.kmp.icon.symbol.MagicClone
import top.yukonga.miuix.kmp.icon.symbol.Photos
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Reset
import top.yukonga.miuix.kmp.icon.symbol.Resolution
import top.yukonga.miuix.kmp.icon.symbol.Save
import top.yukonga.miuix.kmp.icon.symbol.Tune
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
import com.setgo.tank.core.TuyinImages
import com.setgo.tank.core.UnifiedHistory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.setgo.tank.ui.SuiteImmersivePage
import com.setgo.tank.ui.LocalSuiteTopInset

/** 幻影坦克二级页：表图（白底）+ 里图（黑底）合成一张带透明通道的 PNG。 */
@Composable
fun MirageTankScreen(onBack: () -> Unit, onOpenHistory: () -> Unit = {}, loadPath: String? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var frontBmp by remember { mutableStateOf<Bitmap?>(null) }
    var backBmp by remember { mutableStateOf<Bitmap?>(null) }
    var resultBmp by remember { mutableStateOf<Bitmap?>(null) }
    var previewBmp by remember { mutableStateOf<Bitmap?>(null) }
    var previewWhite by remember { mutableStateOf(com.setgo.tank.core.ModulePrefs.getBoolean("phantom_preview_white", true)) }
    var backMix by remember { mutableIntStateOf(com.setgo.tank.core.ModulePrefs.getInt("phantom_back_mix", 50)) }      // 里图混合权重 0-100
    var frontGain by remember { mutableIntStateOf(com.setgo.tank.core.ModulePrefs.getInt("phantom_front_gain", 100)) }   // 表图亮度 50-200 -> /100
    var frontDesat by remember { mutableIntStateOf(com.setgo.tank.core.ModulePrefs.getInt("phantom_front_desat", 0)) }    // 表图去色 0-100
    var backGain by remember { mutableIntStateOf(com.setgo.tank.core.ModulePrefs.getInt("phantom_back_gain", 100)) }    // 里图亮度 50-200 -> /100
    var backDesat by remember { mutableIntStateOf(com.setgo.tank.core.ModulePrefs.getInt("phantom_back_desat", 0)) }     // 里图去色 0-100
    var outScale by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(previewWhite) { com.setgo.tank.core.ModulePrefs.setBoolean("phantom_preview_white", previewWhite) }
    LaunchedEffect(backMix) { com.setgo.tank.core.ModulePrefs.setInt("phantom_back_mix", backMix) }
    LaunchedEffect(frontGain) { com.setgo.tank.core.ModulePrefs.setInt("phantom_front_gain", frontGain) }
    LaunchedEffect(frontDesat) { com.setgo.tank.core.ModulePrefs.setInt("phantom_front_desat", frontDesat) }
    LaunchedEffect(backGain) { com.setgo.tank.core.ModulePrefs.setInt("phantom_back_gain", backGain) }
    LaunchedEffect(backDesat) { com.setgo.tank.core.ModulePrefs.setInt("phantom_back_desat", backDesat) }
    var status by remember { mutableStateOf("") }
    var previewJob by remember { mutableStateOf<Job?>(null) }
    val scrollState = rememberScrollState()

    // 历史记录跳转加载：把历史缩略图作为表图载入（可继续合成）
    LaunchedEffect(loadPath) {
        val p = loadPath
        if (p != null) {
            try {
                val bmp = withContext(Dispatchers.Default) { TuyinImages.decodeFileScaled(p, 2048) }
                if (bmp != null) {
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
            if (ok) UnifiedHistory.add(context, "phantom", "save", bmp)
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

    fun generate() {
        val f = frontBmp; val b = backBmp
        if (f == null || b == null) { status = t("请先选择表图和里图", "請先選擇表圖和裡圖", "Pick cover & inner first"); return }
        scope.launch {
            status = t("正在合成…", "正在合成…", "Compositing…")
            try {
                val out = withContext(Dispatchers.Default) {
                    SuiteEngines.mirageTank(
                        f, b,
                        backMix / 100f, frontGain / 100f, frontDesat / 100f,
                        backGain / 100f, backDesat / 100f, outScale
                    )
                }
                resultBmp = out
                UnifiedHistory.add(context, "phantom", "encode", out)
                previewBmp = withContext(Dispatchers.Default) {
                    SuiteEngines.compositeOn(out, if (previewWhite) 0xFFFFFFFF.toInt() else 0xFF000000.toInt())
                }
                status = t("合成完成，可用下方黑白背景预览效果", "合成完成，可用下方黑白背景預覽效果", "Done. Preview on white/black background below")
            } catch (e: Exception) { status = t("合成失败：", "合成失敗：", "Failed: ") + e.message }
        }
    }

    fun refreshPreview() {
        val r = resultBmp ?: return
        scope.launch {
            previewBmp = withContext(Dispatchers.Default) {
                SuiteEngines.compositeOn(r, if (previewWhite) 0xFFFFFFFF.toInt() else 0xFF000000.toInt())
            }
        }
    }

    // 参数变化实时预览（250ms 防抖，避免拖动滑块频繁重算）
    fun autoPreview() {
        val f = frontBmp; val b = backBmp
        if (f == null || b == null) return
        previewJob?.cancel()
        previewJob = scope.launch {
            delay(250)
            try {
                val out = withContext(Dispatchers.Default) {
                    SuiteEngines.mirageTank(
                        f, b,
                        backMix / 100f, frontGain / 100f, frontDesat / 100f,
                        backGain / 100f, backDesat / 100f, outScale
                    )
                }
                resultBmp = out
                previewBmp = withContext(Dispatchers.Default) {
                    SuiteEngines.compositeOn(out, if (previewWhite) 0xFFFFFFFF.toInt() else 0xFF000000.toInt())
                }
                status = t("参数已更新（实时预览）", "參數已更新（即時預覽）", "Params updated (live preview)")
            } catch (e: Exception) { status = t("预览失败：", "預覽失敗：", "Preview failed: ") + e.message }
        }
    }

SuiteImmersivePage(
        title = t("幻影坦克", "幻影坦克", "Phantom Tank"),
        onBack = onBack,
        trailing = {
            SuiteTopAction(
                text = t("历史", "歷史", "History"),
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 14.dp),
                onClick = onOpenHistory,
            )
        },
    ) {
        FeatureColumn(scrollState = scrollState) {
            FeatureHero(
                headline = t("一张图，同时藏两个画面", "一張圖，同時藏兩個畫面", "Two pictures in one PNG"),
                body = t("白底显示表图，黑底显示里图；利用透明通道，同一张 PNG 在两种背景下呈现不同内容。", "白底顯示表圖，黑底顯示裡圖；利用透明通道，同一張 PNG 在兩種背景下呈現不同內容。", "White background reveals the cover, black reveals the inner image, via alpha."),
                icon = MiuixIcons.Symbol.Layers,
                tint = Color(0xFFF59E0B),
                badges = listOf(t("白底 / 黑底", "白底 / 黑底", "White / Black"), t("单张 PNG", "單張 PNG", "One PNG"), t("实时预览", "即時預覽", "Live preview"))
            )

            FeatureDualPicker(
                title = t("选择表图与里图", "選擇表圖與裡圖", "Pick cover & inner"),
                subtitle = t("左右并排，可一键交换", "左右並排，可一鍵交換", "Side by side, swap anytime"),
                leftLabel = t("表图 · 白底", "表圖 · 白底", "Cover · white"),
                leftTitle = t("白底图", "白底圖", "White-bg image"),
                leftHint = t("白色背景下显示", "白色背景下顯示", "Shown on white"),
                leftBmp = frontBmp,
                leftAccent = SuBlue,
                onPickLeft = { pickFront.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                rightLabel = t("里图 · 黑底", "裡圖 · 黑底", "Inner · black"),
                rightTitle = t("黑底图", "黑底圖", "Black-bg image"),
                rightHint = t("黑色背景下显示", "黑色背景下顯示", "Shown on black"),
                rightBmp = backBmp,
                rightAccent = Color(0xFF1F2937),
                onPickRight = { pickBack.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onSwap = {
                    val tmp = frontBmp; frontBmp = backBmp; backBmp = tmp
                    autoPreview()
                }
            )

            FeatureSection(
                title = t("融合参数", "融合參數", "Adjustments"),
                subtitle = t("拖动即实时预览", "拖動即即時預覽", "Live preview while dragging"),
                icon = MiuixIcons.Symbol.Tune
            ) {
                FeatureSlider(t("里图混合权重", "裡圖混合權重", "Inner mix"), backMix, 0, 100) { backMix = it; autoPreview() }
                FeatureDivider()
                FeatureSlider(t("表图亮度", "表圖亮度", "Cover brightness"), frontGain, 50, 200, t("以 100 为基准缩放色阶", "以 100 為基準縮放色階", "100 = original levels")) { frontGain = it; autoPreview() }
                FeatureDivider()
                FeatureSlider(t("表图去色", "表圖去色", "Cover desat"), frontDesat, 0, 100) { frontDesat = it; autoPreview() }
                FeatureDivider()
                FeatureSlider(t("里图亮度", "裡圖亮度", "Inner brightness"), backGain, 50, 200) { backGain = it; autoPreview() }
                FeatureDivider()
                FeatureSlider(t("里图去色", "裡圖去色", "Inner desat"), backDesat, 0, 100) { backDesat = it; autoPreview() }
                FeatureDivider()
                Row(
                    Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FeatureSecondaryButton(
                        text = t("重置参数", "重置參數", "Reset params"),
                        icon = MiuixIcons.Symbol.Refresh,
                        onClick = {
                            backMix = 50; frontGain = 100; frontDesat = 0; backGain = 100; backDesat = 0
                            autoPreview()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    FeatureSecondaryButton(
                        text = t("重置图片", "重置圖片", "Reset images"),
                        icon = MiuixIcons.Symbol.Reset,
                        danger = true,
                        onClick = {
                            frontBmp = null; backBmp = null; resultBmp = null; previewBmp = null; status = ""
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            FeatureSection(
                title = t("输出尺寸", "輸出尺寸", "Output size"),
                subtitle = t("长边等比缩放", "長邊等比縮放", "Scale by longest edge"),
                icon = MiuixIcons.Symbol.Resolution
            ) {
                Column(Modifier.padding(14.dp)) {
                    FeatureSegmented(
                        options = listOf(t("原尺寸", "原尺寸", "Full"), "75%", "50%"),
                        selected = when (outScale) { 0.75f -> 1; 0.5f -> 2; else -> 0 },
                        onSelect = {
                            outScale = when (it) { 1 -> 0.75f; 2 -> 0.5f; else -> 1f }
                            autoPreview()
                        }
                    )
                }
            }

            FeatureStatus(status, loading = status.startsWith("正在"))
            FeaturePrimaryButton(
                text = t("生成幻影坦克", "生成幻影坦克", "Generate Phantom Tank"),
                icon = MiuixIcons.Symbol.MagicClone,
                enabled = frontBmp != null && backBmp != null,
                loading = status.startsWith("正在"),
                onClick = { generate() }
            )

            if (resultBmp != null) {
                FeatureSection(
                    title = t("成品预览", "成品預覽", "Result preview"),
                    subtitle = if (previewWhite) t("白色背景", "白色背景", "White bg") else t("黑色背景", "黑色背景", "Black bg"),
                    icon = MiuixIcons.Symbol.Photos
                ) {
                    Column(Modifier.padding(14.dp)) {
                        FeatureSegmented(
                            options = listOf(t("白底预览", "白底預覽", "On white"), t("黑底预览", "黑底預覽", "On black")),
                            selected = if (previewWhite) 0 else 1,
                            onSelect = {
                                previewWhite = it == 0
                                refreshPreview()
                            }
                        )
                        Spacer(Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (previewWhite) Color.White else Color.Black)
                                .clickable { previewWhite = !previewWhite; refreshPreview() },
                            contentAlignment = Alignment.Center
                        ) {
                            if (previewBmp != null) {
                                Image(
                                    bitmap = previewBmp!!.asImageBitmap(),
                                    contentDescription = t("黑白背景预览", "黑白背景預覽", "Black/white preview"),
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize().padding(4.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(7.dp))
                        Text(
                            t("点击图片也可切换白底 / 黑底", "點擊圖片也可切換白底 / 黑底", "Tap the image to toggle white / black"),
                            style = TextStyle(color = SuSub, fontSize = 11.5.sp)
                        )
                        Spacer(Modifier.height(12.dp))
                        FeatureResultActions(
                            primaryText = t("保存到相册（透明 PNG）", "保存到相冊（透明 PNG）", "Save transparent PNG"),
                            primaryIcon = MiuixIcons.Symbol.Save,
                            onPrimary = { requestSave(resultBmp, "mirage_tank.png") },
                            onShare = { com.setgo.tank.core.ShareImage.shareBitmap(context, resultBmp, "mirage_tank.png") },
                            secondary = listOf(
                                Triple(t("重置", "重置", "Reset"), MiuixIcons.Symbol.Reset) {
                                    resultBmp = null; previewBmp = null; frontBmp = null; backBmp = null; status = ""
                                }
                            )
                        )
                    }
                }
            }
        }
    }
}
