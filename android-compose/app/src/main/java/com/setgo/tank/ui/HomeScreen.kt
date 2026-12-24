package com.setgo.tank.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.navigationBarsPadding
import com.setgo.tank.BuildConfig
import com.setgo.tank.FeatureItem
import com.setgo.tank.FeatureTextField
import com.setgo.tank.R
import com.setgo.tank.blendColors
import com.setgo.tank.features
import com.setgo.tank.t
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 功能分组（id 对应 MainActivity.features） */
private val HomeGroups = listOf(
    "rac" to listOf("rac", "lsb", "jpeg", "tujia"),
    "视觉欺骗" to listOf("phantom", "prism", "arnold"),
    "textbqb" to listOf("text", "bqb"),
    "detect" to listOf("detect", "batch")
)

private fun groupTitle(key: String): String = when (key) {
    "rac" -> t("图像隐写", "圖像隱寫", "Image steganography")
    "视觉欺骗" -> t("混淆与视觉欺骗", "混淆與視覺欺騙", "Scramble & optical illusion")
    "textbqb" -> t("文本与表情包", "文字與表情包", "Text & stickers")
    else -> t("检测与批量", "檢測與批次", "Detect & batch")
}

/**
 * 主页（v1.0.29 真玻璃版，对齐 REmusic）：
 *
 * - 内容 LazyColumn 挂 `Modifier.layerBackdrop(backdrop)` 作为采样层；
 * - 顶栏 [SuiteGlassTopBar]：32sp 大标题折叠虚化 + 渐进模糊玻璃带（progressiveTextureBlur 80dp）；
 * - 底栏 [SuiteGlassNavBar]：悬浮胶囊真采样模糊（textureBlur 25dp + 44% 染色 + 0.5dp 描边）+ 液态指示块；
 *   内容底部留出底栏高度，列表可以滚到底栏后面被它采样成真模糊。
 */
@Composable
fun SuiteHomeScreen(
    onOpenFeature: (FeatureItem) -> Unit,
    onOpenSettings: () -> Unit,
    backdrop: top.yukonga.miuix.kmp.blur.LayerBackdrop?,
    active: Boolean,
) {
    val colors = MiuixTheme.colorScheme
    val context = LocalContext.current
    val listState = rememberLazyListState()
    var query by rememberSaveable { mutableStateOf("") }
    var favorites by remember { mutableStateOf(HomePrefs.favorites(context)) }
    var recent by remember { mutableStateOf(HomePrefs.recent(context)) }
    val openFeature: (FeatureItem) -> Unit = { item ->
        recent = HomePrefs.noteOpened(context, item.id)
        onOpenFeature(item)
    }
    val toggleFavorite: (FeatureItem) -> Unit = { item ->
        favorites = HomePrefs.toggleFavorite(context, item.id)
    }
    val density = LocalDensity.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val topInset = statusTop + SuiteTopBarMetrics.collapsedHeight + SuiteTopBarMetrics.largeTitleArea + 8.dp
    val bottomInset = SuiteGlassBarMetrics.height + navBottom + 24.dp

    val collapseState = rememberSuiteCollapseState()

    Box(Modifier.fillMaxSize().background(colors.background)) {
        // 采样层只包列表；顶栏、底栏在采样层之外
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (backdrop != null && active) Modifier.layerBackdrop(backdrop)
                    else Modifier
                )
                .nestedScroll(collapseState.connection),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topInset, bottom = bottomInset)
        ) {
            item(key = "hero") { HomeHeroCard() }

            item(key = "search") {
                FeatureTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = t("搜索功能…", "搜尋功能…", "Search modules…"),
                    modifier = Modifier.padding(top = 10.dp)
                )
            }

            val q = query.trim()
            fun matches(item: FeatureItem): Boolean =
                q.isEmpty() ||
                    item.displayTitle().contains(q, ignoreCase = true) ||
                    item.displaySubtitle().contains(q, ignoreCase = true) ||
                    item.id.contains(q, ignoreCase = true) ||
                    item.title.contains(q, ignoreCase = true)

            if (q.isBlank() && favorites.isNotEmpty()) {
                val favItems = features.filter { it.id in favorites }
                item(key = "title-fav") {
                    SmallTitle(
                        text = t("收藏", "收藏", "Favorites"),
                        modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 6.dp)
                    )
                }
                item(key = "group-fav") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 16.dp,
                        insideMargin = PaddingValues(0.dp)
                    ) {
                        favItems.forEachIndexed { index, item ->
                            if (index > 0) HorizontalDivider(modifier = Modifier.padding(start = 56.dp))
                            HomeFeatureRow(
                                item = item,
                                favorite = true,
                                onToggleFavorite = { toggleFavorite(item) },
                                onClick = { openFeature(item) }
                            )
                        }
                    }
                }
            }

            if (q.isBlank() && recent.isNotEmpty()) {
                val recentItems = recent.take(6).mapNotNull { id -> features.firstOrNull { it.id == id } }
                item(key = "title-recent") {
                    SmallTitle(
                        text = t("最近使用", "最近使用", "Recent"),
                        modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 6.dp)
                    )
                }
                item(key = "group-recent") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(recentItems, key = { it.id }) { item ->
                            Card(
                                cornerRadius = 14.dp,
                                insideMargin = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier.clickable { openFeature(item) }
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Image(
                                        painter = painterResource(item.avatarRes),
                                        contentDescription = null,
                                        modifier = Modifier.size(28.dp).clip(RoundedCornerShape(8.dp))
                                    )
                                    Spacer(Modifier.size(8.dp))
                                    Text(
                                        text = item.displayTitle(),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (q.isNotBlank()) {
                val results = features.filter { matches(it) }
                item(key = "title-search") {
                    SmallTitle(
                        text = t("搜索结果", "搜尋結果", "Results") + " · ${results.size}",
                        modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 6.dp)
                    )
                }
                if (results.isEmpty()) {
                    item(key = "search-empty") {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 16.dp,
                            insideMargin = PaddingValues(16.dp)
                        ) {
                            Text(
                                text = t("没有找到相关功能，换个关键词试试", "沒有找到相關功能，換個關鍵字試試", "No matching modules — try another keyword"),
                                color = colors.onBackgroundVariant,
                                fontSize = 13.sp
                            )
                        }
                    }
                } else {
                    item(key = "group-search") {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 16.dp,
                            insideMargin = PaddingValues(0.dp)
                        ) {
                            results.forEachIndexed { index, item ->
                                if (index > 0) HorizontalDivider(modifier = Modifier.padding(start = 56.dp))
                                HomeFeatureRow(
                                    item = item,
                                    favorite = item.id in favorites,
                                    onToggleFavorite = { toggleFavorite(item) },
                                    onClick = { openFeature(item) }
                                )
                            }
                        }
                    }
                }
            } else {
                HomeGroups.forEach { (key, ids) ->
                    val groupItems = ids.mapNotNull { id -> features.firstOrNull { it.id == id } }
                        .filter { matches(it) }
                    if (groupItems.isNotEmpty()) {
                        item(key = "title-$key") {
                            SmallTitle(
                                text = groupTitle(key),
                                modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 6.dp)
                            )
                        }
                        item(key = "group-$key") {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                cornerRadius = 16.dp,
                                insideMargin = PaddingValues(0.dp)
                            ) {
                                groupItems.forEachIndexed { index, item ->
                                    if (index > 0) {
                                        HorizontalDivider(modifier = Modifier.padding(start = 56.dp))
                                    }
                                    HomeFeatureRow(
                                        item = item,
                                        favorite = item.id in favorites,
                                        onToggleFavorite = { toggleFavorite(item) },
                                        onClick = { openFeature(item) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "footer") {
                Text(
                    text = t(
                        "除「表情包混淆」对接云端外，其余模块全部在本机运算，图片不上传。",
                        "除「表情包混淆」對接雲端外，其餘模組全部在本機運算，圖片不上傳。",
                        "Everything runs on-device except the Sticker Obfuscator cloud module."
                    ),
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = colors.onBackgroundVariant,
                    modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 16.dp)
                )
            }
        }

        // 顶栏：模糊渐变（大标题 + 折叠小标题）
        SuiteGlassTopBar(
            title = t("图隐套件", "圖隱套件", "StegoTank"),
            subtitle = t("${features.size} 个模块 · ", "${features.size} 個模組 · ", "${features.size} modules · ") + BuildConfig.VERSION_NAME,
            collapse = collapseState.collapse,
            bandAlpha = collapseState.band,
            backdrop = backdrop,
            modifier = Modifier.align(Alignment.TopCenter),
            trailing = {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 12.dp)
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceContainerHigh.copy(alpha = 0.92f))
                        .clickable(onClick = onOpenSettings),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Settings),
                        contentDescription = t("设置", "設定", "Settings"),
                        tint = colors.onSurface,
                        modifier = Modifier.size(21.dp),
                    )
                }
            },
        )
    }
}

/** 首页功能行：图标 + 标题副标题 + 收藏星标。 */
@Composable
private fun HomeFeatureRow(
    item: FeatureItem,
    favorite: Boolean,
    onToggleFavorite: () -> Unit,
    onClick: () -> Unit
) {
    SuiteNavRow(
        title = item.displayTitle(),
        summary = item.displaySubtitle(),
        startAction = {
            Image(
                painter = painterResource(item.avatarRes),
                contentDescription = null,
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
        },
        endActions = {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onToggleFavorite)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (favorite) "★" else "☆",
                    fontSize = 18.sp,
                    color = if (favorite) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantActions
                )
            }
        },
        onClick = onClick
    )
}

/** 首屏横幅：主题色渐变 + 应用标识 */
@Composable
private fun HomeHeroCard() {
    val primary = MiuixTheme.colorScheme.primary
    val onPrimary = MiuixTheme.colorScheme.onPrimary
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        cornerRadius = 24.dp,
        insideMargin = PaddingValues(0.dp),
        colors = CardDefaults.defaultColors(color = primary, contentColor = onPrimary)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(primary, blendColors(primary, Color.Black, 0.22f))
                    )
                )
                .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = t("图隐套件", "圖隱套件", "StegoTank"),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = onPrimary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = t(
                            "本地隐写 · 加密压缩 · 一键直达常用工具",
                            "本地隱寫 · 加密壓縮 · 一鍵直達常用工具",
                            "On-device steganography, encryption and tools"
                        ),
                        fontSize = 13.sp,
                        color = onPrimary.copy(alpha = 0.85f)
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            t("端侧运算", "端側運算", "On-device"),
                            t("无上传", "無上傳", "No upload"),
                            t("${features.size} 个模块", "${features.size} 個模組", "${features.size} modules")
                        ).forEach { label ->
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(onPrimary.copy(alpha = 0.18f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    color = onPrimary
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.size(12.dp))
                Image(
                    painter = painterResource(R.drawable.ic_launcher),
                    contentDescription = null,
                    modifier = Modifier.size(64.dp)
                )
            }
        }
    }
}