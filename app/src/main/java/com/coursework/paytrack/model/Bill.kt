package com.coursework.paytrack.model

import java.util.UUID

/** 账单类型：支出 / 收入 */
enum class BillType { EXPENSE, INCOME }

/** 账单来源 */
enum class BillSource(val displayName: String) {
    WECHAT("微信"),
    ALIPAY("支付宝"),
    MANUAL("手动")
}

/** 账单状态：自动捕获的需要用户确认，手动录入的直接确认 */
enum class BillStatus { PENDING, CONFIRMED }

data class Bill(
    val id: String = UUID.randomUUID().toString(),
    val type: BillType,
    val amountCents: Long,
    val merchant: String,
    val category: String,
    val source: BillSource,
    val timestamp: Long,
    val rawText: String = "",
    val status: BillStatus = BillStatus.CONFIRMED,
    val notificationKey: String = ""
) {
    val amountYuan: Double get() = amountCents / 100.0
}
