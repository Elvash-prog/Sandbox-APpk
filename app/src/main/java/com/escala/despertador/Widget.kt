package com.escala.despertador

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.ContextThemeWrapper
import android.widget.RemoteViews
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Widget da tela inicial: próximo alarme e os próximos 7 dias, nas cores do tema escolhido. */
class Widget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = build(context)
        ids.forEach { manager.updateAppWidget(it, views) }
    }

    companion object {
        private val br = Locale("pt", "BR")
        private val hhmm = DateTimeFormatter.ofPattern("HH:mm")
        private val dayIds = intArrayOf(R.id.wD0, R.id.wD1, R.id.wD2, R.id.wD3, R.id.wD4, R.id.wD5, R.id.wD6)

        /** Redesenha todos os widgets (chamado sempre que o alarme é reagendado). */
        fun updateAll(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context) ?: return
                val ids = manager.getAppWidgetIds(ComponentName(context, Widget::class.java))
                if (ids.isEmpty()) return
                val views = build(context)
                ids.forEach { manager.updateAppWidget(it, views) }
            }
        }

        fun build(context: Context): RemoteViews {
            // Contexto com o tema escolhido, para pegar as cores da paleta.
            val themed = ContextThemeWrapper(context, R.style.AppTheme).apply {
                theme.applyStyle(Themes.current(context).style, true)
            }
            val c = { res: Int -> themed.pc(res) }
            val prefs = Prefs(context)
            val v = RemoteViews(context.packageName, R.layout.widget)

            v.setInt(R.id.wBg, "setColorFilter", c(R.color.surface))
            v.setTextColor(R.id.wTime, c(R.color.text))
            v.setTextColor(R.id.wLabel, c(R.color.accent))
            v.setTextColor(R.id.wDate, c(R.color.muted))

            val open = PendingIntent.getActivity(
                context, 30, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            v.setOnClickPendingIntent(R.id.wRoot, open)

            if (!prefs.configured) {
                v.setTextViewText(R.id.wTime, "--:--")
                v.setTextViewText(R.id.wDate, context.getString(R.string.widget_setup))
                dayIds.forEach { v.setTextViewText(it, "") }
                return v
            }

            val sched = prefs.schedule()
            val now = LocalDateTime.now()
            val next = if (prefs.enabled) sched.nextAlarm(now) else null
            if (next == null) {
                v.setTextViewText(R.id.wTime, "--:--")
                v.setTextViewText(R.id.wDate, context.getString(R.string.widget_off))
            } else {
                v.setTextViewText(R.id.wTime, next.alarm.format(hhmm))
                val day = when (next.alarm.toLocalDate()) {
                    LocalDate.now() -> context.getString(R.string.today)
                    LocalDate.now().plusDays(1) -> context.getString(R.string.tomorrow)
                    else -> DayActions.shortDay(next.alarm.toLocalDate())
                }
                v.setTextViewText(
                    R.id.wDate,
                    context.getString(if (next.extra) R.string.widget_next_ft else R.string.widget_next, day, next.start.format(hhmm)),
                )
            }

            val today = LocalDate.now()
            val wd = DateTimeFormatter.ofPattern("EEE", br)
            dayIds.forEachIndexed { i, id ->
                val d = today.plusDays(i.toLong())
                val work = sched.isWorkDay(d)
                val ft = !work && d in sched.extra
                val skipped = (work || ft) && d in sched.skipped
                val (label, color) = when {
                    skipped -> context.getString(R.string.label_skipped) to c(R.color.skipped)
                    ft -> context.getString(R.string.label_ft) to c(R.color.ft)
                    work -> context.getString(R.string.label_shift) to c(R.color.accent)
                    else -> context.getString(R.string.label_off) to c(R.color.muted)
                }
                val top = if (i == 0) context.getString(R.string.widget_today) else d.format(wd).trimEnd('.')
                val num = d.dayOfMonth.toString()
                val text = SpannableString("$top\n$num\n$label")
                val start = top.length + 1
                text.setSpan(RelativeSizeSpan(1.6f), start, start + num.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                text.setSpan(StyleSpan(Typeface.BOLD), start, start + num.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                v.setTextViewText(id, text)
                v.setTextColor(id, color)
            }
            return v
        }
    }
}
