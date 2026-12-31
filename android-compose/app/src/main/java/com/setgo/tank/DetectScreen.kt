package com.setgo.tank

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Document
import top.yukonga.miuix.kmp.icon.symbol.Extract
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Photos
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.SecurityBolt
import top.yukonga.miuix.kmp.icon.symbol.Share
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.setgo.tank.core.JpegTank
import com.setgo.tank.core.StegDetect
import com.setgo.tank.core.TujiaTank
import com.setgo.tank.core.TuyinImages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import com.setgo.tank.ui.SuiteImmersivePage
import com.setgo.tank.ui.LocalSuiteTopInset

/** 隐写检测二级页：只作"判断提示"，不保证精确。 */
@Composable
fun DetectScreen(
    onBack: () -> Unit,
    onOpenHistory: () -> Unit = {},
    loadPath: String? = null,
    autoExtract: Boolean = false,
    onOpenExtract: (String, String) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    var imgBmp by remember { mutableStateOf<Bitmap?>(null) }            // 显示用预览（≤2048），不再常驻第二份全尺寸位图
    var imgSource by remember { mutableStateOf<String?>(null) }         // 原图来源：content:// / file:// / 本地路径，分析时再按需全尺寸解码
    var imgDims by remember { mutableStateOf("") }                      // 原图宽高（只读 bounds，不解码像素）
    var rawBytes by remember { mutableStateOf<ByteArray?>(null) }
    var isJpeg by remember { mutableStateOf(false) }
    var isLossy by remember { mutableStateOf(false) } // JPEG/WEBP 等有损格式：8x8 块效应是压缩伪影，不做 RAC 判定
    var analyzing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<StegDetect.Result?>(null) }
    var dctResult by remember { mutableStateOf<StegDetect.DctChiResult?>(null) }
    var containerHit by remember { mutableStateOf<TujiaTank.ContainerHit?>(null) }
    var status by remember { mutableStateOf("") }
    // v1.0.53：批量检测（最多 10 张）+ 报告导出
    var batchMode by remember { mutableStateOf(false) }
    var batchBusy by remember { mutableStateOf(false) }
    var batchItems by remember { mutableStateOf<List<BatchDetectItem>>(emptyList()) }
    var batchStatus by remember { mutableStateOf("") }

    val pickBatch = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris: List<Uri> ->
        if (uris.isNotEmpty()) scope.launch {
            batchBusy = true
            batchStatus = t("正在批量分析…", "正在批量分析…", "Analyzing batch…")
            try {
                val list = withContext(Dispatchers.Default) {
                    uris.mapIndexedNotNull { idx, uri ->
                        runCatching { analyzeUriForBatch(context, uri, idx) }.getOrNull()
                    }
                }
                batchItems = list
                if (list.isNotEmpty()) com.setgo.tank.core.UnifiedHistory.add(context, "detect", "detect", null)
                batchStatus = if (list.isEmpty()) t("没有可分析的图片", "沒有可分析的圖片", "No readable images")
                else t("已完成 ", "已完成 ", "Analyzed ") + list.size + t(" 张图片", " 張圖片", " image(s)")
            } catch (e: Exception) {
                batchStatus = t("批量分析失败：", "批量分析失敗：", "Batch failed: ") + (e.message ?: "")
            } finally {
                batchBusy = false
            }
        }
    }

    fun copyReport(text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("stego_detect_report", text))
    }

    fun shareReport(text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching { context.startActivity(Intent.createChooser(intent, t("分享检测报告", "分享檢測報告", "Share report"))) }
    }

    fun formatSize(n: Int): String = when {
        n >= 1024 * 1024 -> String.format("%.1f MB", n / 1048576f)
        n >= 1024 -> String.format("%.1f KB", n / 1024f)
        else -> "$n B"
    }

    fun runDetect() {
        val source = imgSource
        val preview = imgBmp
        if ((source == null && preview == null) || analyzing) return
        scope.launch {
            analyzing = true
            status = t("正在分析…", "正在分析…", "Analyzing…")
            var full: Bitmap? = null
            try {
                // 分析用原尺寸（≤4096 长边不缩放）：双线性缩放会抹平 RAC 的 8x8 网格调制痕迹；
                // 只在分析期间按需解码，用完立即回收，避免页面常驻占两份大图
                full = source?.let {
                    withContext(Dispatchers.Default) {
                        runCatching { TuyinImages.decodeSourceFull(context, it) }.getOrNull()
                    }
                }
                val bmp = full ?: preview ?: return@launch
                val r = withContext(Dispatchers.Default) { StegDetect.analyze(bmp, isLossy) }
                result = r
                val bytes = rawBytes
                containerHit = if (bytes != null) {
                    withContext(Dispatchers.Default) { runCatching { TujiaTank.inspectContainer(bytes) }.getOrNull() }
                } else null
                dctResult = if (isJpeg && bytes != null) {
                    withContext(Dispatchers.Default) {
                        try {
                            val coeffs = JpegTank.parseCoeffs(bytes, 16384)
                            StegDetect.dctChiSquare(coeffs)
                        } catch (e: Exception) { null }
                    }
                } else null
                com.setgo.tank.core.UnifiedHistory.add(context, "detect", "detect", preview)
                status = ""
            } catch (e: Exception) {
                status = t("分析失败：", "分析失敗：", "Failed: ") + e.message
            } finally {
                if (full != null && full !== preview) runCatching { full.recycle() }
                analyzing = false
            }
        }
    }

    // 载入待检测图片：只解一份 ≤2048 预览；原图来源留给 runDetect 按需全尺寸解码
    suspend fun loadDetectSource(source: String, autoRun: Boolean) {
        try {
            val loaded = withContext(Dispatchers.Default) {
                val preview = TuyinImages.decodeSource(context, source, 2048)
                if (preview == null) return@withContext null
                val size = TuyinImages.imageSizeSource(context, source)
                val bytes = TuyinImages.readSourceBytes(context, source, 12 * 1024 * 1024)
                DetectLoaded(preview, size, bytes)
            }
            if (loaded == null) {
                status = t("读取图片失败", "讀取圖片失敗", "Failed to read image")
                return
            }
            imgBmp = loaded.preview
            imgSource = source
            imgDims = loaded.size?.let { "${it[0]}×${it[1]}" }
                ?: "${loaded.preview.width}×${loaded.preview.height}"
            rawBytes = loaded.bytes
            val bytes = loaded.bytes
            val lossy = bytes != null && isLossyFormat(bytes)
            isJpeg = bytes != null && bytes.size > 3 &&
                (bytes[0].toInt() and 0xFF) == 0xFF &&
                (bytes[1].toInt() and 0xFF) == 0xD8 &&
                (bytes[2].toInt() and 0xFF) == 0xFF
            isLossy = lossy
            result = null
            dctResult = null
            containerHit = null
            status = ""
            if (autoRun) runDetect()
        } catch (e: Exception) {
            status = t("读取图片失败：", "讀取圖片失敗：", "Failed to read image: ") + e.message
        }
    }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch {
            loadDetectSource(uri.toString(), autoRun = false)
        }
    }

    // 分享接图 / 检测跳转：载入后按需自动开始分析（历史记录打开只载图，不自动跑）
    LaunchedEffect(loadPath, autoExtract) {
        val p = loadPath
        if (!p.isNullOrBlank()) loadDetectSource(p, autoRun = autoExtract)
    }

SuiteImmersivePage(
        title = t("隐写检测", "隱寫檢測", "Stego Detect"),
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
                headline = t("给图片做一次隐写体检", "給圖片做一次隱寫體檢", "A quick stego checkup for any image"),
                body = t("检查 LSB 低位分布、RAC 分块调制、图夹容器与 JPEG DCT 痕迹；只给判断提示，不保证 100% 准确。", "檢查 LSB 低位分佈、RAC 分塊調製、圖夾容器與 JPEG DCT 痕跡；只給判斷提示，不保證 100% 準確。", "Scans LSB low bits, RAC blocks, Tujia containers and JPEG DCT traces. Heuristic only."),
                icon = MiuixIcons.Symbol.Search,
                tint = Color(0xFF10B981),
                badges = listOf(t("LSB 卡方", "LSB 卡方", "LSB chi-square"), t("RAC / 图夹", "RAC / 圖夾", "RAC / Tujia"), t("JPEG DCT", "JPEG DCT", "JPEG DCT"))
            )

            FeatureSegmented(
                options = listOf(t("单张检测", "單張檢測", "Single image"), t("批量检测", "批量檢測", "Batch")),
                selected = if (batchMode) 1 else 0,
                onSelect = { batchMode = it == 1; status = ""; batchStatus = "" }
            )
            Spacer(Modifier.height(10.dp))

            if (!batchMode) {
            FeatureStage(
                label = t("待检测图片", "待檢測圖片", "Image to analyze"),
                bmp = imgBmp,
                placeholderTitle = t("选择一张需要检测的图片", "選擇一張需要檢測的圖片", "Choose an image to inspect"),
                placeholderHint = t("保留原图分辨率分析，PNG / JPEG / WEBP 均可", "保留原圖解析度分析，PNG / JPEG / WEBP 均可", "Analyzed at original resolution; PNG/JPEG/WEBP"),
                onPick = { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                accent = Color(0xFF10B981),
                required = true,
                onClear = {
                    imgBmp = null; imgSource = null; imgDims = ""; rawBytes = null
                    result = null; dctResult = null; containerHit = null; status = ""
                }
            )

            if (imgBmp != null) {
                val fmt = when {
                    isJpeg -> "JPEG"
                    isLossy -> t("有损格式", "有損格式", "Lossy")
                    else -> t("无损图片", "無損圖片", "Lossless")
                }
                val dims = imgDims.ifBlank { imgBmp?.let { "${it.width}×${it.height}" } ?: "" }
                FeatureNote(
                    text = dims + " · " + fmt + (rawBytes?.let { " · " + formatSize(it.size) } ?: ""),
                    icon = MiuixIcons.Symbol.Photos,
                    tint = Color(0xFF10B981)
                )
            }

            FeatureStatus(
                if (analyzing) t("正在分析…", "正在分析…", "Analyzing…") else status,
                error = !analyzing && status.isNotBlank(),
                loading = analyzing
            )
            FeaturePrimaryButton(
                text = t("开始检测", "開始檢測", "Analyze image"),
                icon = MiuixIcons.Symbol.Search,
                enabled = imgBmp != null,
                loading = analyzing,
                onClick = { runDetect() }
            )

            val r = result
            if (r != null) {
                val dctP = dctResult?.pMax
                val hit = containerHit
                val (tag, badgeColor) = detectBadge(r, dctP, hit)
                val levelColor = if (badgeColor.isLight()) SuTitle else badgeColor

                FeatureSection(
                    title = t("诊断结论", "診斷結論", "Verdict"),
                    subtitle = tag,
                    icon = MiuixIcons.Symbol.SecurityBolt
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(levelColor.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.SecurityBolt),
                                    contentDescription = null,
                                    tint = levelColor,
                                    modifier = Modifier.size(23.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(
                                detectTitle(r, dctP, hit),
                                style = TextStyle(color = SuTitle, fontSize = 16.sp, fontWeight = FontWeight.Bold, lineHeight = 21.sp),
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            FeatureBadge(tag, levelColor, solid = true)
                        }
                        Spacer(Modifier.height(9.dp))
                        Text(
                            detectSubtitle(r, dctP, hit),
                            style = TextStyle(color = SuSub, fontSize = 12.5.sp, lineHeight = 18.sp)
                        )

                        Spacer(Modifier.height(16.dp))
                        Text(
                            t("关键指标", "關鍵指標", "Key metrics"),
                            style = TextStyle(color = SuTitle, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        )
                        Spacer(Modifier.height(8.dp))

                        val metrics = ArrayList<Triple<String, String, Boolean>>()
                        metrics.add(Triple(t("LSB bit0 相同率", "LSB bit0 相同率", "LSB bit0 match"), String.format("%.1f%%", r.lsbMatchRatio * 100f), false))
                        metrics.add(Triple(t("LSB bit1 相同率", "LSB bit1 相同率", "LSB bit1 match"), String.format("%.1f%%", r.lsbMatchRatio1 * 100f), false))
                        metrics.add(Triple(
                            t("LSB 卡方 R/G/B", "LSB 卡方 R/G/B", "Chi-square R/G/B"),
                            if (r.lsbSampleLow) t("样本不足", "樣本不足", "Too small")
                            else String.format("%.0f%% / %.0f%% / %.0f%%", r.chiPR * 100f, r.chiPG * 100f, r.chiPB * 100f),
                            !r.lsbSampleLow && r.chiPMax > 0.95f
                        ))
                        metrics.add(Triple(
                            t("分通道 bit0 R/G/B", "分通道 bit0 R/G/B", "bit0 per channel R/G/B"),
                            String.format("%.0f%% / %.0f%% / %.0f%%", r.chRatioR * 100f, r.chRatioG * 100f, r.chRatioB * 100f),
                            false
                        ))
                        metrics.add(Triple(t("Alpha 半透明率", "Alpha 半透明率", "Alpha translucent"), String.format("%.1f%%", r.alphaTransRatio * 100f), false))
                        metrics.add(Triple(t("灰度像素", "灰度像素", "Gray pixels"), String.format("%.1f%%", r.grayRatio * 100f), false))
                        if (isJpeg) {
                            val dct = dctResult
                            if (dct == null || dct.sampleLow) {
                                metrics.add(Triple(t("JPEG DCT 系数", "JPEG DCT 係數", "JPEG DCT coeffs"), t("样本不足", "樣本不足", "Too small"), false))
                            } else {
                                metrics.add(Triple(t("JPEG DCT 系数", "JPEG DCT 係數", "JPEG DCT coeffs"), String.format("%.0f%%", dct.pMax * 100f), dct.pMax > 0.3f))
                                metrics.add(Triple(t("DCT 零系数占比", "DCT 零係數佔比", "DCT zero ratio"), String.format("%.0f%%", dct.zeroRatio * 100f), false))
                            }
                        }
                        val metricRows = metrics.chunked(2)
                        metricRows.forEachIndexed { rowIdx, row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { (label, value, warn) ->
                                    FeatureMetricCard(
                                        label = label,
                                        value = value,
                                        tint = if (warn) SuWarn else MiuixTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                            if (rowIdx != metricRows.lastIndex) Spacer(Modifier.height(8.dp))
                        }

                        if (r.hasMagic && r.payloadBytes != null) {
                            Spacer(Modifier.height(8.dp))
                            FeatureMetricCard(
                                label = t("载荷长度", "載荷長度", "Payload length"),
                                value = formatSize(r.payloadBytes) + if (r.encrypted == true) t("（已加密）", "（已加密）", " (encrypted)") else "",
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        val hints = ArrayList<String>()
                        if (hit != null) hints.add(t("图夹容器结构特征：", "圖夾容器結構特徵：", "Tujia container signature: ") + hit.detail)
                        if (r.racStrong) hints.add(t("RAC 分块调制特征明显（8×8 网格三通道同步调制）", "RAC 分塊調製特徵明顯（8×8 網格三通道同步調製）", "Strong RAC block-modulation signature"))
                        if (r.blocky) hints.add(t("分块痕迹（疑似 RAC 分块调制）", "分塊痕跡（疑似 RAC 分塊調製）", "Blocking artifact (possible RAC)"))
                        if (r.highContrast) hints.add(t("高对比直方图（疑似光棱双显）", "高對比直方圖（疑似光棱雙顯）", "High-contrast histogram (possible Prism)"))
                        if (r.chiPMax > 0.95f) hints.add(t("低位分布异常均匀（疑似顺序 LSB 嵌入）", "低位分佈異常均勻（疑似順序 LSB 嵌入）", "Uniform low bits (possible sequential LSB)"))
                        if (isJpeg && dctP != null && dctP > 0.3f) hints.add(t("DCT 系数分布异常（疑似 JSteg 嵌入）", "DCT 係數分佈異常（疑似 JSteg 嵌入）", "Abnormal DCT coeffs (possible JSteg)"))

                        if (hints.isNotEmpty()) {
                            Spacer(Modifier.height(14.dp))
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(SuWarn.copy(alpha = 0.10f))
                                    .padding(13.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    FeatureIconTile(MiuixIcons.Symbol.Info, SuWarn, 24.dp)
                                    Spacer(Modifier.width(7.dp))
                                    Text(
                                        t("可疑线索", "可疑線索", "Suspicious clues"),
                                        style = TextStyle(color = SuWarn, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                    )
                                }
                                Spacer(Modifier.height(7.dp))
                                hints.forEach { h ->
                                    Row(Modifier.padding(vertical = 2.dp)) {
                                        Text("•", style = TextStyle(color = SuWarn, fontSize = 12.5.sp, fontWeight = FontWeight.Bold))
                                        Spacer(Modifier.width(6.dp))
                                        Text(h, style = TextStyle(color = SuTitle, fontSize = 12.5.sp, lineHeight = 18.sp), modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
                val report = buildSingleReport(r, dctResult, hit, isJpeg)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FeatureSecondaryButton(
                        text = t("复制报告", "複製報告", "Copy report"),
                        icon = MiuixIcons.Symbol.Document,
                        onClick = {
                            copyReport(report)
                            status = t("检测报告已复制", "檢測報告已複製", "Report copied")
                        },
                        modifier = Modifier.weight(1f)
                    )
                    FeatureSecondaryButton(
                        text = t("分享报告", "分享報告", "Share report"),
                        icon = MiuixIcons.Symbol.Share,
                        onClick = { shareReport(report) },
                        modifier = Modifier.weight(1f)
                    )
                }
                // 一键去对应模块提取：把当前原图来源直接带过去并自动切到提取模式
                val extractSrc = imgSource
                if (extractSrc != null) {
                    val targets = buildList {
                        if (hit != null) add("tujia" to t("去图夹提取文件", "去圖夾提取檔案", "Extract files with Tujia"))
                        if (r.hasMagic) add("lsb" to t("去 LSB 提取内容", "去 LSB 提取內容", "Extract payload with LSB"))
                        if (r.racStrong) add("rac" to t("去 RAC 提取图片", "去 RAC 提取圖片", "Extract image with RAC"))
                    }
                    targets.forEach { (mod, label) ->
                        FeatureSecondaryButton(
                            text = label,
                            icon = MiuixIcons.Symbol.Extract,
                            onClick = { onOpenExtract(mod, extractSrc) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }
                FeatureSecondaryButton(
                    text = t("重新检测", "重新檢測", "Re-analyze"),
                    icon = MiuixIcons.Symbol.Refresh,
                    enabled = !analyzing,
                    onClick = { runDetect() },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            } else {
                FeatureNote(
                    text = t("一次最多选择 10 张图片；逐张扫描 LSB / RAC / 图夹 / JPEG DCT，并在本机汇总结果，不上传任何图片。", "一次最多選擇 10 張圖片；逐張掃描 LSB / RAC / 圖夾 / JPEG DCT，並在本機彙總結果，不上傳任何圖片。", "Pick up to 10 images; each is scanned locally for LSB / RAC / Tujia / JPEG DCT and summarized on-device."),
                    icon = MiuixIcons.Symbol.Photos,
                    tint = Color(0xFF10B981)
                )
                FeaturePrimaryButton(
                    text = t("选择多张图片", "選擇多張圖片", "Pick multiple images"),
                    icon = MiuixIcons.Symbol.Photos,
                    enabled = !batchBusy,
                    loading = batchBusy,
                    onClick = { pickBatch.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                )
                FeatureStatus(batchStatus, loading = batchBusy)
                if (batchItems.isNotEmpty()) {
                    val report = buildBatchReport(batchItems)
                    FeatureSection(
                        title = t("批量结果", "批量結果", "Batch results"),
                        subtitle = batchItems.size.toString() + " " + t("张", "張", "images"),
                        icon = MiuixIcons.Symbol.SecurityBolt
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            batchItems.forEachIndexed { idx, item ->
                                if (idx > 0) Spacer(Modifier.height(10.dp))
                                val (tag, badgeColor) = detectBadge(item.result, item.dct?.pMax, item.hit)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = item.name,
                                            style = TextStyle(color = SuTitle, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = detectTitle(item.result, item.dct?.pMax, item.hit),
                                            style = TextStyle(color = SuSub, fontSize = 12.sp, lineHeight = 17.sp)
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    FeatureBadge(tag, if (badgeColor.isLight()) SuTitle else badgeColor, solid = true)
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FeatureSecondaryButton(
                            text = t("复制全部报告", "複製全部報告", "Copy all"),
                            icon = MiuixIcons.Symbol.Document,
                            onClick = {
                                copyReport(report)
                                batchStatus = t("批量报告已复制", "批量報告已複製", "Batch report copied")
                            },
                            modifier = Modifier.weight(1f)
                        )
                        FeatureSecondaryButton(
                            text = t("分享报告", "分享報告", "Share"),
                            icon = MiuixIcons.Symbol.Share,
                            onClick = { shareReport(report) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            FeatureNote(
                text = t("提示：加密或低容量嵌入可能被漏检；结论仅基于统计特征，不能作为唯一依据。", "提示：加密或低容量嵌入可能被漏檢；結論僅基於統計特徵，不能作為唯一依據。", "Encrypted or low-payload embedding may evade detection; statistical hints only."),
                icon = MiuixIcons.Symbol.Info
            )
        }
    }
}

/** 有损压缩格式（JPEG / WEBP）：8x8 块效应为压缩固有伪影，RAC 分块检测对其无意义 */
private fun isLossyFormat(bytes: ByteArray): Boolean {
    if (bytes.size < 12) return false
    fun u8(i: Int) = bytes[i].toInt() and 0xFF
    val jpeg = u8(0) == 0xFF && u8(1) == 0xD8 && u8(2) == 0xFF
    val webp = u8(0) == 0x52 && u8(1) == 0x49 && u8(2) == 0x46 && u8(3) == 0x46 && // RIFF
        u8(8) == 0x57 && u8(9) == 0x45 && u8(10) == 0x42 && u8(11) == 0x50          // WEBP
    return jpeg || webp
}

private fun detectLevel(r: StegDetect.Result, dctP: Float? = null, hit: TujiaTank.ContainerHit? = null): Int = when {
    hit != null -> 1
    r.hasMagic -> 1
    r.racStrong -> 2
    r.alphaTransRatio > 0.15f && r.grayRatio > 0.8f -> 2
    r.chiPMax > 0.95f || (dctP != null && dctP > 0.6f) -> 3
    r.lsbMatchRatio < 0.42f || r.lsbMatchRatio1 < 0.42f -> 3
    dctP != null && dctP > 0.3f -> 4
    r.alphaTransRatio > 0.25f -> 4
    else -> 0
}

@Composable
private fun detectTitle(r: StegDetect.Result, dctP: Float? = null, hit: TujiaTank.ContainerHit? = null): String = when (detectLevel(r, dctP, hit)) {
    1 -> if (hit != null) t("检测到图夹隐写", "檢測到圖夾隱寫", "Tujia steganography detected")
    else t("检测到 LSB 隐写", "檢測到 LSB 隱寫", "LSB steganography detected")
    2 -> if (r.racStrong)
        t("检测到 RAC 分块调制", "檢測到 RAC 分塊調製", "RAC block modulation detected")
    else
        t("检测到幻影通道调制", "檢測到幻影通道調製", "Phantom alpha modulation detected")
    3 -> t("疑似藏入数据", "疑似藏入資料", "Possibly hidden data")
    4 -> t("疑似藏入数据", "疑似藏入資料", "Possibly hidden data")
    else -> t("未检测到明显隐写", "未檢測到明顯隱寫", "No obvious steganography")
}

@Composable
private fun detectSubtitle(r: StegDetect.Result, dctP: Float? = null, hit: TujiaTank.ContainerHit? = null): String = when (detectLevel(r, dctP, hit)) {
    1 -> if (hit != null)
        t("载体结构符合图夹特征：", "載體結構符合圖夾特徵：", "Container matches Tujia signature: ") + hit.detail +
            t("（无需解密即可确认）", "（無需解密即可確認）", " (confirmed without decryption)")
    else t("图片位流含图隐套件魔数，确认是 LSB 藏图", "圖片位流含圖隱套件魔數，確認是 LSB 藏圖", "Bit stream carries the suite magic; confirmed LSB image")
    2 -> if (r.racStrong)
        t("8×8 网格三通道同步大幅调制，符合 RAC 双显特征", "8×8 網格三通道同步大幅調製，符合 RAC 雙顯特徵", "8x8 grid with synchronized RGB shifts; matches RAC dual-image")
    else
        t("大量半透明像素且整体为灰度，符合幻影坦克双显特征", "大量半透明像素且整體為灰階，符合幻影坦克雙顯特徵", "Many translucent pixels and full grayscale; matches Phantom dual-image")
    3 -> if (r.chiPMax > 0.95f)
            t("低位分布异常均匀（卡方 p 高），符合顺序 LSB 嵌入特征", "低位分佈異常均勻（卡方 p 高），符合順序 LSB 嵌入特徵", "Uniform low bits (high chi-square p); sequential LSB pattern")
        else if (dctP != null && dctP > 0.6f)
            t("DCT 系数幅值相邻对频率趋平（卡方 p 高），符合 JSteg 嵌入特征", "DCT 係數幅值相鄰對頻率趨平（卡方 p 高），符合 JSteg 嵌入特徵", "Flat DCT magnitude pairs (high chi-square p); JSteg pattern")
        else
            t("相邻像素最低位（bit0/bit1）相同率偏低，位流疑似被随机化改写", "相鄰像素最低位（bit0/bit1）相同率偏低，位流疑似被隨機化改寫", "Low LSB neighbor match (bit0/bit1); bit stream looks randomized")
    4 -> if (dctP != null && dctP > 0.3f)
            t("DCT 系数分布轻度异常，存在 JSteg 嵌入可能", "DCT 係數分佈輕度異常，存在 JSteg 嵌入可能", "Mildly abnormal DCT distribution; JSteg chance")
        else
            t("半透明像素占比偏高，alpha 通道疑似被人为调制", "半透明像素佔比偏高，alpha 通道疑似被人為調製", "High translucent ratio; alpha may be modulated")
    else -> t("最低位分布接近自然图，未发现明显嵌入痕迹", "最低位分佈接近自然圖，未發現明顯嵌入痕跡", "LSB distribution looks natural; no obvious traces")
}

@Composable
private fun detectBadge(r: StegDetect.Result, dctP: Float? = null, hit: TujiaTank.ContainerHit? = null): Pair<String, Color> = when (detectLevel(r, dctP, hit)) {
    1, 2 -> Pair(t("确定", "確定", "Confirmed"), SuDanger)
    3, 4 -> Pair(t("疑似", "疑似", "Suspected"), SuWarn)
    else -> Pair(t("未发现", "未發現", "None"), SuSuccess)
}

/** 隐写检测单张载入结果（预览图 + 原图尺寸 + 原始字节） */
private data class DetectLoaded(val preview: Bitmap, val size: IntArray?, val bytes: ByteArray?)

/** 批量检测单条结果 */
private data class BatchDetectItem(
    val name: String,
    val result: StegDetect.Result,
    val dct: StegDetect.DctChiResult?,
    val hit: TujiaTank.ContainerHit?,
    val level: Int
)

private fun readUriBytes(context: Context, uri: Uri, maxBytes: Int = 12 * 1024 * 1024): ByteArray? {
    return runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val bos = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            while (bos.size() < maxBytes) {
                val r = input.read(buf)
                if (r < 0) break
                bos.write(buf, 0, r)
            }
            bos.toByteArray()
        }
    }.getOrNull()
}

private fun analyzeUriForBatch(context: Context, uri: Uri, index: Int): BatchDetectItem {
    val bmp = TuyinImages.decodeKeepAlpha(context, uri, 0)
        ?: throw IllegalStateException("decode failed")
    try {
        val bytes = readUriBytes(context, uri)
        val lossy = bytes != null && isLossyFormat(bytes)
        val isJpeg = bytes != null && bytes.size > 3 &&
            (bytes[0].toInt() and 0xFF) == 0xFF &&
            (bytes[1].toInt() and 0xFF) == 0xD8 &&
            (bytes[2].toInt() and 0xFF) == 0xFF
        val r = StegDetect.analyze(bmp, lossy)
        val hit = bytes?.let { runCatching { TujiaTank.inspectContainer(it) }.getOrNull() }
        val dct = if (isJpeg && bytes != null) {
            runCatching { StegDetect.dctChiSquare(JpegTank.parseCoeffs(bytes, 16384)) }.getOrNull()
        } else null
        val name = uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "image_${index + 1}"
        return BatchDetectItem(name, r, dct, hit, detectLevel(r, dct?.pMax, hit))
    } finally {
        runCatching { bmp.recycle() }
    }
}

private fun reportVerdict(level: Int, hit: TujiaTank.ContainerHit?): String = when (level) {
    1 -> if (hit != null) "确定 · 图夹容器" else "确定 · LSB 魔数"
    2 -> "确定 · RAC / 幻影通道"
    3 -> "疑似 · 低位统计异常"
    4 -> "疑似 · 弱异常"
    else -> "未发现明显隐写"
}

private fun buildSingleReport(
    r: StegDetect.Result,
    dct: StegDetect.DctChiResult?,
    hit: TujiaTank.ContainerHit?,
    isJpeg: Boolean
): String {
    val level = detectLevel(r, dct?.pMax, hit)
    return buildString {
        appendLine("图隐套件 · 隐写检测报告")
        appendLine("结论：${reportVerdict(level, hit)}")
        if (hit != null) appendLine("图夹容器：${hit.detail}")
        appendLine("LSB bit0 相同率：${String.format("%.1f%%", r.lsbMatchRatio * 100f)}")
        appendLine("LSB bit1 相同率：${String.format("%.1f%%", r.lsbMatchRatio1 * 100f)}")
        if (r.lsbSampleLow) appendLine("LSB 卡方：样本不足")
        else appendLine("LSB 卡方 R/G/B：${String.format("%.1f%% / %.1f%% / %.1f%%", r.chiPR * 100f, r.chiPG * 100f, r.chiPB * 100f)}")
        appendLine("分通道 bit0：R ${String.format("%.1f%%", r.chRatioR * 100f)} / G ${String.format("%.1f%%", r.chRatioG * 100f)} / B ${String.format("%.1f%%", r.chRatioB * 100f)}")
        appendLine("Alpha 半透明率：${String.format("%.1f%%", r.alphaTransRatio * 100f)}")
        appendLine("灰度像素：${String.format("%.1f%%", r.grayRatio * 100f)}")
        if (r.hasMagic) {
            appendLine("LSB 魔数：命中，载荷 ${r.payloadBytes ?: 0} B，${if (r.encrypted == true) "已加密" else "未加密"}")
        }
        if (r.racStrong) appendLine("RAC 分块调制：命中")
        if (r.highContrast) appendLine("高对比直方图：疑似光棱双显")
        if (isJpeg) {
            if (dct == null || dct.sampleLow) appendLine("JPEG DCT：样本不足")
            else appendLine("JPEG DCT 卡方：${String.format("%.1f%%", dct.pMax * 100f)}，零系数 ${String.format("%.1f%%", dct.zeroRatio * 100f)}")
        }
        appendLine("说明：启发式统计结果，仅供判断提示，不保证 100% 准确。")
    }
}

private fun buildBatchReport(items: List<BatchDetectItem>): String = buildString {
    appendLine("图隐套件 · 批量隐写检测报告（${items.size} 张）")
    items.forEachIndexed { idx, item ->
        appendLine()
        appendLine("${idx + 1}. ${item.name}")
        appendLine("   结论：${reportVerdict(item.level, item.hit)}")
        if (item.hit != null) appendLine("   图夹：${item.hit.detail}")
        val chi = if (item.result.lsbSampleLow) "样本不足"
        else String.format("%.0f%% / %.0f%% / %.0f%%", item.result.chiPR * 100f, item.result.chiPG * 100f, item.result.chiPB * 100f)
        appendLine("   LSB 卡方：$chi，bit0 相同率 ${String.format("%.1f%%", item.result.lsbMatchRatio * 100f)}")
        if (item.result.racStrong) appendLine("   RAC 分块调制：命中")
        val dct = item.dct
        if (dct != null && !dct.sampleLow) appendLine("   JPEG DCT：${String.format("%.0f%%", dct.pMax * 100f)}")
    }
    appendLine()
    appendLine("说明：启发式统计结果，仅供判断提示，不保证 100% 准确。")
}
