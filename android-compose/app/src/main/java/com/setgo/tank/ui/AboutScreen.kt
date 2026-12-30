package com.setgo.tank.ui

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.setgo.tank.AvatarCache
import com.setgo.tank.BuildConfig
import com.setgo.tank.FeaturePrimaryButton
import com.setgo.tank.FeatureSecondaryButton
import com.setgo.tank.R
import com.setgo.tank.SuAccentFg
import com.setgo.tank.SuBlue
import com.setgo.tank.SuSub
import com.setgo.tank.SuTitle
import com.setgo.tank.core.UpdateChecker
import com.setgo.tank.core.UpdateCenter
import com.setgo.tank.t
import kotlinx.coroutines.launch
import java.io.File
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Document
import top.yukonga.miuix.kmp.icon.symbol.Feedback1
import top.yukonga.miuix.kmp.icon.symbol.Link
import top.yukonga.miuix.kmp.icon.symbol.SystemUpdate
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

/**
 * 关于页（v1.0.44）：参考 HyperCeiler 关于页的信息架构重做——
 * 顶部品牌 Hero（滚动时收拢）、本机设备卡（设备名 / 型号 / Android / 系统版本）、
 * 开发者、项目与支持、功能开源出处、技术支持，最后是软件说明与版权页脚。
 * 视觉全部使用 miuix 原生组件与图标，跟随主题色实时变化。
 */
@Composable
fun SuiteAboutScreen(
    backdrop: top.yukonga.miuix.kmp.blur.LayerBackdrop?,
    active: Boolean,
) {
    val colors = MiuixTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var developerAvatar by remember { mutableStateOf(AvatarCache.cachedFile(context) ?: R.drawable.avatar_dev) }
    val deviceInfo = remember { loadAboutDeviceInfo(context) }

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val topInset = statusTop + SuiteTopBarMetrics.collapsedHeight + SuiteTopBarMetrics.largeTitleArea + 8.dp
    val bottomInset = SuiteGlassBarMetrics.height + navBottom + 24.dp

    val collapseState = rememberSuiteCollapseState()
    val heroCollapse by remember { derivedStateOf { collapseState.collapseValue.coerceIn(0f, 1f) } }

    LaunchedEffect(Unit) {
        if (!AvatarCache.hasCached(context)) {
            AvatarCache.ensureOnce(context, scope) { ok ->
                if (ok) developerAvatar = AvatarCache.cachedFile(context) ?: R.drawable.avatar_dev
            }
        }
    }

    val openUrl: (String) -> Unit = remember(context) {
        { url ->
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (_: Throwable) {
            }
        }
    }

    val updateChecking = UpdateCenter.checking
    val updateResult = UpdateCenter.result
    var showUpdateDialog by remember { mutableStateOf(false) }

    fun runUpdateCheck() {
        if (UpdateCenter.checking) return
        showUpdateDialog = false
        scope.launch {
            val r = UpdateCenter.check(BuildConfig.VERSION_NAME, startup = false)
            if (r.hasUpdate && r.latest != null) showUpdateDialog = true
        }
    }

    // 启动静默检查发现新版本：进入关于页时自动弹出一次更新弹窗并消费请求
    LaunchedEffect(active, UpdateCenter.dialogRequested) {
        if (active && UpdateCenter.dialogRequested && UpdateCenter.hasUpdate) {
            UpdateCenter.consumeDialog()
            showUpdateDialog = true
        }
    }

    Box(Modifier.fillMaxSize().background(colors.background)) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (backdrop != null && active) Modifier.layerBackdrop(backdrop)
                    else Modifier
                )
                .nestedScroll(collapseState.connection),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topInset, bottom = bottomInset)
        ) {
            item(key = "header") { AboutHeader(heroCollapse) }

            item(key = "device") { AboutDeviceSection(deviceInfo) }

            item(key = "g-dev") {
                SuiteGroup(t("开发者", "開發者", "Developer")) {
                    SuiteNavRow(
                        title = "Gz3192019",
                        summary = t(
                            "StegoTank 作者 · Compose 重构与交互工作台",
                            "StegoTank 作者 · Compose 重構與互動工作台",
                            "Author · Compose rebuild & interaction lab"
                        ),
                        startAction = { AboutAvatar(developerAvatar) },
                        onClick = { openUrl("https://github.com/Gz3192019") }
                    )
                }
            }

            item(key = "g-project") {
                SuiteGroup(t("项目与支持", "專案與支援", "Project & support")) {
                    AboutLinkRow(
                        title = "GitHub 仓库",
                        summary = "github.com/Gz3192019/StegoTank",
                        symbol = MiuixIcons.Symbol.Link,
                        onClick = { openUrl("https://github.com/Gz3192019/StegoTank") }
                    )
                    AboutDivider()
                    val updateSummary = when {
                        updateChecking -> t("正在检查更新…", "正在檢查更新…", "Checking for updates…")
                        updateResult?.error != null -> t("检查失败：", "檢查失敗：", "Check failed: ") +
                            updateResult!!.error + t(" · 点击重试", " · 點擊重試", " · tap to retry")
                        updateResult?.hasUpdate == true && updateResult?.latest != null ->
                            t("发现新版本 ", "發現新版本 ", "New version ") + updateResult!!.latest!!.version +
                                t(" · 点击重新检查", " · 點擊重新檢查", " · tap to recheck")
                        updateResult?.latest != null -> {
                            val cur = updateResult!!.currentVersion
                            val lat = updateResult!!.latest!!.version
                            if (UpdateChecker.compareVersions(cur, lat) > 0)
                                t("当前 ", "目前 ", "Current ") + cur + t(" 已高于线上 ", " 已高於線上 ", " is newer than ") + lat +
                                    t(" · 点击重新检查", " · 點擊重新檢查", " · tap to recheck")
                            else
                                t("已是最新版本 ", "已是最新版本 ", "Up to date · ") + lat +
                                    t(" · 点击重新检查", " · 點擊重新檢查", " · tap to recheck")
                        }
                        else -> t("对比 GitHub Releases 与当前版本", "對比 GitHub Releases 與目前版本", "Compare against GitHub Releases")
                    }
                    AboutLinkRow(
                        title = if (updateChecking) t("检查更新中…", "檢查更新中…", "Checking for updates…")
                        else t("检查更新", "檢查更新", "Check for updates"),
                        summary = updateSummary,
                        symbol = MiuixIcons.Symbol.SystemUpdate,
                        onClick = { runUpdateCheck() }
                    )
                    AboutDivider()
                    AboutLinkRow(
                        title = t("问题反馈", "問題回饋", "Feedback"),
                        summary = t("Issues · 报告问题与功能建议", "Issues · 回報問題與功能建議", "Issues · bugs & feature ideas"),
                        symbol = MiuixIcons.Symbol.Feedback1,
                        onClick = { openUrl("https://github.com/Gz3192019/StegoTank/issues") }
                    )
                    AboutDivider()
                    AboutLinkRow(
                        title = t("开源许可", "開源授權", "License"),
                        summary = "GPL-3.0-or-later",
                        symbol = MiuixIcons.Symbol.Document,
                        onClick = { openUrl("https://www.gnu.org/licenses/gpl-3.0.html") }
                    )
                }
            }

            item(key = "g-src") {
                SuiteGroup(t("图片功能 · 开源出处", "圖片功能 · 開源出處", "Feature sources")) {
                    SuiteNavRow(
                        title = "RAC-Hide",
                        summary = t("DCT 鲁棒隐写 · tuoPzf", "DCT 魯棒隱寫 · tuoPzf", "DCT robust stego · tuoPzf"),
                        startAction = { AboutAvatar(R.drawable.avatar_rac) },
                        onClick = { openUrl("https://github.com/tuoPzf/rac-hide") }
                    )
                    AboutDivider()
                    SuiteNavRow(
                        title = t("幻影坦克", "幻影坦克", "Phantom Tank"),
                        summary = t("wuyr/HideImageMaker · 黑白双显", "wuyr/HideImageMaker · 黑白雙顯", "wuyr/HideImageMaker · dual view"),
                        startAction = { AboutAvatar(R.drawable.avatar_phantom) },
                        onClick = { openUrl("https://github.com/wuyr/HideImageMaker") }
                    )
                    AboutDivider()
                    SuiteNavRow(
                        title = t("光棱坦克", "光稜坦克", "Prism Tank"),
                        summary = t("Mirage_Decode · 亮度通道差分", "Mirage_Decode · 亮度通道差分", "Mirage_Decode · luminance diff"),
                        startAction = { AboutAvatar(R.drawable.avatar_prism) },
                        onClick = { openUrl("https://github.com/TankFactory/Mirage_Decode") }
                    )
                    AboutDivider()
                    SuiteNavRow(
                        title = t("图片混淆", "圖片混淆", "Image Scramble"),
                        summary = t("ObfuscationUtils · Arnold 猫脸置乱", "ObfuscationUtils · Arnold 貓臉置亂", "ObfuscationUtils · Arnold cat map"),
                        startAction = { AboutAvatar(R.drawable.avatar_arnold) },
                        onClick = { openUrl("https://github.com/2195517546/ObfuscationUtils") }
                    )
                }
            }

            item(key = "g-tech") {
                SuiteGroup(t("技术支持 · 开源", "技術支援 · 開源", "Powered by")) {
                    SuiteNavRow(
                        title = "miuix",
                        summary = t("compose-miuix-ui/miuix · HyperOS 组件库", "compose-miuix-ui/miuix · HyperOS 元件庫", "compose-miuix-ui/miuix · HyperOS UI kit"),
                        startAction = { AboutAvatar(R.drawable.avatar_miuix) },
                        onClick = { openUrl("https://github.com/compose-miuix-ui/miuix") }
                    )
                    AboutDivider()
                    SuiteNavRow(
                        title = "Jetpack Compose",
                        summary = t("Android 官方声明式 UI", "Android 官方宣告式 UI", "Android declarative UI"),
                        startAction = { AboutAvatar(R.drawable.avatar_compose) },
                        onClick = { openUrl("https://developer.android.com/jetpack/compose") }
                    )
                    AboutDivider()
                    SuiteNavRow(
                        title = "Kotlin",
                        summary = t("JVM 现代编程语言", "JVM 現代程式語言", "Modern JVM language"),
                        startAction = { AboutAvatar(R.drawable.avatar_kotlin) },
                        onClick = { openUrl("https://kotlinlang.org") }
                    )
                }
            }

            item(key = "g-about") {
                SuiteGroup(t("关于本软件", "關於本軟體", "About this app")) {
                    Text(
                        text = t(
                            "图隐套件（StegoTank）是本地优先的图片隐写与混淆工具箱：RAC 把一张图藏进另一张图（DCT 鲁棒隐写，可提取还原）；幻影坦克与光棱坦克让同一张图在亮/暗或显影后呈现另一幅画面；图片混淆提供 Arnold、小番茄与 PicEncrypt 等置乱模式；LSB / JSteg 把文字或文件藏进像素与 JPEG 的 DCT 系数，并支持 PBKDF2 + AES-256-GCM 加密；图夹 Pro 支持多文件打包与 PNG / GIF 互通；表情包混淆对接网络公共模板；隐写检测扫描图片是否疑似藏入数据。除表情包公共模板外，所有处理都在本机完成。",
                            "圖隱套件（StegoTank）是本地優先的圖片隱寫與混淆工具箱：RAC 把一張圖藏進另一張圖（DCT 魯棒隱寫，可提取還原）；幻影坦克與光稜坦克讓同一張圖在亮/暗或顯影後呈現另一幅畫面；圖片混淆提供 Arnold、小番茄與 PicEncrypt 等置亂模式；LSB / JSteg 把文字或檔案藏進像素與 JPEG 的 DCT 係數，並支援 PBKDF2 + AES-256-GCM 加密；圖夾 Pro 支援多檔案打包與 PNG / GIF 互通；表情包混淆對接網路公共模板；隱寫檢測掃描圖片是否疑似藏入資料。除表情包公共模板外，所有處理都在本機完成。",
                            "StegoTank is a local-first image steganography & scrambling toolbox: RAC hides one image inside another (robust DCT, extractable); Phantom and Prism Tanks reveal a second view under different brightness; Image Scramble ships Arnold, Tomato and PicEncrypt modes; LSB / JSteg hide text or files in pixel LSBs and JPEG DCT coefficients with PBKDF2 + AES-256-GCM; Tujia Pro packs multiple files with PNG / GIF interop; Sticker Obfuscation uses public templates; Stego Detect scans images for hidden payloads. Everything runs on-device except the public sticker templates."
                        ),
                        fontSize = 13.sp,
                        lineHeight = 21.sp,
                        color = colors.onSurfaceVariantSummary,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }

            item(key = "footer") {
                AboutFooter()
            }
        }

        SuiteGlassTopBar(
            title = t("关于", "關於", "About"),
            subtitle = "StegoTank " + BuildConfig.VERSION_NAME,
            collapse = collapseState.collapse,
            bandAlpha = collapseState.band,
            backdrop = backdrop,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        val dialogRelease = updateResult?.latest
        if (dialogRelease != null) {
            WindowDialog(
                title = t("发现新版本 ", "發現新版本 ", "New version ") + dialogRelease.version +
                    if (dialogRelease.prerelease) t("（预发布）", "（預發佈）", " (pre-release)") else "",
                summary = t("当前版本 ", "目前版本 ", "Current ") +
                    (updateResult?.currentVersion ?: BuildConfig.VERSION_NAME) +
                    if (dialogRelease.publishedAt.isNotBlank()) " · " + dialogRelease.publishedAt else "",
                show = showUpdateDialog && updateResult?.hasUpdate == true,
                onDismissRequest = { showUpdateDialog = false }
            ) {
                Column(Modifier.fillMaxWidth()) {
                    if (dialogRelease.title.isNotBlank() && dialogRelease.title != dialogRelease.version) {
                        Text(
                            text = dialogRelease.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = SuTitle
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    val prettyNotes = remember(dialogRelease.notes) {
                        prettyReleaseNotes(dialogRelease.notes)
                    }
                    if (prettyNotes.isNotBlank()) {
                        Text(
                            text = prettyNotes,
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 300.dp)
                                .verticalScroll(rememberScrollState())
                        )
                    } else {
                        Text(
                            text = t("该版本未附带更新说明。", "該版本未附帶更新說明。", "No release notes for this version."),
                            fontSize = 13.sp,
                            color = SuSub
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    if (!dialogRelease.apkUrl.isNullOrBlank()) {
                        FeaturePrimaryButton(
                            text = t("下载 APK", "下載 APK", "Download APK"),
                            icon = MiuixIcons.Symbol.SystemUpdate,
                            onClick = { openUrl(dialogRelease.apkUrl) }
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    if (dialogRelease.htmlUrl.isNotBlank()) {
                        FeatureSecondaryButton(
                            text = t("查看发布页", "查看發佈頁", "Open release page"),
                            icon = MiuixIcons.Symbol.Link,
                            onClick = { openUrl(dialogRelease.htmlUrl) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    FeatureSecondaryButton(
                        text = t("稍后再说", "稍後再說", "Later"),
                        onClick = { showUpdateDialog = false },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

/** 把 GitHub Release body 的简单 Markdown 清理成适合弹窗展示的纯文本。 */
private fun prettyReleaseNotes(raw: String): String {
    val separator = Regex("""^\|[\s:|-]+\|$""")
    val lines = raw.replace("\r\n", "\n").replace("\r", "\n").lines()
    val out = ArrayList<String>(lines.size)
    for (line in lines) {
        val trimmed = line.trim()
        if (separator.matches(trimmed)) continue
        var s = when {
            trimmed.startsWith("#") -> trimmed.trimStart('#').trim()
            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> "• " + trimmed.substring(2).trim()
            else -> trimmed
        }
        s = s.replace("**", "").replace("__", "").replace("`", "")
        out.add(s)
    }
    return out.joinToString("\n").trim()
}

@Composable
private fun AboutHeader(collapse: Float) {
    val scale = 1f - 0.22f * collapse
    val alpha = 1f - 0.55f * collapse
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(96.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    this.alpha = alpha
                }
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.linearGradient(
                        listOf(SuBlue.copy(alpha = 0.16f), SuBlue.copy(alpha = 0.04f))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher),
                contentDescription = null,
                modifier = Modifier.size(76.dp)
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "StegoTank",
            fontSize = 25.sp,
            fontWeight = FontWeight.Bold,
            color = SuTitle
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = t("把一张图，藏进另一张图", "把一張圖，藏進另一張圖", "Hide one image inside another"),
            fontSize = 13.sp,
            color = SuSub
        )
        Spacer(Modifier.height(9.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(SuBlue.copy(alpha = 0.10f))
                .padding(horizontal = 12.dp, vertical = 5.dp)
        ) {
            Text(
                text = "${BuildConfig.VERSION_NAME} · Build ${BuildConfig.VERSION_CODE}",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = SuAccentFg
            )
        }
    }
}

@Composable
private fun AboutDeviceSection(info: AboutDeviceInfo) {
    SuiteGroup(t("本机设备", "本機裝置", "This device")) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                text = info.name,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = SuTitle
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = t("当前运行 StegoTank 的设备", "目前執行 StegoTank 的裝置", "Running StegoTank on this device"),
                fontSize = 12.sp,
                color = SuSub
            )
            Spacer(Modifier.height(10.dp))
            AboutMetric(t("设备型号", "裝置型號", "Model"), info.model)
            AboutMetric(t("Android 版本", "Android 版本", "Android"), info.android)
            AboutMetric(t("系统版本", "系統版本", "System"), info.os)
        }
    }
}

@Composable
private fun AboutMetric(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            color = SuSub,
            modifier = Modifier.width(92.dp)
        )
        Text(
            text = value,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            color = SuTitle,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun AboutLinkRow(
    title: String,
    summary: String,
    symbol: VariableSymbol,
    onClick: () -> Unit
) {
    SuiteNavRow(
        title = title,
        summary = summary,
        startAction = { AboutGlyph(symbol) },
        onClick = onClick
    )
}

@Composable
private fun AboutGlyph(symbol: VariableSymbol) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(SuBlue.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = rememberSymbolPainter(symbol),
            contentDescription = null,
            tint = SuAccentFg,
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun AboutDivider() {
    HorizontalDivider(Modifier.padding(start = 64.dp))
}

@Composable
private fun AboutFooter() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp, top = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = t(
                "StegoTank ${BuildConfig.VERSION_NAME} · Build ${BuildConfig.VERSION_CODE}",
                "StegoTank ${BuildConfig.VERSION_NAME} · Build ${BuildConfig.VERSION_CODE}",
                "StegoTank ${BuildConfig.VERSION_NAME} · Build ${BuildConfig.VERSION_CODE}"
            ),
            fontSize = 12.sp,
            color = SuSub,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = t(
                "© 2026 Gz3192019 · GPL-3.0-or-later\n仅供研究与版权水印等合法用途",
                "© 2026 Gz3192019 · GPL-3.0-or-later\n僅供研究與版權浮水印等合法用途",
                "© 2026 Gz3192019 · GPL-3.0-or-later\nResearch & legal watermarking only"
            ),
            fontSize = 12.sp,
            lineHeight = 18.sp,
            textAlign = TextAlign.Center,
            color = MiuixTheme.colorScheme.onBackgroundVariant
        )
    }
}

@Composable
private fun AboutAvatar(model: Any?) {
    val context = LocalContext.current
    val key = when (model) {
        is File -> "f:" + model.absolutePath
        is Int -> "r:" + model
        else -> "none"
    }
    val bitmap = remember(key) { AvatarBitmaps.get(context, model) }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
        )
    } else {
        Image(
            painter = painterResource(R.drawable.avatar_dev),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
        )
    }
}

// ===================== 本机信息读取 =====================

private data class AboutDeviceInfo(
    val name: String,
    val model: String,
    val android: String,
    val os: String,
)

/** 读取系统属性；隐藏 API 不可用时静默回退，不影响页面。 */
private fun readSystemProp(key: String): String = runCatching {
    val cls = Class.forName("android.os.SystemProperties")
    val get = cls.getMethod("get", String::class.java)
    (get.invoke(null, key) as? String).orEmpty().trim()
}.getOrDefault("")

private fun loadAboutDeviceInfo(context: Context): AboutDeviceInfo {
    val market = readSystemProp("ro.product.marketname")
        .ifBlank { readSystemProp("ro.product.market_name") }
        .ifBlank { Build.MODEL }
    val deviceName = runCatching {
        Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)
    }.getOrNull()?.trim().orEmpty()
        .ifBlank { readSystemProp("persist.sys.device_name") }
        .ifBlank { market }

    val hyperIncremental = readSystemProp("ro.mi.os.version.incremental")
    val hyperName = readSystemProp("ro.mi.os.version.name")
    val miuiName = readSystemProp("ro.miui.ui.version.name")
    val osVersion = when {
        hyperIncremental.isNotBlank() -> {
            val code = if (hyperIncremental.startsWith("OS", ignoreCase = true)) {
                hyperIncremental.drop(2)
            } else hyperIncremental
            "HyperOS $code"
        }
        hyperName.isNotBlank() -> "HyperOS $hyperName"
        miuiName.isNotBlank() -> "MIUI $miuiName"
        else -> Build.DISPLAY.ifBlank { Build.VERSION.INCREMENTAL }.ifBlank { "Android ${Build.VERSION.RELEASE}" }
    }

    return AboutDeviceInfo(
        name = deviceName,
        model = market,
        android = "${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}",
        os = osVersion,
    )
}

/** 头像解码缓存：替代 Coil 的轻量实现（只处理本地资源与本地文件，不联网） */
private object AvatarBitmaps {
    private val cache = HashMap<String, ImageBitmap?>()

    fun get(context: android.content.Context, model: Any?): ImageBitmap? {
        val key = when (model) {
            is File -> "f:" + model.absolutePath
            is Int -> "r:" + model
            else -> return null
        }
        if (cache.containsKey(key)) return cache[key]
        val bmp = runCatching {
            val raw = when (model) {
                is Int -> BitmapFactory.decodeResource(context.resources, model)
                is File -> if (model.exists()) BitmapFactory.decodeFile(model.absolutePath) else null
                else -> null
            }
            raw?.asImageBitmap()
        }.getOrNull()
        cache[key] = bmp
        return bmp
    }
}