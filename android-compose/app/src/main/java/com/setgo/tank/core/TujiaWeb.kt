package com.setgo.tank.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.util.Base64

/**
 * 图夹网页 / 网络原图载入：
 * - 支持 data:image URL、图片直链、以及包含图片的普通网页；
 * - 网页会按 og:image → twitter:image → JSON-LD → <img> → 裸图片 URL 的顺序解析候选，
 *   优先返回真正的 PNG / GIF（图夹可提取格式），其它图片作为兜底返回；
 * - 全程手动处理重定向与大小上限，避免网页过大或图片超限导致 OOM。
 */
object TujiaWeb {

    data class Loaded(
        val bytes: ByteArray,
        val sourceUrl: String,
        val finalUrl: String,
        val fromPage: Boolean,
        val name: String
    )

    class TujiaWebException(message: String) : Exception(message)

    private const val MAX_IMAGE_BYTES = 128L * 1024 * 1024
    private const val MAX_HTML_BYTES = 3L * 1024 * 1024
    private const val MAX_CANDIDATES = 14
    private const val UA = "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    suspend fun loadImage(rawUrl: String, onStatus: (String) -> Unit = {}): Loaded =
        withContext(Dispatchers.IO) {
            var input = rawUrl.trim()
            if (input.isEmpty()) throw TujiaWebException("请先输入图片或网页链接")
            if (input.startsWith("data:image/", ignoreCase = true)) {
                return@withContext decodeDataUrl(input)
            }
            if (!input.startsWith("http://", ignoreCase = true) &&
                !input.startsWith("https://", ignoreCase = true)
            ) {
                input = if (input.startsWith("//")) "https:$input" else "https://$input"
            }

            onStatus("正在连接链接…")
            val first = fetch(input, MAX_IMAGE_BYTES)
            if (looksLikeImage(first.bytes) || first.contentType.startsWith("image/")) {
                return@withContext Loaded(
                    bytes = first.bytes,
                    sourceUrl = input,
                    finalUrl = first.finalUrl,
                    fromPage = false,
                    name = deriveName(first.finalUrl, first.bytes)
                )
            }

            val htmlBytes = if (first.bytes.size > MAX_HTML_BYTES) first.bytes.copyOf(MAX_HTML_BYTES.toInt()) else first.bytes
            val html = String(htmlBytes, Charsets.UTF_8)
            if (!looksLikeHtml(first.contentType, html)) {
                throw TujiaWebException("链接返回的不是图片或网页（${first.contentType.ifBlank { "未知类型" }}）")
            }

            onStatus("正在解析网页中的图片…")
            val candidates = extractImageCandidates(html, first.finalUrl)
            if (candidates.isEmpty()) throw TujiaWebException("网页里没有找到可用的图片链接")

            var fallback: Loaded? = null
            var lastError = ""
            val tryLimit = candidates.take(MAX_CANDIDATES)
            for ((index, candidate) in tryLimit.withIndex()) {
                onStatus("正在尝试图片 ${index + 1}/${tryLimit.size}…")
                val got = runCatching {
                    if (candidate.startsWith("data:image/", ignoreCase = true)) {
                        decodeDataUrl(candidate)
                    } else {
                        val res = fetch(candidate, MAX_IMAGE_BYTES)
                        if (!looksLikeImage(res.bytes) && !res.contentType.startsWith("image/")) {
                            throw TujiaWebException("不是有效图片")
                        }
                        Loaded(
                            bytes = res.bytes,
                            sourceUrl = input,
                            finalUrl = res.finalUrl,
                            fromPage = true,
                            name = deriveName(res.finalUrl, res.bytes)
                        )
                    }
                }.onFailure { lastError = it.message.orEmpty() }.getOrNull() ?: continue

                if (TujiaTank.isPng(got.bytes) || TujiaTank.isGif(got.bytes)) {
                    return@withContext got.copy(fromPage = true)
                }
                if (fallback == null) fallback = got.copy(fromPage = true)
            }
            fallback ?: throw TujiaWebException(
                "未能从网页加载图片" + if (lastError.isNotBlank()) "：$lastError" else ""
            )
        }

    // ---------------- 网络 ----------------

    private data class FetchResult(
        val bytes: ByteArray,
        val contentType: String,
        val finalUrl: String
    )

    private fun fetch(startUrl: String, maxBytes: Long): FetchResult {
        var current = startUrl
        repeat(7) { hop ->
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 45_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", UA)
                setRequestProperty("Accept", "image/avif,image/webp,image/png,image/gif,image/*;q=0.8,text/html;q=0.6,*/*;q=0.5")
                setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.6")
                setRequestProperty("Referer", originOf(current))
            }
            try {
                val code = conn.responseCode
                if (code in 300..399 && code != 304) {
                    val loc = conn.getHeaderField("Location")
                    if (loc.isNullOrBlank()) throw TujiaWebException("链接重定向缺少目标地址")
                    current = URL(URL(current), loc).toString()
                    return@repeat
                }
                if (code !in 200..299) {
                    throw TujiaWebException("链接访问失败 HTTP $code")
                }
                val declared = conn.contentLengthLong
                val limit = if (declared > maxBytes) {
                    throw TujiaWebException("图片超过 ${maxBytes / 1024 / 1024} MB 上限")
                } else maxBytes
                val bytes = conn.inputStream.use { readLimited(it, limit) }
                val ct = conn.contentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
                return FetchResult(bytes, ct, current)
            } catch (e: TujiaWebException) {
                throw e
            } catch (e: Exception) {
                throw TujiaWebException("网络加载失败：${e.message?.take(80) ?: e.javaClass.simpleName}")
            } finally {
                runCatching { conn.disconnect() }
            }
        }
        throw TujiaWebException("重定向次数过多")
    }

    private fun originOf(url: String): String = runCatching {
        val u = URL(url)
        "${u.protocol}://${u.authority}/"
    }.getOrDefault("")

    private fun readLimited(input: InputStream, limit: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            total += n
            if (total > limit) throw TujiaWebException("内容超过 ${limit / 1024 / 1024} MB 上限")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    // ---------------- 网页解析 ----------------

    private fun extractImageCandidates(html: String, baseUrl: String): List<String> {
        val raw = LinkedHashMap<String, Int>() // url -> priority（越小越优先）
        fun add(value: String?, priority: Int) {
            val clean = cleanUrl(value) ?: return
            if (clean.startsWith("data:image/") || clean.startsWith("http://") || clean.startsWith("https://")) {
                val old = raw[clean]
                if (old == null || priority < old) raw[clean] = priority
            }
        }

        // 1) og:image / twitter:image（属性顺序任意）
        val metaTags = Regex("<meta\\b[^>]*>", RegexOption.IGNORE_CASE).findAll(html)
        for (m in metaTags) {
            val tag = m.value
            val key = attr(tag, "property") ?: attr(tag, "name") ?: continue
            val k = key.lowercase()
            if (k == "og:image" || k == "og:image:url" || k == "og:image:secure_url" || k == "twitter:image") {
                add(resolveUrl(baseUrl, attr(tag, "content")), 0)
            }
        }

        // 2) JSON-LD / 内联脚本里的 image 字段
        Regex("\"(?:image|thumbnailUrl|contentUrl)\"\\s*:\\s*\"([^\"]+)\"", RegexOption.IGNORE_CASE)
            .findAll(html).forEach { add(resolveUrl(baseUrl, unescapeJs(it.groupValues[1])), 1) }
        Regex("\"(?:image|thumbnailUrl|contentUrl)\"\\s*:\\s*\\[\\s*\"([^\"]+)\"", RegexOption.IGNORE_CASE)
            .findAll(html).forEach { add(resolveUrl(baseUrl, unescapeJs(it.groupValues[1])), 1) }

        // 3) img 标签：src / data-src / data-original / data-lazy-src / srcset
        val imgTags = Regex("<img\\b[^>]*>", RegexOption.IGNORE_CASE).findAll(html)
        for (m in imgTags) {
            val tag = m.value
            val src = attr(tag, "src") ?: attr(tag, "data-src") ?: attr(tag, "data-original")
                ?: attr(tag, "data-lazy-src") ?: attr(tag, "data-url")
            val candidate = (if (src != null) resolveUrl(baseUrl, src) else null)
                ?: attr(tag, "srcset")?.let { firstSrcSet(it, baseUrl) }
            if (candidate != null) {
                val priority = when {
                    candidate.contains("tujia", true) -> 2
                    Regex("\\.(png|gif)(\\?|$)", RegexOption.IGNORE_CASE).containsMatchIn(candidate) -> 3
                    else -> 5
                }
                add(candidate, priority)
            }
        }

        // 4) 链接 / CSS 背景 / 裸 URL
        Regex("https?://[^\\s\"'<>]+?\\.(?:png|gif|jpe?g|webp)(?:\\?[^\\s\"'<>]*)?", RegexOption.IGNORE_CASE)
            .findAll(html).forEach { add(unescapeHtml(it.value).trimEnd(')', ',', ';'), 6) }
        Regex("url\\(\\s*['\"]?([^'\")\\s]+)['\"]?\\s*\\)", RegexOption.IGNORE_CASE)
            .findAll(html).forEach { add(resolveUrl(baseUrl, it.groupValues[1]), 7) }

        // 5) 页面自身 query 里藏着图片地址（如 /proxy?url=https%3A%2F%2F...png）
        runCatching {
            val query = URL(baseUrl).query.orEmpty()
            Regex("(?:^|&)(?:url|img|image|src|target)=([^&]+)", RegexOption.IGNORE_CASE)
                .findAll(query)
                .forEach { m ->
                    val decoded = runCatching { URLDecoder.decode(m.groupValues[1], "UTF-8") }.getOrNull()
                    add(resolveUrl(baseUrl, decoded), 2)
                }
        }

        return raw.entries.sortedWith(compareBy({ it.value }, { it.key })).map { it.key }.distinct()
    }

    private fun attr(tag: String, name: String): String? {
        val regex = Regex("\\b" + Regex.escape(name) + "\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))", RegexOption.IGNORE_CASE)
        val m = regex.find(tag) ?: return null
        return (m.groups[1]?.value ?: m.groups[2]?.value ?: m.groups[3]?.value)?.let { unescapeHtml(it.trim()) }?.takeIf { it.isNotBlank() }
    }

    private fun firstSrcSet(value: String, baseUrl: String): String? {
        val first = value.split(',').firstOrNull()?.trim()?.substringBefore(' ')?.trim().orEmpty()
        return resolveUrl(baseUrl, first)
    }

    private fun cleanUrl(value: String?): String? {
        if (value == null) return null
        var v = unescapeHtml(unescapeJs(value.trim()))
        if (v.startsWith("//")) v = "https:$v"
        if (v.startsWith("data:image/", ignoreCase = true)) return v
        if (v.startsWith("http://") || v.startsWith("https://")) return v
        return null
    }

    private fun resolveUrl(baseUrl: String, value: String?): String? {
        if (value.isNullOrBlank()) return null
        var v = unescapeHtml(unescapeJs(value.trim()))
        if (v.startsWith("data:image/", ignoreCase = true)) return v
        if (v.startsWith("//")) return "https:$v"
        if (v.startsWith("http://") || v.startsWith("https://")) return v
        if (v.startsWith("javascript:") || v.startsWith("#")) return null
        return runCatching { URL(URL(baseUrl), v).toString() }.getOrNull()
    }

    private fun unescapeJs(s: String): String = s
        .replace("\\u002F", "/")
        .replace("\\u002f", "/")
        .replace("\\u0026", "&")
        .replace("\\/", "/")
        .replace("\\\"", "\"")

    private fun unescapeHtml(s: String): String = s
        .replace("&amp;", "&")
        .replace("&#38;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")

    private fun looksLikeHtml(contentType: String, text: String): Boolean {
        if (contentType.contains("html") || contentType.contains("xhtml")) return true
        val head = text.take(512).trimStart().lowercase()
        return head.startsWith("<!doctype html") || head.startsWith("<html") ||
            (head.startsWith("<") && (text.contains("<img", true) || text.contains("<meta", true)))
    }

    private fun looksLikeImage(bytes: ByteArray): Boolean {
        if (TujiaTank.isPng(bytes) || TujiaTank.isGif(bytes)) return true
        if (bytes.size < 4) return false
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        val b2 = bytes[2].toInt() and 0xFF
        // JPEG: FF D8 FF
        if (b0 == 0xFF && b1 == 0xD8 && b2 == 0xFF) return true
        // WebP: RIFF....WEBP
        if (bytes.size >= 12 && b0 == 'R'.code && b1 == 'I'.code && b2 == 'F'.code &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        ) return true
        // BMP: BM
        return b0 == 'B'.code && b1 == 'M'.code
    }

    private fun decodeDataUrl(input: String): Loaded {
        val comma = input.indexOf(',')
        if (comma < 0) throw TujiaWebException("data 图片格式不正确")
        val meta = input.take(comma)
        val body = input.substring(comma + 1)
        val isBase64 = meta.contains(";base64", ignoreCase = true)
        val bytes = runCatching {
            if (isBase64) Base64.getDecoder().decode(body.trim())
            else URLDecoder.decode(body, "UTF-8").toByteArray(Charsets.ISO_8859_1)
        }.getOrElse { throw TujiaWebException("data 图片解码失败") }
        if (bytes.size > MAX_IMAGE_BYTES) throw TujiaWebException("图片超过 ${MAX_IMAGE_BYTES / 1024 / 1024} MB 上限")
        if (!looksLikeImage(bytes)) throw TujiaWebException("data 内容不是有效图片")
        return Loaded(bytes, "data:image", "data:image", false, deriveName("data:image", bytes))
    }

    private fun deriveName(url: String, bytes: ByteArray): String {
        val path = runCatching { URL(url).path }.getOrDefault("")
        val base = path.substringAfterLast('/').substringBefore('?').trim().ifBlank { "tujia_web" }
        val ext = when {
            TujiaTank.isGif(bytes) -> ".gif"
            TujiaTank.isPng(bytes) -> ".png"
            else -> base.substringAfterLast('.', "").let { if (it.isNotBlank()) ".$it" else ".img" }
        }
        val stem = base.substringBeforeLast('.').ifBlank { "tujia_web" }.take(48)
        return if (stem.endsWith(ext)) stem else stem + ext
    }
}