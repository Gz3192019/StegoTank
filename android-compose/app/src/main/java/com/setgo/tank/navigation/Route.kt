package com.setgo.tank.navigation

import java.net.URLDecoder
import java.net.URLEncoder

/**
 * 图隐套件页面路由（v1.0.29 起不再依赖 miuix-nav 的 NavKey / 序列化）：
 * 自建返回栈，用轻量字符串编码做 rememberSaveable 恢复（进程被杀/转屏后还能弹回原页）。
 */
sealed interface Route {
    /** 主页：功能区 / 关于 双 tab 容器（栈底） */
    data object Main : Route

    /** 功能二级页（RAC / 幻影 / 光棱 / 混淆 / LSB 等）；loadPath 为历史记录跳转携带的图片路径；autoExtract 为 true 时载入后直接切到提取并识别 */
    data class Feature(val id: String, val loadPath: String? = null, val autoExtract: Boolean = false) : Route

    /** 设置页 */
    data object Settings : Route

    /** 嵌入历史页 */
    data object History : Route

    /** 匿名聊天室选线页（原生 Compose 测速列表）；选定线路后由独立 ChatWebActivity 承载 WebView */
    data object Chat : Route
}

internal fun encodeRoute(route: Route): String = when (route) {
    Route.Main -> "main"
    Route.Settings -> "settings"
    Route.History -> "history"
    Route.Chat -> "chat"
    is Route.Feature -> "feature|" + URLEncoder.encode(route.id, "UTF-8") + "|" +
        URLEncoder.encode(route.loadPath ?: "", "UTF-8") + "|" + (if (route.autoExtract) "1" else "0")
}

internal fun decodeRoute(raw: String): Route {
    val parts = raw.split("|", limit = 4)
    return when (parts[0]) {
        "feature" -> Route.Feature(
            id = URLDecoder.decode(parts.getOrElse(1) { "" }, "UTF-8"),
            loadPath = parts.getOrNull(2)?.takeIf { it.isNotEmpty() }?.let { URLDecoder.decode(it, "UTF-8") },
            autoExtract = parts.getOrNull(3) == "1",
        )
        "settings" -> Route.Settings
        "history" -> Route.History
        "chat" -> Route.Chat
        else -> Route.Main
    }
}