package com.coursework.paytrack.data

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 轻量调试日志：记录最近捕获的通知，显示在设置页，方便排查解析问题 */
object DebugLog {

    private const val PREF = "paytrack_debug"
    private const val KEY = "entries"
    private const val MAX_ENTRIES = 10

    private val timeFormat = SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault())

    fun record(context: Context, message: String) {
        val sp = context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val old = sp.getString(KEY, "").orEmpty()
        val line = "${timeFormat.format(Date())}  $message"
        val entries = (listOf(line) + old.split("\n").filter { it.isNotBlank() })
            .take(MAX_ENTRIES)
        sp.edit().putString(KEY, entries.joinToString("\n")).apply()
    }

    fun read(context: Context): String {
        val sp = context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        return sp.getString(KEY, "").orEmpty()
    }

    fun clear(context: Context) {
        context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit().remove(KEY).apply()
    }
}
