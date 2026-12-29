package com.setgo.tank.ui

import android.content.Context

/** 首页最近使用（SharedPreferences 持久化，按打开顺序倒序保留最近 6 个）。 */
internal object HomePrefs {
    private const val PREFS = "suite_home_prefs"
    private const val KEY_RECENT = "recent"
    private const val MAX_RECENT = 6

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun recent(context: Context): List<String> =
        prefs(context).getString(KEY_RECENT, "").orEmpty()
            .split(',').map { it.trim() }.filter { it.isNotEmpty() }

    fun noteOpened(context: Context, id: String): List<String> {
        val next = (listOf(id) + recent(context).filter { it != id }).take(MAX_RECENT)
        prefs(context).edit().putString(KEY_RECENT, next.joinToString(",")).apply()
        return next
    }
}