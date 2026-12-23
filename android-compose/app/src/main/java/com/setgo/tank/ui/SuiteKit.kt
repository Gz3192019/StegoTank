package com.setgo.tank.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape

import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.setgo.tank.FeatureItem
import com.setgo.tank.t
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 图隐套件新 UI 层（v1.0.26）：
 * 统一用 miuix 原生组件（Scaffold / TopAppBar / Card / BasicComponent / Button / TabRow）
 * 承载页面结构，不再自绘顶栏、卡片行与按钮。
 * 旧 SuiteUi.kt 里仍保留颜色令牌与少数控件（自绘开关等），供 9 个功能页复用。
 */

/** 功能项三语标题 */
internal fun FeatureItem.displayTitle(): String = when (id) {
    "rac" -> t("RAC 图隐", "RAC 圖隱", "RAC Stegano")
    "phantom" -> t("幻影坦克", "幻影坦克", "Phantom Tank")
    "prism" -> t("光棱坦克", "光稜坦克", "Prism Tank")
    "arnold" -> t("图片混淆", "圖片混淆", "Image Scramble")
    "lsb" -> t("LSB 隐写", "LSB 隱寫", "LSB Stegano")
    "jpeg" -> t("JPEG 隐写", "JPEG 隱寫", "JPEG Stegano")
    "text" -> t("文本隐写", "文字隱寫", "Text Stegano")
    "detect" -> t("隐写检测", "隱寫檢測", "Stego Detect")
    "bqb" -> t("表情包混淆", "表情包混淆", "Sticker Obfuscator")
    "tujia" -> t("图夹 Pro", "圖夾 Pro", "Folder Pro")
    "batch" -> t("批量队列", "批次佇列", "Batch Queue")
    else -> title
}

/** 功能项三语副标题 */
internal fun FeatureItem.displaySubtitle(): String = when (id) {
    "rac" -> t("把一张图，藏进另一张图", "把一張圖，藏進另一張圖", "Hide one image inside another")
    "phantom" -> t("同一张图随观察方式呈现不同画面", "同一張圖隨觀察方式呈現不同畫面", "One image, two views by brightness")
    "prism" -> t("棱镜级光学变换隐写", "稜鏡級光學變換隱寫", "Prism-grade optical steganography")
    "arnold" -> t("Arnold 置乱，图像像素级打乱", "Arnold 置亂，圖像像素級打亂", "Arnold cat-map pixel shuffling")
    "lsb" -> t("把文字或文件藏进像素末位", "把文字或檔案藏進像素末位", "Hide text or files in pixel LSBs")
    "jpeg" -> t("JSteg · 藏进 JPEG 的 DCT 系数，抗再压缩", "JSteg · 藏進 JPEG 的 DCT 係數，抗再壓縮", "JSteg · hide in JPEG DCT coefficients")
    "text" -> t("零宽字符藏秘密，可加密与压缩", "零寬字元藏秘密，可加密與壓縮", "Hide secrets in zero-width characters")
    "detect" -> t("扫描图片是否疑似藏入数据", "掃描圖片是否疑似藏入資料", "Scan if an image hides data")
    "bqb" -> t("云端水印：上传合成封面，输入水印还原", "雲端浮水印：上傳合成封面，輸入水印還原", "Cloud watermark: upload cover, reveal by code")
    "tujia" -> t("多个文件打包藏进一张图片", "多個檔案打包藏進一張圖片", "Pack multiple files into one image")
    "batch" -> t("多图一次处理，队列逐张出结果", "多圖一次處理，佇列逐張出結果", "Process many images in one queue")
    else -> subtitle
}

/** 分组：SmallTitle + 圆角卡片（miuix 原生 Card 容器，行之间由调用方插 HorizontalDivider） */
@Composable
internal fun SuiteGroup(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier.fillMaxWidth()) {
        SmallTitle(
            text = title,
            modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 6.dp)
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 16.dp,
            insideMargin = PaddingValues(0.dp)
        ) {
            content()
        }
    }
}

/** 可点行：图标 + 标题 + 副标题 + 尾部箭头（miuix BasicComponent 原生行高 56dp） */
@Composable
internal fun SuiteNavRow(
    title: String,
    summary: String? = null,
    startAction: (@Composable () -> Unit)? = null,
    showArrow: Boolean = true,
    endActions: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    BasicComponent(
        title = title,
        summary = summary,
        startAction = startAction,
        endActions = {
            if (endActions != null) {
                endActions()
            } else if (showArrow) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronForward),
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                    modifier = Modifier.size(18.dp)
                )
            }
        },
        onClick = onClick
    )
}

/** 图标底座：圆角方块 + 主题色轻染（功能行左侧） */
@Composable
internal fun SuiteGlyph(
    text: String,
    color: Color,
    size: Dp = 32.dp,
    corner: Dp = 10.dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(color.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 14.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
        )
    }
}

/** 小胶囊标签（浅底 + 主题色字） */
@Composable
internal fun SuitePill(text: String, color: Color = MiuixTheme.colorScheme.onBackgroundVariant) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.10f))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(text = text, color = color, fontSize = 11.sp)
    }
}

/** 详情页骨架：miuix Scaffold + SmallTopAppBar（固定标题 + 返回） */
@Composable
internal fun SuiteDetailScaffold(
    title: String,
    subtitle: String = "",
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit
) {
    top.yukonga.miuix.kmp.basic.Scaffold(
        containerColor = MiuixTheme.colorScheme.background,
        topBar = {
            SmallTopAppBar(
                title = title,
                subtitle = subtitle,
                actions = actions,
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Back),
                            contentDescription = t("返回", "返回", "Back"),
                            tint = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            )
        },
        bottomBar = bottomBar,
        content = content
    )
}

/** 键值说明行（miuix 列表风格，不可点） */
@Composable
internal fun SuiteInfoRow(title: String, summary: String) {
    BasicComponent(title = title, summary = summary)
}

/** 段落文字卡（about / 说明） */
@Composable
internal fun SuiteParagraphCard(text: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 16.dp,
        insideMargin = PaddingValues(16.dp)
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            lineHeight = 20.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
        )
    }
}

/** 细进度条（自绘，替代 material3 LinearProgressIndicator，省掉整个 M3 依赖） */
@Composable
internal fun SuiteProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color = MiuixTheme.colorScheme.primary,
    trackColor: Color = MiuixTheme.colorScheme.surfaceContainerHigh,
    barHeight: Dp = 4.dp
) {
    val fraction = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(barHeight)
            .clip(RoundedCornerShape(barHeight / 2))
            .background(trackColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .fillMaxHeight()
                .clip(RoundedCornerShape(barHeight / 2))
                .background(color)
        )
    }
}

/** 行间距辅助（列表尾部留白） */
@Composable
internal fun SuiteListBottomSpace() {
    Spacer(Modifier.height(24.dp))
}

/** 横向胶囊行 */
@Composable
internal fun SuitePillRow(items: List<String>, color: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { SuitePill(it, color) }
    }
}


