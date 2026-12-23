package com.setgo.tank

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Messages
import top.yukonga.miuix.kmp.icon.symbol.Refresh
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.setgo.tank.core.BqbConstants
import com.setgo.tank.core.ChatProbe
import com.setgo.tank.core.ChatServerEntry
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import com.setgo.tank.ui.SuiteImmersivePage
import com.setgo.tank.ui.LocalSuiteTopInset

/** 延迟分级配色（浅底深字） */
private fun badgeColor(level: String): Color = when (level) {
    "fast" -> SuSuccess
    "medium" -> SuWarn
    "slow" -> Color(0xFFFF7043)
    "very-slow" -> SuDanger
    else -> SuSub
}

/**
 * 匿名聊天室选线页（原生复刻站点 nmlts.html，自用接入，不上传远端仓库）。
 * 本地 HEAD 测速、延迟分级、标记最快线路；点"进入"交给上层打开对应聊天服务。
 */
@Composable
fun ChatScreen(onBack: () -> Unit, onEnter: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    var servers by remember {
        mutableStateOf(
            BqbConstants.CHAT_SERVERS.map {
                ChatServerEntry(url = it, host = it.removePrefix("https://"))
            }
        )
    }
    var testing by remember { mutableStateOf(true) }
    var bestUrl by remember { mutableStateOf<String?>(null) }

    fun retest() {
        scope.launch {
            testing = true
            bestUrl = null
            val results = BqbConstants.CHAT_SERVERS.map { url ->
                async { url to ChatProbe.probe(url) }
            }.awaitAll().toMap()
            servers = servers.map { entry ->
                entry.copy(latency = results[entry.url] ?: -1)
            }
            val reachable = servers.filter { it.latency >= 0 }
            bestUrl = reachable.minByOrNull { it.latency }?.url
            testing = false
        }
    }

    LaunchedEffect(Unit) { retest() }

    val reachableCount = servers.count { it.latency >= 0 }
    val statusText = when {
        testing -> t("正在检测延迟...", "正在偵測延遲...", "Detecting latency...")
        reachableCount == 0 -> t("所有入口均无法连接", "所有入口皆無法連線", "All entries unreachable")
        else -> {
            val best = servers.firstOrNull { it.url == bestUrl }
            t("最快 ${ChatProbe.format(best?.latency ?: 0)}", "最快 ${ChatProbe.format(best?.latency ?: 0)}",
                "Fastest ${ChatProbe.format(best?.latency ?: 0)}")
        }
    }
    val statusColor = when {
        testing -> SuWarn
        reachableCount == 0 -> SuDanger
        else -> SuSuccess
    }

SuiteImmersivePage(
        title = t("匿名聊天室", "匿名聊天室", "Anonymous Chat"),
        onBack = onBack,
    ) {
    FeatureColumn(scrollState = scrollState) {
        FeatureHero(
            headline = t("选一条最快的线路", "選一條最快的線路", "Pick the fastest route"),
            body = t("安全、私密、无需注册；进入前自动在本地测速，优先推荐延迟最低的线路。", "安全、私密、無需註冊；進入前自動在本地測速，優先推薦延遲最低的線路。", "Secure, private, no signup; latency is tested locally and the fastest reachable route is recommended."),
            icon = MiuixIcons.Symbol.Messages,
            tint = SuBlue,
            badges = listOf(t("本地测速", "本地測速", "Local probe"), t("无需注册", "無需註冊", "No signup"), t("隐藏不可达", "隱藏不可達", "Hides unreachable"))
        )

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(statusColor)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                statusText,
                style = TextStyle(color = SuTitle, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                modifier = Modifier.weight(1f)
            )
            FeatureMiniAction(
                text = if (testing) t("检测中", "偵測中", "Testing") else t("重新测速", "重新測速", "Retest"),
                icon = MiuixIcons.Symbol.Refresh,
                tint = SuBlue,
                onClick = { if (!testing) retest() }
            )
        }

        val visibleServers = servers.filter { testing || it.latency >= 0 }
        FeatureSection(
            title = t("可用线路", "可用線路", "Available routes"),
            subtitle = if (testing) t("正在检测全部入口", "正在偵測全部入口", "Probing all entries")
            else "${visibleServers.size} / ${servers.size} " + t("条可达", "條可達", "reachable"),
            icon = MiuixIcons.Symbol.Messages
        ) {
            Column(Modifier.padding(14.dp)) {
                if (visibleServers.isEmpty()) {
                    Text(
                        t("当前没有可连接的入口，请稍后重新测速。", "目前沒有可連線的入口，請稍後重新測速。", "No reachable entries right now — retest in a moment."),
                        style = TextStyle(color = SuSub, fontSize = 12.5.sp, lineHeight = 18.sp)
                    )
                }
                visibleServers.forEachIndexed { idx, entry ->
                    if (idx > 0) FeatureDivider(inset = 0.dp)
                    val level = ChatProbe.classify(entry.latency)
                    val levelColor = badgeColor(level)
                    val isBest = entry.url == bestUrl
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    entry.host,
                                    style = TextStyle(color = SuTitle, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (isBest) {
                                    Spacer(Modifier.width(8.dp))
                                    FeatureBadge(
                                        text = t("最快", "最快", "Best"),
                                        color = SuBlue,
                                        solid = true
                                    )
                                }
                            }
                            Spacer(Modifier.height(7.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                FeatureBadge(
                                    text = if (testing) t("检测中…", "偵測中…", "Testing…")
                                    else ChatProbe.format(entry.latency),
                                    color = if (testing) SuWarn else levelColor
                                )
                                if (!testing && entry.url == bestUrl) {
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        t("推荐", "推薦", "Suggested"),
                                        style = TextStyle(color = SuSub, fontSize = 11.sp)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        FeatureMiniAction(
                            text = t("进入", "進入", "Enter"),
                            icon = MiuixIcons.Symbol.ChevronForward,
                            tint = SuBlue,
                            onClick = { onEnter(entry.url) }
                        )
                    }
                }
            }
        }
    }
    }
}

