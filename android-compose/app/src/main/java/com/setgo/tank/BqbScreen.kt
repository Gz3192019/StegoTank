package com.setgo.tank

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.widget.VideoView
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Document
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.MagicClone
import top.yukonga.miuix.kmp.icon.symbol.Messages
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Save
import top.yukonga.miuix.kmp.icon.symbol.Scan
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.Smile
import top.yukonga.miuix.kmp.icon.symbol.UploadCloud
import top.yukonga.miuix.kmp.icon.symbol.Video
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Popup
import com.setgo.tank.core.BqbClient
import com.setgo.tank.core.BqbConstants
import com.setgo.tank.core.BqbCover
import com.setgo.tank.core.BqbEndpointConfig
import com.setgo.tank.core.BqbEndpointDetector
import com.setgo.tank.core.BqbEndpointStore
import com.setgo.tank.core.BqbQr
import com.setgo.tank.core.BqbWatermark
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
 * 表情包混淆二级页（自用接入，不上传远端仓库）。
 * 复刻站点 bqb 双模式：解密（输入水印 → 多候选探测 → 拉取预览）；制作（选服务器 → 上传 → 合成封面）。
 * 另附纯本地封面合成：选本地底图 + 手输水印，不上传。
 */
@Composable
fun BqbScreen(onBack: () -> Unit, loadPath: String? = null, onOpenChat: () -> Unit = {}, onOpenHistory: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    // 0 = 解密，1 = 制作，2 = 接口
    var mode by remember { mutableStateOf(0) }

    // ---- 接口配置状态（本地持久化，支持自动探测与手动附着） ----
    var endpointConfig by remember { mutableStateOf(BqbEndpointStore.load(context)) }
    var endpointDraft by remember { mutableStateOf(endpointConfig) }
    var endpointCustom by remember { mutableStateOf(BqbEndpointStore.isCustom(context)) }
    var endpointMsg by remember { mutableStateOf("") }
    var detecting by remember { mutableStateOf(false) }
    var healthBusy by remember { mutableStateOf(false) }
    var healthItems by remember { mutableStateOf<List<BqbEndpointDetector.HealthItem>>(emptyList()) }
    var showAdvancedEndpoints by remember { mutableStateOf(false) }

    // ---- 解密状态 ----
    var wmInput by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var resultImage by remember { mutableStateOf<Bitmap?>(null) }
    var resultVideoUrl by remember { mutableStateOf<String?>(null) }
    var originalUrl by remember { mutableStateOf<String?>(null) }
    var resultText by remember { mutableStateOf<String?>(null) }
    var previewBmp by remember { mutableStateOf<Bitmap?>(null) }
    var quickBusy by remember { mutableStateOf(false) }

    // ---- 制作状态 ----
    var server by remember { mutableStateOf(BqbConstants.SERVER_WOFENG) }
    var pickedBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pickedMime by remember { mutableStateOf("image/png") }
    var pickedBmp by remember { mutableStateOf<Bitmap?>(null) }
    var progressText by remember { mutableStateOf("") }
    var coverBmp by remember { mutableStateOf<Bitmap?>(null) }
    var uploadedWm by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(loadPath) {
        val p = loadPath
        if (p != null) {
            val bmp = withContext(Dispatchers.Default) { TuyinImages.decodeFileScaled(p, 2048) }
            if (bmp != null) {
                coverBmp = bmp
                mode = 1
                status = t("已加载历史图片", "已載入歷史圖片", "History image loaded")
            }
        }
    }

    // ---- 本地合成状态 ----
    var localBase by remember { mutableStateOf<Bitmap?>(null) }
    var localText by remember { mutableStateOf("") }

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch {
            try {
                val data = withContext(Dispatchers.Default) {
                    val resolver = context.contentResolver
                    val maxAllowed = BqbConstants.MAX_WOFENG
                    val declaredSize = runCatching {
                        resolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
                    }.getOrDefault(-1L)
                    if (declaredSize > maxAllowed) {
                        throw IllegalStateException("文件超过上限（${maxAllowed / 1024 / 1024}MB）")
                    }
                    val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("无法读取文件")
                    if (bytes.size > maxAllowed) {
                        throw IllegalStateException("文件超过上限（${maxAllowed / 1024 / 1024}MB）")
                    }
                    val rawMime = resolver.getType(uri).orEmpty()
                    val mime = rawMime.ifBlank {
                        if (bytes.size >= 12 &&
                            String(bytes, 4, 4, Charsets.ISO_8859_1) == "ftyp"
                        ) "video/mp4" else "image/png"
                    }
                    val isVideo = mime.startsWith("video/")
                    val bmp = if (isVideo) {
                        runCatching {
                            val mmr = MediaMetadataRetriever()
                            try {
                                mmr.setDataSource(context, uri)
                                mmr.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                            } finally {
                                runCatching { mmr.release() }
                            }
                        }.getOrNull()
                    } else {
                        val img = TuyinImages.decodeUri(context, uri, 2048)
                            ?: throw IllegalStateException("图片解码失败")
                        TuyinImages.imageDataToBitmap(img)
                    }
                    Triple(bytes, mime, bmp)
                }
                pickedBytes = data.first
                pickedMime = data.second
                pickedBmp = data.third
                status = if (data.second.startsWith("video/")) {
                    t("已选视频，可上传合成封面", "已選影片，可上傳合成封面", "Video picked; upload to compose cover")
                } else {
                    t("已选文件，可上传合成封面", "已選檔案，可上傳合成封面", "File picked; upload to compose cover")
                }
            } catch (e: Exception) {
                status = t("读取文件失败：", "讀取檔案失敗：", "Failed to read: ") + e.message
            }
        }
    }

    val pickLocalBase = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch {
            try {
                val bmp = withContext(Dispatchers.Default) { TuyinImages.decodeUri(context, uri, 2048) }
                localBase = TuyinImages.imageDataToBitmap(bmp)
            } catch (e: Exception) {
                status = t("读取底图失败：", "讀取底圖失敗：", "Failed to read base: ") + e.message
            }
        }
    }

    fun copyText(text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("bqb", text))
        status = t("已复制到剪贴板", "已複製到剪貼簿", "Copied to clipboard")
    }

    // ---------------- 解密 ----------------

    fun runProbe(codeArg: String? = null) {
        val wm = (codeArg ?: wmInput).trim().uppercase()
        if (wm.isBlank()) {
            status = t("请输入图片水印", "請輸入圖片水印", "Enter the watermark")
            return
        }
        if (busy) return
        wmInput = wm
        scope.launch {
            busy = true
            resultImage = null; resultVideoUrl = null; originalUrl = null; resultText = null
            try {
                val candidates = endpointConfig.candidates(wm)
                var hitUrl: String? = null
                var hitType: String? = null
                candidates.forEachIndexed { index, url ->
                    if (hitUrl == null) {
                        status = t("正在探测节点 ", "正在探測節點 ", "Probing ") + "${index + 1}/${candidates.size}…"
                        val type = BqbClient.probe(url)
                        if (type != null) { hitUrl = url; hitType = type }
                    }
                }
                if (hitUrl == null) {
                    status = t("未找到对应资源，请核对水印", "未找到對應資源，請核對水印", "No resource found; check the watermark")
                    return@launch
                }
                originalUrl = hitUrl
                if (hitType == "video") {
                    resultVideoUrl = hitUrl
                    status = t("命中视频资源", "命中影片資源", "Video resource hit")
                } else {
                    status = t("正在下载图片…", "正在下載圖片…", "Downloading image…")
                    val bytes = BqbClient.download(hitUrl, false) { got, total ->
                        progressText = if (total > 0) "${got * 100 / total}%" else "${got / 1024}KB"
                    }
                    val bmp = withContext(Dispatchers.Default) { decodeSampled(bytes, 2048) }
                    if (bmp != null) {
                        resultImage = bmp
                        status = t("图片已加载", "圖片已載入", "Image loaded")
                    } else {
                        // 图片解码失败，回退按视频直链播放
                        resultVideoUrl = hitUrl
                        status = t("图片解码失败，已按视频直链打开", "圖片解碼失敗，已按影片直鏈開啟", "Image decode failed; opened as video link")
                    }
                }
            } catch (e: Exception) {
                status = t("探测失败：", "探測失敗：", "Probe failed: ") + e.message
            } finally {
                busy = false
                progressText = ""
            }
        }
    }

    fun saveResultImage() {
        val bmp = resultImage
        if (bmp == null) { status = t("还没有可保存的图片", "還沒有可保存的圖片", "Nothing to save yet"); return }
        scope.launch {
            val name = "bqb_${wmInput.uppercase()}.png"
            val ok = withContext(Dispatchers.Default) {
                TuyinImages.saveBitmapToGallery(context, bmp, name, "image/png", 100)
            }
            if (ok) UnifiedHistory.add(context, "bqb", "save", bmp)
            status = if (ok) t("已保存到相册", "已保存到相冊", "Saved to gallery") else t("保存失败", "保存失敗", "Save failed")
        }
    }

    // ---- 快捷识别：剪贴板 / 二维码图片 → 水印 ----

    fun useRecognizedText(text: String?, source: String, keepContentOnMiss: Boolean = true) {
        val raw = text?.trim().orEmpty()
        if (raw.isEmpty()) {
            status = t("${source}里没有可用内容", "${source}裡沒有可用內容", "$source is empty")
            return
        }
        val code = BqbWatermark.best(raw)
        if (code != null) {
            resultText = null
            status = t("已从${source}识别水印 $code，正在查看…", "已從${source}識別浮水印 $code，正在查看…", "Found $code from $source, revealing…")
            runProbe(code)
        } else if (keepContentOnMiss) {
            resultText = raw.take(2000)
            status = t("已读取${source}，但没有识别到 4–6 位水印", "已讀取${source}，但沒有識別到 4–6 位浮水印", "Read $source, but no 4–6 char watermark found")
        } else {
            status = t("${source}里没有识别到水印", "${source}裡沒有識別到浮水印", "No watermark found in $source")
        }
    }

    fun handleQrBitmap(bmp: Bitmap, source: String) {
        scope.launch {
            quickBusy = true
            status = t("正在识别二维码…", "正在識別二維碼…", "Scanning QR…")
            try {
                val content = withContext(Dispatchers.Default) { BqbQr.decode(bmp) }
                if (content.isNullOrBlank()) {
                    status = t("${source}里没有识别到二维码", "${source}裡沒有識別到二維碼", "No QR code in $source")
                    return@launch
                }
                val code = BqbWatermark.best(content)
                if (code != null) {
                    resultText = null
                    status = t("二维码里识别到水印 $code，正在查看…", "二維碼裡識別到浮水印 $code，正在查看…", "QR contains $code, revealing…")
                    runProbe(code)
                } else {
                    resultText = t("二维码内容:\n", "二維碼內容:\n", "QR content:\n") + content
                    status = t("二维码里没有识别到 4–6 位水印", "二維碼裡沒有識別到 4–6 位浮水印", "QR has no 4–6 char watermark")
                }
            } catch (e: Exception) {
                status = t("二维码识别失败：", "二維碼識別失敗：", "QR scan failed: ") + e.message
            } finally {
                quickBusy = false
                if (busy) quickBusy = false
            }
        }
    }

    fun runScanQr() {
        val bmp = resultImage
        if (bmp == null) {
            status = t("还没有可识别二维码的图片", "還沒有可識別二維碼的圖片", "No image to scan QR on")
            return
        }
        handleQrBitmap(bmp, t("结果图片", "結果圖片", "result image"))
    }

    fun runClipboardExtract() {
        if (quickBusy) return
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clip = cm?.primaryClip
        if (clip == null || clip.itemCount == 0) {
            status = t("剪贴板是空的", "剪貼簿是空的", "Clipboard is empty")
            return
        }
        val item = clip.getItemAt(0)
        val uri = item.uri
        if (uri != null) {
            scope.launch {
                quickBusy = true
                status = t("正在读取剪贴板图片…", "正在讀取剪貼簿圖片…", "Reading clipboard image…")
                try {
                    val bmp = withContext(Dispatchers.Default) {
                        val img = TuyinImages.decodeUri(context, uri, 2048)
                        TuyinImages.imageDataToBitmap(img)
                    }
                    val content = withContext(Dispatchers.Default) { BqbQr.decode(bmp) }
                    if (content != null) {
                        val code = BqbWatermark.best(content)
                        if (code != null) {
                            resultText = null
                            status = t("已从剪贴板二维码识别水印 $code，正在查看…", "已從剪貼簿二維碼識別浮水印 $code，正在查看…", "Found $code in clipboard QR, revealing…")
                            runProbe(code)
                        } else {
                            resultText = t("二维码内容:\n", "二維碼內容:\n", "QR content:\n") + content
                            status = t("二维码里没有识别到水印", "二維碼裡沒有識別到浮水印", "QR has no watermark")
                        }
                    } else {
                        val text = item.coerceToText(context)?.toString()
                        if (!text.isNullOrBlank()) useRecognizedText(text, t("剪贴板", "剪貼簿", "clipboard"))
                        else status = t("剪贴板图片里没有识别到二维码或水印", "剪貼簿圖片裡沒有識別到二維碼或浮水印", "No QR or watermark in clipboard image")
                    }
                } catch (e: Exception) {
                    status = t("读取剪贴板图片失败：", "讀取剪貼簿圖片失敗：", "Failed to read clipboard image: ") + e.message
                } finally {
                    quickBusy = false
                }
            }
            return
        }
        val text = item.coerceToText(context)?.toString()
        useRecognizedText(text, t("剪贴板", "剪貼簿", "clipboard"))
    }

    val pickQr = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch {
            quickBusy = true
            status = t("正在读取二维码图片…", "正在讀取二維碼圖片…", "Reading QR image…")
            try {
                val bmp = withContext(Dispatchers.Default) {
                    val img = TuyinImages.decodeUri(context, uri, 2048)
                    TuyinImages.imageDataToBitmap(img)
                }
                val content = withContext(Dispatchers.Default) { BqbQr.decode(bmp) }
                if (content != null) {
                    val code = BqbWatermark.best(content)
                    if (code != null) {
                        resultText = null
                        status = t("二维码里识别到水印 $code，正在查看…", "二維碼裡識別到浮水印 $code，正在查看…", "QR contains $code, revealing…")
                        runProbe(code)
                    } else {
                        resultText = t("二维码内容:\n", "二維碼內容:\n", "QR content:\n") + content
                        status = t("二维码里没有识别到水印", "二維碼裡沒有識別到浮水印", "QR has no watermark")
                    }
                } else {
                    status = t("图片里没有识别到二维码", "圖片裡沒有識別到二維碼", "No QR code in image")
                }
            } catch (e: Exception) {
                status = t("二维码识别失败：", "二維碼識別失敗：", "QR scan failed: ") + e.message
            } finally {
                quickBusy = false
            }
        }
    }

    // ---------------- 制作（在线上传） ----------------

    fun runUpload() {
        val bytes = pickedBytes
        if (bytes == null) { status = t("请先选择要上传的文件", "請先選擇要上傳的檔案", "Pick a file first"); return }
        scope.launch {
            busy = true
            try {
                status = t("正在上传…", "正在上傳…", "Uploading…")
                val isVideo = pickedMime.startsWith("video/")
                val wm = BqbClient.upload(server, bytes, pickedMime, endpointConfig) { got, total ->
                    progressText = if (total > 0) "${got * 100 / maxOf(total, 1)}%" else "${got / 1024}KB"
                }
                uploadedWm = wm
                status = t("上传成功，水印：", "上傳成功，浮水印：", "Uploaded, watermark: ") + wm
                // 下载固定底图并合成封面
                val baseBytes = BqbClient.download(BqbConstants.FIXED_BASE_IMAGE_URL) { _, _ -> }
                val base = withContext(Dispatchers.Default) { decodeSampled(baseBytes, 600) }
                if (base == null) throw IllegalStateException("底图加载失败")
                val cover = BqbCover.compose(base, wm)
                coverBmp = cover
                BqbClient.registerMinio(
                    endpointConfig.registerUrl,
                    BqbClient.buildMinioUrl(endpointConfig, server, wm, isVideo)
                )
                UnifiedHistory.add(context, "bqb", "upload", cover)
            } catch (e: Exception) {
                status = t("上传失败：", "上傳失敗：", "Upload failed: ") + e.message
            } finally {
                busy = false
                progressText = ""
            }
        }
    }

    fun saveCover() {
        val bmp = coverBmp
        if (bmp == null) { status = t("还没有可保存的封面", "還沒有可保存的封面", "No cover yet"); return }
        scope.launch {
            val name = "bqb_cover_${uploadedWm ?: SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())}.png"
            val ok = withContext(Dispatchers.Default) {
                TuyinImages.saveBitmapToGallery(context, bmp, name, "image/png", 100)
            }
            if (ok) UnifiedHistory.add(context, "bqb", "save", bmp)
            status = if (ok) t("封面已保存到相册", "封面已保存到相冊", "Cover saved to gallery") else t("保存失败", "保存失敗", "Save failed")
        }
    }

    // ---------------- 本地合成（不上传） ----------------

    fun runLocalCompose() {
        val base = localBase
        if (base == null) { status = t("请先选择本地底图", "請先選擇本地底圖", "Pick a local base image"); return }
        val text = localText.trim()
        if (text.isBlank()) { status = t("请输入水印文字", "請輸入浮水印文字", "Enter watermark text"); return }
        scope.launch {
            val cover = withContext(Dispatchers.Default) { BqbCover.compose(base, text) }
            coverBmp = cover
            UnifiedHistory.add(context, "bqb", "local", cover)
            status = t("本地封面已合成（未上传）", "本地封面已合成（未上傳）", "Local cover composed (not uploaded)")
        }
    }

// ---------------- 接口探测 / 手动附着 ----------------

    fun runDetectEndpoints() {
        if (detecting) return
        detecting = true
        endpointMsg = t("正在抓取线上脚本并解析接口…", "正在擷取線上腳本並解析介面…", "Fetching online script and parsing endpoints…")
        healthItems = emptyList()
        scope.launch {
            try {
                val res = BqbEndpointDetector.detect(endpointDraft.normalized())
                val saved = BqbEndpointStore.save(context, res.config)
                endpointConfig = saved
                endpointDraft = saved
                endpointCustom = true
                endpointMsg = if (res.changed.isEmpty()) {
                    t("探测完成：接口已是最新，未发现变化", "探測完成：介面已是最新，未發現變化", "Probe done: endpoints already up to date")
                } else {
                    t("探测完成，已更新：", "探測完成，已更新：", "Probe done, updated: ") + res.changed.joinToString("、")
                }
                healthBusy = true
                healthItems = BqbEndpointDetector.healthCheck(saved)
            } catch (e: Exception) {
                endpointMsg = t("探测失败：", "探測失敗：", "Probe failed: ") + (e.message ?: "未知错误")
            } finally {
                detecting = false
                healthBusy = false
            }
        }
    }

    fun saveDraftEndpoints() {
        val clean = BqbEndpointStore.save(context, endpointDraft)
        endpointConfig = clean
        endpointDraft = clean
        endpointCustom = true
        healthItems = emptyList()
        endpointMsg = t("已保存并立即应用自定义接口", "已儲存並立即套用自訂介面", "Custom endpoints saved and applied")
    }

    fun resetEndpoints() {
        val def = BqbEndpointStore.reset(context)
        endpointConfig = def
        endpointDraft = def
        endpointCustom = false
        healthItems = emptyList()
        endpointMsg = t("已恢复内置默认接口", "已還原內建預設介面", "Built-in endpoints restored")
    }

    fun runHealthCheck() {
        if (healthBusy) return
        healthBusy = true
        healthItems = emptyList()
        endpointMsg = t("正在检测当前已保存接口…", "正在檢測目前儲存的介面…", "Checking saved endpoints…")
        scope.launch {
            try {
                healthItems = BqbEndpointDetector.healthCheck(endpointConfig)
                endpointMsg = t("接口检测完成", "介面檢測完成", "Endpoint check finished")
            } catch (e: Exception) {
                endpointMsg = t("检测失败：", "檢測失敗：", "Check failed: ") + (e.message ?: "未知错误")
            } finally {
                healthBusy = false
            }
        }
    }

    SuiteImmersivePage(
        title = t("表情包混淆", "表情包混淆", "Sticker Obfuscator"),
        onBack = onBack,
        belowBar = {
            FeatureModeBar(
                tabs = listOf(t("解密", "解密", "Reveal"), t("制作", "製作", "Compose"), t("接口", "介面", "API")),
                selected = mode,
                onSelect = { mode = it }
            )
        },
        trailing = {
            SuiteTopAction(
                text = t("历史", "歷史", "History"),
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 14.dp),
                onClick = onOpenHistory,
            )
        }
    ) {
        FeatureColumn(scrollState = scrollState, topExtra = FeatureUi.ModeBarHeight) {
            FeatureHero(
                headline = when (mode) {
                    0 -> t("用水印找回隐藏的封面", "用水印找回隱藏的封面", "Recover the hidden sticker by watermark")
                    1 -> t("上传文件，生成专属水印封面", "上傳檔案，生成專屬浮水印封面", "Upload a file and get a watermarked cover")
                    else -> t("接口可自动探测，也可手动附着", "介面可自動探測，也可手動附著", "Probe endpoints or attach your own")
                },
                body = when (mode) {
                    0 -> t(
                        "输入 4 / 5 位大写水印，自动按水印长度探测 bqb-edge、沃丰与欧普节点并拉取原图或视频。",
                        "輸入 4 / 5 位大寫浮水印，自動按長度探測 bqb-edge、沃豐與歐普節點並拉取原圖或影片。",
                        "Enter a 4/5-letter watermark; probes bqb-edge, Wofeng and Opple nodes by length."
                    )
                    1 -> t(
                        "支持沃丰直传（5 位 · 50MB）与表情包中转（4 位 · 5MB），图片 / 视频均可；也可完全离线选底图合成封面。",
                        "支援沃豐直傳（5 位 · 50MB）與表情包中轉（4 位 · 5MB），圖片 / 影片均可；也可完全離線選底圖合成封面。",
                        "Wofeng (5-char, 50MB) and bqb relay (4-char, 5MB) for image/video, plus fully offline cover composition."
                    )
                    else -> t(
                        "线上脚本改版时，点「探测线上接口」自动抓取最新地址；也可以把自己抓到的接口粘贴进来保存，立即生效并长期保留。",
                        "線上腳本改版時，點「探測線上介面」自動擷取最新位址；也可以把自己抓到的介面貼上並儲存，立即生效並長期保留。",
                        "When the site changes, probe the latest script automatically, or paste your own endpoints and save them on device."
                    )
                },
                icon = if (mode == 2) MiuixIcons.Symbol.Refresh else MiuixIcons.Symbol.Smile,
                tint = Color(0xFFEC4899),
                badges = if (mode == 2) {
                    listOf(
                        if (endpointCustom) t("自定义接口", "自訂介面", "Custom") else t("内置接口", "內建介面", "Built-in"),
                        t("本地持久化", "本地持久化", "Saved locally"),
                        t("可恢复默认", "可還原預設", "Resettable")
                    )
                } else {
                    listOf(t("4 / 5 位水印", "4 / 5 位浮水印", "4/5-letter mark"), t("自动探测", "自動探測", "Auto probe"), t("本地合成", "本地合成", "Offline compose"))
                }
            )

            if (mode == 0) {
                FeatureSection(
                    title = t("输入水印", "輸入浮水印", "Watermark"),
                    subtitle = t("4 / 5 位大写字母（4 位表情包 / 5 位沃丰）", "4 / 5 位大寫字母（4 位表情包 / 5 位沃豐）", "4/5 uppercase letters"),
                    icon = MiuixIcons.Symbol.Search
                ) {
                    Column(Modifier.padding(14.dp)) {
                        FeatureTextField(
                            value = wmInput,
                            onValueChange = { v -> wmInput = v.filter { it.isLetterOrDigit() }.uppercase().take(6) },
                            placeholder = t("例如 ABCD 或 ABCDE", "例如 ABCD 或 ABCDE", "e.g. ABCD or ABCDE")
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            t("会自动转为大写，并按 4 位 / 5 位 / 6 位分别探测对应节点。", "會自動轉為大寫，並按 4 位 / 5 位 / 6 位分別探測對應節點。", "Automatically uppercased; probes nodes matching the code length."),
                            style = TextStyle(color = SuSub, fontSize = 11.5.sp, lineHeight = 16.sp)
                        )
                    }
                }

                FeatureSection(
                    title = t("快捷识别", "快捷識別", "Quick detect"),
                    subtitle = t("剪贴板 / 二维码图片", "剪貼簿 / 二維碼圖片", "Clipboard / QR image"),
                    icon = MiuixIcons.Symbol.Scan
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FeatureSecondaryButton(
                                text = t("读取剪贴板", "讀取剪貼簿", "Read clipboard"),
                                icon = MiuixIcons.Symbol.Copy,
                                enabled = !quickBusy && !busy,
                                onClick = { runClipboardExtract() },
                                modifier = Modifier.weight(1f)
                            )
                            FeatureSecondaryButton(
                                text = t("选二维码图片", "選二維碼圖片", "Pick QR image"),
                                icon = MiuixIcons.Symbol.Scan,
                                enabled = !quickBusy && !busy,
                                onClick = {
                                    pickQr.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(9.dp))
                        Text(
                            t("自动从剪贴板文字 / 图片或二维码中提取 4–6 位水印，识别到后立即探测并显示资源，省去手输。", "自動從剪貼簿文字 / 圖片或二維碼中提取 4–6 位浮水印，識別到後立即探測並顯示資源，省去手輸。", "Extracts a 4–6 char watermark from clipboard text/image or a QR photo and reveals the resource immediately."),
                            style = TextStyle(color = SuSub, fontSize = 11.5.sp, lineHeight = 16.sp)
                        )
                    }
                }

                FeatureStatus(
                    if (busy && progressText.isNotBlank()) status + " · " + progressText else status,
                    loading = busy || quickBusy
                )
                FeaturePrimaryButton(
                    text = t("查看文件", "查看檔案", "Reveal file"),
                    icon = MiuixIcons.Symbol.Search,
                    enabled = !busy && !quickBusy,
                    loading = busy,
                    onClick = { runProbe() }
                )

                resultImage?.let { bmp ->
                    FeatureResultCard(
                        title = t("图片结果", "圖片結果", "Image result"),
                        bmp = bmp,
                        subtitle = wmInput.uppercase() + t(" · 点击可全屏查看", " · 點擊可全屏查看", " · tap to view"),
                        badge = t("已命中", "已命中", "Found"),
                        onImageClick = { previewBmp = bmp }
                    ) {
                        FeatureResultActions(
                            primaryText = t("保存图片", "保存圖片", "Save image"),
                            primaryIcon = MiuixIcons.Symbol.Save,
                            onPrimary = { saveResultImage() },
                            secondary = listOf(
                                Triple(t("识别二维码", "識別二維碼", "Scan QR"), MiuixIcons.Symbol.Scan) { runScanQr() },
                                Triple(t("复制链接", "複製連結", "Copy link"), MiuixIcons.Symbol.Copy) {
                                    copyText(originalUrl ?: wmInput)
                                }
                            )
                        )
                    }
                }

                resultVideoUrl?.let { url ->
                    FeatureSection(
                        title = t("视频结果", "影片結果", "Video result"),
                        subtitle = t("直链内嵌播放", "直鏈內嵌播放", "Inline playback"),
                        icon = MiuixIcons.Symbol.Video
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(216.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.Black)
                            ) {
                                VideoViewHost(url)
                            }
                            Spacer(Modifier.height(9.dp))
                            Text(
                                url,
                                style = TextStyle(color = SuSub, fontSize = 11.sp, lineHeight = 15.sp),
                                maxLines = 2
                            )
                            Spacer(Modifier.height(11.dp))
                            FeatureSecondaryButton(
                                text = t("复制视频链接", "複製影片連結", "Copy video link"),
                                icon = MiuixIcons.Symbol.Copy,
                                onClick = { copyText(url) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                resultText?.let { text ->
                    FeatureSection(
                        title = t("识别结果", "識別結果", "Recognition result"),
                        subtitle = t("可复制", "可複製", "Copyable"),
                        icon = MiuixIcons.Symbol.Document
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    t("识别出的内容", "識別出的內容", "Recognized content"),
                                    style = TextStyle(color = SuTitle, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                                    modifier = Modifier.weight(1f)
                                )
                                FeatureMiniAction(
                                    text = t("复制", "複製", "Copy"),
                                    icon = MiuixIcons.Symbol.Copy
                                ) { copyText(text) }
                            }
                            Spacer(Modifier.height(10.dp))
                            FeatureOutputText(text)
                        }
                    }
                }
            } else if (mode == 1) {
                FeatureSection(
                    title = t("上传通道", "上傳通道", "Upload channel"),
                    subtitle = t("在线上传并合成封面", "在上傳並合成封面", "Online upload & compose"),
                    icon = MiuixIcons.Symbol.UploadCloud
                ) {
                    Column(Modifier.padding(14.dp)) {
                        val serverTabs = listOf(
                            t("沃丰直传 · 5 位", "沃豐直傳 · 5 位", "Wofeng · 5"),
                            t("表情包中转 · 4 位", "表情包中轉 · 4 位", "bqb relay · 4")
                        )
                        val serverIds = BqbConstants.PRIMARY_SERVERS
                        FeatureSegmented(
                            options = serverTabs,
                            selected = serverIds.indexOf(server).coerceAtLeast(0),
                            onSelect = { server = serverIds.getOrElse(it) { BqbConstants.SERVER_WOFENG } }
                        )
                        Spacer(Modifier.height(9.dp))
                        Text(
                            t(
                                "沃丰：服务端生成 5 位水印，支持图片 / 视频，上限 50MB；表情包中转：服务端生成 4 位水印，上限 5MB。上传后会自动向备用节点复制同一水印。",
                                "沃豐：伺服器產生 5 位浮水印，支援圖片 / 影片，上限 50MB；表情包中轉：伺服器產生 4 位浮水印，上限 5MB。上傳後會自動向備用節點複製同一浮水印。",
                                "Wofeng: server issues a 5-letter code, image/video up to 50MB. bqb relay: 4-letter code, up to 5MB. Uploads replicate to backup nodes automatically."
                            ),
                            style = TextStyle(color = SuSub, fontSize = 11.5.sp, lineHeight = 16.sp)
                        )
                        Spacer(Modifier.height(9.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (endpointCustom) t("当前使用：自定义接口", "目前使用：自訂介面", "Using: custom endpoints")
                                else t("当前使用：内置接口", "目前使用：內建介面", "Using: built-in endpoints"),
                                style = TextStyle(color = SuSub, fontSize = 11.5.sp),
                                modifier = Modifier.weight(1f)
                            )
                            FeatureMiniAction(
                                text = t("接口设置", "介面設定", "Endpoints"),
                                icon = MiuixIcons.Symbol.Refresh
                            ) { mode = 2 }
                        }
                    }
                }

                FeatureStage(
                    label = t("待上传文件", "待上傳檔案", "File to upload"),
                    bmp = pickedBmp,
                    placeholderTitle = t("选择要上传的图片或视频", "選擇要上傳的圖片或影片", "Choose an image or video to upload"),
                    placeholderHint = t("支持图片与视频，文件仅用于生成水印封面", "支援圖片與影片，檔案僅用於產生浮水印封面", "Images and videos; used only for the watermark cover"),
                    onPick = { pickFile.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                    accent = Color(0xFFEC4899),
                    required = true,
                    onClear = { pickedBytes = null; pickedBmp = null; status = "" }
                )

                FeatureStatus(
                    if (busy && progressText.isNotBlank()) status + " · " + progressText else status,
                    loading = busy
                )
                FeaturePrimaryButton(
                    text = t("上传并合成封面", "上傳並合成封面", "Upload & compose cover"),
                    icon = MiuixIcons.Symbol.UploadCloud,
                    enabled = !busy && pickedBytes != null,
                    loading = busy,
                    onClick = { runUpload() }
                )

                coverBmp?.let { bmp ->
                    val localCover = uploadedWm == null
                    FeatureResultCard(
                        title = if (localCover) t("本地合成结果", "本地合成結果", "Local cover result") else t("封面结果", "封面結果", "Cover result"),
                        bmp = bmp,
                        subtitle = if (localCover) t("未上传 · 仅在本机合成", "未上傳 · 僅在本機合成", "Not uploaded · on-device only")
                        else t("水印：", "浮水印：", "Watermark: ") + (uploadedWm ?: ""),
                        badge = t("已合成", "已合成", "Composed"),
                        onImageClick = { previewBmp = bmp }
                    ) {
                        FeatureResultActions(
                            primaryText = t("保存封面到相册", "保存封面到相冊", "Save cover"),
                            primaryIcon = MiuixIcons.Symbol.Save,
                            onPrimary = { saveCover() },
                            secondary = emptyList()
                        )
                    }
                }

                FeatureStage(
                    label = t("本地底图", "本地底圖", "Local base image"),
                    bmp = localBase,
                    placeholderTitle = t("选择一张本地底图", "選擇一張本地底圖", "Choose a local base image"),
                    placeholderHint = t("作为封面背景，仅在设备内合成，不上传", "作為封面背景，僅在裝置內合成，不上傳", "Background only; kept on-device, never uploaded"),
                    onPick = { pickLocalBase.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    accent = Color(0xFFEC4899),
                    onClear = { localBase = null }
                )

                FeatureSection(
                    title = t("本地合成（不上传）", "本地合成（不上傳）", "Local compose (offline)"),
                    subtitle = t("仅在设备内完成", "僅在裝置內完成", "On-device only"),
                    icon = MiuixIcons.Symbol.MagicClone
                ) {
                    Column(Modifier.padding(14.dp)) {
                        FeatureTextField(
                            value = localText,
                            onValueChange = { localText = it },
                            placeholder = t("水印文字", "浮水印文字", "Watermark text")
                        )
                        Spacer(Modifier.height(11.dp))
                        FeatureSecondaryButton(
                            text = t("本地合成封面", "本地合成封面", "Compose locally"),
                            icon = MiuixIcons.Symbol.MagicClone,
                            onClick = { runLocalCompose() },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            } else {
                FeatureSection(
                    title = t("自动探测线上接口", "自動探測線上介面", "Probe online endpoints"),
                    subtitle = t("抓取 bqb.js 并解析最新地址", "擷取 bqb.js 並解析最新位址", "Fetch bqb.js and parse current URLs"),
                    icon = MiuixIcons.Symbol.Refresh
                ) {
                    Column(Modifier.padding(14.dp)) {
                        EndpointField(
                            label = t("探测入口，例如 https://bqb.qdqqd.com/", "探測入口，例如 https://bqb.qdqqd.com/", "Probe page URL"),
                            value = endpointDraft.probePageUrl,
                            onChange = { endpointDraft = endpointDraft.copy(probePageUrl = it) }
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            t(
                                "会下载页面引用的 bqb.js，解开混淆后提取中转地址、沃丰凭证、CDN 前缀与解密候选模板；成功后自动保存并检测连通性。",
                                "會下載頁面引用的 bqb.js，解開混淆後擷取中轉位址、沃豐憑證、CDN 前綴與解密候選範本；成功後自動儲存並檢測連線。",
                                "Fetches bqb.js, deobfuscates it, extracts relay/policy/CDN/candidate templates, then saves and health-checks."
                            ),
                            style = TextStyle(color = SuSub, fontSize = 11.5.sp, lineHeight = 16.sp)
                        )
                        Spacer(Modifier.height(11.dp))
                        FeaturePrimaryButton(
                            text = t("探测线上接口并应用", "探測線上介面並套用", "Probe & apply online endpoints"),
                            icon = MiuixIcons.Symbol.Refresh,
                            enabled = !detecting && !busy,
                            loading = detecting,
                            onClick = { runDetectEndpoints() }
                        )
                    }
                }

                FeatureSection(
                    title = t("手动附着接口", "手動附著介面", "Attach custom endpoints"),
                    subtitle = t("粘贴自己的接口，保存后立即生效", "貼上自己的介面，儲存後立即生效", "Paste your own endpoints; applied on save"),
                    icon = MiuixIcons.Symbol.Info
                ) {
                    Column(Modifier.padding(14.dp)) {
                        EndpointField(
                            t("表情包中转地址（4 位）", "表情包中轉位址（4 位）", "bqb relay URL"),
                            endpointDraft.relayUrl
                        ) { endpointDraft = endpointDraft.copy(relayUrl = it) }
                        Spacer(Modifier.height(8.dp))
                        EndpointField(
                            t("沃丰凭证地址（5 位）", "沃豐憑證位址（5 位）", "Wofeng policy URL"),
                            endpointDraft.wofengPolicyUrl
                        ) { endpointDraft = endpointDraft.copy(wofengPolicyUrl = it) }
                        Spacer(Modifier.height(8.dp))
                        EndpointField(
                            t("沃丰 CDN 前缀", "沃豐 CDN 前綴", "Wofeng CDN base"),
                            endpointDraft.wofengCdnBase
                        ) { endpointDraft = endpointDraft.copy(wofengCdnBase = it) }
                        Spacer(Modifier.height(8.dp))
                        EndpointField(
                            t("表情包 CDN 前缀", "表情包 CDN 前綴", "bqb CDN base"),
                            endpointDraft.bqbEdgeBase
                        ) { endpointDraft = endpointDraft.copy(bqbEdgeBase = it) }
                        Spacer(Modifier.height(8.dp))
                        EndpointField(
                            t("索引查询前缀（含 ?watermark=）", "索引查詢前綴（含 ?watermark=）", "Index query prefix"),
                            endpointDraft.urlGetPrefix
                        ) { endpointDraft = endpointDraft.copy(urlGetPrefix = it) }
                        Spacer(Modifier.height(8.dp))
                        EndpointField(
                            t("上报登记地址", "上報登記位址", "Register URL"),
                            endpointDraft.registerUrl
                        ) { endpointDraft = endpointDraft.copy(registerUrl = it) }
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                t("解密候选模板（每行一个，{wm} 为水印）", "解密候選範本（每行一個，{wm} 為浮水印）", "Candidate templates (one per line, {wm} = watermark)"),
                                style = TextStyle(color = SuTitle, fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                                modifier = Modifier.weight(1f)
                            )
                            FeatureMiniAction(
                                text = t("重建模板", "重建範本", "Rebuild"),
                                icon = MiuixIcons.Symbol.Refresh
                            ) {
                                val c = endpointDraft.copy(
                                    template4 = BqbEndpointConfig.defaultTemplate4(
                                        endpointDraft.bqbEdgeBase.trim().trimEnd('/'),
                                        endpointDraft.wofengCdnBase.trim().trimEnd('/'),
                                        endpointDraft.urlGetPrefix.trim()
                                    ),
                                    template5 = BqbEndpointConfig.defaultTemplate5(
                                        endpointDraft.wofengCdnBase.trim().trimEnd('/'),
                                        endpointDraft.urlGetPrefix.trim()
                                    ),
                                    template6 = BqbEndpointConfig.defaultTemplate6(
                                        endpointDraft.wofengCdnBase.trim().trimEnd('/'),
                                        endpointDraft.urlGetPrefix.trim()
                                    )
                                )
                                endpointDraft = c
                                endpointMsg = t("已按当前地址重建 4 / 5 / 6 位候选模板，记得点保存", "已依目前位址重建 4 / 5 / 6 位候選範本，記得點儲存", "Default candidates rebuilt from current URLs — save to apply")
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        EndpointField(
                            t("4 位水印候选（默认 bqb-edge → 沃丰 → 索引）", "4 位浮水印候選（預設 bqb-edge → 沃豐 → 索引）", "4-char candidates"),
                            endpointDraft.template4.joinToString("\n"),
                            multiline = true
                        ) { endpointDraft = endpointDraft.copy(template4 = it.lines()) }
                        Spacer(Modifier.height(8.dp))
                        EndpointField(
                            t("5 位水印候选（默认 沃丰 → 索引）", "5 位浮水印候選（預設 沃豐 → 索引）", "5-char candidates"),
                            endpointDraft.template5.joinToString("\n"),
                            multiline = true
                        ) { endpointDraft = endpointDraft.copy(template5 = it.lines()) }
                        Spacer(Modifier.height(8.dp))
                        EndpointField(
                            t("6 位水印候选（默认 索引 → 沃丰）", "6 位浮水印候選（預設 索引 → 沃豐）", "6-char candidates"),
                            endpointDraft.template6.joinToString("\n"),
                            multiline = true
                        ) { endpointDraft = endpointDraft.copy(template6 = it.lines()) }

                        Spacer(Modifier.height(10.dp))
                        FeatureSecondaryButton(
                            text = if (showAdvancedEndpoints) t("收起高级备用节点", "收起進階備用節點", "Hide advanced nodes")
                            else t("展开高级备用节点（欧普 / 共轨）", "展開進階備用節點（歐普 / 共軌）", "Show advanced nodes"),
                            icon = MiuixIcons.Symbol.Info,
                            onClick = { showAdvancedEndpoints = !showAdvancedEndpoints },
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (showAdvancedEndpoints) {
                            Spacer(Modifier.height(8.dp))
                            EndpointField(
                                t("欧普上传地址", "歐普上傳位址", "Opple upload URL"),
                                endpointDraft.xixiUploadUrl
                            ) { endpointDraft = endpointDraft.copy(xixiUploadUrl = it) }
                            Spacer(Modifier.height(8.dp))
                            EndpointField(
                                t("欧普资源域名", "歐普資源網域", "Opple base URL"),
                                endpointDraft.xixiBase
                            ) { endpointDraft = endpointDraft.copy(xixiBase = it) }
                            Spacer(Modifier.height(8.dp))
                            EndpointField(
                                t("URL 索引登记地址", "URL 索引登記位址", "URL index store"),
                                endpointDraft.urlStore
                            ) { endpointDraft = endpointDraft.copy(urlStore = it) }
                            Spacer(Modifier.height(8.dp))
                            EndpointField(
                                t("共轨 token 地址", "共軌 token 位址", "Gongui token URL"),
                                endpointDraft.gonguiTokenUrl
                            ) { endpointDraft = endpointDraft.copy(gonguiTokenUrl = it) }
                            Spacer(Modifier.height(8.dp))
                            EndpointField(
                                t("共轨上传地址", "共軌上傳位址", "Gongui upload URL"),
                                endpointDraft.gonguiUploadUrl
                            ) { endpointDraft = endpointDraft.copy(gonguiUploadUrl = it) }
                            Spacer(Modifier.height(8.dp))
                            EndpointField(
                                t("共轨资源域名", "共軌資源網域", "Gongui base URL"),
                                endpointDraft.gonguiBase
                            ) { endpointDraft = endpointDraft.copy(gonguiBase = it) }
                        }

                        Spacer(Modifier.height(11.dp))
                        FeaturePrimaryButton(
                            text = t("保存并立即应用", "儲存並立即套用", "Save & apply"),
                            icon = MiuixIcons.Symbol.Save,
                            enabled = !busy,
                            onClick = { saveDraftEndpoints() }
                        )
                        Spacer(Modifier.height(8.dp))
                        FeatureSecondaryButton(
                            text = t("恢复内置默认接口", "還原內建預設介面", "Restore built-in endpoints"),
                            icon = MiuixIcons.Symbol.Refresh,
                            onClick = { resetEndpoints() },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                FeatureSection(
                    title = t("当前接口检测", "目前介面檢測", "Check current endpoints"),
                    subtitle = t("测试已保存配置的连通性", "測試已儲存設定的連線", "Test saved config connectivity"),
                    icon = MiuixIcons.Symbol.Search
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text(
                            if (endpointCustom) t("当前配置：自定义接口（检测的是已保存版本，不是上面的草稿）", "目前設定：自訂介面（檢測的是已儲存版本，不是上面的草稿）", "Current: custom endpoints (checks saved config, not the draft)")
                            else t("当前配置：内置默认接口", "目前設定：內建預設介面", "Current: built-in defaults"),
                            style = TextStyle(color = SuSub, fontSize = 11.5.sp, lineHeight = 16.sp)
                        )
                        Spacer(Modifier.height(10.dp))
                        FeatureSecondaryButton(
                            text = t("测试当前接口", "測試目前介面", "Test current endpoints"),
                            icon = MiuixIcons.Symbol.Refresh,
                            onClick = { runHealthCheck() },
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (healthItems.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            healthItems.forEach { item ->
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        if (item.ok) "✓" else "✗",
                                        style = TextStyle(
                                            color = if (item.ok) MiuixTheme.colorScheme.primary else SuWarn,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        item.name,
                                        style = TextStyle(color = SuTitle, fontSize = 13.sp),
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        item.detail,
                                        style = TextStyle(color = SuSub, fontSize = 11.5.sp)
                                    )
                                }
                            }
                        }
                    }
                }

                FeatureStatus(endpointMsg, loading = detecting || healthBusy)
            }

            FeatureSecondaryButton(
                text = t("进入匿名聊天区", "進入匿名聊天區", "Open anonymous chat"),
                icon = MiuixIcons.Symbol.Messages,
                onClick = onOpenChat,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
    SuiteImageViewer(bmp = previewBmp, onDismiss = { previewBmp = null })
}

@Composable
private fun EndpointField(
    label: String,
    value: String,
    multiline: Boolean = false,
    onChange: (String) -> Unit
) {
    FeatureTextField(
        value = value,
        onValueChange = onChange,
        placeholder = label,
        singleLine = !multiline,
        minHeight = if (multiline) 112.dp else 48.dp,
        textSize = if (multiline) 12 else 13
    )
}

/** VideoView 内嵌宿主：直链播放，加载失败由上层提供复制链接兜底；URL 不变时不重复加载。 */
@Composable
private fun VideoViewHost(url: String) {
    val lastUrl = remember { mutableStateOf<String?>(null) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { ctx ->
                VideoView(ctx).apply {
                    setMediaController(android.widget.MediaController(ctx))
                }
            },
            update = { vv ->
                if (lastUrl.value != url) {
                    lastUrl.value = url
                    vv.setVideoURI(Uri.parse(url))
                    vv.start()
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

/** 按长边上限采样解码字节数组，避免超大图 OOM；失败返回 null。 */
private fun decodeSampled(bytes: ByteArray, targetLong: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val srcW = bounds.outWidth
    val srcH = bounds.outHeight
    if (srcW <= 0 || srcH <= 0) return null
    var sample = 1
    val longest = maxOf(srcW, srcH)
    while (longest / (sample * 2) >= targetLong) sample *= 2
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
}
