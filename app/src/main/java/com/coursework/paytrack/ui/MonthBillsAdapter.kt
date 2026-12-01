package com.coursework.paytrack.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.coursework.paytrack.R
import com.coursework.paytrack.model.Bill
import com.coursework.paytrack.model.BillType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 账单列表行：日期分组头 或 账单条目 */
sealed interface BillRow {
    data class Header(val label: String) : BillRow
    data class Entry(val bill: Bill) : BillRow
}

class MonthBillsAdapter(
    private val onDelete: (Bill) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private val rows = mutableListOf<BillRow>()
    private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())

    fun submit(list: List<BillRow>) {
        rows.clear()
        rows.addAll(list)
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int = when (rows[position]) {
        is BillRow.Header -> TYPE_HEADER
        is BillRow.Entry -> TYPE_ENTRY
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_HEADER) {
            HeaderVH(inflater.inflate(R.layout.item_date_header, parent, false))
        } else {
            EntryVH(inflater.inflate(R.layout.item_bill, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val row = rows[position]) {
            is BillRow.Header -> (holder as HeaderVH).label.text = row.label
            is BillRow.Entry -> bindEntry(holder as EntryVH, row.bill)
        }
    }

    private fun bindEntry(holder: EntryVH, bill: Bill) {
        holder.icon.setImageResource(CategoryIcon.of(bill.category))
        holder.merchant.text = bill.merchant
        holder.meta.text =
            "${bill.category} · ${bill.source.displayName} · ${timeFormat.format(Date(bill.timestamp))}"

        val sign = if (bill.type == BillType.EXPENSE) "-" else "+"
        holder.amount.text = "$sign¥%.2f".format(bill.amountYuan)
        holder.amount.setTextColor(
            if (bill.type == BillType.EXPENSE) 0xFFD14D72.toInt()
            else 0xFF57B981.toInt()
        )

        holder.itemView.setOnLongClickListener {
            onDelete(bill)
            true
        }
    }

    override fun getItemCount(): Int = rows.size

    class HeaderVH(view: View) : RecyclerView.ViewHolder(view) {
        val label: TextView = view.findViewById(R.id.date_label)
    }

    class EntryVH(view: View) : RecyclerView.ViewHolder(view) {
        val icon: android.widget.ImageView = view.findViewById(R.id.bill_icon)
        val merchant: TextView = view.findViewById(R.id.bill_merchant)
        val meta: TextView = view.findViewById(R.id.bill_meta)
        val amount: TextView = view.findViewById(R.id.bill_amount)
    }

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_ENTRY = 1
    }
}
