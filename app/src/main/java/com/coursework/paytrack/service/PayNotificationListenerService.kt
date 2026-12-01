package com.coursework.paytrack.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.coursework.paytrack.data.BillStore
import com.coursework.paytrack.data.DebugLog
import com.coursework.paytrack.model.Bill
import com.coursework.paytrack.model.BillStatus
import com.coursework.paytrack.model.BillSource
import com.coursework.paytrack.parser.CategoryClassifier
import com.coursework.paytrack.parser.PaymentNotificationParser

/**
 * 通知监听服务：在系统层面接收微信 / 支付宝的通知，
 * 解析出真实支付流水后写入本地账单库，状态标记为「待确认」，
 * 由用户在 App 里确认后计入统计。
 */
class PayNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        // 服务刚连上时扫描一次通知栏里已存在的支付通知，避免漏记
        try {
            activeNotifications?.forEach { handle(it) }
        } catch (e: Exception) {
            DebugLog.record(applicationContext, "扫描现有通知失败: ${e.message}")
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        handle(sbn)
    }

    private fun extractMessagesText(extras: android.os.Bundle): String {
        return try {
            @Suppress("DEPRECATION")
            val parcels = extras.getParcelableArray("android.messages") ?: return ""
            parcels.mapNotNull { parcel ->
                val bundle = parcel as? android.os.Bundle
                bundle?.getCharSequence("text")?.toString()
            }.joinToString(" ")
        } catch (e: Exception) {
            ""
        }
    }

    private fun handle(sbn: StatusBarNotification) {
        val pkg = sbn.packageName ?: return
        if (!PaymentNotificationParser.isMonitoredPackage(pkg)) return

        // 跳过分组摘要通知，避免和子通知重复
        val notification = sbn.notification ?: return
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val store = BillStore.get(applicationContext)

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        // 微信等 IM 常用 MessagingStyle，正文藏在消息列表里，一并提取
        val messagesText = extractMessagesText(extras)
        val content = when {
            bigText.isNotBlank() -> bigText
            text.isNotBlank() -> text
            else -> messagesText
        }

        // 微信原地更新同一条通知，key 不变，必须用「内容+时间」签名去重
        val signature = "$title|$content|$messagesText|${notification.`when`}"
        if (store.isNotificationHandled(sbn.key, signature)) return

        DebugLog.record(applicationContext, "捕获通知 [$pkg] 标题=$title 内容=$content 消息列表=$messagesText")

        val parsed = PaymentNotificationParser.parse(pkg, title, "$content $messagesText")
        if (parsed == null) {
            DebugLog.record(applicationContext, "未识别为支付流水，已忽略")
            return
        }

        val source = if (pkg == PaymentNotificationParser.PKG_WECHAT) {
            BillSource.WECHAT
        } else {
            BillSource.ALIPAY
        }

        val category = CategoryClassifier.classify("${parsed.merchant} ${parsed.rawText}")

        store.add(
            Bill(
                type = parsed.type,
                amountCents = parsed.amountCents,
                merchant = parsed.merchant,
                category = category,
                source = source,
                timestamp = sbn.postTime,
                rawText = parsed.rawText,
                status = BillStatus.PENDING,
                notificationKey = sbn.key
            ),
            signature = signature
        )
        DebugLog.record(applicationContext, "已记账 ¥${parsed.amountCents / 100.0}（待确认）")
    }
}
