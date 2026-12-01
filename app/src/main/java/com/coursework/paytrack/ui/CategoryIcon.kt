package com.coursework.paytrack.ui

import com.coursework.paytrack.R

/** 分类对应的卡通贴纸图标 */
object CategoryIcon {
    fun of(category: String): Int = when (category) {
        "餐饮美食" -> R.drawable.ic_cat_food
        "交通出行" -> R.drawable.ic_cat_transport
        "购物消费" -> R.drawable.ic_cat_shopping
        "生活缴费" -> R.drawable.ic_cat_living
        "娱乐休闲" -> R.drawable.ic_cat_fun
        "医疗健康" -> R.drawable.ic_cat_medical
        "教育培训" -> R.drawable.ic_cat_edu
        "转账红包" -> R.drawable.ic_cat_transfer
        "收入" -> R.drawable.ic_cat_income
        else -> R.drawable.ic_cat_other
    }
}
