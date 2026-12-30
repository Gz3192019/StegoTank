package com.setgo.tank.core

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicInteger

/**
 * 统一历史记录：聚合所有功能模块（LSB / JPEG / 文本 / RAC / 幻影 / 光棱 / 混淆 / 图夹 / 批量 / 检测）的操作记录。
 * 每条记录 = 时间 + 模块 + 操作类型 + 缩略图；最多 50 条，新的在前；SharedPreferences 存 JSON，缩略图存 filesDir。
 *
 * v1.0.63 起 [add] 改为异步：缩略图缩放压缩与 JSON 读写都在单线程 IO 队列里跑，调用方（主线程/协程）立即返回，
 * 写完后回主线程递增 [revision] 通知历史页刷新；串行队列保证连续多次 add 的顺序与文件不打架。
 */
object UnifiedHistory {

    data class Entry(
        val ts: Long,          // 时间戳
        val module: String,    // 模块 id：lsb / jpeg / text / rac / phantom / prism / arnold / bqb / tujia / batch / detect
        val action: String,    // 操作类型 id：encode / extract / save / scramble / restore / detect
        val thumb: String?     // 缩略图本地文件绝对路径（无图时为 null）
    )

    private const val PREFS = "tuyin_uni_history"
    private const val KEY = "entries"
    private const val MAX = 50
    private const val THUMB_DIR = "uni_history"

    /** 单线程串行执行器：缩略图与 JSON 的读写按提交顺序依次完成，避免并发互相覆盖。 */
    private val worker = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val thumbSeq = AtomicInteger(0)

    /** 写入 / 清空时自增，历史页与任何组合态历史入口据此自动刷新（页面常驻组合不会重建）。 */
    var revision by mutableIntStateOf(0)
        private set

    /** 记录一条操作（bitmap 非空时在后台生成缩略图并落盘） */
    fun add(context: Context, module: String, action: String, bitmap: Bitmap?) {
        val app = context.applicationContext
        worker.launch {
            try {
                val now = System.currentTimeMillis()
                val thumb = bitmap?.let { saveThumb(app, it, now) }
                val sp = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                val arr = JSONArray(sp.getString(KEY, "[]") ?: "[]")
                val obj = JSONObject().apply {
                    put("ts", now)
                    put("module", module)
                    put("action", action)
                    put("thumb", thumb ?: "")
                }
                arr.put(obj)
                // 最多保留 50 条，新的在前
                val newest = JSONArray()
                for (i in (arr.length() - 1) downTo 0) newest.put(arr.get(i))
                while (newest.length() > MAX) newest.remove(newest.length() - 1)
                sp.edit().putString(KEY, newest.toString()).apply()
                // 清掉超出上限后遗留的旧缩略图文件，避免 filesDir 长期堆积
                try {
                    val keep = HashSet<String>()
                    for (i in 0 until newest.length()) {
                        val t = newest.optJSONObject(i)?.optString("thumb").orEmpty()
                        if (t.isNotEmpty()) keep.add(t)
                    }
                    File(app.filesDir, THUMB_DIR).listFiles()?.forEach { f ->
                        if (f.absolutePath !in keep) f.delete()
                    }
                } catch (_: Throwable) { }
                withContext(Dispatchers.Main.immediate) { revision++ }
            } catch (_: Throwable) { }
        }
    }

    fun list(context: Context): List<Entry> {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val arr = JSONArray(sp.getString(KEY, "[]") ?: "[]")
        val out = ArrayList<Entry>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(Entry(
                ts = o.optLong("ts", 0L),
                module = o.optString("module", ""),
                action = o.optString("action", ""),
                thumb = o.optString("thumb", "").ifEmpty { null }
            ))
        }
        return out
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
        // 清理缩略图文件
        try {
            val dir = File(context.filesDir, THUMB_DIR)
            dir.listFiles()?.forEach { it.delete() }
        } catch (_: Throwable) { }
        revision++
    }

    /** 生成缩略图：最长边 240px，JPEG 80 压缩，存 filesDir/uni_history/thumb_<ts>_<seq>.jpg */
    private fun saveThumb(context: Context, bmp: Bitmap, ts: Long): String? {
        return try {
            val dir = File(context.filesDir, THUMB_DIR)
            if (!dir.exists()) dir.mkdirs()
            val scale = 240f / maxOf(bmp.width, bmp.height)
            val w = (bmp.width * scale).toInt().coerceAtLeast(1)
            val h = (bmp.height * scale).toInt().coerceAtLeast(1)
            val small = Bitmap.createScaledBitmap(bmp, w, h, true)
            val f = File(dir, "thumb_${ts}_${thumbSeq.incrementAndGet()}.jpg")
            FileOutputStream(f).use { small.compress(Bitmap.CompressFormat.JPEG, 80, it) }
            if (small !== bmp) small.recycle()
            f.absolutePath
        } catch (_: Throwable) { null }
    }
}