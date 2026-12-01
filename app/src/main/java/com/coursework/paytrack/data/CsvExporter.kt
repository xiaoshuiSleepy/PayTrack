package com.coursework.paytrack.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.coursework.paytrack.model.Bill
import com.coursework.paytrack.model.BillType
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 把账单导出为 CSV 并通过系统分享发送 */
object CsvExporter {

    fun exportAndShare(context: Context, bills: List<Bill>) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "paytrack_bills.csv")

        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        val sb = StringBuilder()
        sb.append("﻿") // BOM，让 Excel 正确识别 UTF-8
        sb.append("时间,类型,金额(元),类别,商户,来源\n")
        bills.sortedByDescending { it.timestamp }.forEach { b ->
            val type = if (b.type == BillType.EXPENSE) "支出" else "收入"
            val amount = "%.2f".format(b.amountYuan)
            sb.append(dateFormat.format(Date(b.timestamp))).append(',')
                .append(type).append(',')
                .append(amount).append(',')
                .append(escape(b.category)).append(',')
                .append(escape(b.merchant)).append(',')
                .append(b.source.displayName).append('\n')
        }
        file.writeText(sb.toString(), Charsets.UTF_8)

        val uri = FileProvider.getUriForFile(
            context,
            "com.coursework.paytrack.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "导出账单 CSV"))
    }

    private fun escape(value: String): String =
        if (value.contains(',') || value.contains('"') || value.contains('\n')) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
}
