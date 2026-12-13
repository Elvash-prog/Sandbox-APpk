package com.escala.despertador

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.time.LocalTime

/**
 * Relógio próprio do app (no lugar do seletor de hora do Android).
 * Mostra a hora grande em cima; toca nas horas (00–23) e depois nos minutos (de 5 em 5,
 * com −1/+1 para acertar o minuto exato).
 */
class TimeDialog(
    private val activity: Activity,
    private val title: Int,
    initial: LocalTime,
    private val onPick: (LocalTime) -> Unit,
) {
    private var hour = initial.hour
    private var minute = initial.minute
    private var editingHour = true

    private lateinit var hourText: TextView
    private lateinit var minuteText: TextView
    private lateinit var hint: TextView
    private lateinit var grid: LinearLayout

    fun show() {
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(20), dp(18), dp(4))
        }

        root.addView(TextView(activity).apply {
            setText(title)
            textSize = 18f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(color(R.color.text))
            setPadding(dp(6), 0, dp(6), dp(8))
        })

        // Hora grande: [HH] : [MM]
        val display = LinearLayout(activity).apply { gravity = Gravity.CENTER }
        hourText = bigPart { editingHour = true; render() }
        minuteText = bigPart { editingHour = false; render() }
        display.addView(hourText)
        display.addView(TextView(activity).apply {
            text = ":"
            textSize = 48f
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            setTextColor(color(R.color.muted))
            setPadding(dp(6), 0, dp(6), dp(6))
        })
        display.addView(minuteText)
        root.addView(display)

        hint = TextView(activity).apply {
            gravity = Gravity.CENTER
            textSize = 13f
            setTextColor(color(R.color.muted))
            setPadding(0, dp(8), 0, dp(10))
        }
        root.addView(hint)

        grid = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        root.addView(grid)

        render()
        AlertDialog.Builder(activity)
            .setView(root)
            .setPositiveButton(R.string.ok) { _, _ -> onPick(LocalTime.of(hour, minute)) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun bigPart(onClick: () -> Unit) = TextView(activity).apply {
        textSize = 48f
        gravity = Gravity.CENTER
        typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        setPadding(dp(16), dp(2), dp(16), dp(4))
        minWidth = dp(96)
        isClickable = true
        setOnClickListener { onClick() }
    }

    private fun render() {
        hourText.text = "%02d".format(hour)
        minuteText.text = "%02d".format(minute)
        styleBig(hourText, editingHour)
        styleBig(minuteText, !editingHour)
        hint.setText(if (editingHour) R.string.time_pick_hour else R.string.time_pick_minute)

        grid.removeAllViews()
        if (editingHour) {
            (0 until 24).chunked(6).forEach { row -> addRow(row.map { h -> chip("%02d".format(h), h == hour) { pickHour(h) } }) }
        } else {
            (0 until 60 step 5).chunked(4).forEach { row ->
                addRow(row.map { m -> chip("%02d".format(m), m == minute) { minute = m; render() } })
            }
            addRow(
                listOf(
                    chip("−1 min", false, wide = true) { minute = (minute + 59) % 60; render() },
                    chip("+1 min", false, wide = true) { minute = (minute + 1) % 60; render() },
                ),
            )
        }
    }

    private fun pickHour(h: Int) {
        hour = h
        editingHour = false // já passa para os minutos
        render()
    }

    private fun styleBig(v: TextView, active: Boolean) {
        v.setTextColor(color(if (active) R.color.on_accent else R.color.text))
        v.background = GradientDrawable().apply {
            cornerRadius = dp(18).toFloat()
            setColor(color(if (active) R.color.accent else R.color.surface2))
        }
    }

    private fun addRow(cells: List<View>) {
        val row = LinearLayout(activity)
        cells.forEach { row.addView(it, LinearLayout.LayoutParams(0, dp(48), 1f)) }
        grid.addView(row)
    }

    /** Botão redondo de tamanho fixo centralizado na célula (não distorce em telas largas). */
    private fun chip(label: String, selected: Boolean, wide: Boolean = false, onClick: () -> Unit): View {
        val box = FrameLayout(activity)
        val t = TextView(activity).apply {
            text = label
            gravity = Gravity.CENTER
            textSize = 15f
            setTextColor(color(if (selected) R.color.on_accent else R.color.text))
            if (selected) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            background = GradientDrawable().apply {
                cornerRadius = dp(100).toFloat()
                setColor(color(if (selected) R.color.accent else R.color.surface2))
            }
        }
        val w = if (wide) ViewGroup.LayoutParams.MATCH_PARENT else dp(42)
        box.addView(t, FrameLayout.LayoutParams(w, dp(42), Gravity.CENTER).apply {
            if (wide) setMargins(dp(6), 0, dp(6), 0)
        })
        box.setOnClickListener { onClick() }
        return box
    }

    private fun color(res: Int) = activity.getColor(res)
    private fun dp(v: Int) = (v * activity.resources.displayMetrics.density).toInt()
}
