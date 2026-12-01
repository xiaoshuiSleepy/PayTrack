package com.coursework.paytrack.data

import android.content.Context
import com.coursework.paytrack.model.Bill
import com.coursework.paytrack.model.BillSource
import com.coursework.paytrack.model.BillStatus
import com.coursework.paytrack.model.BillType
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 账单本地存储：JSON 文件持久化到应用私有目录。
 * 数据完全离线，不上传任何服务器。
 */
class BillStore private constructor(context: Context) {

    private val file = File(context.filesDir, "bills.json")
    private val bills = mutableListOf<Bill>()
    /** 去重签名：通知 key → 内容签名（标题+正文+时间），微信会原地更新同一条通知 */
    private val notifiedSignatures = mutableMapOf<String, String>()
    private val listeners = mutableListOf<() -> Unit>()

    init {
        load()
    }

    fun addListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    private fun notifyChanged() {
        listeners.forEach { it() }
    }

    @Synchronized
    fun all(): List<Bill> = bills.sortedByDescending { it.timestamp }

    @Synchronized
    fun pending(): List<Bill> = all().filter { it.status == BillStatus.PENDING }

    /** 同一条通知的相同内容只记一次；内容变化（如新的一笔支付）视为新事件 */
    fun isNotificationHandled(key: String, signature: String): Boolean =
        notifiedSignatures[key] == signature

    @Synchronized
    fun add(bill: Bill, signature: String? = null) {
        bills.add(bill)
        if (bill.notificationKey.isNotEmpty()) {
            notifiedSignatures[bill.notificationKey] = signature ?: ""
        }
        save()
        notifyChanged()
    }

    @Synchronized
    fun confirm(id: String, category: String? = null) {
        val index = bills.indexOfFirst { it.id == id }
        if (index >= 0) {
            val old = bills[index]
            bills[index] = old.copy(
                status = BillStatus.CONFIRMED,
                category = category ?: old.category
            )
            save()
            notifyChanged()
        }
    }

    @Synchronized
    fun delete(id: String) {
        if (bills.removeAll { it.id == id }) {
            save()
            notifyChanged()
        }
    }

    @Synchronized
    fun clear() {
        bills.clear()
        notifiedSignatures.clear()
        save()
        notifyChanged()
    }

    private fun load() {
        if (!file.exists()) return
        try {
            val root = JSONObject(file.readText())
            val sigs = root.optJSONObject("notifiedSignatures")
            if (sigs != null) {
                for (key in sigs.keys()) notifiedSignatures[key] = sigs.getString(key)
            }
            val array = root.optJSONArray("bills") ?: return
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                bills.add(
                    Bill(
                        id = o.getString("id"),
                        type = BillType.valueOf(o.getString("type")),
                        amountCents = o.getLong("amountCents"),
                        merchant = o.getString("merchant"),
                        category = o.getString("category"),
                        source = BillSource.valueOf(o.getString("source")),
                        timestamp = o.getLong("timestamp"),
                        rawText = o.optString("rawText"),
                        status = BillStatus.valueOf(o.optString("status", "CONFIRMED")),
                        notificationKey = o.optString("notificationKey")
                    )
                )
            }
        } catch (e: Exception) {
            // 数据损坏时从空开始，避免崩溃
            bills.clear()
            notifiedSignatures.clear()
        }
    }

    @Synchronized
    private fun save() {
        val root = JSONObject()
        val array = JSONArray()
        bills.forEach { b ->
            array.put(JSONObject().apply {
                put("id", b.id)
                put("type", b.type.name)
                put("amountCents", b.amountCents)
                put("merchant", b.merchant)
                put("category", b.category)
                put("source", b.source.name)
                put("timestamp", b.timestamp)
                put("rawText", b.rawText)
                put("status", b.status.name)
                put("notificationKey", b.notificationKey)
            })
        }
        root.put("bills", array)
        root.put("notifiedSignatures", JSONObject(notifiedSignatures.toMap()))
        file.writeText(root.toString())
    }

    companion object {
        @Volatile
        private var instance: BillStore? = null

        fun get(context: Context): BillStore =
            instance ?: synchronized(this) {
                instance ?: BillStore(context.applicationContext).also { instance = it }
            }
    }
}
