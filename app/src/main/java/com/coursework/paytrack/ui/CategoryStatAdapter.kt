package com.coursework.paytrack.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.coursework.paytrack.R

/** 统计页的分类排行条目 */
data class CategoryStat(
    val category: String,
    val amountCents: Long,
    val fraction: Float
)

class CategoryStatAdapter : RecyclerView.Adapter<CategoryStatAdapter.VH>() {

    private val items = mutableListOf<CategoryStat>()

    fun submit(list: List<CategoryStat>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val icon: android.widget.ImageView = view.findViewById(R.id.stat_icon)
        val name: TextView = view.findViewById(R.id.stat_name)
        val amount: TextView = view.findViewById(R.id.stat_amount)
        val percent: TextView = view.findViewById(R.id.stat_percent)
        val bar: View = view.findViewById(R.id.stat_bar)
        val barTrack: View = view.findViewById(R.id.stat_bar_track)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_category_stat, parent, false)
        return VH(view)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val stat = items[position]
        holder.icon.setImageResource(CategoryIcon.of(stat.category))
        holder.name.text = stat.category
        holder.amount.text = "¥%.2f".format(stat.amountCents / 100.0)
        holder.percent.text = "%.0f%%".format(stat.fraction * 100)

        holder.barTrack.post {
            val width = (holder.barTrack.width * stat.fraction).toInt()
            val params = holder.bar.layoutParams
            params.width = width
            holder.bar.layoutParams = params
        }
    }

    override fun getItemCount(): Int = items.size
}
