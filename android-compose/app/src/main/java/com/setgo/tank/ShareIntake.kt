package com.setgo.tank

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

/**
 * 外部分享 / 快捷方式入口的待办队列（v1.0.63）。
 *
 * MainActivity 收到 ACTION_SEND / ACTION_VIEW 图片或快捷方式深链后，把图片复制到 cacheDir/share_in
 * 并写入 [pendingPath]（或写入 [pendingFeature]），AppShell 观察到变化后自动推入对应页面并清零。
 */
object ShareIntake {
    /** 待处理图片的本地缓存绝对路径（分享接图落「隐写检测」并自动分析）。 */
    var pendingPath by mutableStateOf<String?>(null)

    /** 待直接打开的功能 id（桌面长按 App Shortcuts / stegotank://feature/<id> 深链）。 */
    var pendingFeature by mutableStateOf<String?>(null)

    private const val SHARE_DIR = "share_in"
    private const val MAX_SHARE_BYTES = 64L * 1024 * 1024

    /** 把外部 Uri 的图片复制到应用缓存，返回本地文件绝对路径；失败返回 null。须在 IO 线程调用。 */
    fun cacheSharedImage(context: Context, uri: Uri): String? {
        return try {
            val resolver = context.contentResolver
            val mime = resolver.getType(uri) ?: ""
            val ext = when {
                mime.contains("png") -> "png"
                mime.contains("gif") -> "gif"
                mime.contains("webp") -> "webp"
                mime.contains("bmp") -> "bmp"
                else -> "jpg"
            }
            val dir = File(context.cacheDir, SHARE_DIR)
            if (!dir.exists()) dir.mkdirs()
            // 清理上一次分享缓存的旧文件，避免缓存目录堆积
            dir.listFiles()?.forEach { it.delete() }
            val out = File(dir, "shared_${System.currentTimeMillis()}.$ext")
            val copied = resolver.openInputStream(uri)?.use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > MAX_SHARE_BYTES) return@use false
                        output.write(buf, 0, n)
                    }
                    true
                }
            } ?: false
            if (copied && out.length() > 0) out.absolutePath else { out.delete(); null }
        } catch (_: Throwable) {
            null
        }
    }

    /** 解析 stegotank://feature/<id> 深链，合法 id 返回功能 id，否则 null。 */
    fun featureFromDeepLink(uri: Uri?): String? {
        if (uri == null) return null
        if (!uri.scheme.equals("stegotank", ignoreCase = true)) return null
        val host = uri.host.orEmpty()
        val seg = uri.lastPathSegment.orEmpty()
        val id = when {
            host == "feature" && seg.isNotEmpty() -> seg
            host.isNotEmpty() && seg.isEmpty() -> host
            else -> ""
        }
        return id.takeIf { features.any { f -> f.id == it } }
    }
}