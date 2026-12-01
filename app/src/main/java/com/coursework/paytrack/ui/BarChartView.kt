package com.coursework.paytrack.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 月内每日收支净值柱状图（支出 - 收入），纯 Canvas 绘制，无第三方图表依赖。
 * 窗口显示 7 天，跟手拖动逐天平移，松手自动对齐；点击柱子查看当天明细。
 * 正净值柱子向上（绿），负净值向下（红），中间为零轴。
 */
class BarChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    /** 下标 = 日 - 1，单位：分，正数 = 净支出 */
    private var dailyCents: LongArray = LongArray(0)
    private var todayIndex: Int = -1
    private var selectedIndex: Int = -1

    private var windowSize = 7
    /** 窗口左边缘位置，单位为天（浮点，拖动时连续变化） */
    private var windowOffset = 0f
    private var lastTouchX = 0f
    private var dragDistance = 0f

    var onBarSelected: ((dayOfMonth: Int) -> Unit)? = null

    /** 窗口变化回调：参数为当前窗口的起止日（1-based） */
    var onWindowChanged: ((startDay: Int, endDay: Int) -> Unit)? = null

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F6A8C4")
        style = Paint.Style.FILL
    }
    private val barTodayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#D14D72")
        style = Paint.Style.FILL
    }
    private val barNegativePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#C4A8E8")
        style = Paint.Style.FILL
    }
    private val barSelectedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F7B32B")
        style = Paint.Style.FILL
    }
    private val axisPaint = Paint().apply {
        color = Color.parseColor("#F0D4DE")
        strokeWidth = 2f
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#B09AA4")
        textSize = 26f
        textAlign = Paint.Align.CENTER
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#B57708")
        textSize = 28f
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    private val maxOffset: Float
        get() = max(0, dailyCents.size - windowSize).toFloat()

    private fun notifyWindow() {
        if (dailyCents.isEmpty()) return
        val start = windowOffset.roundToInt().coerceIn(0, dailyCents.size)
        val end = min(start + windowSize, dailyCents.size)
        onWindowChanged?.invoke(start + 1, end)
    }

    fun setData(daily: LongArray, todayDayOfMonth: Int) {
        dailyCents = daily
        todayIndex = todayDayOfMonth - 1
        windowOffset = 0f
        selectedIndex = -1
        invalidate()
        notifyWindow()
    }

    /** 选中某天并把它滚动进窗口（尽量居中） */
    fun showDay(dayOfMonth: Int) {
        if (dayOfMonth <= 0 || dailyCents.isEmpty()) return
        selectedIndex = dayOfMonth - 1
        windowOffset = (dayOfMonth - 1 - windowSize / 2).toFloat().coerceIn(0f, maxOffset)
        invalidate()
        notifyWindow()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (dailyCents.isEmpty()) return super.onTouchEvent(event)
        val slot = (width - paddingLeft - paddingRight).toFloat() / windowSize
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                lastTouchX = event.x
                dragDistance = 0f
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = lastTouchX - event.x
                dragDistance += abs(dx)
                lastTouchX = event.x
                val newOffset = (windowOffset + dx / slot).coerceIn(0f, maxOffset)
                if (newOffset != windowOffset) {
                    windowOffset = newOffset
                    invalidate()
                    notifyWindow()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (dragDistance < 20f) {
                    // 视为点按：选中柱子
                    val index = floor(windowOffset + (event.x - paddingLeft) / slot).toInt()
                    if (index in dailyCents.indices) {
                        selectedIndex = index
                        onBarSelected?.invoke(index + 1)
                    }
                }
                // 松手对齐到整数天
                windowOffset = windowOffset.roundToInt().toFloat().coerceIn(0f, maxOffset)
                invalidate()
                notifyWindow()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (dailyCents.isEmpty()) return

        val count = dailyCents.size
        var maxPos = 1L
        var maxNeg = 1L
        dailyCents.forEach { v ->
            if (v > maxPos) maxPos = v
            if (-v > maxNeg) maxNeg = -v
        }

        val labelHeight = 40f
        val valueHeight = 36f
        val chartHeight = height - paddingTop - paddingBottom - labelHeight - valueHeight
        val chartWidth = width - paddingLeft - paddingRight
        val slot = chartWidth.toFloat() / windowSize
        val barWidth = slot * 0.55f
        val chartTop = paddingTop + valueHeight
        val chartBottom = chartTop + chartHeight

        // 零轴位置：按正负最大值比例分配上下空间
        val zeroY = chartTop + chartHeight * (maxPos.toFloat() / (maxPos + maxNeg))
        val upHeight = zeroY - chartTop
        val downHeight = chartBottom - zeroY

        // 零轴
        canvas.drawLine(paddingLeft.toFloat(), zeroY, (width - paddingRight).toFloat(), zeroY, axisPaint)

        val startIndex = floor(windowOffset).toInt().coerceAtLeast(0)
        val endIndex = min(startIndex + windowSize + 1, count)

        for (i in startIndex until endIndex) {
            val value = dailyCents[i]
            val center = paddingLeft + (i - windowOffset) * slot + slot / 2
            val left = center - barWidth / 2

            val rect = if (value >= 0) {
                val barHeight = upHeight * (value.toFloat() / maxPos)
                RectF(left, zeroY - barHeight, left + barWidth, zeroY)
            } else {
                val barHeight = downHeight * (-value.toFloat() / maxNeg)
                RectF(left, zeroY, left + barWidth, zeroY + barHeight)
            }
            val paint = when {
                i == selectedIndex -> barSelectedPaint
                value < 0 -> barNegativePaint
                i == todayIndex -> barTodayPaint
                else -> barPaint
            }
            canvas.drawRoundRect(rect, barWidth / 3, barWidth / 3, paint)

            // 选中柱子标注净值金额（正值在上方，负值在下方）
            if (i == selectedIndex && value != 0L) {
                val labelY = if (value >= 0) rect.top - 8f else rect.bottom + 28f
                canvas.drawText("%.2f".format(value / 100.0), center, labelY, valuePaint)
            }

            // 日期标注
            canvas.drawText(
                (i + 1).toString(),
                center,
                height - paddingBottom.toFloat() - 8f,
                labelPaint
            )
        }
    }
}
