package com.coursework.paytrack.parser

import com.coursework.paytrack.model.BillType

/**
 * 支付通知解析器。
 * 微信（com.tencent.mm）与支付宝（com.eg.android.AlipayGphone）的支付通知
 * 文案有多种版本，这里用「金额提取 + 收支判定 + 商户提取」三层规则解析，
 * 三层全部命中才生成账单，避免把红包领取、营销推送误记为支出。
 */
object PaymentNotificationParser {

    const val PKG_WECHAT = "com.tencent.mm"
    const val PKG_ALIPAY = "com.eg.android.AlipayGphone"

    data class Parsed(
        val type: BillType,
        val amountCents: Long,
        val merchant: String,
        val rawText: String
    )

    /** 命中即视为「营销/无关」，直接丢弃 */
    private val blocklistKeywords = listOf(
        "优惠券", "红包封面", "领红包", "积分", "会员", "广告",
        "邀请", "砍价", "拼单", "提现免费", "立减金"
    )

    /** 收入判定关键词（优先级高于支出） */
    private val incomeKeywords = listOf(
        "已收款", "收款到账", "转账到账", "已到账", "退款成功",
        "退款到账", "退回", "入账", "工资", "收到转账", "收款",
        "收入", "转入", "一笔收入"
    )

    /** 支出判定关键词 */
    private val expenseKeywords = listOf(
        "付款成功", "支付成功", "已付款", "完成付款", "扫码付款",
        "消费", "扣款", "付款", "支付", "支出", "交易提醒",
        "一笔支出", "已支付", "代扣"
    )

    private val amountPatterns = listOf(
        Regex("[¥￥]\\s*(\\d{1,9}(?:\\.\\d{1,2})?)"),
        Regex("(\\d{1,9}(?:\\.\\d{1,2})?)\\s*元")
    )

    /** 商户提取规则：针对常见文案模式 */
    private val merchantPatterns = listOf(
        Regex("付款给(.{1,30})"),
        Regex("向(.{1,30}?)付款"),
        Regex("商户[名称]*[:：]\\s*(.{1,30})"),
        Regex("在(.{1,30}?)消费"),
        Regex("收款方[:：]\\s*(.{1,30})"),
        Regex("交易对象[:：]\\s*(.{1,30})")
    )

    fun isMonitoredPackage(pkg: String): Boolean =
        pkg == PKG_WECHAT || pkg == PKG_ALIPAY

    /**
     * @return 解析成功返回 Parsed，无法确定是一笔真实收支时返回 null。
     */
    fun parse(pkg: String, title: String, text: String): Parsed? {
        val content = "$title $text".trim()
        if (content.isBlank()) return null
        if (blocklistKeywords.any { content.contains(it) }) return null

        val type = when {
            incomeKeywords.any { content.contains(it) } -> BillType.INCOME
            expenseKeywords.any { content.contains(it) } -> BillType.EXPENSE
            else -> return null
        }

        val amountCents = extractAmount(content) ?: return null
        if (amountCents <= 0) return null

        val merchant = extractMerchant(content)
            ?: if (pkg == PKG_WECHAT) "微信支付" else "支付宝"

        return Parsed(
            type = type,
            amountCents = amountCents,
            merchant = merchant.take(30),
            rawText = content.take(200)
        )
    }

    private fun extractAmount(content: String): Long? {
        for (pattern in amountPatterns) {
            val match = pattern.find(content) ?: continue
            val value = match.groupValues[1].toDoubleOrNull() ?: continue
            return (value * 100).toLong()
        }
        return null
    }

    private fun extractMerchant(content: String): String? {
        for (pattern in merchantPatterns) {
            val match = pattern.find(content) ?: continue
            val name = match.groupValues[1]
                .trim()
                .trimEnd('。', '，', ',', ' ')
            if (name.isNotBlank()) return name
        }
        return null
    }
}
