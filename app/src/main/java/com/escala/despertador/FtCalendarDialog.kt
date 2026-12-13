package com.escala.despertador

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Calendário para marcar várias FTs de uma vez: toca nos dias de folga que vai trabalhar,
 * troca de mês com ‹ ›, e salva. Plantões normais aparecem com contorno e não são marcáveis.
 */
class FtCalendarDialog(
    private val activity: Activity,
    private val schedule: ShiftSchedule,
    initial: Set<LocalDate>,
    private val onSave: (Set<LocalDate>) -> Unit,
) {
    private val selected = initial.toMutableSet()
    private val today = LocalDate.now()
    private var month = YearMonth.from(today)
    private val br = Locale("pt", "BR")
    private val monthFmt = DateTimeFormatter.ofPattern("MMMM yyyy", br)

    private lateinit var monthLabel: TextView
    private lateinit var counter: TextView
    private lateinit var grid: LinearLayout

    fun show() {
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(4))
        }

        // Cabeçalho: ‹ mês ›
        val header = LinearLayout(activity).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(navButton("‹") { changeMonth(-1) })
        monthLabel = TextView(activity).apply {
            gravity = Gravity.CENTER
            textSize = 18f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(color(R.color.text))
        }
        header.addView(monthLabel, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(navButton("›") { changeMonth(1) })
        root.addView(header)

        // Dias da semana (começando no domingo)
        val week = LinearLayout(activity)
        listOf("D", "S", "T", "Q", "Q", "S", "S").forEach {
            week.addView(TextView(activity).apply {
                text = it; gravity = Gravity.CENTER; textSize = 12f
                setTextColor(color(R.color.muted))
                setPadding(0, dp(6), 0, dp(6))
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        root.addView(week)

        grid = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        root.addView(grid)

        root.addView(TextView(activity).apply {
            setText(R.string.ft_cal_legend)
            textSize = 12f
            setTextColor(color(R.color.muted))
            setPadding(0, dp(10), 0, 0)
        })
        counter = TextView(activity).apply {
            textSize = 14f
            setTextColor(color(R.color.ft))
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(6), 0, 0)
        }
        root.addView(counter)

        render()
        AlertDialog.Builder(activity)
            .setView(root)
            .setPositiveButton(R.string.save) { _, _ -> onSave(selected.toSet()) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun changeMonth(delta: Long) {
        val next = month.plusMonths(delta)
        if (next.isBefore(YearMonth.from(today))) return
        month = next
        render()
    }

    private fun render() {
        monthLabel.text = month.format(monthFmt).replaceFirstChar { it.titlecase(br) }
        grid.removeAllViews()

        val first = month.atDay(1)
        val lead = first.dayOfWeek.value % 7 // domingo = 0
        var day = first.minusDays(lead.toLong())
        val weeks = (lead + month.lengthOfMonth() + 6) / 7 // só as semanas que o mês usa
        repeat(weeks) {
            val row = LinearLayout(activity)
            repeat(7) {
                row.addView(cell(day), LinearLayout.LayoutParams(0, dp(42), 1f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
                day = day.plusDays(1)
            }
            grid.addView(row)
        }

        val upcoming = selected.count { !it.isBefore(today) && !schedule.isWorkDay(it) }
        counter.text = activity.getString(R.string.ft_cal_count, upcoming)
    }

    private fun cell(date: LocalDate): View {
        val inMonth = YearMonth.from(date) == month
        val past = date.isBefore(today)
        val shift = schedule.isWorkDay(date)
        val isFt = date in selected && !shift

        return TextView(activity).apply {
            gravity = Gravity.CENTER
            textSize = 15f
            if (!inMonth) return@apply // células fora do mês ficam vazias
            text = date.dayOfMonth.toString()
            if (date == today) {
                setTypeface(typeface, Typeface.BOLD)
                paintFlags = paintFlags or android.graphics.Paint.UNDERLINE_TEXT_FLAG
            }

            val bg = GradientDrawable().apply { shape = GradientDrawable.OVAL }
            when {
                isFt -> {
                    bg.setColor(color(R.color.ft))
                    setTextColor(color(R.color.on_ft))
                    setTypeface(typeface, Typeface.BOLD)
                }
                shift -> {
                    bg.setStroke(dp(2), color(R.color.accent))
                    setTextColor(color(R.color.accent))
                }
                else -> {
                    bg.setColor(color(R.color.surface2))
                    setTextColor(color(R.color.text))
                }
            }
            background = bg
            if (past) alpha = 0.35f

            setOnClickListener {
                when {
                    past -> Unit
                    shift -> Toast.makeText(activity, R.string.ft_cal_shift_day, Toast.LENGTH_SHORT).show()
                    else -> {
                        if (!selected.remove(date)) selected.add(date)
                        render()
                    }
                }
            }
        }
    }

    private fun navButton(label: String, onClick: () -> Unit) = TextView(activity).apply {
        text = label
        textSize = 26f
        gravity = Gravity.CENTER
        setTextColor(color(R.color.accent))
        setPadding(dp(16), 0, dp(16), dp(4))
        isClickable = true
        setOnClickListener { onClick() }
    }

    private fun color(res: Int) = activity.getColor(res)
    private fun dp(v: Int) = (v * activity.resources.displayMetrics.density).toInt()
}
