package com.setgo.tank

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TextFieldDefaults
import androidx.compose.ui.unit.DpSize
import androidx.compose.foundation.verticalScroll
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SliderDefaults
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.setgo.tank.ui.LocalSuiteTopInset
import com.setgo.tank.ui.SuiteImmersivePage
import com.setgo.tank.ui.SuiteProgress
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.setgo.tank.core.ModulePrefs
import com.setgo.tank.core.TuyinCore
import com.setgo.tank.core.TuyinImages
import com.setgo.tank.core.TuyinRuler
import com.setgo.tank.core.UnifiedHistory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardColors
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Data
import top.yukonga.miuix.kmp.icon.symbol.Extract
import top.yukonga.miuix.kmp.icon.symbol.Layers
import top.yukonga.miuix.kmp.icon.symbol.MagicClone
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Reset
import top.yukonga.miuix.kmp.icon.symbol.Resolution
import top.yukonga.miuix.kmp.icon.symbol.Save
import top.yukonga.miuix.kmp.icon.symbol.SecurityBolt
import top.yukonga.miuix.kmp.icon.symbol.Tune
import java.io.ByteArrayOutputStream

private val RacBg get() = SuBg
private val RacTitle get() = SuTitle
private val RacSub get() = SuSub
private val RacBlue get() = suiteAccent
/** accent 作前景文字/图标的安全色：accent 过浅（如瓷白）时退化深色，保证可读 */
private val RacBlueFg get() = SuAccentFg
private val RacRed = SuDanger
private val RacDanger = SuDanger
private val RacGreen = SuSuccess
private val RacSegBg get() = SuSegBg

// 封面增强档位（对齐 web coverUpscale）
private val ENHANCE_VALUES = listOf(0, 2048, 2560, 3072, 4096, -1)
// 通道模拟档位（对齐 web simScale / simQuality）
private val SCALE_VALUES = listOf(1.0, 0.9, 0.8, 0.7, 0.6, 0.5)
private val QUALITY_VALUES = listOf(100, 90, 80, 70, 60, 50, 30)

@Composable
private fun enhanceLabelList(): List<String> = listOf(
    t("不放大", "不放大", "No upscale"),
    t("长边缩放到 2048", "長邊縮放到 2048", "Long edge 2048"),
    t("长边缩放到 2560", "長邊縮放到 2560", "Long edge 2560"),
    t("长边缩放到 3072", "長邊縮放到 3072", "Long edge 3072"),
    t("长边缩放到 4096", "長邊縮放到 4096", "Long edge 4096"),
    t("自定义", "自訂", "Custom")
)

@Composable
private fun scaleLabelList(): List<String> = listOf(
    t("不缩放（100%）", "不縮放（100%）", "No scale (100%)"),
    t("缩放 90%", "縮放 90%", "Scale 90%"),
    t("缩放 80%", "縮放 80%", "Scale 80%"),
    t("缩放 70%", "縮放 70%", "Scale 70%"),
    t("缩放 60%", "縮放 60%", "Scale 60%"),
    t("缩放 50%", "縮放 50%", "Scale 50%")
)

@Composable
private fun qualityLabelList(): List<String> = listOf(
    t("q100（无损）", "q100（無損）", "q100 (lossless)"),
    t("q90", "q90", "q90"),
    t("q80", "q80", "q80"),
    t("q70", "q70", "q70"),
    t("q60", "q60", "q60"),
    t("q50（很狠）", "q50（很狠）", "q50 (harsh)"),
    t("q30", "q30", "q30")
)

/** 封面增强放大护栏：目标总像素上限（≈4096×5850，避免超大位图 OOM）。 */
private const val MAX_TARGET_PIXELS = 24_000_000L

/** RAC 图隐二级页：嵌入 / 提取（功能与旧版 App 对齐，一个不差） */
@Composable
fun RacScreen(onBack: () -> Unit, onOpenHistory: () -> Unit = {}, loadPath: String? = null, autoExtract: Boolean = false) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val enhanceLabels = enhanceLabelList()

    var mode by remember { mutableStateOf(!autoExtract) }
    var coverUri by remember { mutableStateOf<Uri?>(null) }
    var secretUri by remember { mutableStateOf<Uri?>(null) }
    var stegoUri by remember { mutableStateOf<Uri?>(null) }
    var coverData by remember { mutableStateOf<TuyinCore.ImageData?>(null) }
    var secretData by remember { mutableStateOf<TuyinCore.ImageData?>(null) }
    var stegoData by remember { mutableStateOf<TuyinCore.ImageData?>(null) }
    var coverBmp by remember { mutableStateOf<Bitmap?>(null) }
    var secretBmp by remember { mutableStateOf<Bitmap?>(null) }
    var stegoBmp by remember { mutableStateOf<Bitmap?>(null) }
    var payloadBytes by remember { mutableStateOf(0) }
    // 记住上次参数（ModulePrefs）
    var enhanceIndex by remember { mutableStateOf(ModulePrefs.getInt("rac_enhance", 0).coerceIn(0, enhanceLabels.lastIndex.coerceAtLeast(0))) }
    var enhancePrevIndex by remember { mutableStateOf(enhanceIndex) }
    var enhanceCustom by remember { mutableStateOf(0) }
    var scaleIndex by remember { mutableStateOf(ModulePrefs.getInt("rac_scale", 0).coerceIn(0, SCALE_VALUES.lastIndex.coerceAtLeast(0))) }
    var qualityIndex by remember { mutableStateOf(ModulePrefs.getInt("rac_quality", 5).coerceIn(0, QUALITY_VALUES.lastIndex.coerceAtLeast(0))) }
    var tier by remember { mutableStateOf(ModulePrefs.getInt("rac_tier", 50).coerceIn(0, 100)) }
    var showCustom by remember { mutableStateOf(ModulePrefs.getBoolean("rac_show_custom", false)) }
    var ppb by remember { mutableStateOf(ModulePrefs.getInt("rac_ppb", 2).coerceAtLeast(1)) }
    var repeat by remember { mutableStateOf(ModulePrefs.getInt("rac_repeat", 1).coerceAtLeast(1)) }
    var nsym by remember { mutableStateOf(ModulePrefs.getInt("rac_nsym", 48).coerceAtLeast(8)) }
    var embedWorking by remember { mutableStateOf(false) }
    var embedProgress by remember { mutableStateOf(0f) }
    var embedStatus by remember { mutableStateOf("") }
    var extractWorking by remember { mutableStateOf(false) }
    var extractStatus by remember { mutableStateOf("") }
    var simWorking by remember { mutableStateOf(false) }
    var simStatus by remember { mutableStateOf("") }
    var manualW by remember { mutableStateOf("") }
    var manualH by remember { mutableStateOf("") }
    var simAttackedBmp by remember { mutableStateOf<Bitmap?>(null) }
    var simRecoveredBmp by remember { mutableStateOf<Bitmap?>(null) }
    var stegoResultBmp by remember { mutableStateOf<Bitmap?>(null) }
    var extractResultBmp by remember { mutableStateOf<Bitmap?>(null) }
    var customInput by remember { mutableStateOf("") }

    // 嵌入 / 提取切换后回到页首
    rememberFeatureModeScrollReset(mode, scrollState)

    // 参数变化即持久化，下次进页沿用
    LaunchedEffect(enhanceIndex) { ModulePrefs.setInt("rac_enhance", enhanceIndex) }
    LaunchedEffect(scaleIndex) { ModulePrefs.setInt("rac_scale", scaleIndex) }
    LaunchedEffect(qualityIndex) { ModulePrefs.setInt("rac_quality", qualityIndex) }
    LaunchedEffect(tier) { ModulePrefs.setInt("rac_tier", tier) }
    LaunchedEffect(showCustom) { ModulePrefs.setBoolean("rac_show_custom", showCustom) }
    LaunchedEffect(ppb) { ModulePrefs.setInt("rac_ppb", ppb) }
    LaunchedEffect(repeat) { ModulePrefs.setInt("rac_repeat", repeat) }
    LaunchedEffect(nsym) { ModulePrefs.setInt("rac_nsym", nsym) }

    // 历史记录跳转 / 检测一键去提取：支持本地路径与 content:// 来源
    LaunchedEffect(loadPath, autoExtract) {
        val p = loadPath
        if (!p.isNullOrBlank()) {
            try {
                if (autoExtract) {
                    val bmp = withContext(Dispatchers.Default) { TuyinImages.decodeSourceFull(context, p) }
                    if (bmp != null) {
                        mode = false
                        stegoData = TuyinImages.bitmapToImageData(bmp)
                        stegoBmp = bmp
                        extractStatus = t("已载入待提取图片，点提取即可恢复隐藏图片", "已載入待提取圖片，點提取即可恢復隱藏圖片", "Image loaded — tap Extract to recover")
                    } else {
                        extractStatus = t("图片读取失败", "圖片讀取失敗", "Failed to load image")
                    }
                } else {
                    val bmp = withContext(Dispatchers.Default) { TuyinImages.decodeSource(context, p, 2048) }
                    if (bmp != null) {
                        mode = true
                        coverData = TuyinImages.bitmapToImageData(bmp)
                        coverBmp = bmp
                        payloadBytes = 0
                        embedStatus = t("已加载历史图片作为封面", "已載入歷史圖片作為封面", "History image loaded as cover")
                    } else {
                        embedStatus = t("历史图片读取失败", "歷史圖片讀取失敗", "Failed to load history image")
                    }
                }
            } catch (e: Exception) {
                if (autoExtract) extractStatus = t("读取图片失败：", "讀取圖片失敗：", "Failed to read image: ") + friendlyError(e)
                else embedStatus = t("读取图片失败：", "讀取圖片失敗：", "Failed to read image: ") + friendlyError(e)
            }
        }
    }

    fun currentOptions(): TuyinCore.Options {
        val o = TuyinCore.Options()
        val t = sliderToTier(tier)
        o.ppb = t[0]; o.repeat = t[1]; o.nsym = t[2]
        if (showCustom) { o.ppb = ppb; o.repeat = repeat; o.nsym = nsym }
        o.marginMin = 40; o.marginGain = 1.4; o.marginMax = 200
        o.secretMax = TuyinImages.SECRET_MAX
        return o
    }

    fun enhanceTargetLong(): Int {
        val v = ENHANCE_VALUES[enhanceIndex]
        return if (v == -1) enhanceCustom else v
    }

    fun enhanceDecodeLong(): Int {
        val t = enhanceTargetLong()
        return if (t > 0) t else TuyinImages.MAX_LONG
    }

    fun enhanceCover(raw: TuyinCore.ImageData): TuyinCore.ImageData {
        val target = enhanceTargetLong()
        if (target <= 0) return raw
        val scale = target.toDouble() / maxOf(raw.width, raw.height)
        var nw = maxOf(1, Math.round(raw.width * scale).toInt())
        var nh = maxOf(1, Math.round(raw.height * scale).toInt())
        val px = nw.toLong() * nh
        if (px > MAX_TARGET_PIXELS) {
            val s = Math.sqrt(MAX_TARGET_PIXELS.toDouble() / px)
            nw = maxOf(1, (nw * s).toInt())
            nh = maxOf(1, (nh * s).toInt())
        }
        if (nw == raw.width && nh == raw.height) return raw
        return TuyinImages.resizeImageData(raw, nw, nh)
    }

    fun loadCover(uri: Uri) {
        scope.launch {
            try {
                embedStatus = t("正在处理封面…", "正在處理封面…", "Processing cover…")
                val data = withContext(Dispatchers.Default) {
                    val raw = TuyinImages.decodeUri(context, uri, enhanceDecodeLong())
                    enhanceCover(raw)
                }
                coverData = data
                coverBmp = TuyinImages.imageDataToBitmap(data)
                payloadBytes = 0
                embedStatus = ""
            } catch (e: Exception) {
                embedStatus = t("处理封面失败：", "處理封面失敗：", "Cover failed: ") + friendlyError(e)
            }
        }
    }

    fun reapplyCover() {
        val uri = coverUri ?: return
        scope.launch {
            try {
                embedStatus = t("正在重新处理封面…", "正在重新處理封面…", "Re-processing cover…")
                val data = withContext(Dispatchers.Default) {
                    val raw = TuyinImages.decodeUri(context, uri, enhanceDecodeLong())
                    enhanceCover(raw)
                }
                coverData = data
                coverBmp = TuyinImages.imageDataToBitmap(data)
                payloadBytes = 0
                embedStatus = ""
            } catch (e: Exception) {
                embedStatus = t("重新处理封面失败：", "重新處理封面失敗：", "Re-cover failed: ") + friendlyError(e)
            }
        }
    }

    fun doEmbed() {
        val cover = coverData ?: run { embedStatus = t("请先选择封面图和秘密图", "請先選擇封面圖和祕密圖", "Pick a cover & secret first"); return }
        val secret = secretData ?: run { embedStatus = t("请先选择封面图和秘密图", "請先選擇封面圖和祕密圖", "Pick a cover & secret first"); return }
        val opts = currentOptions()
        val cap = TuyinCore.capacityBytes(cover.width, cover.height, opts)
        if (cap < 64) { embedStatus = t("封面太小，无法嵌入", "封面太小，無法嵌入", "Cover too small to embed"); return }
        embedWorking = true
        embedStatus = t("正在嵌入…", "正在嵌入…", "Embedding…")
        embedProgress = 0f
        scope.launch {
            try {
                val payload = withContext(Dispatchers.Default) {
                    val jpeg = TuyinImages.fitSecretJpeg(secret, cap, opts.secretMax)
                        ?: throw EmbedTooBigException()
                    TuyinCore.buildPayload(jpeg, opts)
                }
                val stego = withContext(Dispatchers.Default) {
                    TuyinCore.embed(cover, payload, opts) { f -> embedProgress = f }
                }
                payloadBytes = payload.size
                stegoData = stego
                stegoBmp = TuyinImages.imageDataToBitmap(stego)
                stegoResultBmp = stegoBmp
                UnifiedHistory.add(context, "rac", "encode", stegoBmp)
                embedProgress = 1f
                val w = stego.width; val h = stego.height
                embedStatus = t("嵌入完成 ", "嵌入完成 ", "Embedded ") + "${w}×${h}" +
                    t("，可保存隐写图、切“提取”验证或下滑“通道模拟”验证鲁棒性", "，可保存隱寫圖、切「提取」驗證或下滑「通道模擬」驗證魯棒性", ". Save the stego, verify via Extract, or scroll to Channel Sim")
            } catch (e: EmbedTooBigException) {
                embedStatus = t("秘密图太大，塞不进这张封面（可把画质档位往左调）", "祕密圖太大，塞不進這張封面（可把畫質檔位往左調）", "Secret too big for this cover (try a lower quality tier)")
            } catch (e: Exception) {
                embedStatus = t("嵌入失败：", "嵌入失敗：", "Embed failed: ") + friendlyError(e)
            } finally {
                embedWorking = false
            }
        }
    }

    fun doExtract() {
        val data = stegoData ?: run { extractStatus = t("请先选择隐写图", "請先選擇隱寫圖", "Pick a stego image first"); return }
        val w = manualW.trim().toIntOrNull() ?: 0
        val h = manualH.trim().toIntOrNull() ?: 0
        if ((w >= 16) != (h >= 16)) { extractStatus = t("宽和高需同时填写，或都留空自动检测封面尺寸", "寬和高需同時填寫，或都留空自動偵測封面尺寸", "Enter width & height together, or leave both empty for auto"); return }
        val manual = w >= 16 && h >= 16
        extractWorking = true
        extractStatus = if (manual) t("正在提取（按 ", "正在提取（按 ", "Extracting (") + "${w}×${h}" + t(" 恢复）…", " 恢復）…", "）…") else t("正在提取（自动检测封面尺寸）…", "正在提取（自動偵測封面尺寸）…", "Extracting (auto-detect)…")
        scope.launch {
            try {
                val res = withContext(Dispatchers.Default) {
                    if (manual) {
                        val working = TuyinImages.resizeImageData(data, w, h)
                        TuyinCore.extract(working)
                    } else {
                        extractAuto(data)
                    }
                }
                if (res == null) {
                    extractStatus = t("未找到隐藏图片：图片可能不是图隐产物，或已被大幅修改", "未找到隱藏圖片：圖片可能不是圖隱產物，或已被大幅修改", "No hidden image found: not a stego, or heavily modified")
                    return@launch
                }
                val bmp = withContext(Dispatchers.Default) {
                    val raw = BitmapFactory.decodeByteArray(res.jpeg, 0, res.jpeg.size)
                    TuyinImages.applyExifRotationBytes(res.jpeg, raw)
                }
                extractResultBmp = bmp
                UnifiedHistory.add(context, "rac", "extract", bmp)
                extractStatus = t("提取成功 ", "提取成功 ", "Extracted ") + "${bmp.width}×${bmp.height}" +
                        (if (manual) t("（已按 ", "（已按 ", " (restored ") + "${w}×${h}" + t(" 恢复）", " 恢復）", ")") else t("（已自动恢复封面尺寸）", "（已自動恢復封面尺寸）", " (auto-restored cover size)")) +
                        t("，可保存到相册", "，可保存到相冊", "; save to gallery")
            } catch (e: Exception) {
                extractStatus = t("提取失败：", "提取失敗：", "Extract failed: ") + friendlyError(e)
            } finally {
                extractWorking = false
            }
        }
    }

    fun doSimulate() {
        val data = stegoData ?: run { simStatus = t("请先在“嵌入”页生成隐写图，或在“提取”页选择隐写图", "請先在「嵌入」頁生成隱寫圖，或在「提取」頁選擇隱寫圖", "Generate a stego in Embed, or pick one in Extract first"); return }
        simWorking = true
        simStatus = t("模拟通道：缩放 → JPEG 重压缩 → 提取…", "模擬通道：縮放 → JPEG 重壓縮 → 提取…", "Simulating: scale → JPEG recompress → extract…")
        scope.launch {
            try {
                val (attacked, res) = withContext(Dispatchers.Default) {
                    var img = data
                    val scale = SCALE_VALUES[scaleIndex]
                    if (scale < 1.0) {
                        img = TuyinImages.resizeImageData(img,
                            maxOf(8, Math.round(img.width * scale).toInt()),
                            maxOf(8, Math.round(img.height * scale).toInt()))
                    }
                    val q = QUALITY_VALUES[qualityIndex]
                    if (q < 100) {
                        val b = TuyinImages.imageDataToBitmap(img)
                        val baos = ByteArrayOutputStream()
                        b.compress(Bitmap.CompressFormat.JPEG, q, baos)
                        val jpeg = baos.toByteArray()
                        val dec = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)
                        img = TuyinImages.bitmapToImageData(dec)
                        b.recycle(); dec.recycle()
                    }
                    img to extractAuto(img)
                }
                simAttackedBmp = TuyinImages.imageDataToBitmap(attacked)
                if (res != null) {
                    val rec = withContext(Dispatchers.Default) {
                        val raw = BitmapFactory.decodeByteArray(res.jpeg, 0, res.jpeg.size)
                        TuyinImages.applyExifRotationBytes(res.jpeg, raw)
                    }
                    simRecoveredBmp = rec
                    simStatus = t("提取成功：秘密图完好恢复，扛住了这个通道。", "提取成功：祕密圖完好恢復，扛住了這個通道。", "Recovered: the secret survived this channel.")
                } else {
                    simRecoveredBmp = null
                    simStatus = t("提取失败：载荷已超出纠错预算。试试更轻的通道或更稳健的工作点。", "提取失敗：載荷已超出糾錯預算。試試更輕的通道或更穩健的工作點。", "Recovery failed: payload exceeded ECC budget. Try a lighter channel.")
                }
            } catch (e: Exception) {
                simStatus = t("模拟失败：", "模擬失敗：", "Sim failed: ") + friendlyError(e)
            } finally {
                simWorking = false
            }
        }
    }

    fun resetEmbed() {
        coverUri = null; coverData = null; coverBmp = null
        secretUri = null; secretData = null; secretBmp = null
        stegoData = null; stegoBmp = null
        stegoResultBmp = null
        simAttackedBmp = null; simRecoveredBmp = null
        payloadBytes = 0
        embedStatus = ""; simStatus = ""
    }

    fun resetExtract() {
        stegoUri = null; stegoData = null; stegoBmp = null
        extractResultBmp = null
        manualW = ""; manualH = ""
        extractStatus = ""
    }

    val pickCover = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) { coverUri = uri; loadCover(uri) }
    }
    val pickSecret = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            secretUri = uri
            scope.launch {
                try {
                    secretData = withContext(Dispatchers.Default) { TuyinImages.decodeUri(context, uri, TuyinImages.SECRET_MAX) }
                    secretBmp = TuyinImages.imageDataToBitmap(secretData!!)
                } catch (e: Exception) {
                    embedStatus = t("读取秘密图失败：", "讀取祕密圖失敗：", "Failed to read secret: ") + friendlyError(e)
                }
            }
        }
    }
    val pickStego = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            stegoUri = uri
            scope.launch {
                try {
                    stegoData = withContext(Dispatchers.Default) { TuyinImages.decodeUri(context, uri, 0) }
                    stegoBmp = TuyinImages.imageDataToBitmap(stegoData!!)
                } catch (e: Exception) {
                    extractStatus = t("读取隐写图失败：", "讀取隱寫圖失敗：", "Failed to read stego: ") + friendlyError(e)
                }
            }
        }
    }

    var pendingSave by remember { mutableStateOf<(() -> Unit)?>(null) }
    val writePermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            pendingSave?.invoke()
        }
    }
    fun requestSave(bmp: Bitmap?, name: String, onResult: (Boolean) -> Unit) {
        if (bmp == null) { embedStatus = t("还没有可保存的图片", "還沒有可保存的圖片", "Nothing to save yet"); return }
        val doSave: () -> Unit = { scope.launch {
            val ok = withContext(Dispatchers.Default) { TuyinImages.saveBitmapToGallery(context, bmp, name, "image/png", 100) }
            if (ok) UnifiedHistory.add(context, "rac", "save", bmp)
            onResult(ok)
        } }
        if (Build.VERSION.SDK_INT <= 28 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            pendingSave = doSave
            writePermLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        doSave()
    }

SuiteImmersivePage(
        title = t("RAC 图隐", "RAC 圖隱", "RAC Stegano"),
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
                tabs = listOf(t("嵌入", "嵌入", "Embed"), t("提取", "提取", "Extract")),
                selected = if (mode) 0 else 1,
                onSelect = { next ->
                    val embed = next == 0
                    if (embed != mode) {
                        mode = embed
                        embedStatus = ""
                        extractStatus = ""
                        simStatus = ""
                    }
                }
            )
        }
    ) {
        FeatureColumn(scrollState = scrollState, topExtra = FeatureUi.ModeBarHeight) {
            val capacity = remember(coverData, tier, showCustom, ppb, repeat, nsym) {
                val cover = coverData
                if (cover != null) {
                    val o = TuyinCore.Options()
                    val tt = sliderToTier(tier)
                    o.ppb = tt[0]; o.repeat = tt[1]; o.nsym = tt[2]
                    if (showCustom) { o.ppb = ppb; o.repeat = repeat; o.nsym = nsym }
                    o.marginMin = 40; o.marginGain = 1.4; o.marginMax = 200
                    o.secretMax = TuyinImages.SECRET_MAX
                    TuyinCore.capacityBytes(cover.width, cover.height, o)
                } else 0
            }
            FeatureModeContent(mode = mode) { modeNow ->
                val embed = modeNow as Boolean
                if (embed) {
                    FeatureHero(
                        headline = t("把秘密图织进封面的纹理", "把祕密圖織進封面的紋理", "Weave a secret image into the cover texture"),
                        body = t("8×8 分块 DCT 调制加空间标尺：缩放、JPEG 重压缩后仍有机会完整恢复，并可当场模拟验证。", "8×8 分塊 DCT 調製加空間標尺：縮放、JPEG 重壓縮後仍有機會完整恢復，並可當場模擬驗證。", "8×8 block DCT modulation with a spatial ruler; survives scaling and JPEG recompression."),
                        icon = MiuixIcons.Symbol.Layers,
                        tint = SuBlue,
                        badges = listOf(t("8×8 分块", "8×8 分塊", "8×8 blocks"), t("标尺自恢复", "標尺自恢復", "Ruler recovery"), t("通道模拟", "通道模擬", "Channel sim"))
                    )
                } else {
                    FeatureHero(
                        headline = t("从一张带纹理的图里取回秘密图", "從一張帶紋理的圖裡取回祕密圖", "Recover the secret image from a textured cover"),
                        body = t("选一张 RAC 隐写图，自动检测空间标尺并按原尺寸恢复；被缩放或重压缩过也可以手动填原图宽高。", "選一張 RAC 隱寫圖，自動偵測空間標尺並按原尺寸恢復；被縮放或重壓縮過也可以手動填原圖寬高。", "Pick a RAC stego image; the ruler restores the original size automatically, or fill width/height manually."),
                        icon = MiuixIcons.Symbol.Extract,
                        tint = SuBlue,
                        badges = listOf(t("标尺自检测", "標尺自檢測", "Ruler detect"), t("抗缩放压缩", "抗縮放壓縮", "Robust"), t("端侧运算", "端側運算", "On-device"))
                    )
                }
            if (embed) {
                RacEmbedPanel(
                    coverUri = coverUri, coverBmp = coverBmp,
                    secretUri = secretUri, secretBmp = secretBmp,
                    capacity = capacity,
                    payloadBytes = payloadBytes,
                    enhanceIndex = enhanceIndex,
                    enhanceCustomInput = customInput,
                    onCustomInput = { customInput = it.filter { c -> c.isDigit() } },
                    onApplyCustom = { v ->
                        enhanceCustom = v
                        enhancePrevIndex = enhanceIndex
                        enhanceIndex = enhanceLabels.size - 1
                        if (coverUri != null) reapplyCover()
                    },
                    tier = tier, tierName = tierName(tier),
                    showCustom = showCustom, ppb = ppb, repeat = repeat, nsym = nsym,
                    embedWorking = embedWorking, embedProgress = embedProgress, embedStatus = embedStatus,
                    stegoResultBmp = stegoResultBmp,
                    scaleIndex = scaleIndex, qualityIndex = qualityIndex,
                    simWorking = simWorking, simStatus = simStatus,
                    simAttackedBmp = simAttackedBmp, simRecoveredBmp = simRecoveredBmp,
                    onPickCover = { pickCover.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    onPickSecret = { pickSecret.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    onEnhanceChange = { idx ->
                        val prev = enhanceIndex
                        enhanceIndex = idx
                        if (idx == enhanceLabels.size - 1) {
                            enhancePrevIndex = prev
                            customInput = if (enhanceCustom > 0) enhanceCustom.toString() else ""
                        } else {
                            enhancePrevIndex = idx
                            if (coverUri != null) reapplyCover()
                        }
                    },
                    onTierChange = { tier = it },
                    onToggleCustom = { showCustom = !showCustom },
                    onPpbChange = { ppb = it }, onRepeatChange = { repeat = it }, onNsymChange = { nsym = it },
                    onEmbed = { doEmbed() },
                    onSaveStego = { requestSave(stegoResultBmp ?: stegoBmp, "tuyin-stego") { ok -> embedStatus = if (ok) t("已保存到相册", "已保存到相冊", "Saved to gallery") else t("保存失败", "保存失敗", "Save failed") } },
                    onResetEmbed = { resetEmbed() },
                    onScaleChange = { scaleIndex = it }, onQualityChange = { qualityIndex = it },
                    onSimulate = { doSimulate() },
                    onSaveSim = { requestSave(simRecoveredBmp, "tuyin-recovered") { ok -> simStatus = if (ok) t("已保存到相册", "已保存到相冊", "Saved to gallery") else t("保存失败", "保存失敗", "Save failed") } }
                )
            } else {
                RacExtractPanel(
                    stegoUri = stegoUri, stegoBmp = stegoBmp,
                    manualW = manualW, manualH = manualH,
                    extractWorking = extractWorking, extractStatus = extractStatus,
                    extractResultBmp = extractResultBmp,
                    onPickStego = { pickStego.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    onManualW = { manualW = it.filter { c -> c.isDigit() } },
                    onManualH = { manualH = it.filter { c -> c.isDigit() } },
                    onExtract = { doExtract() },
                    onSaveExtracted = { requestSave(extractResultBmp, "tuyin-extracted") { ok -> extractStatus = if (ok) t("已保存到相册", "已保存到相冊", "Saved to gallery") else t("保存失败", "保存失敗", "Save failed") } },
                    onResetExtract = { resetExtract() }
                )
            }
            }
        }
    }
}

private class EmbedTooBigException : Exception()

private fun friendlyError(e: Throwable): String {
    if (e is OutOfMemoryError) return t("内存不足，请降低封面增强尺寸或画质档位", "記憶體不足，請降低封面增強尺寸或畫質檔位", "Out of memory — lower the cover upscale or quality")
    return e.message ?: e.toString()
}

private fun fmtKB(bytes: Int): String {
    if (bytes <= 0) return "0 B"
    if (bytes < 1024) return "<1 KB"
    return String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0)
}

/** 对齐 GUI sliderToTier。 */
private fun sliderToTier(value: Int): IntArray {
    if (value <= 50) {
        val t = value / 50.0
        return intArrayOf(Math.round(6 - t * 4).toInt(), 1, Math.round(32 + t * 16).toInt())
    }
    val t = (value - 50) / 50.0
    return intArrayOf(Math.round(2 - t).toInt(), if (t < 0.5) 1 else 3, 48)
}

private fun tierName(progress: Int): String {
    val t = sliderToTier(progress)
    return when {
        t[0] >= 5 -> t("容量优先", "容量優先", "Capacity-first")
        t[0] <= 1 && t[1] >= 3 -> t("抗压缩", "抗壓縮", "Compression-proof")
        t[0] <= 2 && t[2] >= 48 -> t("均衡", "均衡", "Balanced")
        else -> t("自定义 ", "自訂 ", "Custom ") + "${t[0]}/${t[1]}/${t[2]}"
    }
}

/** 自动检测封面标尺并提取（对齐 web extractImage 无 manual 分支）。 */
private fun extractAuto(stego: TuyinCore.ImageData): TuyinCore.ExtractResult? {
    var working = stego
    val rgb = toRgb(stego.rgba)
    val detected = TuyinRuler.detectRulerSize(rgb, stego.width, stego.height)
    if (detected != null && (detected[0] != stego.width || detected[1] != stego.height)) {
        working = TuyinImages.resizeImageData(stego, detected[0], detected[1])
    }
    return TuyinCore.extract(working)
}

private fun toRgb(rgba: ByteArray): ByteArray {
    val rgb = ByteArray(rgba.size / 4 * 3)
    for (i in 0 until rgba.size / 4) {
        rgb[i * 3] = rgba[i * 4]
        rgb[i * 3 + 1] = rgba[i * 4 + 1]
        rgb[i * 3 + 2] = rgba[i * 4 + 2]
    }
    return rgb
}

/* ================= 新版 miuix 嵌入面板 ================= */

@Composable
private fun RacEmbedPanel(
    coverUri: Uri?, coverBmp: Bitmap?,
    secretUri: Uri?, secretBmp: Bitmap?,
    capacity: Int, payloadBytes: Int,
    enhanceIndex: Int,
    enhanceCustomInput: String,
    onCustomInput: (String) -> Unit,
    onApplyCustom: (Int) -> Unit,
    tier: Int, tierName: String,
    showCustom: Boolean, ppb: Int, repeat: Int, nsym: Int,
    embedWorking: Boolean, embedProgress: Float, embedStatus: String,
    stegoResultBmp: Bitmap?,
    scaleIndex: Int, qualityIndex: Int,
    simWorking: Boolean, simStatus: String,
    simAttackedBmp: Bitmap?, simRecoveredBmp: Bitmap?,
    onPickCover: () -> Unit, onPickSecret: () -> Unit,
    onEnhanceChange: (Int) -> Unit,
    onTierChange: (Int) -> Unit,
    onToggleCustom: () -> Unit,
    onPpbChange: (Int) -> Unit, onRepeatChange: (Int) -> Unit, onNsymChange: (Int) -> Unit,
    onEmbed: () -> Unit,
    onSaveStego: () -> Unit, onResetEmbed: () -> Unit,
    onScaleChange: (Int) -> Unit, onQualityChange: (Int) -> Unit,
    onSimulate: () -> Unit, onSaveSim: () -> Unit
) {
    val context = LocalContext.current
    val tint = SuBlue
    FeatureDualPicker(
        title = t("选择封面与秘密图", "選擇封面與祕密圖", "Pick cover & secret"),
        subtitle = t("封面承载，秘密图被隐藏", "封面承載，祕密圖被隱藏", "Cover carries the hidden secret"),
        leftLabel = t("封面图", "封面圖", "Cover"),
        leftTitle = t("宿主图", "宿主圖", "Host"),
        leftHint = t("细节越丰富越好藏", "細節越豐富越好藏", "Richer detail hides better"),
        leftBmp = coverBmp,
        leftAccent = SuBlue,
        onPickLeft = onPickCover,
        rightLabel = t("秘密图", "祕密圖", "Secret"),
        rightTitle = t("被隐藏", "被隱藏", "Hidden"),
        rightHint = t("自动裁成封面比例", "自動裁成封面比例", "Cropped to cover ratio"),
        rightBmp = secretBmp,
        rightAccent = tint,
        onPickRight = onPickSecret
    )

    FeatureSection(
        title = t("容量评估", "容量評估", "Capacity"),
        subtitle = "≈ " + fmtKB(capacity),
        icon = MiuixIcons.Symbol.Data
    ) {
        Column(Modifier.padding(14.dp)) {
            val occupied = if (payloadBytes > 0 && capacity > 0) {
                (payloadBytes * 100f / capacity).coerceAtMost(100f)
            } else 0f
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    t("可隐藏载荷上限", "可隱藏載荷上限", "Hidden payload limit"),
                    style = TextStyle(color = SuSub, fontSize = 12.sp),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "≈ " + fmtKB(capacity),
                    style = TextStyle(color = SuTitle, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                )
            }
            Spacer(Modifier.height(9.dp))
            FeatureProgressBar(occupied / 100f)
            Spacer(Modifier.height(8.dp))
            Text(
                if (payloadBytes > 0 && capacity > 0) {
                    t("实际载荷：", "實際載荷：", "Payload: ") + fmtKB(payloadBytes) + t(" · 占用 ", " · 佔用 ", " · uses ") + "${occupied.toInt()}%"
                } else t("实际载荷：尚未嵌入", "實際載荷：尚未嵌入", "Payload: not embedded yet"),
                style = TextStyle(color = SuSub, fontSize = 11.5.sp)
            )
            if (capacity in 1..63) {
                Spacer(Modifier.height(7.dp))
                Text(
                    t("封面太小，建议换更大的封面图", "封面太小，建議換更大的封面圖", "Cover too small — pick a larger image"),
                    style = TextStyle(color = SuDanger, fontSize = 11.5.sp)
                )
            }
        }
    }

    val shortEnhance = listOf(t("不放大", "不放大", "None"), "2048", "2560", "3072", "4096", t("自定义", "自訂", "Custom"))
    FeatureSection(
        title = t("封面增强", "封面增強", "Cover upscale"),
        subtitle = t("提升隐藏图清晰度", "提升隱藏圖清晰度", "Sharpens the hidden image"),
        icon = MiuixIcons.Symbol.Resolution
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(t("封面长边目标", "封面長邊目標", "Target long edge"), style = TextStyle(color = SuSub, fontSize = 11.5.sp))
            Spacer(Modifier.height(8.dp))
            FeatureChoiceGrid(
                options = shortEnhance,
                selected = enhanceIndex,
                onSelect = onEnhanceChange,
                columns = 3
            )
            if (enhanceIndex == shortEnhance.lastIndex) {
                Spacer(Modifier.height(10.dp))
                FeatureTextField(
                    value = enhanceCustomInput,
                    onValueChange = onCustomInput,
                    placeholder = t("输入 64~8192 的长边像素", "輸入 64~8192 的長邊像素", "Long edge 64–8192"),
                    singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                val v = enhanceCustomInput.toIntOrNull()
                FeatureSecondaryButton(
                    text = t("应用自定义尺寸", "套用自訂尺寸", "Apply custom size"),
                    icon = MiuixIcons.Symbol.Ok,
                    enabled = v != null && v in 64..8192,
                    onClick = { v?.let(onApplyCustom) },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Spacer(Modifier.height(8.dp))
                Text(
                    if (enhanceIndex == 0) t("保持原图尺寸，不重采样", "保持原圖尺寸，不重採樣", "Keep original size; no resampling")
                    else t("长边重采样到 ", "長邊重採樣到 ", "Resample long edge to ") + shortEnhance[enhanceIndex] + " px" + t("（超大图会自动限幅防 OOM）", "（超大圖會自動限幅防 OOM）", " (clamped to avoid OOM)"),
                    style = TextStyle(color = SuSub, fontSize = 11.5.sp, lineHeight = 16.sp)
                )
            }
        }
    }

    FeatureSection(
        title = t("画质与容量", "畫質與容量", "Quality & capacity"),
        subtitle = tierName,
        icon = MiuixIcons.Symbol.Tune
    ) {
        FeatureSlider(
            label = t("工作点（左抗压缩 · 右大容量）", "工作點（左抗壓縮 · 右大容量）", "Working point (left robust · right spacious)"),
            value = tier,
            min = 0,
            max = 100,
            onChange = onTierChange,
            hint = t("当前：", "當前：", "Now: ") + tierName
        )
        FeatureDivider()
        Column(Modifier.padding(14.dp)) {
            FeatureSecondaryButton(
                text = if (showCustom) t("收起自定义参数", "收起自訂參數", "Hide custom params") else t("展开自定义参数", "展開自訂參數", "Custom params"),
                icon = MiuixIcons.Symbol.Tune,
                onClick = onToggleCustom,
                modifier = Modifier.fillMaxWidth()
            )
            if (showCustom) {
                Spacer(Modifier.height(4.dp))
                FeatureSlider(t("每块系数对 ppb", "每塊係數對 ppb", "Coeff pairs ppb"), ppb, 1, 12, onChange = onPpbChange)
                FeatureDivider()
                FeatureSlider(t("重复 repeat", "重複 repeat", "Repeat"), repeat, 1, 5, onChange = onRepeatChange)
                FeatureDivider()
                FeatureSlider(t("校验 nsym", "校驗 nsym", "Checksum nsym"), nsym, 8, 64, onChange = onNsymChange)
            }
        }
    }

    if (embedWorking) {
        FeatureProgressBar(embedProgress)
        Text(
            "${(embedProgress * 100).toInt()}%",
            style = TextStyle(color = SuSub, fontSize = 11.5.sp),
            modifier = Modifier.fillMaxWidth()
        )
    }
    val embedError = embedStatus.contains("失败") || embedStatus.contains("失敗") || embedStatus.contains("太大") || embedStatus.contains("太小")
    FeatureStatus(embedStatus, error = embedError, loading = embedWorking)
    FeaturePrimaryButton(
        text = t("开始嵌入", "開始嵌入", "Embed secret"),
        icon = MiuixIcons.Symbol.MagicClone,
        enabled = coverBmp != null && secretBmp != null && !embedWorking,
        loading = embedWorking,
        onClick = onEmbed
    )

    if (stegoResultBmp != null) {
        FeatureResultCard(
            title = t("隐写结果", "隱寫結果", "Stego result"),
            bmp = stegoResultBmp,
            subtitle = t("含空间标尺 · 建议保存原图", "含空間標尺 · 建議保存原圖", "Includes spatial ruler · keep original"),
            badge = t("已嵌入", "已嵌入", "Embedded")
        ) {
            FeatureResultActions(
                primaryText = t("保存到相册", "保存到相冊", "Save to gallery"),
                primaryIcon = MiuixIcons.Symbol.Save,
                onPrimary = onSaveStego,
                onShare = { com.setgo.tank.core.ShareImage.shareBitmap(context, stegoResultBmp, "rac_stego.png") },
                secondary = listOf(Triple(t("重置", "重置", "Reset"), MiuixIcons.Symbol.Reset, onResetEmbed))
            )
        }
    } else if (coverBmp != null || secretBmp != null) {
        FeatureSecondaryButton(
            text = t("重置全部图片", "重置全部圖片", "Reset images"),
            icon = MiuixIcons.Symbol.Reset,
            danger = true,
            onClick = onResetEmbed,
            modifier = Modifier.fillMaxWidth()
        )
    }

    val scaleOptions = listOf("100%", "90%", "80%", "70%", "60%", "50%")
    val qualityOptions = listOf("100", "90", "80", "70", "60", "50", "30")
    FeatureSection(
        title = t("通道模拟 · 验证鲁棒性", "通道模擬 · 驗證魯棒性", "Channel sim · robustness"),
        subtitle = t("缩放 → JPEG 重压缩 → 提取", "縮放 → JPEG 重壓縮 → 提取", "Scale → JPEG → extract"),
        icon = MiuixIcons.Symbol.SecurityBolt
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(t("缩放比例", "縮放比例", "Scale"), style = TextStyle(color = SuSub, fontSize = 11.5.sp))
            Spacer(Modifier.height(7.dp))
            FeatureChoiceGrid(
                options = scaleOptions,
                selected = scaleIndex,
                onSelect = onScaleChange,
                columns = 3
            )
            Spacer(Modifier.height(12.dp))
            Text(t("JPEG 重压缩质量（100 = 无损）", "JPEG 重壓縮品質（100 = 無損）", "JPEG quality (100 = lossless)"), style = TextStyle(color = SuSub, fontSize = 11.5.sp))
            Spacer(Modifier.height(7.dp))
            FeatureChoiceGrid(
                options = qualityOptions,
                selected = qualityIndex,
                onSelect = onQualityChange,
                columns = 3
            )
            Spacer(Modifier.height(13.dp))
            FeaturePrimaryButton(
                text = t("模拟通道并提取", "模擬通道並提取", "Simulate & extract"),
                icon = MiuixIcons.Symbol.SecurityBolt,
                enabled = !simWorking && stegoResultBmp != null,
                loading = simWorking,
                onClick = onSimulate
            )
            Spacer(Modifier.height(7.dp))
            val simError = simStatus.contains("失败") || simStatus.contains("失敗")
            FeatureStatus(simStatus, error = simError, loading = simWorking)
        }
    }

    if (simAttackedBmp != null) {
        FeatureResultCard(
            title = t("传输后的图像", "傳輸後的圖像", "After channel"),
            bmp = simAttackedBmp,
            subtitle = t("模拟缩放与 JPEG 重压缩后的画面", "模擬縮放與 JPEG 重壓縮後的畫面", "After simulated scaling & JPEG"),
            badge = t("通道处理", "通道處理", "Processed")
        ) { }
    }
    if (simRecoveredBmp != null) {
        FeatureResultCard(
            title = t("提取结果 · 恢复的秘密图", "提取結果 · 恢復的祕密圖", "Recovered secret"),
            bmp = simRecoveredBmp,
            subtitle = t("纠错成功，秘密图完好恢复", "糾錯成功，祕密圖完好恢復", "ECC succeeded; secret recovered"),
            badge = t("已恢复", "已恢復", "Recovered")
        ) {
            FeatureResultActions(
                primaryText = t("保存恢复图到相册", "保存恢復圖到相冊", "Save recovered"),
                primaryIcon = MiuixIcons.Symbol.Save,
                onPrimary = onSaveSim,
                onShare = { com.setgo.tank.core.ShareImage.shareBitmap(context, simRecoveredBmp, "rac_recovered.png") },
                secondary = emptyList()
            )
        }
    }
}

/* ================= 新版 miuix 提取面板 ================= */

@Composable
private fun RacExtractPanel(
    stegoUri: Uri?, stegoBmp: Bitmap?,
    manualW: String, manualH: String,
    extractWorking: Boolean, extractStatus: String,
    extractResultBmp: Bitmap?,
    onPickStego: () -> Unit,
    onManualW: (String) -> Unit, onManualH: (String) -> Unit,
    onExtract: () -> Unit,
    onSaveExtracted: () -> Unit, onResetExtract: () -> Unit
) {
    val context = LocalContext.current
    FeatureStage(
        label = t("隐写图", "隱寫圖", "Stego image"),
        bmp = stegoBmp,
        placeholderTitle = t("选择要解密的 RAC 隐写图", "選擇要解密的 RAC 隱寫圖", "Choose a RAC stego image"),
        placeholderHint = t("支持原图，或经过缩放 / JPEG 重压缩后的图片", "支援原圖，或經過縮放 / JPEG 重壓縮後的圖片", "Original or scaled / JPEG-recompressed"),
        onPick = onPickStego,
        accent = SuBlue,
        required = true,
        onClear = onResetExtract
    )

    FeatureSection(
        title = t("原图尺寸（可选）", "原圖尺寸（可選）", "Original size (optional)"),
        subtitle = t("标尺失败时手动恢复", "標尺失敗時手動恢復", "Only if ruler detection fails"),
        icon = MiuixIcons.Symbol.Resolution
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                t("留空自动检测封面尺寸；若图片被裁切/拉伸，可填写原图宽高恢复。", "留空自動偵測封面尺寸；若圖片被裁切/拉伸，可填寫原圖寬高恢復。", "Leave blank for auto-detect; fill width & height if cropped/stretched."),
                style = TextStyle(color = SuSub, fontSize = 11.5.sp, lineHeight = 16.sp)
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FeatureTextField(
                    value = manualW,
                    onValueChange = onManualW,
                    placeholder = t("宽", "寬", "W"),
                    modifier = Modifier.weight(1f)
                )
                Text("×", style = TextStyle(color = SuSub, fontSize = 14.sp))
                FeatureTextField(
                    value = manualH,
                    onValueChange = onManualH,
                    placeholder = t("高", "高", "H"),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    FeatureStatus(extractStatus, loading = extractWorking)
    FeaturePrimaryButton(
        text = t("提取秘密图", "提取祕密圖", "Extract secret"),
        icon = MiuixIcons.Symbol.Extract,
        enabled = stegoBmp != null && !extractWorking,
        loading = extractWorking,
        onClick = onExtract
    )

    if (extractResultBmp != null) {
        FeatureResultCard(
            title = t("提取结果", "提取結果", "Extracted secret"),
            bmp = extractResultBmp,
            subtitle = t("秘密图已恢复，可保存到相册", "祕密圖已恢復，可保存到相冊", "Secret recovered; save to gallery"),
            badge = t("成功", "成功", "Recovered")
        ) {
            FeatureResultActions(
                primaryText = t("保存到相册", "保存到相冊", "Save to gallery"),
                primaryIcon = MiuixIcons.Symbol.Save,
                onPrimary = onSaveExtracted,
                onShare = { com.setgo.tank.core.ShareImage.shareBitmap(context, extractResultBmp, "rac_extracted.png") },
                secondary = listOf(Triple(t("重置", "重置", "Reset"), MiuixIcons.Symbol.Reset, onResetExtract))
            )
        }
    } else if (stegoBmp != null) {
        FeatureSecondaryButton(
            text = t("重置", "重置", "Reset"),
            icon = MiuixIcons.Symbol.Reset,
            danger = true,
            onClick = onResetExtract,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
