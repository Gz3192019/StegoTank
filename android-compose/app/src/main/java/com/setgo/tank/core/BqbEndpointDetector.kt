package com.setgo.tank.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/**
 * 表情包混淆 - 线上接口自动探测与健康检查。
 * 站点把接口地址混淆在 bqb.js 里（\xNN 转义 + 字符串拼接），
 * 这里先解转义、去掉 '+' 拼接，再按已知路径特征抓取一整套接口，写回 [BqbEndpointConfig]。
 */
internal object BqbEndpointDetector {

    private const val UA = "Mozilla/5.0 (Linux; Android 15) StegoTank/bqb-probe"

    data class DetectResult(
        val config: BqbEndpointConfig,
        val changed: List<String>,
        val scriptUrl: String
    )

    data class HealthItem(
        val name: String,
        val ok: Boolean,
        val detail: String
    )

    suspend fun detect(current: BqbEndpointConfig): DetectResult = withContext(Dispatchers.IO) {
        val page = current.probePageUrl.ifBlank { BqbEndpointConfig.DEFAULT_PROBE_PAGE }
            .let { if (it.endsWith("/")) it else "$it/" }
        val (pageCode, html) = httpGet(page, 20000, 160_000)
        if (pageCode !in 200..299 || html.isBlank()) {
            throw IllegalStateException("探测页访问失败 HTTP $pageCode")
        }
        val scriptSrc = Regex("""<script[^>]+src=["']([^"']*bqb[^"']*\.js[^"']*)["']""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.getOrNull(1)
            ?: throw IllegalStateException("探测页里未找到 bqb.js")
        val scriptUrl = URI(page).resolve(scriptSrc).toString()
        val (jsCode, rawJs) = httpGet(scriptUrl, 30000, 600_000)
        if (jsCode !in 200..299 || rawJs.isBlank()) {
            throw IllegalStateException("脚本下载失败 HTTP $jsCode")
        }
        val js = decodeJs(rawJs)

        fun grab(pattern: String): String? =
            Regex(pattern).find(js)?.groupValues?.getOrNull(1)?.trim()?.ifBlank { null }

        val bqbEdge = grab("""(https://[A-Za-z0-9.\-]*bqb-edge[A-Za-z0-9.\-]*)""")?.trimEnd('/')
        val rootUrls = Regex("""(https://[A-Za-z0-9.\-]+)/'""").findAll(js)
            .map { it.groupValues[1] }.distinct().toList()
        val relay = rootUrls.lastOrNull { it != bqbEdge } ?: rootUrls.firstOrNull()
        val policy = grab("""(https://[^'"\s]+/spa1/file_upload_policy\?[^'"\s]+)""")
        val wofengCdn = grab("""(https://[A-Za-z0-9.\-]+\.udeskcs\.com/icon/tid[0-9]+/)""")?.trimEnd('/')
        val xixiGet = grab("""(https://[^'"\s]+/url/get\?watermark=)""")
        val xixiStore = grab("""(https://[^'"\s]+/url/store)""")
        val xixiUpload = grab("""(https://[^'"\s]+opple\.com/yc-media/servlet/upload)""")
        val xixiBase = xixiUpload?.let { runCatching { val u = URI(it); "${u.scheme}://${u.authority}" }.getOrNull() }
        val gonguiToken = grab("""(https://[^'"\s]+/qiniu/uToken\.json)""")
        val gonguiUpload = grab("""(https://upload\.qiniup\.com)""")
        val gonguiBase = grab("""(https://[^'"\s]*51gonggui\.com)""")?.trimEnd('/')
        val register = grab("""(https://[^'"\s]*qdqqd\.com/url)""")

        val newEdge = bqbEdge ?: current.bqbEdgeBase
        val newWofeng = wofengCdn ?: current.wofengCdnBase
        val newGet = xixiGet ?: current.urlGetPrefix
        val endpointsChanged = newEdge != current.bqbEdgeBase ||
            newWofeng != current.wofengCdnBase ||
            newGet != current.urlGetPrefix

        val updated = current.copy(
            relayUrl = relay ?: current.relayUrl,
            wofengPolicyUrl = policy ?: current.wofengPolicyUrl,
            wofengCdnBase = newWofeng,
            bqbEdgeBase = newEdge,
            xixiUploadUrl = xixiUpload ?: current.xixiUploadUrl,
            xixiBase = xixiBase ?: current.xixiBase,
            urlStore = xixiStore ?: current.urlStore,
            urlGetPrefix = newGet,
            gonguiTokenUrl = gonguiToken ?: current.gonguiTokenUrl,
            gonguiUploadUrl = gonguiUpload ?: current.gonguiUploadUrl,
            gonguiBase = gonguiBase ?: current.gonguiBase,
            registerUrl = register ?: current.registerUrl,
            template4 = if (endpointsChanged) {
                BqbEndpointConfig.defaultTemplate4(newEdge, newWofeng, newGet)
            } else current.template4,
            template5 = if (endpointsChanged) {
                BqbEndpointConfig.defaultTemplate5(newWofeng, newGet)
            } else current.template5,
            template6 = if (endpointsChanged) {
                BqbEndpointConfig.defaultTemplate6(newWofeng, newGet)
            } else current.template6
        ).normalized()

        val changed = buildList {
            if (updated.relayUrl != current.relayUrl) add("表情包中转地址")
            if (updated.wofengPolicyUrl != current.wofengPolicyUrl) add("沃丰凭证地址")
            if (updated.wofengCdnBase != current.wofengCdnBase) add("沃丰 CDN")
            if (updated.bqbEdgeBase != current.bqbEdgeBase) add("表情包 CDN")
            if (updated.urlGetPrefix != current.urlGetPrefix) add("索引查询")
            if (updated.urlStore != current.urlStore) add("索引登记")
            if (updated.xixiUploadUrl != current.xixiUploadUrl) add("欧普上传")
            if (updated.gonguiTokenUrl != current.gonguiTokenUrl) add("共轨凭证")
            if (updated.registerUrl != current.registerUrl) add("上报登记")
            if (updated.template4 != current.template4 ||
                updated.template5 != current.template5 ||
                updated.template6 != current.template6
            ) add("解密候选模板")
        }
        DetectResult(updated, changed, scriptUrl)
    }

    /** 对当前配置的几类核心地址做连通性检查。 */
    suspend fun healthCheck(config: BqbEndpointConfig): List<HealthItem> = withContext(Dispatchers.IO) {
        val cfg = config.normalized()
        listOf(
            check("沃丰凭证") {
                val (code, body) = httpGet(cfg.wofengPolicyUrl, 12000, 4096)
                HealthItem("沃丰凭证", code in 200..299 && body.contains("signature"), "HTTP $code")
            },
            check("表情包中转") {
                val (code, _) = httpGet(cfg.relayUrl, 12000, 512)
                HealthItem("表情包中转", code in 200..499, "HTTP $code")
            },
            check("表情包 CDN") {
                val (code, _) = httpGet(cfg.bqbEdgeBase + "/", 12000, 512)
                HealthItem("表情包 CDN", code in 200..499, "HTTP $code")
            },
            check("沃丰 CDN") {
                val (code, _) = httpGet(cfg.wofengCdnBase + "/", 12000, 512)
                HealthItem("沃丰 CDN", code in 200..499, "HTTP $code")
            },
            check("索引查询") {
                val (code, _) = httpGet(cfg.urlGetPrefix + "TEST", 12000, 512)
                HealthItem("索引查询", code in 200..499, "HTTP $code")
            }
        )
    }

    private suspend fun check(name: String, block: () -> HealthItem): HealthItem =
        runCatching(block).getOrElse { HealthItem(name, false, it.message ?: "网络错误") }

    /** 解开 bqb.js 里的 \xNN 转义，并把 '+', 'a'+'b' 式拼接直接接起来。 */
    private fun decodeJs(raw: String): String {
        val unhex = Regex("""\\x([0-9a-fA-F]{2})""").replace(raw) { m ->
            m.groupValues[1].toInt(16).toChar().toString()
        }
        return unhex.replace("'+'", "").replace("\"+\"", "")
    }

    private fun httpGet(url: String, timeoutMs: Int, maxChars: Int): Pair<Int, String> {
        val conn = (URL(url).openConnection() as HttpURLConnection)
        return try {
            conn.requestMethod = "GET"
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", UA)
            conn.setRequestProperty("Accept", "*/*")
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                val sb = StringBuilder()
                val buf = CharArray(8192)
                var total = 0
                while (total < maxChars) {
                    val n = reader.read(buf, 0, minOf(buf.size, maxChars - total))
                    if (n <= 0) break
                    sb.append(buf, 0, n)
                    total += n
                }
                sb.toString()
            }.orEmpty()
            code to text
        } finally {
            conn.disconnect()
        }
    }
}