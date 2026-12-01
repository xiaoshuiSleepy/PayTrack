package com.coursework.paytrack.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.coursework.paytrack.R
import com.coursework.paytrack.model.Bill
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 待确认账单：通知自动捕获的流水，确认后计入统计 */
class PendingAdapter(
    private val onConfirm: (Bill) -> Unit,
    private val onDiscard: (Bill) -> Unit
) : RecyclerView.Adapter<PendingAdapter.VH>() {

    private val items = mutableListOf<Bill>()
    private val timeFormat = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())

    fun submit(list: List<Bill>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val icon: android.widget.ImageView = view.findViewById(R.id.bill_icon)
        val merchant: TextView = view.findViewById(R.id.bill_merchant)
        val meta: TextView = view.findViewById(R.id.bill_meta)
        val amount: TextView = view.findViewById(R.id.bill_amount)
        val confirm: Button = view.findViewById(R.id.btn_confirm)
        val discard: Button = view.findViewById(R.id.btn_discard)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_pending_bill, parent, false)
        return VH(view)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val bill = items[position]
        holder.icon.setImageResource(CategoryIcon.of(bill.category))
        holder.merchant.text = bill.merchant
        holder.meta.text = "${bill.category} · ${bill.source.displayName} · ${timeFormat.format(Date(bill.timestamp))}"
        holder.amount.text = "¥%.2f".format(bill.amountYuan)
        holder.confirm.setOnClickListener { onConfirm(bill) }
        holder.discard.setOnClickListener { onDiscard(bill) }
    }

    override fun getItemCount(): Int = items.size
}
