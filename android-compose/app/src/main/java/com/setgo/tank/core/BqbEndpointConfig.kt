package com.setgo.tank.core

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * 表情包混淆可配置接口。
 * 线上 bqb.js 改版频繁：默认配置内置 2026-12 实测可用的一套，
 * 用户既可以在页面点「探测线上接口」自动从最新脚本提取，也可以手动粘贴自己的接口并持久化。
 */
internal data class BqbEndpointConfig(
    /** 自动探测时抓取的网页入口，页面里引用 bqb.js */
    val probePageUrl: String = DEFAULT_PROBE_PAGE,
    /** 表情包（4 位）中转上传地址 */
    val relayUrl: String = BqbConstants.RELAY_URL,
    /** 沃丰（5 位）上传凭证地址 */
    val wofengPolicyUrl: String = BqbConstants.WOFENG_POLICY_URL,
    /** 沃丰 CDN 直链前缀（不含 /{wm}.png） */
    val wofengCdnBase: String = BqbConstants.WOFENG_CDN_BASE,
    /** 表情包 CDN 直链前缀 */
    val bqbEdgeBase: String = BqbConstants.BQB_EDGE_BASE,
    /** 欧普上传 / 资源域名 */
    val xixiUploadUrl: String = BqbConstants.XIXI_UPLOAD_URL,
    val xixiBase: String = BqbConstants.XIXI_BASE,
    /** URL 索引登记与查询 */
    val urlStore: String = BqbConstants.URL_STORE,
    val urlGetPrefix: String = BqbConstants.URL_GET_PREFIX,
    /** 共轨（七牛）上传 */
    val gonguiTokenUrl: String = BqbConstants.GONGUI_TOKEN_URL,
    val gonguiUploadUrl: String = BqbConstants.GONGUI_UPLOAD_URL,
    val gonguiBase: String = BqbConstants.GONGUI_BASE,
    /** 上传成功后向 tc.qdqqd.com/url 报备的登记地址 */
    val registerUrl: String = BqbConstants.MINIO_REGISTER_URL,
    /** 解密候选模板，{wm} 会被替换为水印 */
    val template4: List<String> = defaultTemplate4(bqbEdgeBase, wofengCdnBase, urlGetPrefix),
    val template5: List<String> = defaultTemplate5(wofengCdnBase, urlGetPrefix),
    val template6: List<String> = defaultTemplate6(wofengCdnBase, urlGetPrefix)
) {

    fun candidates(wm: String): List<String> {
        val list = when (wm.length) {
            4 -> template4
            6 -> template6
            else -> template5
        }
        return list.map { it.trim().replace("{wm}", wm) }
            .filter { it.startsWith("http://") || it.startsWith("https://") }
            .distinct()
    }

    /** 去掉首尾空白与空行，避免用户粘贴时带上多余内容。 */
    fun normalized(): BqbEndpointConfig = copy(
        probePageUrl = probePageUrl.trim(),
        relayUrl = relayUrl.trim(),
        wofengPolicyUrl = wofengPolicyUrl.trim(),
        wofengCdnBase = wofengCdnBase.trim().trimEnd('/'),
        bqbEdgeBase = bqbEdgeBase.trim().trimEnd('/'),
        xixiUploadUrl = xixiUploadUrl.trim(),
        xixiBase = xixiBase.trim().trimEnd('/'),
        urlStore = urlStore.trim(),
        urlGetPrefix = urlGetPrefix.trim(),
        gonguiTokenUrl = gonguiTokenUrl.trim(),
        gonguiUploadUrl = gonguiUploadUrl.trim(),
        gonguiBase = gonguiBase.trim().trimEnd('/'),
        registerUrl = registerUrl.trim(),
        template4 = cleanTemplate(template4),
        template5 = cleanTemplate(template5),
        template6 = cleanTemplate(template6)
    )

    companion object {
        const val DEFAULT_PROBE_PAGE = "https://bqb.qdqqd.com/"

        fun defaultTemplate4(edgeBase: String, wofengBase: String, getPrefix: String): List<String> = listOf(
            "$edgeBase/{wm}.png",
            "$edgeBase/{wm}.mp4",
            "$wofengBase/{wm}.png",
            "$wofengBase/{wm}.mp4",
            "$getPrefix{wm}"
        )

        fun defaultTemplate5(wofengBase: String, getPrefix: String): List<String> = listOf(
            "$wofengBase/{wm}.png",
            "$wofengBase/{wm}.mp4",
            "$getPrefix{wm}"
        )

        fun defaultTemplate6(wofengBase: String, getPrefix: String): List<String> = listOf(
            "$getPrefix{wm}",
            "$wofengBase/{wm}.png",
            "$wofengBase/{wm}.mp4"
        )

        private fun cleanTemplate(list: List<String>): List<String> =
            list.map { it.trim() }.filter { it.isNotBlank() }.distinct()
    }
}

/** 本地持久化：SharedPreferences 存一份 JSON；没有记录时使用内置默认配置。 */
internal object BqbEndpointStore {
    private const val PREF = "bqb_endpoint_config_v2"
    private const val KEY_JSON = "config_json"

    fun load(context: Context): BqbEndpointConfig {
        val raw = context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY_JSON, null)
            ?: return BqbEndpointConfig()
        return runCatching { fromJson(JSONObject(raw)) }.getOrDefault(BqbEndpointConfig())
    }

    fun save(context: Context, config: BqbEndpointConfig): BqbEndpointConfig {
        val clean = config.normalized()
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
            .putString(KEY_JSON, toJson(clean).toString())
            .apply()
        return clean
    }

    fun reset(context: Context): BqbEndpointConfig {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().remove(KEY_JSON).apply()
        return BqbEndpointConfig()
    }

    fun isCustom(context: Context): Boolean =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).contains(KEY_JSON)

    private fun toJson(c: BqbEndpointConfig): JSONObject = JSONObject()
        .put("probePageUrl", c.probePageUrl)
        .put("relayUrl", c.relayUrl)
        .put("wofengPolicyUrl", c.wofengPolicyUrl)
        .put("wofengCdnBase", c.wofengCdnBase)
        .put("bqbEdgeBase", c.bqbEdgeBase)
        .put("xixiUploadUrl", c.xixiUploadUrl)
        .put("xixiBase", c.xixiBase)
        .put("urlStore", c.urlStore)
        .put("urlGetPrefix", c.urlGetPrefix)
        .put("gonguiTokenUrl", c.gonguiTokenUrl)
        .put("gonguiUploadUrl", c.gonguiUploadUrl)
        .put("gonguiBase", c.gonguiBase)
        .put("registerUrl", c.registerUrl)
        .put("template4", JSONArray(c.template4))
        .put("template5", JSONArray(c.template5))
        .put("template6", JSONArray(c.template6))

    private fun fromJson(j: JSONObject): BqbEndpointConfig {
        val d = BqbEndpointConfig()
        return BqbEndpointConfig(
            probePageUrl = j.optString("probePageUrl", d.probePageUrl),
            relayUrl = j.optString("relayUrl", d.relayUrl),
            wofengPolicyUrl = j.optString("wofengPolicyUrl", d.wofengPolicyUrl),
            wofengCdnBase = j.optString("wofengCdnBase", d.wofengCdnBase),
            bqbEdgeBase = j.optString("bqbEdgeBase", d.bqbEdgeBase),
            xixiUploadUrl = j.optString("xixiUploadUrl", d.xixiUploadUrl),
            xixiBase = j.optString("xixiBase", d.xixiBase),
            urlStore = j.optString("urlStore", d.urlStore),
            urlGetPrefix = j.optString("urlGetPrefix", d.urlGetPrefix),
            gonguiTokenUrl = j.optString("gonguiTokenUrl", d.gonguiTokenUrl),
            gonguiUploadUrl = j.optString("gonguiUploadUrl", d.gonguiUploadUrl),
            gonguiBase = j.optString("gonguiBase", d.gonguiBase),
            registerUrl = j.optString("registerUrl", d.registerUrl),
            template4 = j.optStringList("template4", d.template4),
            template5 = j.optStringList("template5", d.template5),
            template6 = j.optStringList("template6", d.template6)
        ).normalized()
    }

    private fun JSONObject.optStringList(key: String, fallback: List<String>): List<String> {
        val arr = optJSONArray(key) ?: return fallback
        return buildList {
            for (i in 0 until arr.length()) {
                val s = arr.optString(i)
                if (s.isNotBlank()) add(s)
            }
        }.ifEmpty { fallback }
    }
}