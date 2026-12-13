package com.escala.despertador

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Calendário próprio do app (no lugar do seletor de data do Android, que fica torto em
 * alguns celulares). Três usos:
 *  - [Mode.Single]: escolher um dia (ex.: um dia de plantão).
 *  - [Mode.Multi]: marcar/desmarcar várias FTs de uma vez.
 *  - [Mode.Range]: escolher um período tocando no primeiro e no último dia.
 */
class CalendarDialog(
    private val activity: Activity,
    private val schedule: ShiftSchedule?,
    private val mode: Mode,
) {
    sealed class Mode {
        class Single(val title: Int, val initial: LocalDate, val onPick: (LocalDate) -> Unit) : Mode()
        class Multi(val initial: Set<LocalDate>, val onSave: (Set<LocalDate>) -> Unit) : Mode()
        class Range(val onPick: (LocalDate, LocalDate) -> Unit) : Mode()
    }

    private val today = LocalDate.now()
    private val br = Locale("pt", "BR")
    private val monthFmt = DateTimeFormatter.ofPattern("MMMM 'de' yyyy", br)
    private val ddmm = DateTimeFormatter.ofPattern("dd/MM")

    private val selected: MutableSet<LocalDate> =
        (mode as? Mode.Multi)?.initial?.toMutableSet() ?: mutableSetOf()
    private var single: LocalDate? = (mode as? Mode.Single)?.initial
    private var rangeStart: LocalDate? = null
    private var rangeEnd: LocalDate? = null
    private var month: YearMonth = YearMonth.from(single ?: today)

    private lateinit var monthLabel: TextView
    private lateinit var info: TextView
    private lateinit var grid: LinearLayout
    private var dialog: AlertDialog? = null

    /** No modo Single dá para voltar a meses passados (um plantão antigo também serve). */
    private val allowPast get() = mode is Mode.Single

    fun show() {
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(20), dp(18), dp(4))
        }

        root.addView(TextView(activity).apply {
            setText(
                when (mode) {
                    is Mode.Single -> mode.title
                    is Mode.Multi -> R.string.cal_title_multi
                    is Mode.Range -> R.string.cal_title_range
                },
            )
            textSize = 18f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(color(R.color.text))
            setPadding(dp(6), 0, dp(6), dp(12))
        })

        // ‹ mês ›
        val header = LinearLayout(activity).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(navButton("‹") { changeMonth(-1) })
        monthLabel = TextView(activity).apply {
            gravity = Gravity.CENTER
            textSize = 16f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(color(R.color.text))
        }
        header.addView(monthLabel, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(navButton("›") { changeMonth(1) })
        root.addView(header)

        // Dias da semana (começando no domingo)
        val week = LinearLayout(activity)
        listOf("D", "S", "T", "Q", "Q", "S", "S").forEach {
            week.addView(TextView(activity).apply {
                text = it; gravity = Gravity.CENTER; textSize = 12f
                setTextColor(color(R.color.muted))
                setPadding(0, dp(8), 0, dp(6))
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        root.addView(week)

        grid = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        root.addView(grid)

        info = TextView(activity).apply {
            textSize = 13f
            setTextColor(color(R.color.muted))
            setPadding(dp(6), dp(12), dp(6), 0)
        }
        root.addView(info)

        render()
        dialog = AlertDialog.Builder(activity)
            .setView(root)
            .setPositiveButton(if (mode is Mode.Multi) R.string.save else R.string.ok, null)
            .setNegativeButton(R.string.cancel, null)
            .create()
        dialog!!.setOnShowListener {
            dialog!!.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { confirm() }
            updateOk()
        }
        dialog!!.show()
    }

    private fun confirm() {
        when (mode) {
            is Mode.Single -> single?.let(mode.onPick)
            is Mode.Multi -> mode.onSave(selected.toSet())
            is Mode.Range -> {
                val s = rangeStart ?: return
                mode.onPick(s, rangeEnd ?: s)
            }
        }
        dialog?.dismiss()
    }

    private fun updateOk() {
        dialog?.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled = when (mode) {
            is Mode.Single -> single != null
            is Mode.Multi -> true
            is Mode.Range -> rangeStart != null
        }
    }

    private fun changeMonth(delta: Long) {
        val next = month.plusMonths(delta)
        if (!allowPast && next.isBefore(YearMonth.from(today))) return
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
                row.addView(cell(day), LinearLayout.LayoutParams(0, dp(46), 1f))
                day = day.plusDays(1)
            }
            grid.addView(row)
        }
        info.text = infoText()
        updateOk()
    }

    private fun infoText(): String = when (mode) {
        is Mode.Single -> activity.getString(R.string.cal_info_single)
        is Mode.Multi -> activity.getString(
            R.string.cal_info_multi,
            selected.count { !it.isBefore(today) && schedule?.isWorkDay(it) != true },
        )
        is Mode.Range -> {
            val s = rangeStart
            val e = rangeEnd
            when {
                s == null -> activity.getString(R.string.cal_info_range_start)
                e == null -> activity.getString(R.string.cal_info_range_end, s.format(ddmm))
                else -> activity.getString(
                    R.string.cal_info_range_done, s.format(ddmm), e.format(ddmm),
                    generateSequence(s) { it.plusDays(1) }.takeWhile { !it.isAfter(e) }
                        .count { schedule?.isWorkDay(it) != true },
                )
            }
        }
    }

    private fun inRange(d: LocalDate): Boolean {
        val s = rangeStart ?: return false
        val e = rangeEnd ?: return d == s
        return !d.isBefore(s) && !d.isAfter(e)
    }

    /** Célula = espaço flexível com um círculo de tamanho fixo no meio (não vira elipse). */
    private fun cell(date: LocalDate): View {
        val box = FrameLayout(activity)
        if (YearMonth.from(date) != month) return box // fora do mês: vazio

        val past = date.isBefore(today)
        val shift = schedule?.isWorkDay(date) == true && mode !is Mode.Single
        val chosen = when (mode) {
            is Mode.Single -> date == single
            is Mode.Multi -> date in selected && !shift
            is Mode.Range -> inRange(date) && !shift // plantão normal no meio continua com contorno
        }
        val chosenColor = if (mode is Mode.Single) R.color.accent else R.color.ft
        val onChosen = if (mode is Mode.Single) R.color.on_accent else R.color.on_ft

        val circle = TextView(activity).apply {
            gravity = Gravity.CENTER
            textSize = 15f
            text = date.dayOfMonth.toString()
            val bg = GradientDrawable().apply { shape = GradientDrawable.OVAL }
            when {
                chosen -> {
                    bg.setColor(color(chosenColor))
                    setTextColor(color(onChosen))
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                }
                shift -> {
                    bg.setStroke(dp(2), color(R.color.accent))
                    setTextColor(color(R.color.accent))
                }
                else -> setTextColor(color(R.color.text))
            }
            if (date == today && !chosen) {
                if (!shift) bg.setStroke(dp(1), color(R.color.muted))
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                paintFlags = paintFlags or Paint.UNDERLINE_TEXT_FLAG
            }
            background = bg
            if (past && !allowPast) alpha = 0.3f
        }
        box.addView(circle, FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER))
        box.setOnClickListener { onTap(date, past, shift) }
        return box
    }

    private fun onTap(date: LocalDate, past: Boolean, shift: Boolean) {
        if (past && !allowPast) return
        when (mode) {
            is Mode.Single -> single = date
            is Mode.Multi -> {
                if (shift) {
                    Toast.makeText(activity, R.string.ft_cal_shift_day, Toast.LENGTH_SHORT).show()
                    return
                }
                if (!selected.remove(date)) selected.add(date)
            }
            is Mode.Range -> {
                val s = rangeStart
                when {
                    s == null || rangeEnd != null -> { rangeStart = date; rangeEnd = null }
                    date.isBefore(s) -> rangeStart = date
                    else -> rangeEnd = date
                }
            }
        }
        render()
    }

    private fun navButton(label: String, onClick: () -> Unit) = TextView(activity).apply {
        text = label
        textSize = 26f
        gravity = Gravity.CENTER
        setTextColor(color(R.color.accent))
        setPadding(dp(18), 0, dp(18), dp(4))
        isClickable = true
        setOnClickListener { onClick() }
    }

    private fun color(res: Int) = activity.getColor(res)
    private fun dp(v: Int) = (v * activity.resources.displayMetrics.density).toInt()
}
