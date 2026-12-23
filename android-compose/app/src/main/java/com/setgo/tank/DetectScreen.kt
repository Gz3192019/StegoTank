package com.setgo.tank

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
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Photos
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.Security1
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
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
import com.setgo.tank.ui.SuiteImmersivePage
import com.setgo.tank.ui.LocalSuiteTopInset

/** 隐写检测二级页：只作"判断提示"，不保证精确。 */
@Composable
fun DetectScreen(onBack: () -> Unit, onOpenHistory: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    var imgBmp by remember { mutableStateOf<Bitmap?>(null) }
    var imgBmpFull by remember { mutableStateOf<Bitmap?>(null) } // 原尺寸副本：RAC 是像素级 8x8 网格调制，缩放/降采样会破坏网格对齐导致漏检
    var rawBytes by remember { mutableStateOf<ByteArray?>(null) }
    var isJpeg by remember { mutableStateOf(false) }
    var isLossy by remember { mutableStateOf(false) } // JPEG/WEBP 等有损格式：8x8 块效应是压缩伪影，不做 RAC 判定
    var analyzing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<StegDetect.Result?>(null) }
    var dctResult by remember { mutableStateOf<StegDetect.DctChiResult?>(null) }
    var containerHit by remember { mutableStateOf<TujiaTank.ContainerHit?>(null) }
    var status by remember { mutableStateOf("") }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch {
            try {
                val bmp = withContext(Dispatchers.Default) { TuyinImages.decodeKeepAlpha(context, uri, 2048) }
                // 检测分析用原尺寸（≤4096 长边不缩放）：双线性缩放会抹平 RAC 的 8x8 网格调制痕迹
                val bmpFull = withContext(Dispatchers.Default) { TuyinImages.decodeKeepAlpha(context, uri, 0) }
                val bytes = withContext(Dispatchers.Default) {
                    try {
                        val bos = java.io.ByteArrayOutputStream()
                        val input = context.contentResolver.openInputStream(uri)
                        if (input != null) {
                            val buf = ByteArray(8192)
                            while (bos.size() < 12 * 1024 * 1024) {
                                val r = input.read(buf)
                                if (r < 0) break
                                bos.write(buf, 0, r)
                            }
                            input.close()
                        }
                        bos.toByteArray()
                    } catch (e: Exception) { null }
                }
                imgBmp = bmp
                imgBmpFull = bmpFull
                rawBytes = bytes
                val lossy = bytes != null && isLossyFormat(bytes)
                isJpeg = bytes != null && bytes.size > 3 &&
                    (bytes[0].toInt() and 0xFF) == 0xFF &&
                    (bytes[1].toInt() and 0xFF) == 0xD8 &&
                    (bytes[2].toInt() and 0xFF) == 0xFF
                isLossy = lossy
                result = null
                dctResult = null
                containerHit = null
            } catch (e: Exception) { status = t("读取图片失败：", "讀取圖片失敗：", "Failed to read image: ") + e.message }
        }
    }

    fun formatSize(n: Int): String = when {
        n >= 1024 * 1024 -> String.format("%.1f MB", n / 1048576f)
        n >= 1024 -> String.format("%.1f KB", n / 1024f)
        else -> "$n B"
    }

    fun runDetect() {
        val bmp = imgBmpFull ?: imgBmp ?: return
        scope.launch {
            analyzing = true
            status = t("正在分析…", "正在分析…", "Analyzing…")
            try {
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
                status = ""
            } catch (e: Exception) {
                status = t("分析失败：", "分析失敗：", "Failed: ") + e.message
            } finally {
                analyzing = false
            }
        }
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

            FeatureStage(
                label = t("待检测图片", "待檢測圖片", "Image to analyze"),
                bmp = imgBmp,
                placeholderTitle = t("选择一张需要检测的图片", "選擇一張需要檢測的圖片", "Choose an image to inspect"),
                placeholderHint = t("保留原图分辨率分析，PNG / JPEG / WEBP 均可", "保留原圖解析度分析，PNG / JPEG / WEBP 均可", "Analyzed at original resolution; PNG/JPEG/WEBP"),
                onPick = { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                accent = Color(0xFF10B981),
                required = true,
                onClear = {
                    imgBmp = null; imgBmpFull = null; rawBytes = null
                    result = null; dctResult = null; containerHit = null; status = ""
                }
            )

            if (imgBmp != null) {
                val fmt = when {
                    isJpeg -> "JPEG"
                    isLossy -> t("有损格式", "有損格式", "Lossy")
                    else -> t("无损图片", "無損圖片", "Lossless")
                }
                val dims = imgBmpFull?.let { "${it.width}×${it.height}" } ?: imgBmp?.let { "${it.width}×${it.height}" } ?: ""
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
                    icon = MiuixIcons.Symbol.Security1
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
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Security1),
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
                FeatureSecondaryButton(
                    text = t("重新检测", "重新檢測", "Re-analyze"),
                    icon = MiuixIcons.Symbol.Refresh,
                    enabled = !analyzing,
                    onClick = { runDetect() },
                    modifier = Modifier.fillMaxWidth()
                )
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
