package com.setgo.tank.core

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/**
 * 通过 FileProvider 调起系统分享，不用先写入相册再手动找图。
 * 临时文件放在 cacheDir/shared_out/，自动清理超过 1 小时的旧文件。
 */
object ShareImage {
    private const val DIR_NAME = "shared_out"
    private const val MAX_AGE_MS = 60L * 60L * 1000L

    fun shareBitmap(context: Context, bitmap: Bitmap?, fileName: String = "image.png", onDone: ((Boolean) -> Unit)? = null) {
        if (bitmap == null) {
            onDone?.invoke(false)
            return
        }
        Thread {
            val result = runCatching {
                val dir = prepareDir(context)
                val safe = fileName.ifBlank { "image.png" }
                val out = File(dir, safe)
                FileOutputStream(out).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                sendSingle(context, FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", out), "image/png")
            }.isSuccess
            Handler(Looper.getMainLooper()).post {
                if (!result) Toast.makeText(context, "分享失败", Toast.LENGTH_SHORT).show()
                onDone?.invoke(result)
            }
        }.start()
    }

    fun shareBytes(context: Context, bytes: ByteArray?, fileName: String, mime: String = "image/jpeg", onDone: ((Boolean) -> Unit)? = null) {
        if (bytes == null) {
            onDone?.invoke(false)
            return
        }
        Thread {
            val result = runCatching {
                val dir = prepareDir(context)
                val out = File(dir, fileName.ifBlank { "image.jpg" })
                out.writeBytes(bytes)
                sendSingle(context, FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", out), mime)
            }.isSuccess
            Handler(Looper.getMainLooper()).post {
                if (!result) Toast.makeText(context, "分享失败", Toast.LENGTH_SHORT).show()
                onDone?.invoke(result)
            }
        }.start()
    }

    /** 批量队列直接分享缓存目录里已完成的结果，无需先落相册。 */
    fun sharePaths(context: Context, paths: List<String>) {
        val valid = paths.map { File(it) }.filter { it.exists() && it.length() > 0L }
        if (valid.isEmpty()) {
            Toast.makeText(context, "没有可分享的结果", Toast.LENGTH_SHORT).show()
            return
        }
        runCatching {
            val uris = ArrayList(valid.map { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it) })
            val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "image/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                clipData = ClipData.newRawUri(null, uris.first()).apply {
                    for (i in 1 until uris.size) addItem(ClipData.Item(uris[i]))
                }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(send, null))
        }.onFailure {
            Toast.makeText(context, "无法调起分享面板", Toast.LENGTH_SHORT).show()
        }
    }

    private fun sendSingle(context: Context, uri: android.net.Uri, mime: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, null))
    }

    private fun prepareDir(context: Context): File {
        val dir = File(context.cacheDir, DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        val now = System.currentTimeMillis()
        dir.listFiles()?.forEach { f ->
            if (now - f.lastModified() > MAX_AGE_MS) runCatching { f.delete() }
        }
        return dir
    }
}
