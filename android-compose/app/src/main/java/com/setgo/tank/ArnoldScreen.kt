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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Key
import top.yukonga.miuix.kmp.icon.symbol.Layers
import top.yukonga.miuix.kmp.icon.symbol.MagicClone
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Refresh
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.setgo.tank.core.SuiteEngines
import com.setgo.tank.core.TuyinImages
import com.setgo.tank.core.UnifiedHistory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.setgo.tank.ui.SuiteImmersivePage
import com.setgo.tank.ui.LocalSuiteTopInset

/**
 * 图片混淆二级页：多种可逆混淆算法。
 * 链式操作：混淆/还原结果直接作为下一次输入，可连续操作；保存统一为 PNG 无损（JPEG 会失真导致还原失败）。
 */
@Composable
fun ArnoldScreen(onBack: () -> Unit, onOpenHistory: () -> Unit = {}, loadPath: String? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    var originalBmp by remember { mutableStateOf<Bitmap?>(null) }  // 原始图（相册选入 / 历史加载）
    var currentBmp by remember { mutableStateOf<Bitmap?>(null) }   // 当前工作图（链式结果）
    var scrambles by remember { mutableIntStateOf(0) }             // 已混淆次数
    var restores by remember { mutableIntStateOf(0) }              // 已还原次数
    var algo by remember {
        mutableStateOf(
            runCatching { SuiteEngines.ScrambleAlgo.valueOf(com.setgo.tank.core.ModulePrefs.getString("arnold_algo", "")) }
                .getOrDefault(SuiteEngines.ScrambleAlgo.Tomato)
        )
    }
    LaunchedEffect(algo) { com.setgo.tank.core.ModulePrefs.setString("arnold_algo", algo.name) }
    var key by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var previewBmp by remember { mutableStateOf<Bitmap?>(null) }

    // 历史记录跳转加载：把历史缩略图作为新的原始图载入
    LaunchedEffect(loadPath) {
        val p = loadPath
        if (p != null) {
            try {
                val bmp = withContext(Dispatchers.Default) { TuyinImages.decodeFileScaled(p, 2048) }
                if (bmp != null) {
                    originalBmp = bmp; currentBmp = bmp; scrambles = 0; restores = 0
                    status = t("已加载历史图片，可继续操作", "已載入歷史圖片，可繼續操作", "History image loaded")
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
            if (ok) UnifiedHistory.add(context, "arnold", "save", bmp)
            status = if (ok) t("已保存到相册（PNG 无损）", "已保存到相冊（PNG 無損）", "Saved to gallery (lossless PNG)") else t("保存失败", "保存失敗", "Save failed")
        } }
        if (Build.VERSION.SDK_INT <= 28 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            pendingSave = doSave
            writePermLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        doSave()
    }

    val pickSrc = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch {
            try {
                val data = withContext(Dispatchers.Default) { TuyinImages.decodeUri(context, uri, 2048) }
                val bmp = TuyinImages.imageDataToBitmap(data)
                originalBmp = bmp; currentBmp = bmp; scrambles = 0; restores = 0
                status = t("已选图，可连续混淆或还原", "已選圖，可連續混淆或還原", "Image picked; scramble or restore anytime")
            } catch (e: Exception) { status = t("读取图片失败：", "讀取圖片失敗：", "Failed to read image: ") + e.message }
        }
    }

    fun runScramble() {
        val cur = currentBmp
        if (cur == null) { status = t("请先选择要混淆的图片", "請先選擇要混淆的圖片", "Pick an image first"); return }
        if (algo.needsKey && key.isBlank()) { status = t("请先输入密钥", "請先輸入密鑰", "Enter a key first"); return }
        scope.launch {
            status = t("正在混淆…", "正在混淆…", "Scrambling…")
            try {
                val out = withContext(Dispatchers.Default) { SuiteEngines.obfuscate(cur, algo, key, reverse = false) }
                currentBmp = out; scrambles++
                UnifiedHistory.add(context, "arnold", "scramble", out)
                status = t("已混淆 " + scrambles + " 次，继续点可链式操作", "已混淆 " + scrambles + " 次，繼續點可鏈式操作", "Scrambled x" + scrambles + "; keep tapping to chain")
            } catch (e: Exception) { status = t("混淆失败：", "混淆失敗：", "Failed: ") + e.message }
        }
    }

    fun runRestore() {
        val cur = currentBmp
        if (cur == null) { status = t("请先选择要还原的图片", "請先選擇要還原的圖片", "Pick an image first"); return }
        if (algo.needsKey && key.isBlank()) { status = t("请先输入密钥", "請先輸入密鑰", "Enter a key first"); return }
        scope.launch {
            status = t("正在还原…", "正在還原…", "Restoring…")
            try {
                val out = withContext(Dispatchers.Default) { SuiteEngines.obfuscate(cur, algo, key, reverse = true) }
                currentBmp = out; restores++
                UnifiedHistory.add(context, "arnold", "restore", out)
                status = t("已还原 " + restores + " 次（需与混淆时算法、密钥一致）", "已還原 " + restores + " 次（需與混淆時算法、密鑰一致）", "Restored x" + restores + " (same algo & key)")
            } catch (e: Exception) { status = t("还原失败：", "還原失敗：", "Failed: ") + e.message }
        }
    }

    fun saveName(): String {
        val date = SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())
        return algo.name.lowercase() + "_" + date + ".png"
    }

    fun stateText(): String = when {
        scrambles == 0 && restores == 0 -> t("原始图", "原始圖", "Original")
        restores == 0 -> t("已混淆 " + scrambles + " 次", "已混淆 " + scrambles + " 次", "Scrambled x" + scrambles)
        scrambles == 0 -> t("已还原 " + restores + " 次", "已還原 " + restores + " 次", "Restored x" + restores)
        else -> t("已混淆 " + scrambles + " 次 · 已还原 " + restores + " 次", "已混淆 " + scrambles + " 次 · 已還原 " + restores + " 次", "Scrambled x" + scrambles + " · restored x" + restores)
    }

SuiteImmersivePage(
        title = t("图片混淆", "圖片混淆", "Image Scramble"),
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
                headline = t("把照片揉碎，再无损拼回来", "把照片揉碎，再無損拼回來", "Scramble a photo, then restore it losslessly"),
                body = t("兼容小番茄与 PicEncrypt 系 8 种可逆算法，结果可继续作为下一张输入图链式操作。", "兼容小番茄與 PicEncrypt 系 8 種可逆演算法，結果可繼續作為下一張輸入圖鏈式操作。", "8 reversible algorithms; each result can feed the next operation."),
                icon = MiuixIcons.Symbol.Layers,
                tint = Color(0xFF0EA5A4),
                badges = listOf(t("8 种算法", "8 種演算法", "8 algorithms"), t("可逆还原", "可逆還原", "Reversible"), t("PNG 无损", "PNG 無損", "PNG lossless"))
            )

            FeatureStage(
                label = if (originalBmp == null) t("原始图片", "原始圖片", "Original image") else t("当前工作图", "當前工作圖", "Working image"),
                bmp = currentBmp,
                placeholderTitle = t("选择一张要混淆的图片", "選擇一張要混淆的圖片", "Choose an image to scramble"),
                placeholderHint = t("重新选图会把链式计数归零，从原始图重新开始", "重新選圖會把鏈式計數歸零，從原始圖重新開始", "Picking again resets the chain counter"),
                onPick = { pickSrc.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                accent = Color(0xFF0EA5A4),
                required = true,
                onClear = { currentBmp = null; originalBmp = null; scrambles = 0; restores = 0; status = "" }
            )

            if (currentBmp != null && (scrambles > 0 || restores > 0)) {
                FeatureNote(
                    text = t("当前状态：", "當前狀態：", "Current: ") + stateText() + t(" · 继续混淆下一轮，或按原算法/密钥还原", " · 繼續混淆下一輪，或按原演算法/密鑰還原", " · scramble again or restore with the same algo/key"),
                    icon = MiuixIcons.Symbol.Refresh,
                    tint = Color(0xFF0EA5A4)
                )
            }

            FeatureSection(
                title = t("混淆算法", "混淆演算法", "Algorithm"),
                subtitle = t("当前：", "當前：", "Now: ") + algoLabel(algo),
                icon = MiuixIcons.Symbol.Tune
            ) {
                Column(Modifier.padding(14.dp)) {
                    fun choose(a: SuiteEngines.ScrambleAlgo) {
                        algo = a
                        key = when (a) {
                            SuiteEngines.ScrambleAlgo.PicEncryptRow,
                            SuiteEngines.ScrambleAlgo.PicEncryptRowColumn -> "0.168437"
                            SuiteEngines.ScrambleAlgo.Block,
                            SuiteEngines.ScrambleAlgo.RowPixel,
                            SuiteEngines.ScrambleAlgo.PerPixel,
                            SuiteEngines.ScrambleAlgo.Random -> "123456"
                            else -> ""
                        }
                    }
                    val algos = listOf(
                        SuiteEngines.ScrambleAlgo.Tomato,
                        SuiteEngines.ScrambleAlgo.Block,
                        SuiteEngines.ScrambleAlgo.RowPixel,
                        SuiteEngines.ScrambleAlgo.PerPixel,
                        SuiteEngines.ScrambleAlgo.PicEncryptRow,
                        SuiteEngines.ScrambleAlgo.PicEncryptRowColumn,
                        SuiteEngines.ScrambleAlgo.Sort,
                        SuiteEngines.ScrambleAlgo.Random
                    )
                    FeatureChoiceGrid(
                        options = algos.map { algoLabel(it) },
                        selected = algos.indexOf(algo),
                        onSelect = { choose(algos[it]) },
                        columns = 3
                    )
                    Spacer(Modifier.height(11.dp))
                    FeatureNote(
                        text = algoLabel(algo) + " · " + algoHint(algo),
                        icon = MiuixIcons.Symbol.Info,
                        tint = Color(0xFF0EA5A4)
                    )
                }
            }

            if (algo.needsKey) {
                FeatureSection(
                    title = t("密钥", "密鑰", "Key"),
                    subtitle = t("混淆 / 还原保持一致", "混淆 / 還原保持一致", "Same for both directions"),
                    icon = MiuixIcons.Symbol.Key
                ) {
                    Column(Modifier.padding(14.dp)) {
                        FeatureTextField(
                            value = key,
                            onValueChange = { key = it },
                            placeholder = t("输入密钥…", "輸入密鑰…", "Enter key…"),
                            enabled = algo.needsKey
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            t("方块 / 行像素 / 全像素 = 任意字符串（与 ybzj 一致）；行模式 / 行列混淆 = 小数（如 0.168437）", "方塊 / 行像素 / 全像素 = 任意字串（與 ybzj 一致）；行模式 / 行列混淆 = 小數（如 0.168437）", "Block/Row/All pixel: any string; Row mode/Row+col: decimal (e.g. 0.168437)"),
                            style = TextStyle(color = SuSub, fontSize = 11.5.sp, lineHeight = 16.sp)
                        )
                    }
                }
            } else {
                FeatureNote(
                    text = t("该算法免密钥，直接混淆 / 还原即可。", "該演算法免密鑰，直接混淆 / 還原即可。", "This algorithm needs no key."),
                    icon = MiuixIcons.Symbol.Ok,
                    tint = Color(0xFF0EA5A4)
                )
            }

            FeatureStatus(status, loading = status.startsWith("正在"))
            FeaturePrimaryButton(
                text = t("开始混淆", "開始混淆", "Scramble current"),
                icon = MiuixIcons.Symbol.MagicClone,
                enabled = currentBmp != null && (!algo.needsKey || key.isNotBlank()),
                loading = status.startsWith("正在"),
                onClick = { runScramble() }
            )
            FeatureSecondaryButton(
                text = t("对当前图还原", "對當前圖還原", "Restore current"),
                icon = MiuixIcons.Symbol.Reset,
                enabled = currentBmp != null && (!algo.needsKey || key.isNotBlank()),
                onClick = { runRestore() },
                modifier = Modifier.fillMaxWidth()
            )

            if (currentBmp != null) {
                FeatureResultCard(
                    title = t("当前图片", "當前圖片", "Current image"),
                    bmp = currentBmp,
                    subtitle = stateText() + " · " + t("点击大图全屏查看", "點擊大圖全屏查看", "Tap image for full screen"),
                    badge = if (scrambles + restores > 0) t("已处理", "已處理", "Processed") else t("原始", "原始", "Original"),
                    onImageClick = { previewBmp = currentBmp }
                ) {
                    FeatureResultActions(
                        primaryText = t("保存到相册（PNG 无损）", "保存到相冊（PNG 無損）", "Save lossless PNG"),
                        primaryIcon = MiuixIcons.Symbol.Save,
                        onPrimary = { requestSave(currentBmp, saveName()) },
                        onShare = {
                            com.setgo.tank.core.ShareImage.shareBitmap(context, currentBmp, saveName()) { ok ->
                                if (ok) status = t("已调起系统分享（发送时请勾选原图）", "已調起系統分享（傳送時請勾選原圖）", "Shared — choose Original when sending")
                            }
                        },
                        secondary = listOf(
                            Triple(t("重置", "重置", "Reset"), MiuixIcons.Symbol.Reset) {
                                currentBmp = null; originalBmp = null; scrambles = 0; restores = 0; status = ""
                            }
                        )
                    )
                }
                FeatureNote(
                    text = t("结果请以 PNG 无损保存并发送原图；JPEG 压缩会破坏像素导致无法还原。", "結果請以 PNG 無損保存並發送原圖；JPEG 壓縮會破壞像素導致無法還原。", "Keep results as lossless PNG; JPEG compression breaks restoration."),
                    icon = MiuixIcons.Symbol.Info
                )
            }
        }
    }
    SuiteImageViewer(bmp = previewBmp, onDismiss = { previewBmp = null })
}

/** 混淆算法名三语映射（数据结构的 label 为中文，显示层翻译） */
@Composable
private fun algoLabel(a: SuiteEngines.ScrambleAlgo): String = when (a) {
    SuiteEngines.ScrambleAlgo.Tomato -> t("小番茄", "小番茄", "Tomato")
    SuiteEngines.ScrambleAlgo.Block -> t("方块混淆", "方塊混淆", "Block")
    SuiteEngines.ScrambleAlgo.RowPixel -> t("行像素", "行像素", "Row pixel")
    SuiteEngines.ScrambleAlgo.PerPixel -> t("全像素", "全像素", "All pixel")
    SuiteEngines.ScrambleAlgo.PicEncryptRow -> t("行模式", "行模式", "Row mode")
    SuiteEngines.ScrambleAlgo.PicEncryptRowColumn -> t("行列混淆", "行列混淆", "Row+col")
    SuiteEngines.ScrambleAlgo.Sort -> t("排序", "排序", "Sort")
    SuiteEngines.ScrambleAlgo.Random -> t("种子随机", "種子隨機", "Seed random")
}

@Composable
private fun algoHint(a: SuiteEngines.ScrambleAlgo): String = when (a) {
    SuiteEngines.ScrambleAlgo.Tomato -> t("Gilbert 曲线 + 黄金分割偏移，免密钥，与在线小番茄混淆/解混淆互通", "Gilbert 曲線 + 黃金分割偏移，免密鑰，與線上小番茄混淆/解混淆互通", "Gilbert curve + golden offset; interoperable with online Tomato tool")
    SuiteEngines.ScrambleAlgo.Block -> t("32×32 方块位置打乱，PicEncrypt/ybzj 方块混淆（任意字符串密钥，尺寸会补齐到 32 倍数）", "32×32 方塊位置打亂，PicEncrypt/ybzj 方塊混淆（任意字串密鑰，尺寸會補齊到 32 倍數）", "32×32 block shuffle, PicEncrypt/ybzj Block mode (string key; padded to 32)")
    SuiteEngines.ScrambleAlgo.RowPixel -> t("逐行像素重排，PicEncrypt/ybzj 行像素混淆（任意字符串密钥）", "逐行像素重排，PicEncrypt/ybzj 行像素混淆（任意字串密鑰）", "Row-wise pixel shuffle, PicEncrypt/ybzj Row pixel mode")
    SuiteEngines.ScrambleAlgo.PerPixel -> t("行列同时置乱，PicEncrypt/ybzj 全像素混淆（任意字符串密钥）", "行列同時置亂，PicEncrypt/ybzj 全像素混淆（任意字串密鑰）", "Row+col pixel shuffle, PicEncrypt/ybzj All pixel mode")
    SuiteEngines.ScrambleAlgo.PicEncryptRow -> t("逻辑斯蒂混沌置换，PicEncrypt/ybzj 行模式（小数密钥）", "邏輯斯蒂混沌置換，PicEncrypt/ybzj 行模式（小數密鑰）", "Logistic chaotic shuffle, PicEncrypt/ybzj Row mode (float key)")
    SuiteEngines.ScrambleAlgo.PicEncryptRowColumn -> t("行列双重混沌置换，PicEncrypt/ybzj 行列混淆（小数密钥）", "行列雙重混沌置換，PicEncrypt/ybzj 行列混淆（小數密鑰）", "Row+col chaotic shuffle, PicEncrypt/ybzj Row+col mode (float key)")
    SuiteEngines.ScrambleAlgo.Sort -> t("按亮度排序，无需密钥", "按亮度排序，無需密鑰", "Sort by luminance; no key")
    SuiteEngines.ScrambleAlgo.Random -> t("种子随机置乱（任意字符串密钥）", "種子隨機置亂（任意字串密鑰）", "Seed-based random shuffle")
}
