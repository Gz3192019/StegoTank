package com.setgo.tank.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.random.Random

/** 沃丰（wofeng）上传凭证 */
internal data class WofengPolicy(
    val host: String,
    val policy: String,
    val signature: String,
    val accessId: String,
    val dir: String
)

/**
 * 表情包混淆云端网络层（纯 HttpURLConnection，不引入第三方网络库）。
 * 链路对齐 2026-12 线上 bqb.js：
 * - 表情包（bqb）：中转换 4 位水印 → 其余节点后台复制
 * - 沃丰（wofeng）：取上传凭证 → OSS 表单上传（5 位水印）→ 其余节点后台复制
 * - 欧普（xixi）/ 共轨（gongui）：上传后走 URL 索引登记，主要作为复制节点与解密兜底
 * - 解密：按水印长度选择节点顺序 → Range 探测 → 拉取；二维码识别改为本地 ZXing 解码
 */
internal object BqbClient {

    private val replicaScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // ---------------- 上传入口 ----------------

    suspend fun upload(
        server: String,
        bytes: ByteArray,
        mime: String,
        config: BqbEndpointConfig,
        progress: (Long, Long) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val isVideo = mime.startsWith("video/")
        if (!mime.startsWith("image/") && !isVideo) throw IllegalStateException("文件异常")
        val limit = BqbConstants.maxSize(server)
        if (limit > 0 && bytes.size > limit) {
            throw IllegalStateException("文件超过上限（${limit / 1024 / 1024}MB）")
        }
        val cfg = config.normalized()
        val wm = when (server) {
            BqbConstants.SERVER_WOFENG -> uploadWofeng(cfg, generateWatermark(5), bytes, mime, progress)
            BqbConstants.SERVER_BQB -> relayUpload(cfg, bytes, mime, progress)
            BqbConstants.SERVER_XIXI -> uploadXixi(cfg, generateWatermark(5), bytes, mime, progress)
            BqbConstants.SERVER_GONGUI -> uploadGongui(cfg, generateWatermark(6), bytes, mime, progress)
            else -> throw IllegalStateException("未知上传通道")
        }
        replicateAsync(cfg, server, wm, bytes, mime)
        wm
    }

    /** 站点行为：主通道成功后，用同一水印把文件后台复制到备用节点（失败忽略）。 */
    private fun replicateAsync(
        config: BqbEndpointConfig,
        fromServer: String,
        wm: String,
        bytes: ByteArray,
        mime: String
    ) {
        val targets = BqbConstants.SERVER_REPLICAS[fromServer].orEmpty()
        if (targets.isEmpty() || wm.isBlank()) return
        replicaScope.launch {
            targets.forEach { target ->
                val limit = BqbConstants.maxSize(target)
                if (limit > 0 && bytes.size > limit) return@forEach
                runCatching {
                    when (target) {
                        BqbConstants.SERVER_WOFENG -> uploadWofeng(config, wm, bytes, mime) { _, _ -> }
                        BqbConstants.SERVER_XIXI -> uploadXixi(config, wm, bytes, mime) { _, _ -> }
                        BqbConstants.SERVER_GONGUI -> uploadGongui(config, wm, bytes, mime) { _, _ -> }
                    }
                }
            }
        }
    }

    /** 表情包（bqb）中转：POST 文件到中转地址，返回后端分配的 4 位水印。 */
    private fun relayUpload(
        config: BqbEndpointConfig,
        bytes: ByteArray,
        mime: String,
        progress: (Long, Long) -> Unit
    ): String {
        val ext = if (mime.startsWith("video/")) "mp4" else "png"
        val res = postMultipart(
            url = config.relayUrl,
            fields = emptyMap(),
            fileField = "file",
            fileName = "upload.$ext",
            mime = mime,
            bytes = bytes,
            progress = progress
        )
        if (res.code !in 200..299) throw IllegalStateException("中转失败 HTTP ${res.code}")
        val json = runCatching { JSONObject(res.text) }.getOrNull()
            ?: throw IllegalStateException("中转响应解析失败")
        if (!json.optBoolean("success")) {
            val msg = json.optString("errorMessage").ifBlank { json.optString("message") }
            throw IllegalStateException(msg.ifBlank { "中转失败" })
        }
        val fileName = json.optString("fileName")
        if (fileName.isBlank()) throw IllegalStateException("中转未返回水印")
        return fileName.uppercase()
    }

    /** 沃丰（wofeng）：GET 上传凭证 → OSS 表单上传，返回 5 位水印。 */
    private fun uploadWofeng(
        config: BqbEndpointConfig,
        wm: String,
        bytes: ByteArray,
        mime: String,
        progress: (Long, Long) -> Unit
    ): String {
        val policy = fetchWofengPolicy(config.wofengPolicyUrl)
        val ext = if (mime.startsWith("video/")) "mp4" else "png"
        val key = policy.dir + wm + "." + ext
        val fields = linkedMapOf(
            "key" to key,
            "policy" to policy.policy,
            "OSSAccessKeyId" to policy.accessId,
            "signature" to policy.signature
        )
        val res = postMultipart(
            url = policy.host,
            fields = fields,
            fileField = "file",
            fileName = "upload.$ext",
            mime = mime,
            bytes = bytes,
            progress = progress
        )
        if (res.code !in 200..299) throw IllegalStateException("上传失败 HTTP ${res.code}")
        return wm
    }

    private fun fetchWofengPolicy(policyUrl: String): WofengPolicy {
        val conn = openGet(policyUrl, sendReferer = false)
        val code = conn.responseCode
        val text = conn.readTextSafe()
        conn.disconnect()
        if (code !in 200..299) throw IllegalStateException("上传凭证失败 HTTP $code")
        val json = runCatching { JSONObject(text) }.getOrNull()
            ?: throw IllegalStateException("网络异常")
        val host = json.optString("host").trimEnd('/')
        val signature = json.optString("signature")
        if (host.isBlank() || signature.isBlank()) throw IllegalStateException("网络异常")
        val rawDir = json.optString("dir").ifBlank { "icon/tid26/" }
        val dir = if (rawDir.endsWith("/")) rawDir else "$rawDir/"
        return WofengPolicy(
            host = host,
            policy = json.optString("policy"),
            signature = signature,
            accessId = json.optString("accessid").ifBlank { BqbConstants.WOFENG_ACCESS_KEY_ID },
            dir = dir
        )
    }

    /** 欧普（xixi）：上传文件 → 拼出资源 URL → 到 URL 索引登记，返回水印。 */
    private fun uploadXixi(
        config: BqbEndpointConfig,
        wm: String,
        bytes: ByteArray,
        mime: String,
        progress: (Long, Long) -> Unit
    ): String {
        val ext = if (mime.startsWith("video/")) "mp4" else "png"
        val res = postMultipart(
            url = config.xixiUploadUrl,
            fields = emptyMap(),
            fileField = "file",
            fileName = "upload.$ext",
            mime = mime,
            bytes = bytes,
            progress = progress
        )
        if (res.code !in 200..299) throw IllegalStateException("欧普上传失败 HTTP ${res.code}")
        val json = runCatching { JSONObject(res.text) }.getOrNull()
            ?: throw IllegalStateException("欧普响应解析失败")
        val path = json.optString("url").ifBlank {
            json.optJSONObject("data")?.optString("url").orEmpty()
        }
        if (path.isBlank()) throw IllegalStateException("欧普未返回文件地址")
        val full = if (path.startsWith("http")) "$path#.$ext" else "${config.xixiBase.trimEnd('/')}$path#.$ext"
        return postUrlStore(config.urlStore, full, wm).ifBlank { wm }
    }

    /** 共轨（gongui）：取七牛 token → 上传七牛 → 到 URL 索引登记，返回水印。 */
    private fun uploadGongui(
        config: BqbEndpointConfig,
        wm: String,
        bytes: ByteArray,
        mime: String,
        progress: (Long, Long) -> Unit
    ): String {
        val token = fetchGonguiToken(config.gonguiTokenUrl)
        val ext = if (mime.startsWith("video/")) "mp4" else "png"
        val res = postMultipart(
            url = config.gonguiUploadUrl,
            fields = linkedMapOf("token" to token),
            fileField = "file",
            fileName = "upload.$ext",
            mime = mime,
            bytes = bytes,
            progress = progress
        )
        if (res.code !in 200..299) throw IllegalStateException("共轨上传失败 HTTP ${res.code}")
        val json = runCatching { JSONObject(res.text) }.getOrNull()
        val hash = json?.optString("hash").orEmpty()
        if (hash.isBlank()) throw IllegalStateException("网络异常")
        val full = "${config.gonguiBase.trimEnd('/')}/$hash#.$ext"
        return postUrlStore(config.urlStore, full, wm).ifBlank { wm }
    }

    private fun fetchGonguiToken(tokenUrl: String): String {
        val conn = openPost(tokenUrl)
        conn.doOutput = true
        conn.outputStream.use { }
        val code = conn.responseCode
        val text = conn.readTextSafe()
        conn.disconnect()
        if (code !in 200..299) throw IllegalStateException("网络异常 HTTP $code")
        val json = runCatching { JSONObject(text) }.getOrNull()
        val token = json?.optJSONObject("data")?.optString("token").orEmpty()
        if (token.isBlank()) throw IllegalStateException("网络异常")
        return token
    }

    /** URL 索引登记：{url, watermark} → 返回后端实际记录的水印。 */
    private fun postUrlStore(storeUrl: String, url: String, watermark: String): String {
        val conn = openPost(storeUrl)
        conn.setRequestProperty("Content-Type", "application/json")
        conn.doOutput = true
        val body = JSONObject().put("url", url).put("watermark", watermark).toString()
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val text = conn.readTextSafe()
        conn.disconnect()
        if (code !in 200..299) throw IllegalStateException("登记失败 HTTP $code")
        return runCatching { JSONObject(text).optString("watermark") }.getOrDefault("")
    }

    // ---------------- 解密探测 / 下载 ----------------

    /**
     * Range 探测候选地址，返回 "image" / "video" / null。
     * 判定顺序：content-type 前缀 → URL 正则 video|_video_mp4 → 默认 image。
     */
    suspend fun probe(url: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = openGet(url, sendReferer = false)
            conn.connectTimeout = BqbConstants.PROBE_TIMEOUT_MS
            conn.readTimeout = BqbConstants.PROBE_TIMEOUT_MS
            conn.setRequestProperty("Range", "bytes=0-0")
            val code = conn.responseCode
            val ok = code in 200..299 || code == 206
            val contentType = conn.getHeaderField("Content-Type")?.lowercase().orEmpty()
            conn.disconnect()
            if (!ok) return@withContext null
            when {
                contentType.contains("text/html") -> null
                contentType.contains("video") -> "video"
                contentType.contains("image") -> "image"
                Regex("video|_video_mp4|\\.mp4").containsMatchIn(url.lowercase()) -> "video"
                contentType.isBlank() -> null
                else -> "image"
            }
        }.getOrNull()
    }

    /** 全量下载资源为字节数组，进度回调（已下载 / 总长度，长度未知时总长度为 0）。 */
    suspend fun download(
        url: String,
        sendReferer: Boolean = false,
        progress: (Long, Long) -> Unit
    ): ByteArray = withContext(Dispatchers.IO) {
        val conn = openGet(url, sendReferer)
        conn.connectTimeout = 15000
        conn.readTimeout = 60000
        val code = conn.responseCode
        if (code !in 200..299 && code != 206) {
            conn.disconnect()
            throw IllegalStateException("资源加载失败 HTTP $code")
        }
        val total = conn.getHeaderField("Content-Length")?.toLongOrNull() ?: 0L
        val out = ByteArrayOutputStream()
        conn.inputStream.use { input ->
            val buf = ByteArray(64 * 1024)
            var read: Int
            while (input.read(buf).also { read = it } != -1) {
                out.write(buf, 0, read)
                progress(out.size().toLong(), total)
            }
        }
        conn.disconnect()
        out.toByteArray()
    }

    // ---------------- 登记 ----------------

    /** minio 登记（仅记录失败，不抛异常）；url 为空时直接返回。 */
    suspend fun registerMinio(registerUrl: String, url: String) = withContext(Dispatchers.IO) {
        if (registerUrl.isBlank() || url.isBlank()) return@withContext
        runCatching {
            val conn = openPost(registerUrl)
            conn.setRequestProperty("Content-Type", "application/json")
            conn.doOutput = true
            conn.outputStream.use { it.write(JSONObject().put("url", url).toString().toByteArray()) }
            conn.responseCode
            conn.disconnect()
        }
        Unit
    }

    // ---------------- 工具 ----------------

    /** 生成 n 位随机水印（字符集对齐站点）。 */
    fun generateWatermark(n: Int): String {
        val chars = BqbConstants.WATERMARK_CHARS
        return buildString { repeat(n) { append(chars[Random.nextInt(chars.length)]) } }
    }

    /** 上传后向 tc.qdqqd.com/url 登记的告知链接（仅 bqb / wofeng 有）。 */
    fun buildMinioUrl(config: BqbEndpointConfig, server: String, wm: String, isVideo: Boolean): String {
        val ext = if (isVideo) "mp4" else "png"
        return when (server) {
            BqbConstants.SERVER_BQB -> "${config.bqbEdgeBase.trimEnd('/')}/$wm.$ext"
            BqbConstants.SERVER_WOFENG -> "${config.wofengCdnBase.trimEnd('/')}/$wm.$ext"
            else -> ""
        }
    }

    private fun openGet(url: String, sendReferer: Boolean = false): HttpURLConnection {
        val conn = (URL(url).openConnection() as HttpURLConnection)
        conn.requestMethod = "GET"
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) StegoTank/bqb")
        // 站点统一 referrerPolicy=no-referrer，带 Referer 可能被 CDN 防盗链拦截
        if (sendReferer) conn.setRequestProperty("Referer", "https://bqb.qdqqd.com/")
        return conn
    }

    private fun openPost(url: String): HttpURLConnection {
        val conn = (URL(url).openConnection() as HttpURLConnection)
        conn.requestMethod = "POST"
        conn.connectTimeout = 15000
        conn.readTimeout = 60000
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) StegoTank/bqb")
        conn.setRequestProperty("Referer", "https://bqb.qdqqd.com/")
        conn.instanceFollowRedirects = false
        return conn
    }

    private data class HttpResult(val code: Int, val text: String)

    private fun HttpURLConnection.readTextSafe(): String =
        runCatching { errorStream?.bufferedReader()?.use { it.readText() } ?: inputStream.bufferedReader().use { it.readText() } }
            .getOrDefault("")

    private fun multipartBoundary(): String =
        "----BqbBoundary" + System.currentTimeMillis().toString(16) + Random.nextLong(0xFFFF)

    /**
     * 流式 multipart/form-data POST：先普通字段，再文件字段。
     * 使用固定长度流，避免把 50MB 级文件重复拷成多份字节数组。
     */
    private fun postMultipart(
        url: String,
        fields: Map<String, String>,
        fileField: String,
        fileName: String,
        mime: String,
        bytes: ByteArray,
        progress: ((Long, Long) -> Unit)? = null
    ): HttpResult {
        val boundary = multipartBoundary()
        val head = ByteArrayOutputStream()
        fields.forEach { (name, value) ->
            head.writeText("--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n")
            head.writeText(value)
            head.writeText("\r\n")
        }
        head.writeText("--$boundary\r\nContent-Disposition: form-data; name=\"$fileField\"; filename=\"$fileName\"\r\nContent-Type: $mime\r\n\r\n")
        val fileHeader = head.toByteArray()
        val tail = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)

        val conn = openPost(url)
        conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        conn.setFixedLengthStreamingMode(fileHeader.size.toLong() + bytes.size + tail.size)
        conn.doOutput = true
        conn.outputStream.use { out ->
            out.write(fileHeader)
            val buf = ByteArray(64 * 1024)
            var off = 0
            while (off < bytes.size) {
                val n = minOf(buf.size, bytes.size - off)
                out.write(bytes, off, n)
                off += n
                progress?.invoke(off.toLong(), bytes.size.toLong())
            }
            out.write(tail)
            out.flush()
        }
        val code = conn.responseCode
        val text = conn.readTextSafe()
        conn.disconnect()
        return HttpResult(code, text)
    }

    private fun ByteArrayOutputStream.writeText(s: String) {
        write(s.toByteArray(Charsets.UTF_8))
    }
}