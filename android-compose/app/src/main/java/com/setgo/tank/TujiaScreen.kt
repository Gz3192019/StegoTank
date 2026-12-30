package com.setgo.tank

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Document
import top.yukonga.miuix.kmp.icon.symbol.Extract
import top.yukonga.miuix.kmp.icon.symbol.Folder
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Lock
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Save
import top.yukonga.miuix.kmp.icon.symbol.Share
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.setgo.tank.core.PasswordVault
import com.setgo.tank.core.TujiaTank
import com.setgo.tank.core.TuyinImages
import com.setgo.tank.core.TujiaWeb
import com.setgo.tank.core.UnifiedHistory
import com.setgo.tank.ui.LocalSuiteTopInset
import com.setgo.tank.ui.SuiteImmersivePage
import com.setgo.tank.ui.SuiteProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val TjTitle get() = SuTitle
private val TjSub get() = SuSub
private val TjAccentFg get() = SuAccentFg
private val TjSegBg get() = SuSegBg
private val TjBlue get() = SuBlue
private val TjGreen get() = SuBlue
private val TjRed get() = SuDanger

/**
 * 图夹（Tujia Pro 兼容）原生页面：完全本地实现嵌入 / 提取，
 * 不再依赖 WebView 与在线网页；格式与 tujiapro.com 前端保持互通。
 */
@Composable
fun TujiaScreen(onBack: () -> Unit, onOpenHistory: () -> Unit = {}, loadPath: String? = null, autoExtract: Boolean = false) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    var mode by remember { mutableStateOf(true) } // true=嵌入 false=提取

    // 嵌入状态
    var coverBytes by remember { mutableStateOf<ByteArray?>(null) }
    var coverBmp by remember { mutableStateOf<Bitmap?>(null) }
    var coverName by remember { mutableStateOf("") }
    var hiddenFiles by remember { mutableStateOf<List<TujiaTank.TujiaFile>>(emptyList()) }
    var password by remember { mutableStateOf("") }
    var password2 by remember { mutableStateOf("") }
    var watermark by remember { mutableStateOf("") }
    var embedWorking by remember { mutableStateOf(false) }
    var embedStatus by remember { mutableStateOf("") }
    var embedIsError by remember { mutableStateOf(false) }
    var resultBmp by remember { mutableStateOf<Bitmap?>(null) }
    var resultPath by remember { mutableStateOf("") }
    var resultUri by remember { mutableStateOf<Uri?>(null) }

    // 提取状态
    var stegoBytes by remember { mutableStateOf<ByteArray?>(null) }
    var stegoBmp by remember { mutableStateOf<Bitmap?>(null) }
    var stegoName by remember { mutableStateOf("") }
    var extractPassword by remember { mutableStateOf("") }
    var extractWorking by remember { mutableStateOf(false) }
    var extractStatus by remember { mutableStateOf("") }
    var extractIsError by remember { mutableStateOf(false) }
    var extracted by remember { mutableStateOf<List<TujiaTank.TujiaFile>>(emptyList()) }
    var expandedIndex by remember { mutableStateOf(-1) }
    var webUrl by remember { mutableStateOf("") }
    var webWorking by remember { mutableStateOf(false) }
    var webStatus by remember { mutableStateOf("") }

    // 打包 / 解包切换后回到页首
    rememberFeatureModeScrollReset(mode, scrollState)

    // 历史记录跳转 / 检测一键去提取 / 分享接图：支持本地路径与 content:// 来源
    LaunchedEffect(loadPath, autoExtract) {
        val p = loadPath
        if (p.isNullOrBlank()) return@LaunchedEffect
        val loaded = runCatching {
            withContext(Dispatchers.IO) {
                val bytes = TuyinImages.readSourceBytes(context, p, MAX_IMAGE_READ.toInt()) ?: return@withContext null
                val bmp = decodeOriented(bytes)
                val name = p.substringAfterLast('/').substringAfterLast(':', "tujia_image").ifBlank { "tujia_image" }
                Triple(bytes, bmp, name)
            }
        }.getOrNull() ?: return@LaunchedEffect
        if (autoExtract) {
            stegoBytes = loaded.first
            stegoBmp = loaded.second
            stegoName = loaded.third
            extracted = emptyList()
            expandedIndex = -1
            mode = false
            extractStatus = t("已载入待提取图片，输入密码（如有）后点提取", "已載入待提取圖片，輸入密碼（如有）後點提取", "Image loaded — enter password if any, then extract")
            extractIsError = false
        } else {
            coverBytes = loaded.first
            coverBmp = loaded.second
            coverName = loaded.third
            resultBmp = null
            resultPath = ""
            resultUri = null
            mode = true
            embedStatus = t("已从历史记录载入封面", "已從歷史記錄載入封面", "Loaded cover from history")
            embedIsError = false
        }
    }

    val pickCover = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val triple = withContext(Dispatchers.IO) {
                        val bytes = context.contentResolver.openInputStream(uri)?.use { readLimited(it, MAX_IMAGE_READ) }
                            ?: error("无法读取封面文件")
                        val bmp = decodeOriented(bytes)
                        val name = queryDisplayName(context, uri)
                        Triple(bytes, bmp, name)
                    }
                    coverBytes = triple.first
                    coverBmp = triple.second
                    coverName = triple.third
                    resultBmp = null
                    resultPath = ""
                    resultUri = null
                    embedStatus = ""
                    embedIsError = false
                } catch (e: Exception) {
                    embedStatus = t("封面读取失败：", "封面讀取失敗：", "Failed to read cover: ") + friendlyMsg(e)
                    embedIsError = true
                }
            }
        }
    }

    val pickHidden = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                embedStatus = t("正在读取文件…", "正在讀取檔案…", "Reading files…")
                embedIsError = false
                try {
                    val result = withContext(Dispatchers.IO) {
                        var failed = 0
                        val list = mutableListOf<TujiaTank.TujiaFile>()
                        for (u in uris) {
                            val parsed = runCatching {
                                val name = queryDisplayName(context, u)
                                val data = context.contentResolver.openInputStream(u)?.use { readLimited(it, TujiaTank.MAX_HIDDEN_BYTES) }
                                    ?: error("无法读取 $name")
                                TujiaTank.TujiaFile(name, data)
                            }.getOrNull()
                            if (parsed == null) failed++ else list += parsed
                        }
                        list to failed
                    }
                    val added = result.first
                    val failed = result.second
                    if (added.isEmpty()) {
                        embedStatus = t("未能读取所选文件（可能超过单文件上限）", "未能讀取所選檔案（可能超過單檔上限）", "Failed to read selected files")
                        embedIsError = true
                    } else if (hiddenFiles.sumOf { it.data.size.toLong() } + added.sumOf { it.data.size.toLong() } > TujiaTank.MAX_HIDDEN_BYTES) {
                        embedStatus = t("文件总大小超过 ", "檔案總大小超過 ", "Total size exceeds ") + (TujiaTank.MAX_HIDDEN_BYTES / 1024 / 1024) + " MB"
                        embedIsError = true
                    } else {
                        hiddenFiles = hiddenFiles + added
                        embedStatus = t("已添加 ", "已加入 ", "Added ") + added.size + t(" 个文件", " 個檔案", " file(s)") +
                            if (failed > 0) t("，${failed} 个读取失败", "，${failed} 個讀取失敗", ", $failed failed") else ""
                        embedIsError = failed > 0
                        resultBmp = null
                        resultPath = ""
                        resultUri = null
                    }
                } catch (e: Exception) {
                    embedStatus = t("读取失败：", "讀取失敗：", "Read failed: ") + friendlyMsg(e)
                    embedIsError = true
                }
            }
        }
    }

    val pickStego = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val triple = withContext(Dispatchers.IO) {
                        val bytes = context.contentResolver.openInputStream(uri)?.use { readLimited(it, MAX_IMAGE_READ) }
                            ?: error("无法读取图片")
                        val bmp = decodeOriented(bytes)
                        Triple(bytes, bmp, queryDisplayName(context, uri))
                    }
                    stegoBytes = triple.first
                    stegoBmp = triple.second
                    stegoName = triple.third
                    extracted = emptyList()
                    expandedIndex = -1
                    extractStatus = ""
                    extractIsError = false
                    webStatus = ""
                } catch (e: Exception) {
                    extractStatus = t("图片读取失败：", "圖片讀取失敗：", "Failed to read image: ") + friendlyMsg(e)
                    extractIsError = true
                }
            }
        }
    }

    fun loadFromWeb() {
        val raw = webUrl.trim()
        if (raw.isBlank()) {
            webStatus = t("请先粘贴图片或网页链接", "請先貼上圖片或網頁連結", "Paste an image or page URL first")
            return
        }
        if (webWorking) return
        webWorking = true
        webStatus = t("正在连接链接…", "正在連線連結…", "Connecting…")
        extractStatus = ""
        extractIsError = false
        extracted = emptyList()
        expandedIndex = -1
        val main = Handler(Looper.getMainLooper())
        scope.launch {
            try {
                val loaded = withContext(Dispatchers.IO) {
                    TujiaWeb.loadImage(raw) { msg -> main.post { webStatus = msg } }
                }
                val bmp = withContext(Dispatchers.IO) { decodeOriented(loaded.bytes) }
                    ?: throw TujiaTank.TujiaException("图片解码失败")
                stegoBytes = loaded.bytes
                stegoBmp = bmp
                stegoName = loaded.name
                val isContainer = TujiaTank.isPng(loaded.bytes) || TujiaTank.isGif(loaded.bytes)
                val via = if (loaded.fromPage) t("已从网页解析原图：", "已從網頁解析原圖：", "Parsed image from page: ")
                else t("已载入网络图片：", "已載入網路圖片：", "Loaded web image: ")
                webStatus = via + loaded.name
                extractStatus = if (isContainer) {
                    t("图片已就绪，输入密码后点击提取", "圖片已就緒，輸入密碼後點擊提取", "Image ready — enter password and extract")
                } else {
                    t("该链接返回的是 JPG / WebP 等有损图片，图夹数据已丢失，请获取 PNG / GIF 原图", "該連結回傳的是 JPG / WebP 等有損圖片，圖夾資料已遺失，請取得 PNG / GIF 原圖", "This link returned a lossy JPG/WebP; Tujia data is gone — use the original PNG/GIF")
                }
                extractIsError = !isContainer
            } catch (e: Exception) {
                webStatus = t("载入失败：", "載入失敗：", "Load failed: ") + friendlyMsg(e)
                extractIsError = true
            } finally {
                webWorking = false
            }
        }
    }

    fun doEmbed() {
        val cover = coverBytes
        if (cover == null) {
            embedStatus = t("请先选择一张封面图片", "請先選擇一張封面圖片", "Pick a cover image first")
            embedIsError = true
            return
        }
        if (hiddenFiles.isEmpty()) {
            embedStatus = t("请先选择要隐藏的文件", "請先選擇要隱藏的檔案", "Pick files to hide first")
            embedIsError = true
            return
        }
        if (password != password2) {
            embedStatus = t("两次输入的密码不一致", "兩次輸入的密碼不一致", "Passwords do not match")
            embedIsError = true
            return
        }
        val totalBytes = hiddenFiles.sumOf { it.data.size.toLong() }
        if (totalBytes > TujiaTank.MAX_HIDDEN_BYTES) {
            embedStatus = t("隐藏文件总大小超过 ", "隱藏檔案總大小超過 ", "Total size exceeds ") + (TujiaTank.MAX_HIDDEN_BYTES / 1024 / 1024) + " MB"
            embedIsError = true
            return
        }
        embedWorking = true
        embedStatus = t("正在处理封面…", "正在處理封面…", "Preparing cover…")
        embedIsError = false
        resultBmp = null
        resultPath = ""
        resultUri = null
        val filesSnapshot = hiddenFiles.toList()
        val pw = password
        val wm = watermark.trim()
        val coverNameSnapshot = coverName
        val main = Handler(Looper.getMainLooper())
        scope.launch {
            try {
                val out = withContext(Dispatchers.IO) {
                    val prepared = if (TujiaTank.isGif(cover)) cover else preparePngCover(cover, wm)
                    val isGif = TujiaTank.isGif(prepared)
                    val embedded = TujiaTank.embed(prepared, filesSnapshot, pw) { stage ->
                        val msg = when (stage) {
                            TujiaTank.Stage.PACK -> t("正在打包文件…", "正在打包檔案…", "Packing files…")
                            TujiaTank.Stage.ENCRYPT -> t("正在加密隐藏数据…", "正在加密隱藏資料…", "Encrypting payload…")
                            TujiaTank.Stage.WRITE -> t("正在写入封面图片…", "正在寫入封面圖片…", "Writing into image…")
                            TujiaTank.Stage.VERIFY -> t("正在自检生成结果…", "正在自檢生成結果…", "Verifying output…")
                        }
                        main.post { embedStatus = msg }
                    }
                    val ext = if (isGif) "gif" else "png"
                    val mime = if (isGif) "image/gif" else "image/png"
                    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    val base = coverNameSnapshot.substringBeforeLast('.').ifBlank { "tujia" }
                        .replace(Regex("[\\\\/:*?\"<>|]"), "_").take(32)
                    val fileName = "tujia_${base}_$stamp.$ext"
                    val saved = saveToDownloads(context, fileName, mime, embedded)
                        ?: throw TujiaTank.TujiaException("保存失败：无法写入存储")
                    val preview = decodeOriented(embedded) ?: BitmapFactory.decodeByteArray(embedded, 0, embedded.size)
                    Triple(embedded, saved, preview)
                }
                resultBmp = out.third
                resultPath = out.second.path
                resultUri = out.second.uri
                out.third?.let { UnifiedHistory.add(context, "tujia", "encode", it) }
                PasswordVault.save(context, pw)
                embedStatus = t("生成成功（已自检），已保存到 ", "生成成功（已自檢），已儲存到 ", "Done & verified, saved to ") + out.second.path
                embedIsError = false
            } catch (e: Exception) {
                embedStatus = t("生成失败：", "生成失敗：", "Failed: ") + friendlyMsg(e)
                embedIsError = true
            } finally {
                embedWorking = false
            }
        }
    }

    fun doExtract() {
        val bytes = stegoBytes
        if (bytes == null) {
            extractStatus = t("请先选择图夹图片", "請先選擇圖夾圖片", "Pick a Tujia image first")
            extractIsError = true
            return
        }
        extractWorking = true
        extractStatus = t("正在解析并解密…", "正在解析並解密…", "Parsing & decrypting…")
        extractIsError = false
        extracted = emptyList()
        expandedIndex = -1
        val pw = extractPassword
        val bmpForHistory = stegoBmp
        scope.launch {
            try {
                val files = withContext(Dispatchers.IO) { TujiaTank.extract(bytes, pw) }
                extracted = files
                PasswordVault.save(context, pw)
                UnifiedHistory.add(context, "tujia", "extract", bmpForHistory)
                extractStatus = t("提取成功，共 ", "提取成功，共 ", "Extracted ") + files.size + t(" 个文件", " 個檔案", " file(s)")
                extractIsError = false
            } catch (e: Exception) {
                extractStatus = t("提取失败：", "提取失敗：", "Extract failed: ") + friendlyMsg(e)
                extractIsError = true
            } finally {
                extractWorking = false
            }
        }
    }

    fun saveAllExtracted() {
        if (extracted.isEmpty()) return
        extractStatus = t("正在保存…", "正在儲存…", "Saving…")
        extractIsError = false
        val snapshot = extracted.toList()
        scope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    var ok = 0
                    var failed = 0
                    var dir = ""
                    for (f in snapshot) {
                        val saved = saveToDownloads(context, f.name, guessMime(f.name), f.data)
                        if (saved == null) { failed++; continue }
                        ok++
                        dir = saved.path.substringBeforeLast('/', saved.path)
                    }
                    Triple(ok, failed, dir)
                }
                if (res.first == 0) {
                    extractStatus = t("保存失败", "儲存失敗", "Save failed")
                    extractIsError = true
                } else {
                    extractStatus = t("已保存 ", "已儲存 ", "Saved ") + res.first + t(" 个文件到 ", " 個檔案到 ", " file(s) to ") + res.third +
                        if (res.second > 0) t("（${res.second} 个失败）", "（${res.second} 個失敗）", " (${res.second} failed)") else ""
                    extractIsError = res.second > 0
                }
            } catch (e: Exception) {
                extractStatus = t("保存失败：", "儲存失敗：", "Save failed: ") + friendlyMsg(e)
                extractIsError = true
            }
        }
    }

    fun saveOne(file: TujiaTank.TujiaFile, shareAfter: Boolean = false) {
        scope.launch {
            try {
                val saved = withContext(Dispatchers.IO) { saveToDownloads(context, file.name, guessMime(file.name), file.data) }
                if (saved != null) {
                    extractStatus = t("已保存：", "已儲存：", "Saved: ") + saved.path
                    extractIsError = false
                    if (shareAfter) shareSaved(context, saved.uri, guessMime(file.name))
                } else {
                    extractStatus = t("保存失败", "儲存失敗", "Save failed")
                    extractIsError = true
                }
            } catch (e: Exception) {
                extractStatus = t("保存失败：", "儲存失敗：", "Save failed: ") + friendlyMsg(e)
                extractIsError = true
            }
        }
    }

SuiteImmersivePage(
        title = t("图夹 Pro", "圖夾 Pro", "Tujia Pro"),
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
                tabs = listOf(t("打包隐藏", "打包隱藏", "Embed"), t("解包提取", "解包提取", "Extract")),
                selected = if (mode) 0 else 1,
                onSelect = { next ->
                    val embed = next == 0
                    if (embed != mode) {
                        mode = embed
                        embedStatus = ""
                        extractStatus = ""
                        webStatus = ""
                    }
                }
            )
        }
    ) {
        FeatureColumn(scrollState = scrollState, topExtra = FeatureUi.ModeBarHeight) {
            FeatureModeContent(mode = mode) { modeNow ->
                val embed = modeNow as Boolean
                FeatureHero(
                    headline = if (embed) t("把任意文件塞进一张图里", "把任意檔案塞進一張圖裡", "Pack any files into one image")
                    else t("从一张图里解包所有隐藏文件", "從一張圖裡解包所有隱藏檔案", "Unpack every hidden file from an image"),
                    body = if (embed) t("多文件打包，可选 AES-256-GCM 加密，再无损嵌进 PNG / GIF 封面；全程本地处理并自动自检。", "多檔案打包，可選 AES-256-GCM 加密，再無損嵌進 PNG / GIF 封面；全程本地處理並自動自檢。", "Bundle files, optionally AES-256-GCM encrypt, embed into PNG/GIF, verified locally.")
                    else t("输入密码即可还原打包文件，支持逐个保存、分享与文本预览；全程本地完成。", "輸入密碼即可還原打包檔案，支援逐個儲存、分享與文字預覽；全程本地完成。", "Restore packed files with a password; save, share or preview text locally."),
                    icon = MiuixIcons.Symbol.Folder,
                    tint = SuBlue,
                    badges = if (embed) listOf(t("多文件打包", "多檔案打包", "Multi-file"), t("AES-256-GCM", "AES-256-GCM", "AES-256-GCM"), t("自动自检", "自動自檢", "Self-verified"))
                    else listOf(t("逐个保存", "逐個儲存", "Save one by one"), t("文本预览", "文字預覽", "Text preview"), t("本地解包", "本地解包", "On-device"))
                )

            if (embed) {
                TujiaEmbedPanel(
                    coverBmp = coverBmp,
                    coverName = coverName,
                    coverIsGif = coverBytes?.let { TujiaTank.isGif(it) } == true,
                    hiddenFiles = hiddenFiles,
                    password = password,
                    password2 = password2,
                    watermark = watermark,
                    working = embedWorking,
                    status = embedStatus,
                    isError = embedIsError,
                    resultBmp = resultBmp,
                    resultPath = resultPath,
                    canShareResult = resultUri != null,
                    onPickCover = { pickCover.launch(arrayOf("image/*")) },
                    onPickFiles = { pickHidden.launch(arrayOf("*/*")) },
                    onRemoveFile = { idx ->
                        hiddenFiles = hiddenFiles.filterIndexed { i, _ -> i != idx }
                        resultBmp = null
                        resultPath = ""
                        resultUri = null
                    },
                    onClearFiles = {
                        hiddenFiles = emptyList()
                        resultBmp = null
                        resultPath = ""
                        resultUri = null
                    },
                    onPassword = { password = it },
                    onPassword2 = { password2 = it },
                    onWatermark = { watermark = it },
                    onEmbed = { doEmbed() },
                    onShareResult = { resultUri?.let { shareSaved(context, it, if (coverBytes?.let { b -> TujiaTank.isGif(b) } == true) "image/gif" else "image/png") } }
                )
            } else {
                TujiaExtractPanel(
                    stegoBmp = stegoBmp,
                    stegoName = stegoName,
                    password = extractPassword,
                    working = extractWorking,
                    status = extractStatus,
                    isError = extractIsError,
                    files = extracted,
                    expandedIndex = expandedIndex,
                    webUrl = webUrl,
                    webWorking = webWorking,
                    webStatus = webStatus,
                    onPickStego = { pickStego.launch(arrayOf("image/*")) },
                    onWebUrl = { webUrl = it; if (webStatus.isNotBlank()) webStatus = "" },
                    onLoadWeb = { loadFromWeb() },
                    onPasteClipboard = {
                        runCatching {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val text = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)
                                ?.coerceToText(context)?.toString().orEmpty().trim()
                            if (text.isNotBlank()) {
                                webUrl = text
                                webStatus = t("已粘贴剪贴板链接", "已貼上剪貼簿連結", "Link pasted from clipboard")
                                extractIsError = false
                            } else {
                                webStatus = t("剪贴板里没有文本链接", "剪貼簿裡沒有文字連結", "Clipboard has no text link")
                                extractIsError = true
                            }
                        }.onFailure {
                            webStatus = t("读取剪贴板失败", "讀取剪貼簿失敗", "Clipboard read failed")
                            extractIsError = true
                        }
                    },
                    onPassword = { extractPassword = it },
                    onExtract = { doExtract() },
                    onToggle = { idx -> expandedIndex = if (expandedIndex == idx) -1 else idx },
                    onSaveOne = { saveOne(it, false) },
                    onShareOne = { saveOne(it, true) },
                    onSaveAll = { saveAllExtracted() },
                    onCopyText = { text ->
                        runCatching {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("图夹文本", text))
                            extractStatus = t("已复制文本到剪贴板", "已複製文字到剪貼簿", "Copied text")
                            extractIsError = false
                        }
                    }
                )
            }
            }
        }
    }
}

/* ================= 新版 miuix 嵌入面板 ================= */

@Composable
private fun TujiaEmbedPanel(
    coverBmp: Bitmap?,
    coverName: String,
    coverIsGif: Boolean,
    hiddenFiles: List<TujiaTank.TujiaFile>,
    password: String,
    password2: String,
    watermark: String,
    working: Boolean,
    status: String,
    isError: Boolean,
    resultBmp: Bitmap?,
    resultPath: String,
    canShareResult: Boolean,
    onPickCover: () -> Unit,
    onPickFiles: () -> Unit,
    onRemoveFile: (Int) -> Unit,
    onClearFiles: () -> Unit,
    onPassword: (String) -> Unit,
    onPassword2: (String) -> Unit,
    onWatermark: (String) -> Unit,
    onEmbed: () -> Unit,
    onShareResult: () -> Unit
) {
    val tint = SuBlue
    FeatureStage(
        label = t("封面图片", "封面圖片", "Cover image"),
        bmp = coverBmp,
        placeholderTitle = t("选择一张 PNG / GIF 封面", "選擇一張 PNG / GIF 封面", "Choose a PNG / GIF cover"),
        placeholderHint = if (coverName.isBlank()) t("PNG / GIF 无损嵌入；JPG 等会先转为 PNG 并校正方向", "PNG / GIF 無損嵌入；JPG 等會先轉為 PNG 並校正方向", "PNG/GIF lossless; JPG is converted to PNG with EXIF fixed")
        else coverName,
        onPick = onPickCover,
        accent = SuBlue,
        required = true,
        ratio = 16f / 10f
    )

    val totalSize = hiddenFiles.sumOf { it.data.size.toLong() }
    FeatureSection(
        title = t("隐藏文件", "隱藏檔案", "Hidden files"),
        subtitle = if (hiddenFiles.isEmpty()) t("任意类型 · 可多选", "任意類型 · 可多選", "Any type · multi-select")
        else "${hiddenFiles.size} ${t("个", "個", "files")} · ${formatBytes(totalSize)}",
        icon = MiuixIcons.Symbol.Folder
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        t("添加要隐藏的文件", "加入要隱藏的檔案", "Add files to hide"),
                        style = TextStyle(color = SuTitle, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        t("单个或总大小上限 ", "單個或總大小上限 ", "Per-file/total limit ") + (TujiaTank.MAX_HIDDEN_BYTES / 1024 / 1024) + " MB",
                        style = TextStyle(color = SuSub, fontSize = 11.5.sp)
                    )
                }
                FeatureMiniAction(
                    text = t("添加", "加入", "Add"),
                    icon = MiuixIcons.Symbol.Add,
                    tint = tint,
                    onClick = onPickFiles
                )
            }
            if (hiddenFiles.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                hiddenFiles.forEachIndexed { idx, f ->
                    if (idx > 0) FeatureDivider(inset = 0.dp)
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FeatureIconTile(MiuixIcons.Symbol.Document, tint, 34.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                f.name,
                                style = TextStyle(color = SuTitle, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(formatBytes(f.data.size.toLong()), style = TextStyle(color = SuSub, fontSize = 11.sp))
                        }
                        Spacer(Modifier.width(8.dp))
                        FeatureMiniAction(
                            text = t("移除", "移除", "Remove"),
                            icon = MiuixIcons.Symbol.Delete,
                            tint = SuDanger,
                            onClick = { onRemoveFile(idx) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    FeatureMiniAction(
                        text = t("清空列表", "清空列表", "Clear all"),
                        icon = MiuixIcons.Symbol.Delete,
                        tint = SuSub,
                        onClick = onClearFiles
                    )
                }
            }
        }
    }

    FeatureSection(
        title = t("加密与外观", "加密與外觀", "Security & look"),
        subtitle = t("可选 · 仅 PNG 水印", "可選 · 僅 PNG 浮水印", "Optional · PNG watermark"),
        icon = MiuixIcons.Symbol.Lock
    ) {
        Column(Modifier.padding(14.dp)) {
            FeatureTextField(
                value = password,
                onValueChange = onPassword,
                placeholder = t("解压密码…（留空 = 动态混淆）", "解壓密碼…（留空 = 動態混淆）", "Password… (blank = obfuscate)"),
                password = true
            )
            Spacer(Modifier.height(8.dp))
            FeatureRememberedPasswordChip(onUse = { onPassword(it); onPassword2(it) })
            if (password.isNotEmpty()) {
                Spacer(Modifier.height(9.dp))
                FeatureTextField(
                    value = password2,
                    onValueChange = onPassword2,
                    placeholder = t("再次输入确认密码", "再次輸入確認密碼", "Confirm password"),
                    password = true
                )
                if (password2.isNotEmpty() && password != password2) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        t("两次输入的密码不一致", "兩次輸入的密碼不一致", "Passwords do not match"),
                        style = TextStyle(color = SuDanger, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            FeatureTextField(
                value = watermark,
                onValueChange = onWatermark,
                placeholder = t("水印文字（可选，仅 PNG）", "浮水印文字（可選，僅 PNG）", "Watermark (optional, PNG only)"),
                enabled = !coverIsGif
            )
            if (coverIsGif) {
                Spacer(Modifier.height(6.dp))
                Text(
                    t("GIF 封面暂不支持水印，水印仅对 PNG 生效", "GIF 封面暫不支援浮水印，浮水印僅對 PNG 生效", "GIF covers don't support watermarks; PNG only"),
                    style = TextStyle(color = SuSub, fontSize = 11.5.sp)
                )
            }
            Spacer(Modifier.height(11.dp))
            FeatureNote(
                text = t("填写密码后使用 AES-256-GCM（图夹 PRO 兼容，PBKDF2 10 万轮）；封面转 PNG 自动校正 EXIF 方向并清除 GPS 等隐私元数据。", "填寫密碼後使用 AES-256-GCM（圖夾 PRO 相容，PBKDF2 10 萬輪）；封面轉 PNG 自動校正 EXIF 方向並清除 GPS 等隱私中繼資料。", "Password enables AES-256-GCM (Tujia PRO compatible, PBKDF2 100k); PNG conversion fixes EXIF and strips GPS."),
                icon = MiuixIcons.Symbol.Lock,
                tint = tint
            )
        }
    }

    if (working) FeatureProgressBar(0.62f)
    FeatureStatus(status, error = isError, loading = working)
    FeaturePrimaryButton(
        text = t("生成图夹并保存", "生成圖夾並儲存", "Embed & save"),
        icon = MiuixIcons.Symbol.Save,
        enabled = !working,
        loading = working,
        onClick = onEmbed
    )

    if (resultBmp != null) {
        FeatureResultCard(
            title = t("生成结果", "生成結果", "Result"),
            bmp = resultBmp,
            subtitle = if (resultPath.isNotBlank()) t("已保存：", "已儲存：", "Saved: ") + resultPath
            else t("已自动自检，可通过文件分享", "已自動自檢，可透過檔案分享", "Verified; ready to share as a file"),
            badge = t("已自检", "已自檢", "Verified")
        ) {
            FeatureResultActions(
                primaryText = t("分享原图文件", "分享原圖檔案", "Share original file"),
                primaryIcon = MiuixIcons.Symbol.Share,
                onPrimary = onShareResult,
                secondary = emptyList(),
                primaryEnabled = canShareResult
            )
        }
        FeatureNote(
            text = t("请用「文件」方式发送原图；微信 / QQ 直接发图会压缩导致数据损坏。", "請用「檔案」方式傳送原圖；微信 / QQ 直接發圖會壓縮導致資料損壞。", "Send as a file; direct image sharing compresses and breaks the payload."),
            icon = MiuixIcons.Symbol.Info
        )
    }
}

/* ================= 新版 miuix 提取面板 ================= */

@Composable
private fun TujiaExtractPanel(
    stegoBmp: Bitmap?,
    stegoName: String,
    password: String,
    working: Boolean,
    status: String,
    isError: Boolean,
    files: List<TujiaTank.TujiaFile>,
    expandedIndex: Int,
    webUrl: String,
    webWorking: Boolean,
    webStatus: String,
    onPickStego: () -> Unit,
    onWebUrl: (String) -> Unit,
    onLoadWeb: () -> Unit,
    onPasteClipboard: () -> Unit,
    onPassword: (String) -> Unit,
    onExtract: () -> Unit,
    onToggle: (Int) -> Unit,
    onSaveOne: (TujiaTank.TujiaFile) -> Unit,
    onShareOne: (TujiaTank.TujiaFile) -> Unit,
    onSaveAll: () -> Unit,
    onCopyText: (String) -> Unit
) {
    val tint = SuBlue
    FeatureStage(
        label = t("图夹图片", "圖夾圖片", "Tujia image"),
        bmp = stegoBmp,
        placeholderTitle = t("选择要解包的图夹图片", "選擇要解包的圖夾圖片", "Choose a Tujia image to unpack"),
        placeholderHint = if (stegoName.isBlank()) t("支持当前图夹 PRO 的 PNG / GIF 图片", "支援目前圖夾 PRO 的 PNG / GIF 圖片", "Supports current Tujia PRO PNG / GIF images")
        else stegoName,
        onPick = onPickStego,
        accent = SuBlue,
        required = true
    )

    FeatureSection(
        title = t("从链接载入", "從連結載入", "Load from link"),
        subtitle = t("图片直链 / 含图网页", "圖片直鏈 / 含圖網頁", "Direct image / web page"),
        icon = MiuixIcons.Symbol.Refresh
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    t("网络原图地址", "網路原圖位址", "Image or page URL"),
                    style = TextStyle(color = SuTitle, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                    modifier = Modifier.weight(1f)
                )
                FeatureMiniAction(
                    text = t("粘贴剪贴板", "貼上剪貼簿", "Paste"),
                    icon = MiuixIcons.Symbol.Copy,
                    tint = tint,
                    onClick = onPasteClipboard
                )
            }
            Spacer(Modifier.height(9.dp))
            FeatureTextField(
                value = webUrl,
                onValueChange = onWebUrl,
                placeholder = t("粘贴 PNG / GIF 直链，或含图的网页链接…", "貼上 PNG / GIF 直鏈，或含圖的網頁連結…", "Paste a PNG/GIF link or a page containing it…"),
                singleLine = false,
                minHeight = 72.dp,
                textSize = 12
            )
            Spacer(Modifier.height(9.dp))
            FeatureSecondaryButton(
                text = t("解析并载入图片", "解析並載入圖片", "Resolve & load image"),
                icon = MiuixIcons.Symbol.Refresh,
                enabled = webUrl.isNotBlank() && !webWorking,
                onClick = onLoadWeb,
                modifier = Modifier.fillMaxWidth()
            )
            if (webStatus.isNotBlank()) {
                Spacer(Modifier.height(9.dp))
                FeatureStatus(webStatus, loading = webWorking)
            }
            Spacer(Modifier.height(9.dp))
            Text(
                t("支持直接粘贴图片直链，或贴吧 / 图床等包含图片的网页；会自动解析 og:image 与页面图片。只接受未压缩的 PNG / GIF 原图。", "支援直接貼上圖片直鏈，或貼吧 / 圖床等包含圖片的網頁；會自動解析 og:image 與頁面圖片。只接受未壓縮的 PNG / GIF 原圖。", "Works with direct image links or pages containing images (og:image / <img>). Only uncompressed PNG/GIF originals can be extracted."),
                style = TextStyle(color = SuSub, fontSize = 11.5.sp, lineHeight = 16.sp)
            )
        }
    }

    FeatureSection(
        title = t("解压密码", "解壓密碼", "Password"),
        subtitle = t("无密码可留空", "無密碼可留空", "Blank if none"),
        icon = MiuixIcons.Symbol.Lock
    ) {
        Column(Modifier.padding(14.dp)) {
            FeatureTextField(
                value = password,
                onValueChange = onPassword,
                placeholder = t("输入密码…（无密码图夹留空）", "輸入密碼…（無密碼圖夾留空）", "Password… (blank if none)"),
                password = true
            )
            Spacer(Modifier.height(8.dp))
            FeatureRememberedPasswordChip(onUse = onPassword)
            Spacer(Modifier.height(10.dp))
            FeatureNote(
                text = t("优先支持当前图夹 PRO 图夹；旧版 DYNAMIC 动态混淆格式暂不兼容。", "優先支援目前圖夾 PRO 圖夾；舊版 DYNAMIC 動態混淆格式暫不相容。", "Supports current Tujia PRO images; legacy DYNAMIC format is not supported."),
                icon = MiuixIcons.Symbol.Info,
                tint = tint
            )
        }
    }

    if (working) FeatureProgressBar(0.55f)
    FeatureStatus(status, error = isError, loading = working)
    FeaturePrimaryButton(
        text = t("提取隐藏文件", "提取隱藏檔案", "Extract hidden files"),
        icon = MiuixIcons.Symbol.Extract,
        enabled = !working,
        loading = working,
        onClick = onExtract
    )

    if (files.isNotEmpty()) {
        val totalSize = files.sumOf { it.data.size.toLong() }
        FeatureResultCard(
            title = t("提取结果", "提取結果", "Extracted files"),
            bmp = null,
            subtitle = "${files.size} ${t("个文件", "個檔案", "files")} · ${formatBytes(totalSize)}",
            badge = t("已完成", "已完成", "Done")
        ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            t("已成功解包", "已成功解包", "Unpacked successfully"),
                            style = TextStyle(color = SuTitle, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            t("点击文件行可展开文本预览", "點擊檔案列可展開文字預覽", "Tap a file to preview text"),
                            style = TextStyle(color = SuSub, fontSize = 11.5.sp)
                        )
                    }
                    FeatureMiniAction(
                        text = t("全部保存", "全部儲存", "Save all"),
                        icon = MiuixIcons.Symbol.Save,
                        tint = tint,
                        onClick = onSaveAll
                    )
                }
                Spacer(Modifier.height(10.dp))
                files.forEachIndexed { idx, f ->
                    if (idx > 0) FeatureDivider(inset = 0.dp)
                    val expanded = expandedIndex == idx
                    val preview = if (expanded) textPreview(f) else null
                    Column(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onToggle(idx) }
                                .padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FeatureIconTile(MiuixIcons.Symbol.Document, tint, 34.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    f.name,
                                    style = TextStyle(color = SuTitle, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    formatBytes(f.data.size.toLong()) + t(" · 点击展开", " · 點擊展開", " · tap to expand"),
                                    style = TextStyle(color = SuSub, fontSize = 11.sp)
                                )
                            }
                        }
                        Spacer(Modifier.height(9.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            FeatureSecondaryButton(
                                text = t("保存", "儲存", "Save"),
                                icon = MiuixIcons.Symbol.Save,
                                onClick = { onSaveOne(f) },
                                modifier = Modifier.weight(1f)
                            )
                            FeatureSecondaryButton(
                                text = t("分享", "分享", "Share"),
                                icon = MiuixIcons.Symbol.Share,
                                onClick = { onShareOne(f) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (expanded) {
                            Spacer(Modifier.height(9.dp))
                            if (preview != null) {
                                FeatureOutputText(preview)
                                Spacer(Modifier.height(7.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    FeatureMiniAction(
                                        text = t("复制文本", "複製文字", "Copy text"),
                                        icon = MiuixIcons.Symbol.Copy,
                                        tint = tint,
                                        onClick = { onCopyText(preview) }
                                    )
                                }
                            } else {
                                Text(
                                    t("二进制文件，暂不支持文本预览，请点击「保存」导出。", "二進位檔案，暫不支援文字預覽，請點擊「儲存」匯出。", "Binary file — no text preview; tap Save to export."),
                                    style = TextStyle(color = SuSub, fontSize = 11.5.sp, lineHeight = 16.sp)
                                )
                            }
                        }
                    }
                }
            }
        }
}

private const val MAX_IMAGE_READ = 128L * 1024 * 1024

data class SavedTujiaFile(val path: String, val uri: Uri)

/** 分块读取并对大小设上限，避免误选超大文件导致 OOM。 */
private fun readLimited(input: InputStream, limit: Long): ByteArray {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(64 * 1024)
    var total = 0L
    while (true) {
        val n = input.read(buf)
        if (n <= 0) break
        total += n
        if (total > limit) throw TujiaTank.TujiaException("文件超过 ${limit / 1024 / 1024} MB 上限")
        out.write(buf, 0, n)
    }
    return out.toByteArray()
}

/** 解码图片并按 EXIF 方向自动旋转，避免竖拍照片被转成 PNG 后方向躺倒。 */
private fun decodeOriented(bytes: ByteArray): Bitmap? {
    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
    val orientation = runCatching {
        ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    if (orientation == ExifInterface.ORIENTATION_NORMAL || orientation == ExifInterface.ORIENTATION_UNDEFINED) return bmp
    val m = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
        ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
        else -> return bmp
    }
    return runCatching {
        val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        if (rotated !== bmp) bmp.recycle()
        rotated
    }.getOrDefault(bmp)
}

/* ================= 工具函数 ================= */

private fun queryDisplayName(context: Context, uri: Uri): String {
    var name = uri.lastPathSegment?.substringAfterLast('/') ?: "file"
    try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val n = c.getString(idx)
                    if (!n.isNullOrBlank()) name = n
                }
            }
        }
    } catch (_: Throwable) {
        // 某些 provider 不支持 query，退回 Uri 末段名
    }
    return name
}

private fun preparePngCover(cover: ByteArray, watermark: String): ByteArray {
    // decodeOriented 已按 EXIF 方向旋转；重新编码为 PNG 时不携带任何 EXIF/GPS 等隐私元数据
    var bmp = decodeOriented(cover)
        ?: throw TujiaTank.TujiaException("无法解码该封面图片")
    if (watermark.isNotBlank()) {
        val mutable = if (bmp.isMutable) bmp else bmp.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(mutable)
        val minSide = minOf(mutable.width, mutable.height).toFloat()
        val textSize = (minSide * 0.055f).coerceAtLeast(18f)
        val margin = (minSide * 0.04f).coerceAtLeast(10f)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.argb(242, 255, 255, 255)
            this.textSize = textSize
            isFakeBoldText = true
        }
        val wmWidth = textPaint.measureText(watermark)
        val padH = textSize * 0.5f
        val padV = textSize * 0.28f
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.argb(115, 0, 0, 0) }
        val left = margin
        val top = margin
        val rectBottom = top + textSize + padV * 2
        val rectRight = (left + wmWidth + padH * 2).coerceAtMost(mutable.width - margin)
        canvas.drawRoundRect(left, top, rectRight, rectBottom, textSize * 0.35f, textSize * 0.35f, bgPaint)
        canvas.drawText(watermark, left + padH, top + padV + textSize * 0.85f, textPaint)
        bmp = mutable
    }
    val out = ByteArrayOutputStream()
    if (!bmp.compress(Bitmap.CompressFormat.PNG, 100, out)) throw TujiaTank.TujiaException("PNG 转换失败")
    return out.toByteArray()
}

/** 写入公共下载目录 Download/图夹，返回展示路径与可分享 Uri；失败落到 App 私有目录（经 FileProvider 分享）。 */
private fun saveToDownloads(context: Context, name: String, mime: String, bytes: ByteArray): SavedTujiaFile? {
    val safe = sanitizeName(name)
    try {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, safe)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/图夹")
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("下载条目创建失败")
        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("无法写入输出流")
        return SavedTujiaFile("Downloads/图夹/$safe", uri)
    } catch (_: Throwable) {
        // fallback below
    }
    return runCatching {
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        val outDir = File(dir, "图夹").apply { mkdirs() }
        val f = File(outDir, safe)
        f.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
        SavedTujiaFile(f.absolutePath, uri)
    }.getOrNull()
}

private fun shareSaved(context: Context, uri: Uri, mime: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("stego", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "分享"))
    }
}

private fun sanitizeName(name: String): String {
    var n = name.trim().ifBlank { "tujia_${System.currentTimeMillis()}" }
    n = n.replace(Regex("[\\\\/:*?\"<>|]"), "_")
    if (n.length > 120) {
        val dot = n.lastIndexOf('.')
        n = if (dot in 1 until n.length - 1) n.substring(0, 96) + n.substring(dot) else n.take(120)
    }
    return n
}

private fun guessMime(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
    "txt", "md", "json", "xml", "csv", "log" -> "text/plain"
    "png" -> "image/png"
    "gif" -> "image/gif"
    "jpg", "jpeg" -> "image/jpeg"
    "webp" -> "image/webp"
    "pdf" -> "application/pdf"
    "zip" -> "application/zip"
    "mp3" -> "audio/mpeg"
    "mp4" -> "video/mp4"
    "apk" -> "application/vnd.android.package-archive"
    else -> "application/octet-stream"
}

private fun formatBytes(n: Long): String = when {
    n >= 1024L * 1024 * 1024 -> String.format(Locale.US, "%.2f GB", n / 1024.0 / 1024 / 1024)
    n >= 1024L * 1024 -> String.format(Locale.US, "%.2f MB", n / 1024.0 / 1024)
    n >= 1024L -> String.format(Locale.US, "%.1f KB", n / 1024.0)
    else -> "$n B"
}

private fun textPreview(f: TujiaTank.TujiaFile): String? {
    if (f.data.isEmpty() || f.data.size > 256 * 1024) return null
    val ext = f.name.substringAfterLast('.', "").lowercase()
    val textLike = ext in setOf("txt", "md", "json", "xml", "csv", "log", "yml", "yaml", "html", "htm", "css", "js", "kt", "java", "py", "ini", "cfg")
    if (!textLike) return null
    val s = runCatching { String(f.data, Charsets.UTF_8) }.getOrNull() ?: return null
    val bad = s.count { it == '\uFFFD' }
    if (bad > s.length / 20) return null
    return if (s.length > 4000) s.take(4000) + "\n…" else s
}

private fun friendlyMsg(e: Throwable): String {
    val m = e.message?.trim().orEmpty()
    return if (m.isNotBlank()) m else e.javaClass.simpleName
}
