package com.setgo.tank.core

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 崩溃 / 调试日志本地落盘（仅自用调试，不上传远端仓库）。
 * 未捕获异常堆栈与手动埋点都追加写到 App 外部私有目录 crash.log，闪退重启后可取出发送。
 */
internal object CrashLog {

    private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val appContext = context.applicationContext
        val default = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching<Unit> {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                write(appContext, "UNCAUGHT thread=${thread.name}", sw.toString())
            }
            default?.uncaughtException(thread, throwable)
        }
    }

    /** 手动写一行调试标记（带时间戳与线程名） */
    fun log(context: Context, tag: String, message: String) {
        runCatching<Unit> { write(context.applicationContext, tag, message) }
    }

    /** 记录一段异常堆栈 */
    fun append(context: Context, tag: String, throwable: Throwable?) {
        runCatching<Unit> {
            val sw = StringWriter()
            throwable?.printStackTrace(PrintWriter(sw))
            write(context.applicationContext, tag, sw.toString())
        }
    }

    private fun write(appContext: Context, tag: String, detail: String?) {
        val file = logFile(appContext)
        val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault()).format(Date())
        val sb = StringBuilder("===== $ts  $tag =====\n")
        if (!detail.isNullOrBlank()) sb.appendLine(detail)
        sb.appendLine()
        file.appendText(sb.toString())
    }

    /** 崩溃日志文件路径（App 外部私有目录，文件管理器 / adb 可访问） */
    fun logFile(context: Context): File {
        val dir = context.applicationContext.getExternalFilesDir(null)
            ?: context.applicationContext.filesDir
        return File(dir, "crash.log")
    }
}
