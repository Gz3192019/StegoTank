package com.setgo.tank.core

import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 图片文字识别（OCR）预留接口。
 * 站点网页版用 Tesseract.js（chi_sim+eng）本地 worker；本工程曾评估接入 ML Kit 捆绑中文识别，
 * 但模型 + 原生库 + 运行时会使安装包增大约 26MB 并在冷启动自动初始化，低频辅助功能不值得，
 * 故未内置 OCR 引擎。当前识别返回 null，页面侧提示暂不可用；后续如需离线识别再换轻量方案。
 */
internal object BqbOcr {

    /** 识别图片文字；未内置引擎，固定返回 null。 */
    suspend fun recognize(bitmap: Bitmap): String? = withContext(Dispatchers.Default) {
        null
    }
}
