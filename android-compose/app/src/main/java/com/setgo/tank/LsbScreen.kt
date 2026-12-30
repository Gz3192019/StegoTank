package com.setgo.tank

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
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
import top.yukonga.miuix.kmp.icon.symbol.Lock
import top.yukonga.miuix.kmp.icon.symbol.MagicClone
import top.yukonga.miuix.kmp.icon.symbol.Reset
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.Save
import top.yukonga.miuix.kmp.theme.MiuixTheme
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.setgo.tank.core.LsbTank
import com.setgo.tank.core.PasswordVault
import com.setgo.tank.core.TuyinImages
import com.setgo.tank.core.UnifiedHistory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.setgo.tank.ui.SuiteImmersivePage
import com.setgo.tank.ui.LocalSuiteTopInset

/** LSB 隐写二级页：把文本或任意文件藏进 PNG 像素末位（2-bit/通道），可选密码加密。 */
@Composable
fun LsbScreen(onBack: () -> Unit, onOpenHistory: () -> Unit = {}, loadPath: String? = null, autoExtract: Boolean = false) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    var mode by remember { mutableStateOf(false) } // false=嵌入, true=提取
    var carrierBmp by remember { mutableStateOf<Bitmap?>(null) }
    var stegoBmp by remember { mutableStateOf<Bitmap?>(null) }
    var resultBmp by remember { mutableStateOf<Bitmap?>(null) }
    var textMode by remember { mutableStateOf(com.setgo.tank.core.ModulePrefs.getBoolean("lsb_text_mode", true)) } // true=文本, false=文件
    var bits1 by remember { mutableStateOf(com.setgo.tank.core.ModulePrefs.getBoolean("lsb_bits1", false)) } // true=低 1 位（更隐蔽），false=低 2 位（容量优先）
    var textInput by remember { mutableStateOf("") }
    var fileBytes by remember { mutableStateOf<ByteArray?>(null) }
    var fileName by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var extractedText by remember { mutableStateOf<String?>(null) }
    var extractedBytes by remember { mutableStateOf<ByteArray?>(null) }
    var extractedType by remember { mutableIntStateOf(LsbTank.TYPE_TEXT) }
    var traceMode by remember { mutableStateOf(false) }
    var traceBmp by remember { mutableStateOf<Bitmap?>(null) }
    var traceRatio by remember { mutableStateOf(0f) }
    var traceLoading by remember { mutableStateOf(false) }

    // 嵌入 / 提取切换后回到页首（两模式共用滚动位置会从另一模式的半腰着陆）
    rememberFeatureModeScrollReset(mode, scrollState)

    // 历史记录 / 检测跳转 / 分享接图：autoExtract=true 时直接把图片作为待提取图并切到提取模式
    LaunchedEffect(loadPath, autoExtract) {
        val p = loadPath
        if (!p.isNullOrBlank()) {
            try {
                val bmp = withContext(Dispatchers.Default) { TuyinImages.decodeSource(context, p, if (autoExtract) 0 else 2048) }
                if (bmp != null) {
                    if (autoExtract) {
                        mode = true
                        stegoBmp = bmp
                        carrierBmp = null
                        status = t("已载入待提取图片，点下方按钮继续", "已載入待提取圖片，點下方按鈕繼續", "Image loaded — tap the button below to decode")
                    } else {
                        mode = false
                        carrierBmp = bmp
                        status = t("已加载历史图片，可继续嵌入", "已載入歷史圖片，可繼續嵌入", "History image loaded as carrier")
                    }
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
            if (ok) UnifiedHistory.add(context, "lsb", "save", bmp)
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
    val pickStego = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch {
            try {
                val data = withContext(Dispatchers.Default) { TuyinImages.decodeUri(context, uri, 2048) }
                stegoBmp = TuyinImages.imageDataToBitmap(data)
            } catch (e: Exception) { status = t("读取图片失败：", "讀取圖片失敗：", "Failed to read image: ") + e.message }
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
        val pwd = password
        val encrypted = pwd.isNotBlank()
        scope.launch {
            status = t("正在嵌入…", "正在嵌入…", "Encoding…")
            try {
                resultBmp = withContext(Dispatchers.Default) {
                    LsbTank.encode(
                        c,
                        if (textMode) LsbTank.TYPE_TEXT else LsbTank.TYPE_FILE,
                        data,
                        pwd,
                        if (bits1) 1 else 2
                    )
                }
                PasswordVault.save(context, pwd)
                traceMode = false
                traceBmp = null
                UnifiedHistory.add(context, "lsb", "encode", resultBmp)
                val modeLabel = if (bits1) t("低 1 位", "低 1 位", "1-bit") else t("低 2 位", "低 2 位", "2-bit")
                status = if (encrypted) t("嵌入完成（已加密 · ", "嵌入完成（已加密 · ", "Done (encrypted · ") + modeLabel + t("），肉眼几乎看不出差异", "），肉眼幾乎看不出差異", "), visually identical")
                else t("嵌入完成（", "嵌入完成（", "Done (") + modeLabel + t("），肉眼几乎看不出差异", "），肉眼幾乎看不出差異", "), visually identical")
            } catch (e: Exception) {
                val m = e.message ?: ""
                status = if (m.contains("carrier too small")) {
                    t("内容超出图片容量，请换更大的图、缩短内容或改用低 2 位模式", "內容超出圖片容量，請換更大的圖、縮短內容或改用低 2 位模式", "Payload too large — use a bigger image, shorter content, or 2-bit mode")
                } else t("嵌入失败：", "嵌入失敗：", "Failed: ") + m
            }
        }
    }

    fun runExtract() {
        val s = stegoBmp
        if (s == null) { status = t("请先选择 LSB 图片", "請先選擇 LSB 圖片", "Pick the LSB image first"); return }
        scope.launch {
            status = t("正在提取…", "正在提取…", "Decoding…")
            try {
                val r = withContext(Dispatchers.Default) { LsbTank.decode(s, password.ifBlank { null }) }
                PasswordVault.save(context, password)
                UnifiedHistory.add(context, "lsb", "extract", s)
                val modeLabel = if (r.bitsPerChannel == 1) t("低 1 位", "低 1 位", "1-bit") else t("低 2 位", "低 2 位", "2-bit")
                extractedType = r.type
                if (r.type == LsbTank.TYPE_TEXT) {
                    extractedText = String(r.data, Charsets.UTF_8)
                    extractedBytes = null
                    status = t("提取完成 · ", "提取完成 · ", "Done · ") + modeLabel
                } else {
                    extractedBytes = r.data
                    extractedText = null
                    status = t("已提取文件：", "已提取檔案：", "Extracted file: ") + formatSize(r.data.size) + " · " + modeLabel
                }
            } catch (e: Exception) {
                val m = e.message ?: ""
                status = when {
                    m.contains("wrong password") -> t("密码错误", "密碼錯誤", "Wrong password")
                    m.contains("password required") -> t("该图已加密，请输入密码", "該圖已加密，請輸入密碼", "This image is encrypted; enter the password")
                    m.contains("not an LSB image") -> t("这不是 LSB 图或数据已损坏", "這不是 LSB 圖或資料已損壞", "Not an LSB image or data corrupted")
                    else -> t("提取失败：", "提取失敗：", "Failed: ") + m
                }
            }
        }
    }

val bitsPerChannel = if (bits1) 1 else 2
val plainCap = carrierBmp?.let { LsbTank.capacityOf(it.width * it.height, bitsPerChannel) } ?: 0
    // 载荷字节数组按内容记忆化：直接拿 toByteArray() 当下游 key 会因引用每次新建而反复重启后台计算
    val payloadBytes = remember(textMode, textInput, fileBytes) {
        if (textMode) textInput.toByteArray(Charsets.UTF_8) else fileBytes
    }
    var payloadNeed by remember { mutableIntStateOf(0) }
    // 加密容量估算要先跑 GZIP，大文本放主线程会卡输入：防抖 150ms 后挪到后台算
    LaunchedEffect(payloadBytes, password) {
        val pb = payloadBytes
        if (pb == null || pb.isEmpty()) {
            payloadNeed = 0
            return@LaunchedEffect
        }
        val encrypted = password.isNotBlank()
        delay(150)
        payloadNeed = withContext(Dispatchers.Default) {
            runCatching { LsbTank.encodedSizeOf(pb, encrypted) }.getOrDefault(Int.MAX_VALUE)
        }
    }
    val overflow = payloadBytes != null && payloadBytes.isNotEmpty() && payloadNeed > plainCap
    val usageFrac = if (payloadBytes != null && payloadBytes.isNotEmpty() && plainCap > 0) {
        (payloadNeed.toFloat() / plainCap).coerceIn(0f, 1f)
    } else 0f

    SuiteImmersivePage(
        title = t("LSB 隐写", "LSB 隱寫", "LSB Stegano"),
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
                        headline = t("藏在像素末位的隐形信封", "藏在像素末位的隱形信封", "An invisible envelope in the lowest bits"),
                        body = t("把文字或文件写进 PNG 通道低位（1/2 bit 可选），可自动压缩并加密，肉眼几乎看不出差别。", "把文字或檔案寫進 PNG 通道低位（1/2 bit 可選），可自動壓縮並加密，肉眼幾乎看不出差別。", "Hide text or files in PNG low bits (1/2-bit), with transparent compression and encryption."),
                        icon = MiuixIcons.Symbol.Image,
                        tint = SuBlue,
                        badges = listOf(
                            t("PNG 无损", "PNG 無損", "PNG lossless"),
                            t("低 1/2 位可选", "低 1/2 位可選", "1/2-bit"),
                            t("端侧运算", "端側運算", "On-device")
                        )
                    )
                } else {
                    FeatureHero(
                        headline = t("从像素末位取回那封信", "從像素末位取回那封信", "Take the letter back out of the lowest bits"),
                        body = t("选一张本工具生成的 PNG，自动识别 1 / 2 bit 与加密标记，文字或文件原样取回。", "選一張本工具產生的 PNG，自動識別 1 / 2 bit 與加密標記，文字或檔案原樣取回。", "Pick a PNG made by this tool; bit depth and encryption are auto-detected."),
                        icon = MiuixIcons.Symbol.Image,
                        tint = SuBlue,
                        badges = listOf(
                            t("自动识别位深", "自動識別位深", "Auto bit depth"),
                            t("可选密码", "可選密碼", "Password"),
                            t("端侧运算", "端側運算", "On-device")
                        )
                    )
                }

            if (embed) {
                FeatureStage(
                    label = t("载体图片", "載體圖片", "Carrier image"),
                    bmp = carrierBmp,
                    placeholderTitle = t("选择一张 PNG 载体图", "選擇一張 PNG 載體圖", "Choose a PNG carrier"),
                    placeholderHint = t("图片越大，可嵌入的文字与文件容量越高", "圖片越大，可嵌入的文字與檔案容量越高", "Larger images hold more text and files"),
                    onPick = { pickCarrier.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    accent = SuBlue,
                    required = true,
                    onClear = { carrierBmp = null; resultBmp = null; status = "" }
                )

                FeatureSection(
                    title = t("嵌入模式", "嵌入模式", "Embedding mode"),
                    subtitle = t("低 1 位更隐蔽，低 2 位容量翻倍", "低 1 位更隱蔽，低 2 位容量翻倍", "1-bit is stealthier; 2-bit doubles capacity"),
                    icon = MiuixIcons.Symbol.Image
                ) {
                    Column(Modifier.padding(14.dp)) {
                        FeatureSegmented(
                            options = listOf(t("低 2 位 · 容量", "低 2 位 · 容量", "2-bit · Capacity"), t("低 1 位 · 隐蔽", "低 1 位 · 隱蔽", "1-bit · Stealth")),
                            selected = if (bits1) 1 else 0,
                            onSelect = {
                                bits1 = it == 1
                                com.setgo.tank.core.ModulePrefs.setBoolean("lsb_bits1", bits1)
                            }
                        )
                        Spacer(Modifier.height(7.dp))
                        Text(
                            t("低 1 位只在每个通道写 1 bit，痕迹更轻，但可用容量减半；提取时会自动识别两种模式。", "低 1 位只在每個通道寫 1 bit，痕跡更輕，但可用容量減半；提取時會自動識別兩種模式。", "1-bit writes one bit per channel for lighter traces with half the capacity; decoding auto-detects both."),
                            style = TextStyle(color = SuSub, fontSize = 11.5.sp, lineHeight = 16.sp)
                        )
                    }
                }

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
                                com.setgo.tank.core.ModulePrefs.setBoolean("lsb_text_mode", textMode)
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
                                t("已输入 ", "已輸入 ", "Text: ") + textInput.toByteArray(Charsets.UTF_8).size + t(" 字节", " 字節", " B"),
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
                    if (carrierBmp != null) {
                        FeatureDivider()
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    t("容量占用", "容量佔用", "Capacity"),
                                    style = TextStyle(color = SuTitle, fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    formatSize(payloadNeed) + " / " + formatSize(plainCap) +
                                        if (payloadBytes != null && payloadBytes.isNotEmpty()) String.format("  %.0f%%", payloadNeed.toFloat() / plainCap * 100f) else "",
                                    style = TextStyle(color = if (overflow) SuDanger else SuSub, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(MiuixTheme.colorScheme.surfaceVariant)
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(usageFrac)
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (overflow) SuDanger else MiuixTheme.colorScheme.primary)
                                )
                            }
                            if (overflow) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    t("内容超出容量，请换更大的图或缩短内容", "內容超出容量，請換更大的圖或縮短內容", "Too large — use a bigger image or shorter payload"),
                                    style = TextStyle(color = SuDanger, fontSize = 11.5.sp)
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
                        Text(
                            t("写入采用 PBKDF2 + AES-256-GCM，并自动压缩可压缩内容；提取时需输入相同密码。", "寫入採用 PBKDF2 + AES-256-GCM，並自動壓縮可壓縮內容；提取時需輸入相同密碼。", "PBKDF2 + AES-256-GCM with transparent compression; enter the same password to decode."),
                            style = TextStyle(color = SuSub, fontSize = 11.5.sp, lineHeight = 16.sp)
                        )
                    }
                }

                FeatureStatus(status, loading = status.startsWith("正在"))
                FeaturePrimaryButton(
                    text = t("生成 LSB 图片", "生成 LSB 圖片", "Generate LSB image"),
                    icon = MiuixIcons.Symbol.MagicClone,
                    enabled = carrierBmp != null && payloadBytes != null && payloadBytes.isNotEmpty(),
                    loading = status.startsWith("正在"),
                    onClick = { runEncode() }
                )

                if (resultBmp != null) {
                    FeatureResultCard(
                        title = if (traceMode) t("像素痕迹放大", "像素痕跡放大", "Pixel trace map") else t("嵌入结果", "嵌入結果", "Result"),
                        bmp = if (traceMode && traceBmp != null) traceBmp else resultBmp,
                        subtitle = if (traceMode && traceBmp != null)
                            t("深色=未变 · 青/黄/红=差值 1/2/3 · 改动像素 ", "深色=未變 · 青/黃/紅=差值 1/2/3 · 改動像素 ", "Dark=unchanged · cyan/amber/red=diff 1/2/3 · changed ") + "%.2f%%".format(traceRatio * 100f)
                        else t("无损 PNG · 可直接分享", "無損 PNG · 可直接分享", "Lossless PNG · ready to share"),
                        badge = t("已完成", "已完成", "Done")
                    ) {
                        FeatureSecondaryButton(
                            text = when {
                                traceLoading -> t("正在生成痕迹图…", "正在生成痕跡圖…", "Rendering trace…")
                                traceMode -> t("返回隐写图", "返回隱寫圖", "Back to stego image")
                                else -> t("放大查看像素痕迹", "放大查看像素痕跡", "Zoom pixel differences")
                            },
                            icon = MiuixIcons.Symbol.Search,
                            enabled = !traceLoading,
                            onClick = {
                                if (traceMode) { traceMode = false; return@FeatureSecondaryButton }
                                if (traceBmp != null) { traceMode = true; return@FeatureSecondaryButton }
                                traceLoading = true
                                scope.launch {
                                    val (tb, ratio) = withContext(Dispatchers.Default) {
                                        com.setgo.tank.core.LsbDiff.renderTrace(carrierBmp, resultBmp)
                                    }
                                    traceLoading = false
                                    if (tb != null) {
                                        traceBmp = tb
                                        traceRatio = ratio
                                        traceMode = true
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        FeatureResultActions(
                            primaryText = t("保存到相册", "保存到相冊", "Save to gallery"),
                            primaryIcon = MiuixIcons.Symbol.Save,
                            onPrimary = { requestSave(if (traceMode && traceBmp != null) traceBmp else resultBmp, if (traceMode) "lsb_trace.png" else "lsb_embed.png") },
                            onShare = { com.setgo.tank.core.ShareImage.shareBitmap(context, if (traceMode && traceBmp != null) traceBmp else resultBmp, if (traceMode) "lsb_trace.png" else "lsb_embed.png") },
                            secondary = listOf(
                                Triple(t("重置", "重置", "Reset"), MiuixIcons.Symbol.Reset) {
                                    resultBmp = null; carrierBmp = null; textInput = ""; fileBytes = null; fileName = ""; status = ""; traceMode = false; traceBmp = null
                                }
                            )
                        )
                    }
                }
            } else {
                FeatureStage(
                    label = t("LSB 图片", "LSB 圖片", "LSB image"),
                    bmp = stegoBmp,
                    placeholderTitle = t("选择要提取的 LSB 图片", "選擇要提取的 LSB 圖片", "Choose an LSB image to decode"),
                    placeholderHint = t("支持本工具生成的 PNG，或经明文通道转发后的原图", "支援本工具生成的 PNG，或經明文通道轉發後的原圖", "PNG made by this tool, or forwarded unchanged"),
                    onPick = { pickStego.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    accent = SuBlue,
                    required = true,
                    onClear = { stegoBmp = null; extractedText = null; extractedBytes = null; status = "" }
                )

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
                    enabled = stegoBmp != null,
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
                                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("tuyin_lsb_text", textValue))
                                status = t("已复制文字", "已複製文字", "Text copied")
                            },
                            secondary = listOf(
                                Triple(t("重置", "重置", "Reset"), MiuixIcons.Symbol.Reset) {
                                    stegoBmp = null; extractedText = null; extractedBytes = null; status = ""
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
                                    stegoBmp = null; extractedText = null; extractedBytes = null; status = ""
                                }
                            )
                        )
                    }
                }
                if (stegoBmp != null && extractedText == null && extractedBytes == null) {
                    FeatureSecondaryButton(
                        text = t("重置", "重置", "Reset"),
                        icon = MiuixIcons.Symbol.Reset,
                        danger = true,
                        onClick = { stegoBmp = null; extractedText = null; extractedBytes = null; status = "" },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            }
        }
    }
}
