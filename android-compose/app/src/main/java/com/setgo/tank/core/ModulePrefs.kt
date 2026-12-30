package com.setgo.tank.core

import android.content.Context

/**
 * 各模块「记住上次参数」偏好（v1.0.63）。
 * 只存少量轻量选项（位数、模式、算法档位等），SharedPreferences 读写都是毫秒级，同步调用即可。
 * 需在 Application/Activity 启动时调用 [init] 一次。
 */
object ModulePrefs {
    private const val PREFS = "tuyin_module_opts"
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    private fun sp() = appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun getBoolean(key: String, def: Boolean): Boolean = sp()?.getBoolean(key, def) ?: def
    fun setBoolean(key: String, value: Boolean) { sp()?.edit()?.putBoolean(key, value)?.apply() }

    fun getInt(key: String, def: Int): Int = sp()?.getInt(key, def) ?: def
    fun setInt(key: String, value: Int) { sp()?.edit()?.putInt(key, value)?.apply() }

    fun getString(key: String, def: String): String = sp()?.getString(key, def) ?: def
    fun setString(key: String, value: String) { sp()?.edit()?.putString(key, value)?.apply() }
}