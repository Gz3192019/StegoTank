package com.setgo.tank.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/** 一条匿名聊天线路：url / host / 延迟 ms（-1 不可达） */
internal data class ChatServerEntry(
    val url: String,
    val host: String,
    var latency: Long = -1
)

/**
 * 匿名聊天线路测速。对齐站点 nmlts.html：HEAD 请求、8s 超时、失败重试一次；
 * 延迟分类 fast <3s / medium <5s / slow <10s / very-slow ≥10s / unreachable。
 */
internal object ChatProbe {

    suspend fun probe(url: String): Long = withContext(Dispatchers.IO) {
        var latency = headOnce(url)
        if (latency < 0) latency = headOnce(url)
        latency
    }

    private fun headOnce(url: String): Long {
        val start = System.currentTimeMillis()
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = BqbConstants.CHAT_PROBE_TIMEOUT_MS
                readTimeout = BqbConstants.CHAT_PROBE_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) StegoTank/chat")
            }
            val code = conn.responseCode
            val end = System.currentTimeMillis()
            if (code in 200..399) end - start else -1
        } catch (_: Exception) {
            -1
        } finally {
            conn?.disconnect()
        }
    }

    /** 延迟分级：fast / medium / slow / very-slow / unreachable */
    fun classify(latency: Long): String = when {
        latency < 0 -> "unreachable"
        latency < 3000 -> "fast"
        latency < 5000 -> "medium"
        latency < 10000 -> "slow"
        else -> "very-slow"
    }

    /** 延迟文案：不可达显示"超时"，否则保留两位秒 */
    fun format(latency: Long): String =
        if (latency < 0) "超时" else "%.2fs".format(latency / 1000.0)
}
