package com.coursework.paytrack.data

import android.content.Context

/** 用户设置：监听开关等，SharedPreferences 持久化 */
class Prefs(context: Context) {

    private val sp = context.getSharedPreferences("paytrack_prefs", Context.MODE_PRIVATE)

    var wechatEnabled: Boolean
        get() = sp.getBoolean(KEY_WECHAT, true)
        set(value) = sp.edit().putBoolean(KEY_WECHAT, value).apply()

    var alipayEnabled: Boolean
        get() = sp.getBoolean(KEY_ALIPAY, true)
        set(value) = sp.edit().putBoolean(KEY_ALIPAY, value).apply()

    /** 每月预算（分），0 表示未设置 */
    var monthlyBudgetCents: Long
        get() = sp.getLong(KEY_BUDGET, 0L)
        set(value) = sp.edit().putLong(KEY_BUDGET, value).apply()

    companion object {
        private const val KEY_WECHAT = "wechat_enabled"
        private const val KEY_ALIPAY = "alipay_enabled"
        private const val KEY_BUDGET = "monthly_budget_cents"
    }
}
