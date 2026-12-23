package com.setgo.tank.core

import java.net.URLDecoder

/**
 * 表情包水印解析器：从剪贴板文本、分享文案、二维码内容或图片 URL 中提取 4–6 位水印。
 * 水印字符集与站点 generateWatermark 对齐：大写字母（去掉 I），另兼容数字与旧码。
 */
internal object BqbWatermark {

    private val STOP = setOf(
        "HTTP", "HTTPS", "WWW", "COM", "NET", "ORG", "CN", "TOP", "XYZ", "SITE",
        "HTML", "JSON", "TEXT", "FILE", "FILES", "LINK", "LINKS", "URL", "URLS", "API",
        "PNG", "JPEG", "JPG", "WEBP", "GIF", "MP4", "MOV", "AVI", "PDF", "ZIP",
        "BQB", "WOFENG", "XIXI", "GONGUI", "STEGO", "TANK", "STEG", "DATA",
        "THIS", "THAT", "WITH", "FROM", "YOUR", "HAVE", "WILL", "JUST", "LIKE", "MORE",
        "SOME", "TIME", "VERY", "GOOD", "ONLY", "OVER", "SUCH", "TAKE", "INTO", "YEAR",
        "THEY", "THEM", "THEN", "WHEN", "WHAT", "WERE", "BEEN", "BEING", "HERE", "THERE",
        "THANK", "THANKS", "PLEASE", "SHARE", "CLICK", "COPY", "OPEN", "SAVE", "SEND",
        "LOAD", "VIEW", "FULL", "SCREEN", "FOUND", "ERROR", "EMPTY", "VALID", "CHECK",
        "SCAN", "AUTO", "PROBE", "NODE", "SERVER", "HOST", "PATH", "IMAGE", "VIDEO",
        "PHOTO", "STICKER", "WATER", "MARK", "CODE", "SIZE", "NAME", "TYPE", "NEXT",
        "PREV", "BACK", "HOME", "MENU", "EDIT", "DONE", "MODE", "INFO", "USER", "TRUE",
        "FALSE", "NULL", "NONE", "TEST", "DEMO", "FREE", "HELP", "SHOW", "HIDE", "READ",
        "WRITE", "MAKE", "WORK", "PLAY", "STOP", "EXIT", "QUIT", "SORT", "FIND", "LOST"
    )

    /** 返回按可信度排序的水印候选（已去重）。 */
    fun findAll(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        val text = decodeIfNeeded(raw.trim())
        val hits = LinkedHashSet<String>()

        fun add(value: String?, strong: Boolean = true) {
            val c = value?.trim()?.uppercase() ?: return
            if (!isValid(c, strong)) return
            hits += c
        }

        // 1) 明确参数：?watermark=ABCD / wm=ABCD / code=...
        Regex("(?i)(?:watermark|wm|wmid|code|filename|fileName)=([A-Za-z0-9]{4,6})")
            .findAll(text).forEach { add(it.groupValues[1]) }

        // 2) 路径 / 文件名：/ABCD.png、/ABCD.mp4、bqb_ABCD.png
        Regex("(?i)/([A-Za-z0-9]{4,6})\\.(?:png|gif|jpe?g|webp|mp4)(?=$|[?#&])")
            .findAll(text).forEach { add(it.groupValues[1]) }
        Regex("(?i)(?:bqb|tj|stego)[_-]([A-Za-z0-9]{4,6})(?:\\.|$|[?_&])")
            .findAll(text).forEach { add(it.groupValues[1]) }

        // 3) 中文语境：水印：ABCD / 提取码 ABCD / 口令为 ABCD
        Regex("(?:水印|浮水印|提取码|提取碼|口令|代码|代碼|解压码|解壓碼)\\s*(?:是|为|為|[:：])?\\s*([A-Za-z0-9]{4,6})")
            .findAll(text).forEach { add(it.groupValues[1]) }

        // 4) 整段文本本身就是水印
        add(text)

        // 5) 文本中的独立大写代码（只有原始大写才采纳，避免普通英文单词）
        Regex("(?<![A-Za-z0-9])([A-Z0-9]{4,6})(?![A-Za-z0-9])")
            .findAll(text)
            .forEach { m ->
                val token = m.groupValues[1]
                if (token.any { it.isLetter() } && token == token.uppercase()) add(token, strong = false)
            }

        // 6) 常见分享文案里的小写水印（带上下文或纯 4/5 位字母）
        Regex("(?i)(?:watermark|水印|浮水印|提取码|口令)\\s*[:：]?\\s*([a-z]{4,6})")
            .findAll(text).forEach { add(it.groupValues[1]) }

        return hits.toList()
    }

    fun best(raw: String?): String? = findAll(raw).firstOrNull()

    /** 水印是否合法：4–6 位大写字母 / 数字，排除站点不使用的 I 与常见英文词。 */
    fun isValid(code: String, strong: Boolean = true): Boolean {
        val c = code.uppercase()
        if (c.length !in 4..6) return false
        if (!c.all { it in 'A'..'Z' || it in '0'..'9' }) return false
        if (c.contains('I')) return false
        if (c.count { it in 'A'..'Z' } < 2) return false
        if (c in STOP) return false
        if (!strong && c.length > 5 && c.all { it in 'A'..'Z' } && c.any { it in "AEIOU" } && !c.any { it.isDigit() }) {
            // 6 位纯字母容易撞普通英文词；除非来自明确上下文，否则不当作水印
            return false
        }
        return true
    }

    private fun decodeIfNeeded(text: String): String {
        if (!text.contains('%')) return text
        return runCatching { URLDecoder.decode(text, "UTF-8") }.getOrDefault(text)
    }
}