package com.setgo.tank

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardColors
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.setgo.tank.core.UnifiedHistory
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import com.setgo.tank.ui.LocalSuiteTopInset
import com.setgo.tank.ui.SuiteImmersivePage
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 统一历史记录页：聚合所有功能模块（LSB / RAC / 幻影 / 光棱 / 混淆）的操作记录，点击跳转对应模块并加载图片。 */
@Composable
fun HistoryScreen(onBack: () -> Unit, onOpenModule: (String, String) -> Unit) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    // 页面在路由栈里常驻组合：监听 UnifiedHistory.revision，别的模块新增记录后返回即可见
    val revision = UnifiedHistory.revision
    val entries = remember(revision) { UnifiedHistory.list(context) }
    var filter by rememberSaveable { mutableStateOf(0) }
    val shown = remember(entries, filter) {
        if (filter == 0) entries else entries.filter { historyCategory(it.action) == filter }
    }
    var status by remember { mutableStateOf("") }

    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }

    SuiteImmersivePage(
        title = t("历史记录", "歷史記錄", "History"),
        onBack = onBack,
        trailing = {
            if (entries.isNotEmpty()) {
                SuitePillButton(
                    text = t("清空", "清空", "Clear"),
                    color = SuDanger,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 14.dp)
                ) {
                    UnifiedHistory.clear(context)
                    status = t("已清空历史", "已清空歷史", "History cleared")
                }
            }
        }
    ) {
        Box(Modifier.fillMaxSize()) {
        if (entries.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(top = LocalSuiteTopInset.current),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    t("暂无操作记录", "暫無操作記錄", "No records yet"),
                    style = TextStyle(color = SuSub, fontSize = 14.sp)
                )
                if (status.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    SuiteStatusText(status)
                }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(top = LocalSuiteTopInset.current)) {
                // 分类筛选：全部 / 生成（嵌入·混淆）/ 提取（提取·还原）/ 保存
                FeatureModeBar(
                    tabs = listOf(
                        t("全部", "全部", "All"),
                        t("生成", "生成", "Create"),
                        t("提取", "提取", "Extract"),
                        t("保存", "保存", "Save"),
                        t("检测", "檢測", "Detect")
                    ),
                    selected = filter,
                    onSelect = { filter = it }
                )
                Spacer(Modifier.height(2.dp))
                if (shown.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            t("该分类暂无记录", "該分類暫無記錄", "No records in this category"),
                            style = TextStyle(color = SuSub, fontSize = 14.sp)
                        )
                    }
                } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 84.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(shown) { e ->
                    val thumb = e.thumb
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (thumb != null) Modifier.clip(RoundedCornerShape(FeatureUi.CardRadius)).clickable {
                                    onOpenModule(e.module, thumb)
                                } else Modifier
                            ),
                        cornerRadius = FeatureUi.CardRadius,
                        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        colors = CardColors(color = SuCardBg, contentColor = SuTitle)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(SuSegBg),
                                contentAlignment = Alignment.Center
                            ) {
                                if (thumb != null) {
                                    FileThumb(path = thumb, size = 52.dp)
                                } else {
                                    Text(moduleTag(e.module), style = TextStyle(color = SuSub, fontSize = 14.sp))
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        moduleLabel(e.module),
                                        style = TextStyle(color = SuTitle, fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    FeatureBadge(actionLabel(e.action), actionColor(e.action))
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    fmt.format(Date(e.ts)),
                                    style = TextStyle(color = SuSub, fontSize = 12.sp)
                                )
                            }
                            if (thumb != null) {
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronForward),
                                    contentDescription = null,
                                    tint = SuSub,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
                }
            }
        }
        }
    }
}

/** 动作归入筛选分类：1 生成（嵌入/混淆/上传/本地） 2 提取（提取/还原） 3 保存 4 检测 */
private fun historyCategory(action: String): Int = when (action) {
    "encode", "scramble", "upload", "local" -> 1
    "extract", "restore" -> 2
    "save" -> 3
    "detect" -> 4
    else -> 1
}

/** 模块 id → 三语名称 */
@Composable
private fun moduleLabel(module: String): String = when (module) {
    "lsb" -> t("LSB 隐写", "LSB 隱寫", "LSB Stegano")
    "rac" -> t("RAC 图隐", "RAC 圖隱", "RAC Stegano")
    "phantom" -> t("幻影坦克", "幻影坦克", "Phantom Tank")
    "prism" -> t("光棱坦克", "光稜坦克", "Prism Tank")
    "arnold" -> t("图片混淆", "圖片混淆", "Image Scramble")
    "bqb" -> t("表情包混淆", "表情包混淆", "Sticker Obfuscator")
    "tujia" -> t("图夹 Pro", "圖夾 Pro", "Tujia Pro")
    "jpeg" -> t("JPEG 隐写", "JPEG 隱寫", "JPEG Stegano")
    "text" -> t("文本隐写", "文字隱寫", "Text Stegano")
    "batch" -> t("批量处理", "批次處理", "Batch")
    "detect" -> t("隐写检测", "隱寫檢測", "Stego Detect")
    else -> module
}

/** 模块 id → 无缩略图时占位字 */
private fun moduleTag(module: String): String = when (module) {
    "lsb" -> "位"
    "rac" -> "隐"
    "phantom" -> "幻"
    "prism" -> "棱"
    "arnold" -> "混"
    "bqb" -> "云"
    "tujia" -> "夹"
    "jpeg" -> "J"
    "text" -> "文"
    "batch" -> "批"
    "detect" -> "检"
    else -> "图"
}

/** 操作类型 id → 三语名称 */
@Composable
private fun actionLabel(action: String): String = when (action) {
    "encode" -> t("嵌入", "嵌入", "Encode")
    "extract" -> t("提取", "提取", "Extract")
    "save" -> t("保存", "保存", "Save")
    "scramble" -> t("混淆", "混淆", "Scramble")
    "restore" -> t("还原", "還原", "Restore")
    "upload" -> t("上传", "上傳", "Upload")
    "local" -> t("本地", "本地", "Local")
    "detect" -> t("检测", "檢測", "Detect")
    else -> action
}

/** 操作类型 id → 标签颜色 */
private fun actionColor(action: String): Color = when (action) {
    "encode", "restore", "detect" -> SuBlue
    "save", "local" -> SuSuccess
    "scramble", "upload" -> SuWarn
    else -> SuSub
}

/** 历史列表缩略图：本地文件采样解码（IO 线程异步，不阻塞列表滚动） */
private val thumbCache = object : LinkedHashMap<String, ImageBitmap?>(64, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap?>?): Boolean =
        size > 64
}

private fun cachedThumb(path: String): ImageBitmap? = synchronized(thumbCache) {
    if (thumbCache.containsKey(path)) thumbCache[path] else null
}

private fun storeThumb(path: String, bmp: ImageBitmap?) {
    synchronized(thumbCache) { thumbCache[path] = bmp }
}

private fun decodeThumb(path: String): ImageBitmap? = runCatching {
    val file = File(path)
    if (!file.exists()) return@runCatching null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= 240 && bounds.outHeight / (sample * 2) >= 240) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    BitmapFactory.decodeFile(path, opts)?.asImageBitmap()
}.getOrNull()

@Composable
private fun FileThumb(path: String, size: Dp) {
    val bitmap by produceState<ImageBitmap?>(initialValue = cachedThumb(path), key1 = path) {
        if (value == null) {
            val decoded = withContext(Dispatchers.IO) { decodeThumb(path) }
            storeThumb(path, decoded)
            value = decoded
        }
    }
    val bmp = bitmap
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).clip(RoundedCornerShape(12.dp))
        )
    }
}
