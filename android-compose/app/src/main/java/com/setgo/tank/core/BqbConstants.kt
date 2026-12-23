package com.setgo.tank.core

/**
 * 表情包混淆（bqb）云端链路常量。
 * 2026-12 起站点 bqb.js 切换到新一批公共中转节点，本文件按线上脚本逐字段对齐：
 * 上传支持 表情包(bqb 4 位) / 沃丰(wofeng 5 位) / 欧普(xixi 5 位) / 共轨(gongui 6 位)，
 * 其中主选单以 沃丰、表情包 为主，欧普 / 共轨作为后台复制与解密兜底。
 */
internal object BqbConstants {

    // ---------------- 服务端标识 ----------------

    const val SERVER_BQB = "bqb"
    const val SERVER_WOFENG = "wofeng"
    const val SERVER_XIXI = "xixi"
    const val SERVER_GONGUI = "gongui"

    /** 页面可选的主上传通道（站点当前可用项） */
    val PRIMARY_SERVERS = listOf(SERVER_WOFENG, SERVER_BQB)

    // ---------------- 上传接口 ----------------

    /** 表情包（bqb）中转：POST 文件到这里，换取后端分配的 4 位水印 */
    const val RELAY_URL = "https://bqbjk.caozhilou.cn/"

    /** 沃丰（wofeng）上传凭证（GET）：返回 host / policy / signature / accessid / dir */
    const val WOFENG_POLICY_URL =
        "https://udesk.test.caozhilou.cn/spa1/file_upload_policy?marking=web.mg.rich_editor_copy&key=1"

    /** 沃丰兜底 AccessKeyId（与接口返回的 accessid 一致） */
    const val WOFENG_ACCESS_KEY_ID = "LTAI5t6yX5M8PcbrAdeugTWP"

    /** 欧普（xixi）文件上传接口 */
    const val XIXI_UPLOAD_URL = "https://cac.opple.com/yc-media/servlet/upload"

    /** 欧普资源前缀 */
    const val XIXI_BASE = "https://cac.opple.com"

    /** 统一 URL 索引：欧普/共轨上传后登记 {url, watermark}，解密时按水印换回直链 */
    const val URL_STORE = "https://xixikefu-edge.test.caozhilou.cn/url/store"
    const val URL_GET_PREFIX = "https://xixikefu-edge.test.caozhilou.cn/url/get?watermark="

    /** 共轨（gongui）七牛上传凭证（POST）与上传地址 */
    const val GONGUI_TOKEN_URL =
        "https://gongui.test.caozhilou.cn/commonrail/api/rest-api/qiniu/uToken.json"
    const val GONGUI_UPLOAD_URL = "https://upload.qiniup.com"
    const val GONGUI_BASE = "https://static2.51gonggui.com"

    /** minio / 通知登记：把已上传资源的公网 URL 报给后端索引（失败不阻断流程） */
    const val MINIO_REGISTER_URL = "https://tc.qdqqd.com/url"

    /** 固定封面底图（站点默认底图） */
    const val FIXED_BASE_IMAGE_URL =
        "https://zkaicc.huilan.com/aicc/api/aicc-file/miniofile/preViewPicture/aicc/THR80EMV_1789653247816.jpg"

    /** 匿名聊天室入口（多线路测速选线页，点"进入"跳转各域名聊天服务） */
    const val CHAT_URL = "https://tj.qdqqd.com/nmlts.html"

    /** 匿名聊天备用线路（与站点 servers 数组一致）；测速 HEAD，超时 8s，失败重试一次 */
    val CHAT_SERVERS = listOf(
        "https://nmlts.caozhilou.cn",
        "https://nmlts.dpdns.org",
        "https://nmlts.412291.xyz",
        "https://nmlts.0147258.xyz",
        "https://nmlts.zone.id",
        "https://z.nmlts.qd.je",
        "https://nmlts.lovie.me"
    )

    /** 线路测速超时（ms），对齐站点 8000ms */
    const val CHAT_PROBE_TIMEOUT_MS = 8000

    /** 水印字符集：25 个大写字母，去掉 I（与站点 generateWatermark 一致） */
    const val WATERMARK_CHARS = "ABCDEFGHJKLMNOPQRSTUVWXYZ"

    /** 探测超时（ms），对齐站点 probeUrl 的 12000ms */
    const val PROBE_TIMEOUT_MS = 12000

    /** 封面画布边长（px），站点固定 600 */
    const val COVER_SIZE = 600

    /** 各通道文件上限（字节），对齐站点 SERVER_MAX_SIZE */
    const val MAX_BQB = 5L * 1024 * 1024
    const val MAX_WOFENG = 50L * 1024 * 1024
    const val MAX_XIXI = 50L * 1024 * 1024
    const val MAX_GONGUI = 200L * 1024 * 1024

    fun maxSize(server: String): Long = when (server) {
        SERVER_BQB -> MAX_BQB
        SERVER_WOFENG -> MAX_WOFENG
        SERVER_XIXI -> MAX_XIXI
        SERVER_GONGUI -> MAX_GONGUI
        else -> 0L
    }

    /** 该通道解密时优先读取的 CDN 直链（仅 bqb / wofeng 有固定拼接规则） */
    const val BQB_EDGE_BASE = "https://bqb-edge.caozhilou.cn"
    const val WOFENG_CDN_BASE = "https://pro-cs-freq.udeskcs.com/icon/tid26"

    /** 上传后主通道需要回传到 tc.qdqqd.com/url 的告知链接；欧普/共轨无 */
    fun notifyUrl(server: String, wm: String, isVideo: Boolean): String? {
        val ext = if (isVideo) "mp4" else "png"
        return when (server) {
            SERVER_BQB -> "$BQB_EDGE_BASE/$wm.$ext"
            SERVER_WOFENG -> "$WOFENG_CDN_BASE/$wm.$ext"
            else -> null
        }
    }

    /** 某主通道上传完成后，站点会顺手复制到这些备用节点（同一水印，失败忽略） */
    val SERVER_REPLICAS: Map<String, List<String>> = mapOf(
        SERVER_BQB to listOf(SERVER_WOFENG, SERVER_XIXI, SERVER_GONGUI),
        SERVER_WOFENG to listOf(SERVER_XIXI, SERVER_GONGUI),
        SERVER_XIXI to listOf(SERVER_WOFENG, SERVER_GONGUI),
        SERVER_GONGUI to listOf(SERVER_WOFENG, SERVER_XIXI)
    )

    /**
     * 解密候选地址，严格对齐线上 viewImage：
     * - 4 位（表情包）：bqb-edge png/mp4 → 沃丰 png/mp4 → 欧普索引
     * - 6 位（共轨）：欧普索引 → 沃丰 png/mp4
     * - 其它（多为 5 位沃丰）：沃丰 png/mp4 → 欧普索引
     */
    fun candidates(wm: String): List<String> {
        val udesk = listOf(
            "$WOFENG_CDN_BASE/$wm.png",
            "$WOFENG_CDN_BASE/$wm.mp4"
        )
        val xixi = "$URL_GET_PREFIX$wm"
        return when (wm.length) {
            4 -> listOf(
                "$BQB_EDGE_BASE/$wm.png",
                "$BQB_EDGE_BASE/$wm.mp4"
            ) + udesk + xixi
            6 -> listOf(xixi) + udesk
            else -> udesk + xixi
        }
    }
}