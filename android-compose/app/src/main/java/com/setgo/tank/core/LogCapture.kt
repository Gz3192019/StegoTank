package com.setgo.tank.core

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 诊断日志导出（仅自用调试，不上传远端仓库）。
 * 汇总崩溃堆栈（crash.log）+ 当前进程 logcat + 设备/版本信息，写入公共 Download 目录；
 * 公共目录不可用时兜底写入 App 外部私有目录。
 */
internal object LogCapture {

    data class Result(
        val savedPath: String,
        val crashBytes: Long,
        val logcatChars: Int,
        val error: String? = null
    )

    fun capture(context: Context): Result {
        val appCtx = context.applicationContext
        val sb = StringBuilder()
        val now = Date()
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(now)

        sb.appendLine("===== StegoTank 诊断日志 =====")
        sb.appendLine("时间: $stamp")
        sb.appendLine("机型: ${Build.MODEL} (${Build.MANUFACTURER})")
        sb.appendLine("系统: Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        val version = runCatching {
            val pi = appCtx.packageManager.getPackageInfo(appCtx.packageName, 0)
            "${pi.versionName} (code ${pi.versionCode})"
        }.getOrDefault("unknown")
        sb.appendLine("包名: ${appCtx.packageName}")
        sb.appendLine("版本: $version")
        sb.appendLine()

        // 1. 崩溃堆栈（全局未捕获异常处理器落盘）
        val crashFile = CrashLog.logFile(appCtx)
        val crashText = if (crashFile.exists()) crashFile.readText() else ""
        sb.appendLine("===== 崩溃堆栈 crash.log (${crashFile.length()} bytes) =====")
        sb.appendLine(crashText.ifEmpty { "（暂无崩溃记录）" })
        sb.appendLine()

        // 2. logcat 缓冲（普通应用可读自身进程；崩溃已死进程的历史以 crash.log 为准）
        sb.appendLine("===== logcat (main/system 缓冲) =====")
        val logcat = runCatching { readLogcat() }
            .getOrElse { "（logcat 读取失败: ${it.javaClass.simpleName}: ${it.message}）" }
        sb.appendLine(logcat.ifEmpty { "（logcat 为空）" })

        val name = "StegoTank-log-" +
            SimpleDateFormat("yyyyMMdd-HHmmss", Locale.getDefault()).format(now) + ".txt"
        val bytes = sb.toString().toByteArray(Charsets.UTF_8)

        return write(appCtx, name, bytes, crashFile.length(), logcat.length)
    }

    private fun readLogcat(): String {
        // 不带 --pid：尽量捞 main/system 缓冲里残留的上次崩溃记录（普通应用可读自身进程历史）
        val proc = Runtime.getRuntime().exec(
            arrayOf("logcat", "-d", "-v", "time", "-b", "main,system")
        )
        val out = proc.inputStream.bufferedReader().readText()
        val err = proc.errorStream.bufferedReader().readText()
        proc.waitFor()
        val keywords = listOf(
            "FATAL", "AndroidRuntime", "libc", "DEBUG", "SIGSEGV", "SIGABRT",
            "com.setgo.tank", "ChatWeb", "ChatScreen", "CrashLog", "Exception", "Error"
        )
        val matched = out.lines().filter { line -> keywords.any { line.contains(it, ignoreCase = true) } }
        val sb = StringBuilder()
        if (matched.isNotEmpty()) {
            sb.appendLine("--- 崩溃相关行（过滤自 main/system）---")
            matched.takeLast(300).forEach { sb.appendLine(it) }
            sb.appendLine()
        }
        sb.appendLine("--- 当前进程尾部日志（最后 120 行）---")
        out.lines().takeLast(120).forEach { sb.appendLine(it) }
        if (err.isNotBlank()) sb.appendLine("\n[stderr]\n$err")
        return sb.toString()
    }

    private fun write(
        ctx: Context,
        name: String,
        bytes: ByteArray,
        crashBytes: Long,
        logcatChars: Int
    ): Result {
        // 优先写入公共 Download（文件管理器直接可见，无需存储权限）
        runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri: Uri = ctx.contentResolver.insert(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI, values
            ) ?: return@runCatching
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            return Result("Download/$name", crashBytes, logcatChars)
        }
        // 兜底：App 外部私有目录
        val dir = ctx.getExternalFilesDir(null) ?: ctx.filesDir
        val file = File(dir, name)
        file.writeBytes(bytes)
        return Result(file.absolutePath, crashBytes, logcatChars)
    }
}
