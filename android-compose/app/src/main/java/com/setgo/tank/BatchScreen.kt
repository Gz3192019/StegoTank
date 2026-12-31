package com.setgo.tank

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.setgo.tank.core.JpegTank
import com.setgo.tank.core.LsbTank
import com.setgo.tank.core.PasswordVault
import com.setgo.tank.core.SuiteEngines
import com.setgo.tank.core.TuyinImages
import com.setgo.tank.ui.LocalSuiteTopInset
import com.setgo.tank.ui.SuiteImmersivePage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.CloseSquare
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Document
import top.yukonga.miuix.kmp.icon.symbol.Folder
import top.yukonga.miuix.kmp.icon.symbol.Layers
import top.yukonga.miuix.kmp.icon.symbol.Lock
import top.yukonga.miuix.kmp.icon.symbol.MagicClone
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Save
import top.yukonga.miuix.kmp.icon.symbol.Share
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.ByteArrayOutputStream
import java.io.File

private enum class BatchMode { LSB, JPEG, SCRAMBLE }
private enum class BatchState { WAITING, RUNNING, DONE, FAILED }

private data class BatchTask(
    val id: Long,
    val uri: Uri,
    val name: String,
    val thumb: Bitmap? = null,
    val state: BatchState = BatchState.WAITING,
    val message: String = "",
    val outPath: String? = null,
    val outName: String = "",
    val outMime: String = "image/png",
    val outSize: Int = 0
)

private data class BatchOutput(
    val path: String,
    val name: String,
    val mime: String,
    val size: Int
)

/**
 * 批量处理队列：一次最多选 10 张图，按顺序逐张处理同一份配置。
 * - LSB / JPEG：同一段文字或文件嵌入每一张载体；
 * - 图片混淆：同一算法 + 密钥批量置乱 / 还原；
 * 单张失败不阻断后续；结果先落应用缓存，可一键全部写入相册。
 */
@Composable
fun BatchScreen(onBack: () -> Unit, onOpenHistory: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val accent = Color(0xFF0EA5A4)

    var mode by remember {
        mutableStateOf(
            runCatching {
                BatchMode.valueOf(com.setgo.tank.core.ModulePrefs.getString("batch_mode", BatchMode.LSB.name))
            }.getOrDefault(BatchMode.LSB)
        )
    }
    var tasks by remember { mutableStateOf<List<BatchTask>>(emptyList()) }
    var picking by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var queueJob by remember { mutableStateOf<Job?>(null) }
    var status by remember { mutableStateOf("") }

    // LSB / JPEG 载荷
    var textMode by remember { mutableStateOf(true) }
    var textInput by remember { mutableStateOf("") }
    var fileBytes by remember { mutableStateOf<ByteArray?>(null) }
    var fileName by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var bitMode by remember { mutableStateOf(com.setgo.tank.core.ModulePrefs.getInt("batch_bit_mode", 0)) } // 0 = 低 2 位，1 = 低 1 位

    // 图片混淆
    var algo by remember {
        mutableStateOf(
            runCatching {
                SuiteEngines.ScrambleAlgo.valueOf(
                    com.setgo.tank.core.ModulePrefs.getString("batch_algo", SuiteEngines.ScrambleAlgo.Tomato.name)
                )
            }.getOrDefault(SuiteEngines.ScrambleAlgo.Tomato)
        )
    }
    var scrambleKey by remember { mutableStateOf("1") }
    var scrambleReverse by remember { mutableStateOf(false) }

    val payloadBytes: ByteArray? = if (textMode) {
        if (textInput.isEmpty()) null else textInput.toByteArray(Charsets.UTF_8)
    } else fileBytes

    fun clearOutputs() {
        tasks.forEach { t -> t.outPath?.let { runCatching { File(it).delete() } } }
        tasks = tasks.map {
            it.copy(state = BatchState.WAITING, message = "", outPath = null, outName = "", outSize = 0)
        }
    }

    fun updateTask(id: Long, change: (BatchTask) -> BatchTask) {
        tasks = tasks.map { if (it.id == id) change(it) else it }
    }

    val pickImages = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            scope.launch {
                picking = true
                status = t("正在读取所选图片…", "正在讀取所選圖片…", "Loading selected images…")
                try {
                    clearOutputs()
                    val loaded = withContext(Dispatchers.IO) {
                        uris.take(10).mapIndexed { idx, uri ->
                            val name = queryDisplayName(context, uri) ?: "image_${idx + 1}.png"
                            val thumb = runCatching { TuyinImages.decodeBitmapSampled(context, uri, 256) }.getOrNull()
                            BatchTask(id = System.nanoTime() + idx, uri = uri, name = name, thumb = thumb)
                        }
                    }
                    tasks = loaded
                    status = t("已选择 ", "已選擇 ", "Selected ") + "${loaded.size}/${10}" + t(" 张图片", " 張圖片", " images")
                } catch (e: Exception) {
                    status = t("读取图片失败：", "讀取圖片失敗：", "Failed to load images: ") + batchErrText(e)
                } finally {
                    picking = false
                }
            }
        }
    }

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                status = t("正在读取文件…", "正在讀取檔案…", "Reading file…")
                try {
                    val result = withContext(Dispatchers.IO) {
                        val name = queryDisplayName(context, uri) ?: "payload.bin"
                        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                            val out = ByteArrayOutputStream()
                            val buf = ByteArray(64 * 1024)
                            var total = 0L
                            while (true) {
                                val n = input.read(buf)
                                if (n <= 0) break
                                total += n
                                if (total > 64L * 1024 * 1024) throw IllegalStateException("文件超过 64MB 上限")
                                out.write(buf, 0, n)
                            }
                            out.toByteArray()
                        } ?: throw IllegalStateException("无法打开文件")
                        name to bytes
                    }
                    fileName = result.first
                    fileBytes = result.second
                    status = t("已选择文件：", "已選擇檔案：", "File picked: ") + fileName + " · " + formatBatchSize(result.second.size)
                } catch (e: Exception) {
                    status = t("读取文件失败：", "讀取檔案失敗：", "Failed to read file: ") + batchErrText(e)
                }
            }
        }
    }

    val doneCount = tasks.count { it.state == BatchState.DONE }
    val failCount = tasks.count { it.state == BatchState.FAILED }
    val finishedCount = doneCount + failCount
    val progress = if (tasks.isEmpty()) 0f else finishedCount.toFloat() / tasks.size

    val keyReady = when (algo) {
        SuiteEngines.ScrambleAlgo.PicEncryptRow,
        SuiteEngines.ScrambleAlgo.PicEncryptRowColumn -> scrambleKey.trim().toDoubleOrNull() != null
        else -> !algo.needsKey || scrambleKey.isNotBlank()
    }
    val payloadReady = payloadBytes != null && payloadBytes.isNotEmpty()
    val canRun = tasks.isNotEmpty() && !running && when (mode) {
        BatchMode.LSB, BatchMode.JPEG -> payloadReady
        BatchMode.SCRAMBLE -> keyReady
    }

    fun runQueue() {
        if (running) return
        if (tasks.isEmpty()) {
            status = t("请先选择要处理的图片", "請先選擇要處理的圖片", "Pick images first")
            return
        }
        val runMode = mode
        val runData = payloadBytes
        val runTextMode = textMode
        val runPassword = password
        val runBits1 = bitMode == 1
        val runAlgo = algo
        val runKey = scrambleKey.trim()
        val runReverse = scrambleReverse
        if (runMode != BatchMode.SCRAMBLE) {
            if (runData == null || runData.isEmpty()) {
                status = t("请先输入文字或选择文件", "請先輸入文字或選擇檔案", "Enter text or pick a file first")
                return
            }
        } else if (!keyReady) {
            status = t("请先填写有效的混淆密钥", "請先填寫有效的混淆密鑰", "Enter a valid scramble key")
            return
        }
        clearOutputs()
        val snapshot = tasks
        running = true
        status = t("队列开始，共 ", "佇列開始，共 ", "Queue started · ") + "${snapshot.size}" + t(" 张", " 張", " images")
        queueJob = scope.launch {
            var ok = 0
            var bad = 0
            var firstOutThumb: Bitmap? = null
            val historyAction = when (runMode) {
                BatchMode.LSB, BatchMode.JPEG -> "encode"
                BatchMode.SCRAMBLE -> if (runReverse) "restore" else "scramble"
            }
            try {
                snapshot.forEachIndexed { index, task ->
                    ensureActive()
                    updateTask(task.id) { it.copy(state = BatchState.RUNNING, message = t("处理中…", "處理中…", "Processing…")) }
                    status = t("正在处理 ", "正在處理 ", "Processing ") + "${index + 1}/${snapshot.size}…"
                    try {
                        val out = withContext(Dispatchers.Default) {
                            processOne(
                                context, task, index, runMode, runTextMode, runData, runPassword,
                                runBits1, runAlgo, runKey, runReverse
                            )
                        }
                        val outThumb = withContext(Dispatchers.IO) { TuyinImages.decodeFileScaled(out.path, 256) }
                        updateTask(task.id) {
                            it.copy(
                                state = BatchState.DONE,
                                message = t("完成 · ", "完成 · ", "Done · ") + formatBatchSize(out.size),
                                outPath = out.path,
                                outName = out.name,
                                outMime = out.mime,
                                outSize = out.size,
                                thumb = outThumb ?: it.thumb
                            )
                        }
                        ok++
                        if (firstOutThumb == null) firstOutThumb = outThumb
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        val msg = friendlyBatchError(e)
                        updateTask(task.id) { it.copy(state = BatchState.FAILED, message = msg) }
                        bad++
                    }
                }
                status = if (bad == 0) {
                    t("队列完成：成功 ", "佇列完成：成功 ", "Queue done: ") + "$ok" + t(" 张，可保存到相册", " 張，可儲存到相冊", " images ready to save")
                } else {
                    t("队列完成：成功 ", "佇列完成：成功 ", "Queue done: ") + "$ok" + t(" 张 · 失败 ", " 張 · 失敗 ", " · failed ") + "$bad" + t(" 张", " 張", "")
                }
                if (ok > 0) {
                    runCatching { PasswordVault.save(context, runPassword) }
                    com.setgo.tank.core.UnifiedHistory.add(context, "batch", historyAction, firstOutThumb)
                }
            } catch (e: CancellationException) {
                tasks = tasks.map {
                    if (it.state == BatchState.RUNNING) it.copy(state = BatchState.WAITING, message = t("已取消", "已取消", "Cancelled"))
                    else it
                }
                status = t("已取消队列，已完成的结果会保留", "已取消佇列，已完成的結果會保留", "Queue cancelled; finished results kept")
            } finally {
                running = false
                queueJob = null
            }
        }
    }

    fun saveAll() {
        if (saving || running) return
        val ready = tasks.filter { it.state == BatchState.DONE && it.outPath != null }
        if (ready.isEmpty()) {
            status = t("还没有可保存的结果", "還沒有可儲存的結果", "No finished results yet")
            return
        }
        scope.launch {
            saving = true
            status = t("正在写入相册…", "正在寫入相冊…", "Saving to gallery…")
            val ok = withContext(Dispatchers.IO) {
                var count = 0
                ready.forEach { task ->
                    val path = task.outPath ?: return@forEach
                    val bytes = runCatching { File(path).readBytes() }.getOrNull() ?: return@forEach
                    if (TuyinImages.saveBytesToGallery(context, bytes, task.outName, task.outMime)) count++
                }
                count
            }
            status = t("已保存 ", "已儲存 ", "Saved ") + "$ok/${ready.size}" + t(" 张到相册（Pictures/图隐）", " 張到相冊（Pictures/圖隱）", " to Pictures/图隐")
            if (ok > 0) com.setgo.tank.core.UnifiedHistory.add(context, "batch", "save", ready.firstOrNull()?.thumb)
            saving = false
        }
    }

    SuiteImmersivePage(
        title = t("批量队列", "批次佇列", "Batch Queue"),
        onBack = onBack,
        trailing = {
            SuiteTopAction(
                text = t("历史", "歷史", "History"),
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 14.dp),
                onClick = onOpenHistory
            )
        }
    ) {
        FeatureColumn(scrollState = scrollState) {
            FeatureHero(
                headline = t("一次选一批，按队列逐个处理", "一次選一批，按佇列逐個處理", "Pick a batch, process it in order"),
                body = t("同一份载荷可批量嵌入多张载体，也能批量混淆/还原图片；逐张显示状态，单张失败不影响后续。", "同一份載荷可批量嵌入多張載體，也能批量混淆/還原圖片；逐張顯示狀態，單張失敗不影響後續。", "Embed one payload into many carriers, or scramble/restore a batch. One failure never blocks the rest."),
                icon = MiuixIcons.Symbol.Layers,
                tint = accent,
                badges = listOf(t("最多 10 张", "最多 10 張", "Up to 10"), t("顺序队列", "順序佇列", "Sequential"), t("批量保存", "批次儲存", "Save all"))
            )

            FeatureSection(
                title = t("处理方式", "處理方式", "Operation"),
                subtitle = when (mode) {
                    BatchMode.LSB -> t("LSB 隐写 · 同一载荷嵌入多张图", "LSB 隱寫 · 同一載荷嵌入多張圖", "LSB · embed one payload into many")
                    BatchMode.JPEG -> t("JPEG 隐写 · 生成 DCT 隐写 JPEG", "JPEG 隱寫 · 產生 DCT 隱寫 JPEG", "JPEG · generate DCT stego files")
                    BatchMode.SCRAMBLE -> t("图片混淆 · 批量置乱或还原", "圖片混淆 · 批次置亂或還原", "Scramble · batch scramble or restore")
                },
                icon = MiuixIcons.Symbol.MagicClone
            ) {
                Column(Modifier.padding(14.dp)) {
                    FeatureSegmented(
                        options = listOf(
                            t("LSB 隐写", "LSB 隱寫", "LSB"),
                            t("JPEG 隐写", "JPEG 隱寫", "JPEG"),
                            t("图片混淆", "圖片混淆", "Scramble")
                        ),
                        selected = mode.ordinal,
                        onSelect = { idx ->
                            if (!running && idx != mode.ordinal) {
                                mode = BatchMode.entries[idx]
                                com.setgo.tank.core.ModulePrefs.setString("batch_mode", mode.name)
                                clearOutputs()
                                status = ""
                            }
                        }
                    )
                }
            }

            FeatureSection(
                title = t("图片队列", "圖片佇列", "Image queue"),
                subtitle = if (tasks.isEmpty()) t("最多 10 张", "最多 10 張", "Up to 10 images")
                else t("已选 ", "已選 ", "Selected ") + "${tasks.size}" + t(" 张 · 完成 ", " 張 · 完成 ", " · done ") + doneCount,
                icon = MiuixIcons.Symbol.Folder
            ) {
                Column(Modifier.fillMaxWidth()) {
                    if (tasks.isEmpty()) {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(accent.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Folder),
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                t("还没有选择图片", "還沒有選擇圖片", "No images selected"),
                                style = TextStyle(color = SuTitle, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                t("一次最多选择 10 张，按顺序逐张处理", "一次最多選擇 10 張，按順序逐張處理", "Pick up to 10 images; they run one by one"),
                                style = TextStyle(color = SuSub, fontSize = 11.5.sp)
                            )
                            Spacer(Modifier.height(12.dp))
                            FeatureSecondaryButton(
                                text = t("选择图片", "選擇圖片", "Pick images"),
                                icon = MiuixIcons.Symbol.Folder,
                                enabled = !picking && !running,
                                onClick = {
                                    pickImages.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    } else {
                        tasks.forEachIndexed { index, task ->
                            BatchTaskRow(task = task, index = index)
                            if (index != tasks.lastIndex) FeatureDivider(inset = 14.dp)
                        }
                        FeatureDivider(inset = 14.dp)
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    t("队列进度 ", "佇列進度 ", "Queue progress "),
                                    style = TextStyle(color = SuTitle, fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    "$finishedCount/${tasks.size}" + if (failCount > 0) " · ${t("失败", "失敗", "failed")} $failCount" else "",
                                    style = TextStyle(color = if (failCount > 0) SuDanger else SuSub, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            FeatureProgressBar(progress = progress)
                            Spacer(Modifier.height(11.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FeatureSecondaryButton(
                                    text = t("重新选图", "重新選圖", "Repick"),
                                    icon = MiuixIcons.Symbol.Folder,
                                    enabled = !picking && !running,
                                    onClick = {
                                        pickImages.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                FeatureSecondaryButton(
                                    text = t("清空", "清空", "Clear"),
                                    icon = MiuixIcons.Symbol.Delete,
                                    danger = true,
                                    enabled = !running,
                                    onClick = {
                                        clearOutputs()
                                        tasks = emptyList()
                                        status = ""
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            if (mode == BatchMode.LSB || mode == BatchMode.JPEG) {
                FeatureSection(
                    title = t("嵌入内容", "嵌入內容", "Payload"),
                    subtitle = if (textMode) t("同一段文字写入每张图", "同一段文字寫入每張圖", "Same text for every image")
                    else t("同一个文件写入每张图", "同一個檔案寫入每張圖", "Same file for every image"),
                    icon = MiuixIcons.Symbol.Document
                ) {
                    Column(Modifier.padding(14.dp)) {
                        FeatureSegmented(
                            options = listOf(t("文字", "文字", "Text"), t("文件", "檔案", "File")),
                            selected = if (textMode) 0 else 1,
                            onSelect = { if (!running) textMode = it == 0 }
                        )
                        Spacer(Modifier.height(10.dp))
                        if (textMode) {
                            FeatureTextField(
                                value = textInput,
                                onValueChange = { textInput = it },
                                placeholder = t("输入要批量嵌入的文字…", "輸入要批量嵌入的文字…", "Text to embed into every image…"),
                                singleLine = false,
                                minHeight = 104.dp,
                                enabled = !running,
                                textSize = 13
                            )
                        } else {
                            if (fileBytes != null) {
                                FeatureNote(
                                    text = fileName + " · " + formatBatchSize(fileBytes?.size ?: 0),
                                    icon = MiuixIcons.Symbol.Document,
                                    tint = accent
                                )
                                Spacer(Modifier.height(8.dp))
                            }
                            FeatureSecondaryButton(
                                text = if (fileBytes == null) t("选择要嵌入的文件", "選擇要嵌入的檔案", "Pick payload file")
                                else t("更换文件", "更換檔案", "Change file"),
                                icon = MiuixIcons.Symbol.Folder,
                                enabled = !running,
                                onClick = { pickFile.launch(arrayOf("*/*")) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                if (mode == BatchMode.LSB) {
                    FeatureSection(
                        title = t("LSB 嵌入模式", "LSB 嵌入模式", "LSB mode"),
                        subtitle = t("低 1 位更隐蔽，低 2 位容量更大", "低 1 位更隱蔽，低 2 位容量更大", "1-bit is subtler; 2-bit holds more"),
                        icon = MiuixIcons.Symbol.Layers
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            FeatureSegmented(
                                options = listOf(t("低 2 位 · 容量大", "低 2 位 · 容量大", "2-bit · larger"), t("低 1 位 · 更隐蔽", "低 1 位 · 更隱蔽", "1-bit · subtler")),
                                selected = bitMode,
                                onSelect = {
                                    if (!running) {
                                        bitMode = it
                                        com.setgo.tank.core.ModulePrefs.setInt("batch_bit_mode", bitMode)
                                    }
                                }
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                t("提取端会自动识别位深，无需记住本次选择。", "提取端會自動識別位深，無需記住本次選擇。", "Extraction auto-detects the bit depth."),
                                style = TextStyle(color = SuSub, fontSize = 11.5.sp, lineHeight = 16.sp)
                            )
                        }
                    }
                }

                FeatureSection(
                    title = t("统一密码（可选）", "統一密碼（可選）", "Shared password (optional)"),
                    subtitle = t("留空则不加密；加密会先压缩再加密", "留空則不加密；加密會先壓縮再加密", "Blank = no encryption; payload is compressed first"),
                    icon = MiuixIcons.Symbol.Lock
                ) {
                    Column(Modifier.padding(14.dp)) {
                        FeatureTextField(
                            value = password,
                            onValueChange = { password = it },
                            placeholder = t("输入统一密码…", "輸入統一密碼…", "Shared password…"),
                            password = true,
                            enabled = !running
                        )
                        Spacer(Modifier.height(8.dp))
                        FeatureRememberedPasswordChip(onUse = { password = it })
                    }
                }
            } else {
                FeatureSection(
                    title = t("混淆设置", "混淆設定", "Scramble settings"),
                    subtitle = t("当前：", "當前：", "Now: ") + batchAlgoLabel(algo),
                    icon = MiuixIcons.Symbol.MagicClone
                ) {
                    Column(Modifier.padding(14.dp)) {
                        FeatureChoiceGrid(
                            options = SuiteEngines.ScrambleAlgo.entries.map { batchAlgoLabel(it) },
                            selected = algo.ordinal,
                            onSelect = { idx ->
                                if (!running) {
                                    val a = SuiteEngines.ScrambleAlgo.entries[idx]
                                    algo = a
                                    com.setgo.tank.core.ModulePrefs.setString("batch_algo", a.name)
                                    scrambleKey = when (a) {
                                        SuiteEngines.ScrambleAlgo.PicEncryptRow,
                                        SuiteEngines.ScrambleAlgo.PicEncryptRowColumn -> "0.168437"
                                        SuiteEngines.ScrambleAlgo.Block,
                                        SuiteEngines.ScrambleAlgo.RowPixel,
                                        SuiteEngines.ScrambleAlgo.PerPixel,
                                        SuiteEngines.ScrambleAlgo.Random -> "123456"
                                        SuiteEngines.ScrambleAlgo.Tomato -> "1"
                                        else -> ""
                                    }
                                }
                            },
                            columns = 2
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = t("队列动作", "佇列動作", "Queue action"),
                            style = TextStyle(color = SuTitle, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        )
                        Spacer(Modifier.height(8.dp))
                        FeatureSegmented(
                            options = listOf(t("批量混淆", "批次混淆", "Scramble"), t("批量还原", "批次還原", "Restore")),
                            selected = if (scrambleReverse) 1 else 0,
                            onSelect = { if (!running) scrambleReverse = it == 1 }
                        )
                        Spacer(Modifier.height(12.dp))
                        FeatureTextField(
                            value = scrambleKey,
                            onValueChange = { scrambleKey = it },
                            placeholder = when (algo) {
                                SuiteEngines.ScrambleAlgo.Tomato -> t("倍率（默认 1，可留空）", "倍率（預設 1，可留空）", "Scale (default 1)")
                                SuiteEngines.ScrambleAlgo.PicEncryptRow,
                                SuiteEngines.ScrambleAlgo.PicEncryptRowColumn -> t("小数密钥，如 0.168437", "小數密鑰，如 0.168437", "Decimal key, e.g. 0.168437")
                                else -> if (algo.needsKey) t("输入混淆密钥…", "輸入混淆密鑰…", "Scramble key…")
                                else t("此算法无需密钥", "此演算法無需密鑰", "No key needed")
                            },
                            singleLine = true,
                            enabled = !running && algo != SuiteEngines.ScrambleAlgo.Sort,
                            textSize = 13
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            t("输出统一为 PNG 无损；还原时必须与混淆时的算法和密钥完全一致。", "輸出統一為 PNG 無損；還原時必須與混淆時的演算法和密鑰完全一致。", "Outputs are lossless PNG; restore needs the same algorithm and key."),
                            style = TextStyle(color = SuSub, fontSize = 11.5.sp, lineHeight = 16.sp)
                        )
                    }
                }
            }

            FeatureStatus(
                text = status,
                loading = picking || running || saving,
                error = status.contains("失败") || status.contains("失敗") || status.contains("请先") || status.contains("請先"),
                success = status.startsWith("队列完成") || status.startsWith("佇列完成") || status.startsWith("已保存") || status.startsWith("已儲存")
            )

            if (running) {
                FeatureSecondaryButton(
                    text = t("取消队列", "取消佇列", "Cancel queue"),
                    icon = MiuixIcons.Symbol.CloseSquare,
                    danger = true,
                    onClick = { queueJob?.cancel() },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                FeaturePrimaryButton(
                    text = if (finishedCount > 0) t("重新运行队列", "重新執行佇列", "Run queue again")
                    else t("开始处理队列", "開始處理佇列", "Start queue"),
                    icon = MiuixIcons.Symbol.Refresh,
                    enabled = canRun && !saving,
                    loading = running,
                    onClick = { runQueue() }
                )
                if (doneCount > 0) {
                    FeaturePrimaryButton(
                        text = t("保存全部到相册", "儲存全部到相冊", "Save all to gallery"),
                        icon = MiuixIcons.Symbol.Save,
                        enabled = !saving,
                        loading = saving,
                        onClick = { saveAll() }
                    )
                    Spacer(Modifier.height(8.dp))
                    FeatureSecondaryButton(
                        text = t("分享全部结果（无需先存相册）", "分享全部結果（無需先存相冊）", "Share all results"),
                        icon = MiuixIcons.Symbol.Share,
                        enabled = !saving,
                        onClick = {
                            com.setgo.tank.core.ShareImage.sharePaths(context, tasks.mapNotNull { it.outPath })
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun BatchTaskRow(task: BatchTask, index: Int) {
    val stateColor = when (task.state) {
        BatchState.WAITING -> SuSub
        BatchState.RUNNING -> MiuixTheme.colorScheme.primary
        BatchState.DONE -> SuSuccess
        BatchState.FAILED -> SuDanger
    }
    val stateLabel = when (task.state) {
        BatchState.WAITING -> t("等待处理", "等待處理", "Waiting")
        BatchState.RUNNING -> t("处理中…", "處理中…", "Processing…")
        BatchState.DONE -> t("完成", "完成", "Done")
        BatchState.FAILED -> t("失败", "失敗", "Failed")
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(50.dp).clip(RoundedCornerShape(12.dp)).background(MiuixTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            val thumb = task.thumb
            if (thumb != null && !thumb.isRecycled) {
                Image(
                    bitmap = thumb.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Text(
                    "${index + 1}",
                    style = TextStyle(color = SuSub, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                )
            }
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(
                task.name,
                style = TextStyle(color = SuTitle, fontSize = 13.5.sp, fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                task.message.ifBlank { stateLabel },
                style = TextStyle(color = stateColor, fontSize = 11.5.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            when (task.state) {
                BatchState.DONE -> "✓"
                BatchState.FAILED -> "!"
                BatchState.RUNNING -> "…"
                BatchState.WAITING -> "${index + 1}"
            },
            style = TextStyle(color = stateColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        )
    }
}

private fun processOne(
    ctx: Context,
    task: BatchTask,
    index: Int,
    mode: BatchMode,
    textMode: Boolean,
    data: ByteArray?,
    password: String,
    bits1: Boolean,
    algo: SuiteEngines.ScrambleAlgo,
    key: String,
    reverse: Boolean
): BatchOutput {
    val img = TuyinImages.decodeUri(ctx, task.uri, 2048)
    val bmp = TuyinImages.imageDataToBitmap(img)
    val dir = File(ctx.cacheDir, "batch_out").apply { mkdirs() }
    val stem = task.name.substringBeforeLast('.').ifBlank { "image_${index + 1}" }
        .replace(Regex("[^A-Za-z0-9_\\-\\u4e00-\\u9fa5]"), "_")
        .take(28)
    val token = "${System.currentTimeMillis()}_${index + 1}"
    return try {
        when (mode) {
            BatchMode.LSB -> {
                val outBmp = LsbTank.encode(
                    bmp,
                    if (textMode) LsbTank.TYPE_TEXT else LsbTank.TYPE_FILE,
                    data!!,
                    password,
                    if (bits1) 1 else 2
                )
                val bytes = compressPng(outBmp)
                if (outBmp !== bmp) outBmp.recycle()
                val f = File(dir, "lsb_${stem}_${token}.png")
                f.writeBytes(bytes)
                BatchOutput(f.absolutePath, "lsb_${stem}.png", "image/png", bytes.size)
            }
            BatchMode.JPEG -> {
                val bytes = JpegTank.encode(
                    bmp,
                    if (textMode) JpegTank.TYPE_TEXT else JpegTank.TYPE_FILE,
                    data!!,
                    password.ifBlank { null }
                )
                val f = File(dir, "jpeg_${stem}_${token}.jpg")
                f.writeBytes(bytes)
                BatchOutput(f.absolutePath, "jpeg_${stem}.jpg", "image/jpeg", bytes.size)
            }
            BatchMode.SCRAMBLE -> {
                val outBmp = SuiteEngines.obfuscate(bmp, algo, key, reverse)
                val bytes = compressPng(outBmp)
                if (outBmp !== bmp) outBmp.recycle()
                val f = File(dir, "scramble_${stem}_${token}.png")
                f.writeBytes(bytes)
                BatchOutput(f.absolutePath, "scramble_${stem}.png", "image/png", bytes.size)
            }
        }
    } finally {
        if (!bmp.isRecycled) bmp.recycle()
    }
}

private fun compressPng(bitmap: Bitmap): ByteArray =
    ByteArrayOutputStream().use { out ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        out.toByteArray()
    }

private fun queryDisplayName(ctx: Context, uri: Uri): String? {
    return runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) c.getString(idx) else null
            } else null
        }
    }.getOrNull()?.takeIf { it.isNotBlank() }
}

private fun formatBatchSize(bytes: Int): String = when {
    bytes >= 1024 * 1024 -> String.format("%.1f MB", bytes / 1048576f)
    bytes >= 1024 -> String.format("%.1f KB", bytes / 1024f)
    else -> "$bytes B"
}

private fun batchAlgoLabel(algo: SuiteEngines.ScrambleAlgo): String = when (algo) {
    SuiteEngines.ScrambleAlgo.Tomato -> t("小番茄", "小番茄", "Tomato")
    SuiteEngines.ScrambleAlgo.Block -> t("方块混淆", "方塊混淆", "Block")
    SuiteEngines.ScrambleAlgo.RowPixel -> t("行像素", "行像素", "Row pixel")
    SuiteEngines.ScrambleAlgo.PerPixel -> t("全像素", "全像素", "Per pixel")
    SuiteEngines.ScrambleAlgo.PicEncryptRow -> t("行模式", "行模式", "Row mode")
    SuiteEngines.ScrambleAlgo.PicEncryptRowColumn -> t("行列混淆", "行列混淆", "Row+col")
    SuiteEngines.ScrambleAlgo.Sort -> t("排序", "排序", "Sort")
    SuiteEngines.ScrambleAlgo.Random -> t("种子随机", "種子隨機", "Seeded random")
}

private fun batchErrText(e: Throwable): String =
    e.message?.take(90)?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName

private fun friendlyBatchError(e: Throwable): String {
    val m = e.message.orEmpty()
    return when {
        m.contains("carrier too small", ignoreCase = true) -> t("容量不足，换大图或缩短内容", "容量不足，換大圖或縮短內容", "Carrier too small")
        m.contains("not png", ignoreCase = true) || m.contains("unsupported", ignoreCase = true) -> t("图片格式不支持", "圖片格式不支援", "Unsupported image")
        m.isBlank() -> t("处理失败", "處理失敗", "Processing failed")
        else -> m.take(90)
    }
}