package com.setgo.tank

import android.Manifest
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Document
import top.yukonga.miuix.kmp.icon.symbol.Extract
import top.yukonga.miuix.kmp.icon.symbol.Folder
import top.yukonga.miuix.kmp.icon.symbol.Image
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Lock
import top.yukonga.miuix.kmp.icon.symbol.MagicClone
import top.yukonga.miuix.kmp.icon.symbol.Reset
import top.yukonga.miuix.kmp.icon.symbol.Save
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.setgo.tank.core.JpegTank
import com.setgo.tank.core.PasswordVault
import com.setgo.tank.core.TuyinImages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.setgo.tank.ui.SuiteImmersivePage
import com.setgo.tank.ui.LocalSuiteTopInset

/** JPEG 隐写（JSteg）二级页：把文本/文件藏进 JPEG 的 DCT 系数末位，可抵抗再压缩。 */
@Composable
fun JpegScreen(onBack: () -> Unit, onOpenHistory: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    var mode by remember { mutableStateOf(false) } // false=嵌入, true=提取
    var carrierBmp by remember { mutableStateOf<Bitmap?>(null) }
    var textMode by remember { mutableStateOf(com.setgo.tank.core.ModulePrefs.getBoolean("jpeg_text_mode", true)) }
    var textInput by remember { mutableStateOf("") }
    var fileBytes by remember { mutableStateOf<ByteArray?>(null) }
    var fileName by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    // 嵌入 / 提取切换后回到页首
    rememberFeatureModeScrollReset(mode, scrollState)
    var jpegBytes by remember { mutableStateOf<ByteArray?>(null) }
    var previewBmp by remember { mutableStateOf<Bitmap?>(null) }
    var stegoFile by remember { mutableStateOf<ByteArray?>(null) }
    var stegoName by remember { mutableStateOf("") }
    var stegoPreview by remember { mutableStateOf<Bitmap?>(null) }
    var extractedText by remember { mutableStateOf<String?>(null) }
    var extractedBytes by remember { mutableStateOf<ByteArray?>(null) }
    // 容量计算要跑全图 DCT，放到后台线程并缓存，避免在主线程重组时卡顿
    var carrierCap by remember { mutableStateOf(0) }
    LaunchedEffect(carrierBmp) {
        val b = carrierBmp
        carrierCap = if (b == null) 0 else withContext(Dispatchers.Default) {
            runCatching { JpegTank.capacityOf(b) }.getOrDefault(0)
        }
    }

    var pendingSave by remember { mutableStateOf<(() -> Unit)?>(null) }
    val writePermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) pendingSave?.invoke()
    }
    fun requestSave(bytes: ByteArray?, name: String) {
        if (bytes == null) { status = t("还没有可保存的图片", "還沒有可保存的圖片", "Nothing to save yet"); return }
        val doSave: () -> Unit = { scope.launch {
            val ok = withContext(Dispatchers.Default) { TuyinImages.saveBytesToGallery(context, bytes, name, "image/jpeg") }
            if (ok) com.setgo.tank.core.UnifiedHistory.add(context, "jpeg", "save", previewBmp)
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

    val pickCarrier = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch {
            try {
                val data = withContext(Dispatchers.Default) { TuyinImages.decodeUri(context, uri, 2048) }
                carrierBmp = TuyinImages.imageDataToBitmap(data)
            } catch (e: Exception) { status = t("读取载体图失败：", "讀取載體圖失敗：", "Failed to read carrier: ") + e.message }
        }
    }
    val pickJpeg = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            try {
                val bytes = withContext(Dispatchers.Default) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }
                if (bytes != null) {
                    stegoFile = bytes; stegoName = uri.lastPathSegment ?: "image.jpg"
                    stegoPreview = withContext(Dispatchers.Default) {
                        runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
                    }
                }
            } catch (e: Exception) { status = t("读取 JPEG 失败：", "讀取 JPEG 失敗：", "Failed to read JPEG: ") + e.message }
        }
    }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            try {
                val bytes = withContext(Dispatchers.Default) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }
                if (bytes != null) { fileBytes = bytes; fileName = uri.lastPathSegment ?: "file" }
            } catch (e: Exception) { status = t("读取文件失败：", "讀取檔案失敗：", "Failed to read file: ") + e.message }
        }
    }
    val saveFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        if (uri != null) scope.launch {
            val bytes = extractedBytes
            if (bytes == null) { status = t("没有可保存的文件", "沒有可保存的檔案", "Nothing to save"); return@launch }
            val ok = withContext(Dispatchers.Default) {
                runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } }.isSuccess
            }
            status = if (ok) t("文件已保存", "檔案已儲存", "File saved") else t("保存失败", "儲存失敗", "Save failed")
        }
    }

    fun formatSize(n: Int): String = when {
        n >= 1024 * 1024 -> String.format("%.1f MB", n / 1048576f)
        n >= 1024 -> String.format("%.1f KB", n / 1024f)
        else -> "$n B"
    }

    fun runEncode() {
        val c = carrierBmp
        if (c == null) { status = t("请先选择载体图片", "請先選擇載體圖片", "Pick a carrier image first"); return }
        val data = if (textMode) textInput.toByteArray(Charsets.UTF_8) else fileBytes
        if (data == null || data.isEmpty()) { status = t("请先输入文字或选择文件", "請先輸入文字或選擇檔案", "Enter text or pick a file first"); return }
        scope.launch {
            status = t("正在嵌入…", "正在嵌入…", "Encoding…")
            try {
                val bytes = withContext(Dispatchers.Default) {
                    JpegTank.encode(c, if (textMode) JpegTank.TYPE_TEXT else JpegTank.TYPE_FILE, data, password.ifBlank { null })
                }
                jpegBytes = bytes
                PasswordVault.save(context, password)
                previewBmp = withContext(Dispatchers.Default) {
                    runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
                }
                com.setgo.tank.core.UnifiedHistory.add(context, "jpeg", "encode", previewBmp)
                val cap = carrierCap.takeIf { it > 0 } ?: withContext(Dispatchers.Default) { JpegTank.capacityOf(c) }
                status = if (password.isNotBlank()) t("嵌入完成（已加密）· 生成 JPEG ", "嵌入完成（已加密）· 生成 JPEG ", "Done (encrypted) · JPEG ") + formatSize(bytes.size) + t(" / 容量 ", " / 容量 ", " / cap ") + formatSize(cap)
                else t("嵌入完成 · 生成 JPEG ", "嵌入完成 · 生成 JPEG ", "Done · JPEG ") + formatSize(bytes.size) + t(" / 容量 ", " / 容量 ", " / cap ") + formatSize(cap)
            } catch (e: Exception) {
                status = t("嵌入失败：", "嵌入失敗：", "Failed: ") + e.message
            }
        }
    }

    fun runExtract() {
        val s = stegoFile
        if (s == null) { status = t("请先选择 JPEG 文件", "請先選擇 JPEG 檔案", "Pick a JPEG file first"); return }
        scope.launch {
            status = t("正在提取…", "正在提取…", "Decoding…")
            try {
                val r = withContext(Dispatchers.Default) { JpegTank.decode(s, password.ifBlank { null }) }
                PasswordVault.save(context, password)
                com.setgo.tank.core.UnifiedHistory.add(context, "jpeg", "extract", stegoPreview)
                if (r.type == JpegTank.TYPE_TEXT) {
                    extractedText = String(r.data, Charsets.UTF_8)
                    extractedBytes = null
                    status = t("提取完成", "提取完成", "Done")
                } else {
                    extractedBytes = r.data
                    extractedText = null
                    status = t("已提取文件：", "已提取檔案：", "Extracted file: ") + formatSize(r.data.size)
                }
            } catch (e: Exception) {
                val m = e.message ?: ""
                status = when {
                    m.contains("wrong password") -> t("密码错误", "密碼錯誤", "Wrong password")
                    m.contains("password required") -> t("该图已加密，请输入密码", "該圖已加密，請輸入密碼", "This image is encrypted; enter the password")
                    m.contains("not a JSteg JPEG") -> t("这不是 JSteg JPEG 或数据已损坏", "這不是 JSteg JPEG 或資料已損壞", "Not a JSteg JPEG or data corrupted")
                    else -> t("提取失败：", "提取失敗：", "Failed: ") + m
                }
            }
        }
    }

SuiteImmersivePage(
        title = t("JPEG 隐写", "JPEG 隱寫", "JPEG Stegano"),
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
                tabs = listOf(t("嵌入", "嵌入", "Encode"), t("提取", "提取", "Decode")),
                selected = if (mode) 1 else 0,
                onSelect = { next -> if (next != (if (mode) 1 else 0)) { mode = next == 1; status = "" } }
            )
        },
    ) {
        FeatureColumn(scrollState = scrollState, topExtra = FeatureUi.ModeBarHeight) {
            FeatureModeContent(mode = mode) { modeNow ->
                val embed = !(modeNow as Boolean)
                if (embed) {
                    FeatureHero(
                        headline = t("写进 JPEG 频域的暗线", "寫進 JPEG 頻域的暗線", "A hidden thread in JPEG frequency"),
                        body = t("把文字或文件藏进 DCT 系数末位，重新着色也不易丢失；输出仍是标准 JPEG。", "把文字或檔案藏進 DCT 係數末位，重新著色也不易遺失；輸出仍是標準 JPEG。", "Payload lives in LSBs of DCT coefficients; output stays a standard JPEG."),
                        icon = MiuixIcons.Symbol.Image,
                        tint = SuBlue,
                        badges = listOf(
                            t("DCT 系数", "DCT 係數", "DCT coefficients"),
                            t("抗再压缩", "抗再壓縮", "Recompress-resistant"),
                            t("JPEG 输出", "JPEG 輸出", "JPEG output")
                        )
                    )
                } else {
                    FeatureHero(
                        headline = t("从 JPEG 频域里找回暗线", "從 JPEG 頻域裡找回暗線", "Recover the hidden thread from JPEG frequency"),
                        body = t("选一张本工具生成的 JSteg JPEG，用生成时的密码解出文字或文件。", "選一張本工具產生的 JSteg JPEG，用產生時的密碼解出文字或檔案。", "Pick a JSteg JPEG made by this tool and decode it with the same password."),
                        icon = MiuixIcons.Symbol.Image,
                        tint = SuBlue,
                        badges = listOf(
                            t("只认本工具输出", "只認本工具輸出", "This tool only"),
                            t("可选密码", "可選密碼", "Password"),
                            t("端侧运算", "端側運算", "On-device")
                        )
                    )
                }

            if (embed) {
                FeatureStage(
                    label = t("载体图片", "載體圖片", "Carrier image"),
                    bmp = carrierBmp,
                    placeholderTitle = t("选择一张照片作为载体", "選擇一張照片作為載體", "Choose a carrier photo"),
                    placeholderHint = if (carrierCap > 0) t("当前可嵌入约 ", "目前可嵌入約 ", "About ") + formatSize(carrierCap) else t("会先计算 DCT 容量，再决定能否嵌入", "會先計算 DCT 容量，再決定能否嵌入", "DCT capacity is calculated after picking"),
                    onPick = { pickCarrier.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    accent = SuBlue,
                    required = true,
                    onClear = { carrierBmp = null; jpegBytes = null; previewBmp = null; status = "" }
                )

                FeatureSection(
                    title = t("嵌入内容", "嵌入內容", "Payload"),
                    subtitle = t("文本 / 文件任选其一", "文字 / 檔案任選其一", "Text or file"),
                    icon = MiuixIcons.Symbol.Document
                ) {
                    Column(Modifier.padding(14.dp)) {
                        FeatureSegmented(
                            options = listOf(t("文本", "文字", "Text"), t("文件", "檔案", "File")),
                            selected = if (textMode) 0 else 1,
                            onSelect = {
                                textMode = it == 0
                                com.setgo.tank.core.ModulePrefs.setBoolean("jpeg_text_mode", textMode)
                            }
                        )
                        Spacer(Modifier.height(11.dp))
                        if (textMode) {
                            FeatureTextField(
                                value = textInput,
                                onValueChange = { textInput = it },
                                placeholder = t("输入要隐藏的文字…", "輸入要隱藏的文字…", "Type the text to hide…"),
                                singleLine = false,
                                minHeight = 108.dp
                            )
                            Spacer(Modifier.height(7.dp))
                            Text(
                                t("已输入 ", "已輸入 ", "Text: ") + textInput.toByteArray(Charsets.UTF_8).size + t(" 字节", " 字節", " B") +
                                    if (carrierCap > 0) t(" · 容量约 ", " · 容量約 ", " · capacity ") + formatSize(carrierCap) else "",
                                style = TextStyle(color = SuSub, fontSize = 11.5.sp)
                            )
                        } else {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MiuixTheme.colorScheme.surfaceVariant)
                            ) {
                                FeatureFilePickerRow(
                                    title = t("选择一个要隐藏的文件", "選擇一個要隱藏的檔案", "Choose a file to hide"),
                                    selectedName = fileName.takeIf { fileBytes != null },
                                    selectedSize = fileBytes?.let { formatSize(it.size) },
                                    buttonText = t("选择", "選擇", "Choose"),
                                    onClick = { pickFile.launch(arrayOf("application/octet-stream")) }
                                )
                            }
                        }
                    }
                }

                FeatureSection(
                    title = t("加密保护", "加密保護", "Encryption"),
                    subtitle = t("可选 · 端侧加密", "可選 · 端側加密", "Optional · on-device"),
                    icon = MiuixIcons.Symbol.Lock
                ) {
                    Column(Modifier.padding(14.dp)) {
                        FeatureTextField(
                            value = password,
                            onValueChange = { password = it },
                            placeholder = t("设置密码…（留空不加密）", "設定密碼…（留空不加密）", "Set password… (blank = none)"),
                            password = true
                        )
                        Spacer(Modifier.height(8.dp))
                        FeatureRememberedPasswordChip(onUse = { password = it })
                        Spacer(Modifier.height(4.dp))
                        Text(
                            t("写入采用 PBKDF2 + AES-256-GCM，并自动压缩可压缩内容；提取时需输入相同密码。", "寫入採用 PBKDF2 + AES-256-GCM，並自動壓縮可壓縮內容；提取時需輸入相同密碼。", "PBKDF2 + AES-256-GCM with transparent compression; enter the same password to decode."),
                            style = TextStyle(color = SuSub, fontSize = 11.5.sp, lineHeight = 16.sp)
                        )
                    }
                }

                FeatureStatus(status, loading = status.startsWith("正在"))
                FeaturePrimaryButton(
                    text = t("生成 JPEG 隐写图", "生成 JPEG 隱寫圖", "Generate JPEG"),
                    icon = MiuixIcons.Symbol.MagicClone,
                    enabled = carrierBmp != null,
                    loading = status.startsWith("正在"),
                    onClick = { runEncode() }
                )

                if (jpegBytes != null && previewBmp != null) {
                    FeatureResultCard(
                        title = t("嵌入结果", "嵌入結果", "Result"),
                        bmp = previewBmp,
                        subtitle = t("标准 JPEG · 可直接分享", "標準 JPEG · 可直接分享", "Standard JPEG · ready to share"),
                        badge = t("已完成", "已完成", "Done")
                    ) {
                        FeatureResultActions(
                            primaryText = t("保存到相册", "保存到相冊", "Save to gallery"),
                            primaryIcon = MiuixIcons.Symbol.Save,
                        onPrimary = { requestSave(jpegBytes, "jpeg_stego.jpg") },
                        onShare = {
                            com.setgo.tank.core.ShareImage.shareBytes(context, jpegBytes, "jpeg_stego.jpg", "image/jpeg") { ok ->
                                status = if (ok) t("已调起系统分享", "已調起系統分享", "Shared via system sheet") else status
                            }
                        },
                            secondary = listOf(
                                Triple(t("重置", "重置", "Reset"), MiuixIcons.Symbol.Reset) {
                                    jpegBytes = null; previewBmp = null; carrierBmp = null; textInput = ""; fileBytes = null; fileName = ""; status = ""
                                }
                            )
                        )
                    }
                    FeatureNote(
                        text = t("转发提示：发送时请选择「原图」或以文件发送，避免二次压缩把频域数据洗掉。", "轉發提示：發送時請選擇「原圖」或以檔案發送，避免二次壓縮把頻域資料洗掉。", "Share tip: send as “Original” or as a file; re-compression may erase the DCT payload."),
                        icon = MiuixIcons.Symbol.Info
                    )
                }
            } else {
                FeatureStage(
                    label = t("JSteg JPEG", "JSteg JPEG", "JSteg JPEG"),
                    bmp = stegoPreview,
                    placeholderTitle = t("选择本工具生成的 JPEG", "選擇本工具生成的 JPEG", "Choose a JSteg JPEG"),
                    placeholderHint = t("必须是本工具生成的 JSteg 文件，普通 JPEG 无法提取", "必須是本工具生成的 JSteg 檔案，普通 JPEG 無法提取", "Must be made by this tool; ordinary JPEGs cannot be decoded"),
                    onPick = { pickJpeg.launch(arrayOf("image/jpeg", "image/jpg")) },
                    accent = SuBlue,
                    required = true,
                    onClear = { stegoFile = null; stegoName = ""; stegoPreview = null; extractedText = null; extractedBytes = null; status = "" }
                )
                if (stegoFile != null) {
                    FeatureNote(
                        text = stegoName + " · " + formatSize(stegoFile!!.size),
                        icon = MiuixIcons.Symbol.Document
                    )
                }

                FeatureSection(
                    title = t("解密密码", "解密密碼", "Password"),
                    subtitle = t("未加密可留空", "未加密可留空", "Blank if unencrypted"),
                    icon = MiuixIcons.Symbol.Lock
                ) {
                    Column(Modifier.padding(14.dp)) {
                        FeatureTextField(
                            value = password,
                            onValueChange = { password = it },
                            placeholder = t("输入密码…（未加密可留空）", "輸入密碼…（未加密可留空）", "Password… (blank if unencrypted)"),
                            password = true
                        )
                        Spacer(Modifier.height(8.dp))
                        FeatureRememberedPasswordChip(onUse = { password = it })
                    }
                }

                FeatureStatus(status, loading = status.startsWith("正在"))
                FeaturePrimaryButton(
                    text = t("提取内容", "提取內容", "Decode payload"),
                    icon = MiuixIcons.Symbol.Extract,
                    enabled = stegoFile != null,
                    loading = status.startsWith("正在"),
                    onClick = { runExtract() }
                )

                if (extractedText != null) {
                    val textValue = extractedText.orEmpty()
                    FeatureResultCard(
                        title = t("提取结果", "提取結果", "Decoded result"),
                        bmp = null,
                        subtitle = t("文本 · ", "文字 · ", "Text · ") + textValue.length + t(" 字", " 字", " chars"),
                        badge = t("已完成", "已完成", "Done")
                    ) {
                        FeatureOutputText(textValue)
                        Spacer(Modifier.height(8.dp))
                        FeatureResultActions(
                            primaryText = t("复制文字", "複製文字", "Copy text"),
                            primaryIcon = MiuixIcons.Symbol.Copy,
                            onPrimary = {
                                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                cm?.setPrimaryClip(android.content.ClipData.newPlainText("tuyin_jpeg_text", textValue))
                                status = t("已复制文字", "已複製文字", "Text copied")
                            },
                            secondary = listOf(
                                Triple(t("重置", "重置", "Reset"), MiuixIcons.Symbol.Reset) {
                                    stegoFile = null; stegoName = ""; stegoPreview = null; extractedText = null; extractedBytes = null; status = ""
                                }
                            )
                        )
                    }
                }
                if (extractedBytes != null) {
                    val bytes = extractedBytes!!
                    FeatureResultCard(
                        title = t("提取的文件", "提取的檔案", "Decoded file"),
                        bmp = null,
                        subtitle = formatSize(bytes.size),
                        badge = t("已完成", "已完成", "Done")
                    ) {
                        FeatureResultActions(
                            primaryText = t("保存文件", "儲存檔案", "Save file"),
                            primaryIcon = MiuixIcons.Symbol.Save,
                            onPrimary = { saveFileLauncher.launch("tuyin_extract.bin") },
                            secondary = listOf(
                                Triple(t("重置", "重置", "Reset"), MiuixIcons.Symbol.Reset) {
                                    stegoFile = null; stegoName = ""; stegoPreview = null; extractedText = null; extractedBytes = null; status = ""
                                }
                            )
                        )
                    }
                }
                if (stegoFile != null && extractedText == null && extractedBytes == null) {
                    FeatureSecondaryButton(
                        text = t("重置", "重置", "Reset"),
                        icon = MiuixIcons.Symbol.Reset,
                        danger = true,
                        onClick = { stegoFile = null; stegoName = ""; stegoPreview = null; extractedText = null; extractedBytes = null; status = "" },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            }
        }
    }
}
