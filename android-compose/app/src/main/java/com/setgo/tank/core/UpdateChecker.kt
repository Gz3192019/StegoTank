package com.setgo.tank.core

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * 关于页检查更新：直接请求 GitHub Releases API，解析出线上最高版本并与本机版本比较。
 *
 * - 不依赖浏览器 / WebView；API 直连失败时自动尝试 gh-proxy / ghfast 镜像前缀；
 * - 版本比较按数字段逐段比较（1.0.50 > 1.0.7），tag 开头的 v 与 - 后缀忽略；
 * - 选中版本附带发布说明与 APK 资源地址，由关于页决定「下载 APK」还是「查看发布页」。
 */
internal object UpdateChecker {

    private const val API_URL =
        "https://api.github.com/repos/Gz3192019/StegoTank/releases?per_page=20"
    private val ENDPOINTS = listOf(
        API_URL,
        "https://gh-proxy.com/$API_URL",
        "https://ghfast.top/$API_URL"
    )

    data class ReleaseInfo(
        val version: String,
        val title: String,
        val notes: String,
        val htmlUrl: String,
        val apkUrl: String?,
        val publishedAt: String,
        val prerelease: Boolean
    )

    data class Result(
        val currentVersion: String,
        val latest: ReleaseInfo?,
        val hasUpdate: Boolean,
        val error: String?
    )

    suspend fun check(currentVersion: String): Result = withContext(Dispatchers.IO) {
        var lastError: String? = null
        for (url in ENDPOINTS) {
            try {
                val (code, body) = httpGet(url)
                if (code == 200) {
                    val list = parseReleases(body)
                    if (list.isNotEmpty()) {
                        val latest = list.maxWithOrNull { a, b -> compareVersions(a.version, b.version) }
                        if (latest != null) {
                            return@withContext Result(
                                currentVersion = currentVersion,
                                latest = latest,
                                hasUpdate = compareVersions(latest.version, currentVersion) > 0,
                                error = null
                            )
                        }
                    } else {
                        lastError = "没有可用发行版"
                    }
                } else if (code == 403 || code == 429) {
                    lastError = "GitHub API 限流（HTTP $code）"
                } else {
                    lastError = "HTTP $code"
                }
            } catch (e: Exception) {
                lastError = e.message ?: "网络错误"
            }
        }
        Result(currentVersion, null, false, lastError ?: "无法连接 GitHub")
    }

    /** 逐段数字比较版本号，忽略前缀 v / V 与 -、+ 后缀。返回 -1 / 0 / 1。 */
    fun compareVersions(a: String, b: String): Int {
        val pa = versionParts(a)
        val pb = versionParts(b)
        val n = maxOf(pa.size, pb.size)
        for (i in 0 until n) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return if (x > y) 1 else -1
        }
        return 0
    }

    private fun versionParts(v: String): List<Int> {
        val core = v.trim().removePrefix("v").removePrefix("V")
            .substringBefore('-').substringBefore('+')
        return core.split('.').map { seg ->
            seg.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        }
    }

    private fun parseReleases(body: String): List<ReleaseInfo> {
        val arr = runCatching { JSONArray(body) }.getOrNull() ?: return emptyList()
        val out = mutableListOf<ReleaseInfo>()
        for (i in 0 until arr.length()) {
            val o = runCatching { arr.getJSONObject(i) }.getOrNull() ?: continue
            if (o.optBoolean("draft", false)) continue
            val tag = o.optString("tag_name").trim()
            if (tag.isBlank()) continue
            val name = o.optString("name").trim().ifBlank { tag }
            val notes = o.optString("body").trim()
            val html = o.optString("html_url").trim()
            val published = o.optString("published_at").trim().take(10)
            val apk = pickApkUrl(o.optJSONArray("assets"))
            out += ReleaseInfo(
                version = if (tag.startsWith("v", ignoreCase = true)) tag else "v$tag",
                title = name,
                notes = notes,
                htmlUrl = html,
                apkUrl = apk,
                publishedAt = published,
                prerelease = o.optBoolean("prerelease", false)
            )
        }
        return out
    }

    private fun pickApkUrl(assets: JSONArray?): String? {
        if (assets == null) return null
        var firstApk: String? = null
        for (i in 0 until assets.length()) {
            val a = runCatching { assets.getJSONObject(i) }.getOrNull() ?: continue
            val name = a.optString("name")
            val url = a.optString("browser_download_url")
            if (!name.endsWith(".apk", ignoreCase = true) || url.isBlank()) continue
            if (firstApk == null) firstApk = url
            if (name.contains("StegoTank", ignoreCase = true)) return url
        }
        return firstApk
    }

    private fun httpGet(url: String): Pair<Int, String> {
        val conn = (URL(url).openConnection() as HttpURLConnection)
        return try {
            conn.requestMethod = "GET"
            conn.connectTimeout = 12000
            conn.readTimeout = 15000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "StegoTank-Android-UpdateChecker")
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            code to text
        } finally {
            conn.disconnect()
        }
    }
}

/**
 * 检查更新偏好与全站共享状态（v1.0.63）：
 * - [autoCheckEnabled]：启动时是否静默检查一次（默认开，设置页「交互/检查更新」可切换）；
 * - [result]：最近一次检查结果，关于页与启动检查共用；有更新时首页底栏「关于」项显示红点；
 * - [dialogRequested]：静默检查发现新版本后挂起，关于页处于活跃状态时自动弹出一次并消费复位。
 */
internal object UpdateCenter {
    private const val PREFS = "tuyin_update"
    private const val KEY_AUTO = "auto_check"
    private var appContext: Context? = null

    var autoCheck by mutableStateOf(true)
        private set
    var result by mutableStateOf<UpdateChecker.Result?>(null)
        private set
    var checking by mutableStateOf(false)
        private set
    var dialogRequested by mutableStateOf(false)
        private set

    val hasUpdate: Boolean get() = result?.hasUpdate == true

    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        result = null
        dialogRequested = false
        checking = false
        autoCheck = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_AUTO, true)
    }

    fun setAutoCheckEnabled(on: Boolean) {
        autoCheck = on
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putBoolean(KEY_AUTO, on)?.apply()
    }

    /** 消费弹窗请求（关于页弹出后调用）。 */
    fun consumeDialog() {
        dialogRequested = false
    }

    /** 执行一次检查更新并写回共享结果；startup=true 时若发现新版本会挂起一个待弹出的弹窗请求。 */
    suspend fun check(currentVersion: String, startup: Boolean = false): UpdateChecker.Result {
        if (checking) return result ?: UpdateChecker.Result(currentVersion, null, false, null)
        checking = true
        val r = try {
            UpdateChecker.check(currentVersion)
        } catch (e: Exception) {
            UpdateChecker.Result(currentVersion, null, false, e.message ?: "网络错误")
        }
        result = r
        checking = false
        if (startup && r.hasUpdate) dialogRequested = true
        return r
    }
}