package com.coursework.paytrack

import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.view.View
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.coursework.paytrack.data.BillStore
import com.coursework.paytrack.data.CsvExporter
import com.coursework.paytrack.data.Prefs
import com.coursework.paytrack.model.Bill
import com.coursework.paytrack.model.BillSource
import com.coursework.paytrack.model.BillType
import com.coursework.paytrack.parser.CategoryClassifier
import com.coursework.paytrack.service.PayNotificationListenerService
import com.coursework.paytrack.ui.BarChartView
import com.coursework.paytrack.ui.BillRow
import com.coursework.paytrack.ui.CategoryStat
import com.coursework.paytrack.ui.CategoryStatAdapter
import com.coursework.paytrack.ui.MonthBillsAdapter
import com.coursework.paytrack.ui.PendingAdapter
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var store: BillStore
    private lateinit var prefs: Prefs

    // 账单页
    private lateinit var billAdapter: MonthBillsAdapter
    private lateinit var pendingAdapter: PendingAdapter
    private lateinit var pendingSection: View
    private lateinit var totalMonth: TextView
    private lateinit var emptyView: TextView
    private lateinit var budgetCard: View
    private lateinit var budgetRemaining: TextView
    private lateinit var budgetTotal: TextView
    private lateinit var budgetBar: View
    private lateinit var budgetBarTrack: View
    private lateinit var billMonthLabel: TextView
    private var billsYear: Int = 0
    private var billsMonth: Int = 0 // 1-12

    // 统计页
    private lateinit var monthLabel: TextView
    private lateinit var statExpense: TextView
    private lateinit var statIncome: TextView
    private lateinit var statDayDetail: TextView
    private lateinit var chart: BarChartView
    private lateinit var statAdapter: CategoryStatAdapter
    private var shownYear: Int = 0
    private var shownMonth: Int = 0 // 1-12
    private var dailyExpense = LongArray(0)
    private var dailyIncome = LongArray(0)

    // 页面
    private lateinit var pageBills: View
    private lateinit var pageStats: View
    private lateinit var pageSettings: View
    private lateinit var navBills: LinearLayout
    private lateinit var navStats: LinearLayout
    private lateinit var navSettings: LinearLayout

    private val storeListener: () -> Unit = { runOnUiThread { refresh() } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        store = BillStore.get(this)
        prefs = Prefs(this)

        bindViews()
        setupBillsPage()
        setupStatsPage()
        setupSettingsPage()
        setupBottomNav()

        val now = Calendar.getInstance()
        shownYear = now.get(Calendar.YEAR)
        shownMonth = now.get(Calendar.MONTH) + 1
        billsYear = shownYear
        billsMonth = shownMonth

        // 调试入口：adb 可用 --ei page N 直接打开指定页（截图用）
        val startPage = intent?.getIntExtra("page", -1) ?: -1
        showPage(if (startPage in 0..2) startPage else 0)
        refresh()
    }

    override fun onResume() {
        super.onResume()
        store.addListener(storeListener)
        refreshNotificationStatus()
        refresh()
        // MIUI 等定制系统杀进程后不会自动重绑监听服务，打开 App 时主动请求重连
        requestListenerRebind()
    }

    private fun requestListenerRebind() {
        try {
            NotificationListenerService.requestRebind(
                ComponentName(this, PayNotificationListenerService::class.java)
            )
            com.coursework.paytrack.data.DebugLog.record(this, "已请求系统重新绑定监听服务")
        } catch (e: Exception) {
            // 部分机型可能抛安全异常，忽略即可
        }
    }

    override fun onPause() {
        store.removeListener(storeListener)
        super.onPause()
    }

    private fun bindViews() {
        pageBills = findViewById(R.id.page_bills)
        pageStats = findViewById(R.id.page_stats)
        pageSettings = findViewById(R.id.page_settings)
        navBills = findViewById(R.id.nav_bills)
        navStats = findViewById(R.id.nav_stats)
        navSettings = findViewById(R.id.nav_settings)
    }

    // ---------- 账单页 ----------

    private fun setupBillsPage() {
        totalMonth = findViewById(R.id.total_month)
        emptyView = findViewById(R.id.bills_empty)
        pendingSection = findViewById(R.id.pending_section)
        budgetCard = findViewById(R.id.budget_card)
        budgetRemaining = findViewById(R.id.budget_remaining)
        budgetTotal = findViewById(R.id.budget_total)
        budgetBar = findViewById(R.id.budget_bar)
        budgetBarTrack = findViewById(R.id.budget_bar_track)
        budgetCard.setOnClickListener { showBudgetDialog() }

        billAdapter = MonthBillsAdapter(onDelete = { bill -> confirmDelete(bill) })
        findViewById<RecyclerView>(R.id.bill_list).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = billAdapter
        }

        billMonthLabel = findViewById(R.id.bill_month_label)
        findViewById<View>(R.id.bill_prev).setOnClickListener { shiftBillsMonth(-1) }
        findViewById<View>(R.id.bill_next).setOnClickListener { shiftBillsMonth(1) }
        billMonthLabel.setOnClickListener {
            showMonthPicker(billsYear, billsMonth) { y, m ->
                billsYear = y
                billsMonth = m
                refreshBillsPage()
            }
        }

        pendingAdapter = PendingAdapter(
            onConfirm = { bill -> confirmPending(bill) },
            onDiscard = { bill -> store.delete(bill.id) }
        )
        findViewById<RecyclerView>(R.id.pending_list).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = pendingAdapter
        }

        findViewById<View>(R.id.btn_add).setOnClickListener { showAddDialog() }
    }

    private fun refreshBillsPage() {
        val all = store.all().filter { it.status == com.coursework.paytrack.model.BillStatus.CONFIRMED }

        // 按选中月份过滤，再按日期分组插入日期头
        billMonthLabel.text = "${billsYear}年${billsMonth}月"
        val monthBills = all.filter { isInMonth(it.timestamp, billsYear, billsMonth) }
        val dayKey = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val dayLabel = SimpleDateFormat("M月d日 E", Locale.CHINESE)
        val rows = mutableListOf<BillRow>()
        var lastDay = ""
        for (bill in monthBills) {
            val key = dayKey.format(Date(bill.timestamp))
            if (key != lastDay) {
                rows.add(BillRow.Header(dayLabel.format(Date(bill.timestamp))))
                lastDay = key
            }
            rows.add(BillRow.Entry(bill))
        }
        billAdapter.submit(rows)
        emptyView.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE

        val pending = store.pending()
        pendingAdapter.submit(pending)
        pendingSection.visibility = if (pending.isEmpty()) View.GONE else View.VISIBLE

        val now = Calendar.getInstance()
        val monthExpense = all
            .filter { it.type == BillType.EXPENSE && isInMonth(it.timestamp, now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1) }
            .sumOf { it.amountCents }
        totalMonth.text = "本月支出 ¥%.2f".format(monthExpense / 100.0)

        // 预算卡片：剩余预算 + 进度条，超支变红
        val budget = prefs.monthlyBudgetCents
        if (budget > 0) {
            val remaining = budget - monthExpense
            budgetRemaining.text = "¥%.2f".format(remaining / 100.0)
            budgetTotal.text = "月预算 ¥%.2f".format(budget / 100.0)

            val fraction = (monthExpense.toFloat() / budget).coerceAtMost(1f)
            val color = when {
                fraction >= 1f -> 0xFF8E1F3F.toInt()      // 超支：深红
                fraction >= 0.7f -> 0xFFFFD966.toInt()    // 超 70%：金
                else -> 0xFFFFFFFF.toInt()                // 正常：白
            }
            budgetRemaining.setTextColor(if (remaining < 0) 0xFFFFD966.toInt() else 0xFFFFFFFF.toInt())
            budgetBarTrack.post {
                val params = budgetBar.layoutParams
                params.width = (budgetBarTrack.width * fraction).toInt()
                budgetBar.layoutParams = params
                budgetBar.setBackgroundColor(color)
            }
        } else {
            budgetRemaining.text = "未设置"
            budgetRemaining.setTextColor(0xFFFFE3EC.toInt())
            budgetTotal.text = ""
            budgetBarTrack.post {
                val params = budgetBar.layoutParams
                params.width = 0
                budgetBar.layoutParams = params
            }
        }
    }

    // ---------- 统计页 ----------

    private fun setupStatsPage() {
        monthLabel = findViewById(R.id.stat_month_label)
        statExpense = findViewById(R.id.stat_expense)
        statIncome = findViewById(R.id.stat_income)
        statDayDetail = findViewById(R.id.stat_day_detail)
        chart = findViewById(R.id.stat_chart)
        chart.onBarSelected = { day -> updateDayDetail(day) }
        chart.onWindowChanged = { start, end ->
            findViewById<TextView>(R.id.stat_chart_range).text = "${start}日 - ${end}日"
        }

        statAdapter = CategoryStatAdapter()
        findViewById<RecyclerView>(R.id.stat_list).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = statAdapter
        }

        findViewById<View>(R.id.stat_prev).setOnClickListener { shiftMonth(-1) }
        findViewById<View>(R.id.stat_next).setOnClickListener { shiftMonth(1) }
        monthLabel.setOnClickListener {
            showMonthPicker(shownYear, shownMonth) { y, m ->
                shownYear = y
                shownMonth = m
                refreshStatsPage()
            }
        }
    }

    private fun shiftBillsMonth(delta: Int) {
        var m = billsMonth + delta
        var y = billsYear
        if (m < 1) { m = 12; y-- }
        if (m > 12) { m = 1; y++ }
        billsMonth = m
        billsYear = y
        refreshBillsPage()
    }

    /** 月份快速选择器：年份左右切换 + 12 个月宫格直选 */
    private fun showMonthPicker(
        currentYear: Int,
        currentMonth: Int,
        onPicked: (year: Int, month: Int) -> Unit
    ) {
        val view = layoutInflater.inflate(R.layout.dialog_month_picker, null)
        val yearLabel = view.findViewById<TextView>(R.id.year_label)
        val grid = view.findViewById<android.widget.GridLayout>(R.id.month_grid)
        var year = currentYear

        val dialog = AlertDialog.Builder(this).setView(view).create()

        fun rebuild() {
            yearLabel.text = "${year}年"
            grid.removeAllViews()
            for (m in 1..12) {
                val cell = TextView(this).apply {
                    text = "${m}月"
                    textSize = 15f
                    gravity = android.view.Gravity.CENTER
                    setPadding(0, 28, 0, 28)
                    val selected = (year == currentYear && m == currentMonth)
                    setTextColor(if (selected) 0xFFFFFFFF.toInt() else 0xFF1A1D21.toInt())
                    if (selected) {
                        background = getDrawable(R.drawable.bg_circle)
                        background?.setTint(0xFFD16B8C.toInt())
                    } else {
                        setBackgroundResource(0)
                    }
                    setOnClickListener {
                        onPicked(year, m)
                        dialog.dismiss()
                    }
                }
                val params = android.widget.GridLayout.LayoutParams().apply {
                    width = 0
                    columnSpec = android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED, 1f)
                }
                grid.addView(cell, params)
            }
        }

        view.findViewById<View>(R.id.year_prev).setOnClickListener { year--; rebuild() }
        view.findViewById<View>(R.id.year_next).setOnClickListener { year++; rebuild() }
        rebuild()
        dialog.show()
    }

    private fun shiftMonth(delta: Int) {
        var m = shownMonth + delta
        var y = shownYear
        if (m < 1) { m = 12; y-- }
        if (m > 12) { m = 1; y++ }
        shownMonth = m
        shownYear = y
        refreshStatsPage()
    }

    private fun refreshStatsPage() {
        monthLabel.text = "${shownYear}年${shownMonth}月"

        val monthBills = store.all()
            .filter { it.status == com.coursework.paytrack.model.BillStatus.CONFIRMED }
            .filter { isInMonth(it.timestamp, shownYear, shownMonth) }

        val expense = monthBills.filter { it.type == BillType.EXPENSE }
        val income = monthBills.filter { it.type == BillType.INCOME }
        statExpense.text = "¥%.2f".format(expense.sumOf { it.amountCents } / 100.0)
        statIncome.text = "¥%.2f".format(income.sumOf { it.amountCents } / 100.0)

        // 每日支出 / 收入
        val days = daysInMonth(shownYear, shownMonth)
        val daily = LongArray(days)
        val dailyIn = LongArray(days)
        expense.forEach { b ->
            val cal = Calendar.getInstance().apply { timeInMillis = b.timestamp }
            daily[cal.get(Calendar.DAY_OF_MONTH) - 1] += b.amountCents
        }
        income.forEach { b ->
            val cal = Calendar.getInstance().apply { timeInMillis = b.timestamp }
            dailyIn[cal.get(Calendar.DAY_OF_MONTH) - 1] += b.amountCents
        }
        dailyExpense = daily
        dailyIncome = dailyIn

        val today = Calendar.getInstance()
        val todayDay = if (today.get(Calendar.YEAR) == shownYear && today.get(Calendar.MONTH) + 1 == shownMonth) {
            today.get(Calendar.DAY_OF_MONTH)
        } else -1
        val dailyNet = LongArray(days) { daily[it] - dailyIn[it] }
        chart.setData(dailyNet, todayDay)

        // 默认选中：本月选今天，其他月份选支出最高的一天
        val defaultDay = if (todayDay > 0) {
            todayDay
        } else {
            val maxIdx = daily.indices.maxByOrNull { daily[it] } ?: -1
            if (maxIdx >= 0 && daily[maxIdx] > 0) maxIdx + 1 else -1
        }
        if (defaultDay > 0) {
            chart.showDay(defaultDay)
            updateDayDetail(defaultDay)
        } else {
            statDayDetail.text = getString(R.string.day_detail_hint)
        }

        // 分类排行
        val total = expense.sumOf { it.amountCents }
        val stats = expense.groupBy { it.category }
            .map { (category, list) ->
                CategoryStat(
                    category = category,
                    amountCents = list.sumOf { it.amountCents },
                    fraction = if (total > 0) list.sumOf { it.amountCents }.toFloat() / total else 0f
                )
            }
            .sortedByDescending { it.amountCents }
        statAdapter.submit(stats)
    }

    private fun updateDayDetail(day: Int) {
        val expense = dailyExpense.getOrElse(day - 1) { 0 }
        val income = dailyIncome.getOrElse(day - 1) { 0 }
        statDayDetail.text = if (expense == 0L && income == 0L) {
            "${shownMonth}月${day}日 无收支记录"
        } else {
            "${shownMonth}月${day}日  支出 ¥%.2f  收入 ¥%.2f"
                .format(expense / 100.0, income / 100.0)
        }
    }

    // ---------- 设置页 ----------

    private fun setupSettingsPage() {
        findViewById<View>(R.id.btn_notification_access).setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }

        findViewById<View>(R.id.btn_fix_listener).setOnClickListener {
            requestListenerRebind()
            AlertDialog.Builder(this)
                .setTitle("已请求重新连接")
                .setMessage("如果仍收不到通知，请到「通知使用权」设置里把智记账的开关关掉再打开，系统会强制重连。")
                .setPositiveButton("去检查开关") { _, _ ->
                    startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
                .setNegativeButton("知道了", null)
                .show()
        }

        findViewById<View>(R.id.btn_battery).setOnClickListener {
            // 优先跳小米自启动管理，失败则退到应用详情页
            val intents = listOf(
                Intent().setComponent(
                    ComponentName(
                        "com.miui.securitycenter",
                        "com.miui.permcenter.autostart.AutoStartManagementActivity"
                    )
                ),
                Intent("miui.intent.action.OP_AUTO_START").addCategory(Intent.CATEGORY_DEFAULT),
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(
                    android.net.Uri.parse("package:$packageName")
                )
            )
            var opened = false
            for (intent in intents) {
                try {
                    startActivity(intent)
                    opened = true
                    break
                } catch (e: Exception) {
                    // 尝试下一个入口
                }
            }
            if (opened) {
                Toast.makeText(
                    this,
                    "请允许「智记账」自启动，并把省电策略设为「无限制」",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        val switchWechat = findViewById<androidx.appcompat.widget.SwitchCompat>(R.id.switch_wechat)
        val switchAlipay = findViewById<androidx.appcompat.widget.SwitchCompat>(R.id.switch_alipay)
        switchWechat.isChecked = prefs.wechatEnabled
        switchAlipay.isChecked = prefs.alipayEnabled
        switchWechat.setOnCheckedChangeListener { _, checked -> prefs.wechatEnabled = checked }
        switchAlipay.setOnCheckedChangeListener { _, checked -> prefs.alipayEnabled = checked }

        findViewById<View>(R.id.btn_export).setOnClickListener {
            val confirmed = store.all().filter { it.status == com.coursework.paytrack.model.BillStatus.CONFIRMED }
            if (confirmed.isEmpty()) {
                Toast.makeText(this, "还没有可导出的账单", Toast.LENGTH_SHORT).show()
            } else {
                CsvExporter.exportAndShare(this, confirmed)
            }
        }

        findViewById<View>(R.id.btn_clear).setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("清空全部数据")
                .setMessage("将删除所有账单记录，且无法恢复。确定继续吗？")
                .setPositiveButton("清空") { _, _ -> store.clear() }
                .setNegativeButton("取消", null)
                .show()
        }
    }

    private fun refreshNotificationStatus() {
        val statusView = findViewById<TextView>(R.id.notification_status)
        if (hasNotificationAccess()) {
            statusView.text = "已开启，正在监听微信 / 支付宝的支付通知"
            statusView.setTextColor(0xFF0E9F6E.toInt())
        } else {
            statusView.text = "未开启：点下方按钮授权后，才能自动捕获支付通知"
            statusView.setTextColor(0xFFD92D20.toInt())
        }

        val debugView = findViewById<TextView>(R.id.debug_log)
        val log = com.coursework.paytrack.data.DebugLog.read(this)
        debugView.text = log.ifBlank { getString(R.string.debug_empty) }
    }

    private fun hasNotificationAccess(): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)

    // ---------- 底部导航 ----------

    private fun setupBottomNav() {
        navBills.setOnClickListener { showPage(0) }
        navStats.setOnClickListener { showPage(1) }
        navSettings.setOnClickListener { showPage(2) }
    }

    private fun showPage(index: Int) {
        pageBills.visibility = if (index == 0) View.VISIBLE else View.GONE
        pageStats.visibility = if (index == 1) View.VISIBLE else View.GONE
        pageSettings.visibility = if (index == 2) View.VISIBLE else View.GONE

        setNavActive(navBills, index == 0)
        setNavActive(navStats, index == 1)
        setNavActive(navSettings, index == 2)

        if (index == 2) refreshNotificationStatus()
    }

    private fun setNavActive(nav: LinearLayout, active: Boolean) {
        val color = if (active) 0xFFD16B8C.toInt() else 0xFFC4AEB8.toInt()
        for (i in 0 until nav.childCount) {
            when (val child = nav.getChildAt(i)) {
                is TextView -> child.setTextColor(color)
                is android.widget.ImageView -> child.setColorFilter(color)
            }
        }
    }

    // ---------- 对话框 ----------

    private fun showAddDialog() {
        val view = layoutInflater.inflate(R.layout.dialog_add_bill, null)
        val amountInput = view.findViewById<EditText>(R.id.input_amount)
        val merchantInput = view.findViewById<EditText>(R.id.input_merchant)
        val typeGroup = view.findViewById<RadioGroup>(R.id.input_type)
        val categorySpinner = view.findViewById<Spinner>(R.id.input_category)
        val dateText = view.findViewById<TextView>(R.id.input_date)

        val categories = CategoryClassifier.ALL_CATEGORIES
        categorySpinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            categories
        )

        // 记账日期：默认今天，可点开日历修改
        val billCal = Calendar.getInstance()
        val dateFormat = SimpleDateFormat("yyyy年M月d日", Locale.CHINESE)
        fun updateDateText() {
            dateText.text = "📅 ${dateFormat.format(billCal.time)}（点击修改）"
        }
        updateDateText()
        dateText.setOnClickListener {
            android.app.DatePickerDialog(
                this,
                { _, y, m, d ->
                    billCal.set(Calendar.YEAR, y)
                    billCal.set(Calendar.MONTH, m)
                    billCal.set(Calendar.DAY_OF_MONTH, d)
                    updateDateText()
                },
                billCal.get(Calendar.YEAR),
                billCal.get(Calendar.MONTH),
                billCal.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        AlertDialog.Builder(this)
            .setTitle("手动记一笔")
            .setView(view)
            .setPositiveButton("保存") { _, _ ->
                val amount = amountInput.text.toString().toDoubleOrNull()
                if (amount == null || amount <= 0) {
                    Toast.makeText(this, "请输入正确金额", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val merchant = merchantInput.text.toString().ifBlank { "手动记账" }
                val type = if (typeGroup.checkedRadioButtonId == R.id.type_income) {
                    BillType.INCOME
                } else {
                    BillType.EXPENSE
                }
                store.add(
                    Bill(
                        type = type,
                        amountCents = (amount * 100).toLong(),
                        merchant = merchant,
                        category = categories[categorySpinner.selectedItemPosition],
                        source = BillSource.MANUAL,
                        timestamp = billCal.timeInMillis
                    )
                )
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showBudgetDialog() {
        val input = EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or
                android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
            hint = "每月预算（元）"
            val current = prefs.monthlyBudgetCents
            if (current > 0) setText("%.2f".format(current / 100.0))
            setPadding(48, 32, 48, 32)
        }
        AlertDialog.Builder(this)
            .setTitle("设置每月预算")
            .setView(input)
            .setPositiveButton("保存") { _, _ ->
                val value = input.text.toString().toDoubleOrNull()
                if (value == null || value <= 0) {
                    Toast.makeText(this, "请输入正确金额", Toast.LENGTH_SHORT).show()
                } else {
                    prefs.monthlyBudgetCents = (value * 100).toLong()
                    refreshBillsPage()
                }
            }
            .setNeutralButton("清除预算") { _, _ ->
                prefs.monthlyBudgetCents = 0
                refreshBillsPage()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun confirmPending(bill: Bill) {
        val categories = CategoryClassifier.ALL_CATEGORIES.toTypedArray()
        val current = categories.indexOf(bill.category).coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle("确认分类")
            .setSingleChoiceItems(categories, current, null)
            .setPositiveButton("确认入账") { dialog, _ ->
                val selected = (dialog as AlertDialog).listView.checkedItemPosition
                store.confirm(
                    bill.id,
                    if (selected >= 0) categories[selected] else bill.category
                )
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun confirmDelete(bill: Bill) {
        AlertDialog.Builder(this)
            .setTitle("删除这条账单？")
            .setMessage("${bill.merchant}  ¥%.2f".format(bill.amountYuan))
            .setPositiveButton("删除") { _, _ -> store.delete(bill.id) }
            .setNegativeButton("取消", null)
            .show()
    }

    // ---------- 工具 ----------

    private fun refresh() {
        refreshBillsPage()
        refreshStatsPage()
    }

    private fun isInMonth(timestamp: Long, year: Int, month: Int): Boolean {
        val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
        return cal.get(Calendar.YEAR) == year && cal.get(Calendar.MONTH) + 1 == month
    }

    private fun daysInMonth(year: Int, month: Int): Int {
        val cal = Calendar.getInstance()
        cal.set(year, month - 1, 1)
        return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }
}
