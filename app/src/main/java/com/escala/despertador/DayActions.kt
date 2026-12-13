package com.escala.despertador

import android.app.Activity
import android.app.AlertDialog
import android.widget.Toast
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Menu de um dia (usado na tela principal e no mês inteiro): pular/voltar o alarme, marcar/desmarcar FT. */
object DayActions {
    private val br = Locale("pt", "BR")

    fun shortDay(d: LocalDate): String =
        DateTimeFormatter.ofPattern("EEE", br).format(d).trimEnd('.').replaceFirstChar { it.titlecase(br) } +
            ", " + DateTimeFormatter.ofPattern("dd/MM").format(d)

    fun show(activity: Activity, d: LocalDate, onChanged: () -> Unit) {
        fun toast(res: Int, vararg args: Any) =
            Toast.makeText(activity, activity.getString(res, *args), Toast.LENGTH_LONG).show()

        if (d.isBefore(LocalDate.now())) { toast(R.string.past_day); return }
        val prefs = Prefs(activity)
        val sched = prefs.schedule()
        val day = shortDay(d)
        val work = sched.isWorkDay(d)
        val ft = !work && d in sched.extra
        val skipped = d in sched.skipped

        val title = activity.getString(
            when {
                work -> R.string.day_title_shift
                ft -> R.string.day_title_ft
                else -> R.string.day_title_off
            },
            day,
        )
        val actions = mutableListOf<Pair<Int, () -> Unit>>()
        when {
            ft -> actions += R.string.action_remove_ft to {
                prefs.extra = prefs.extra - d
                prefs.skipped = prefs.skipped - d
                toast(R.string.ft_removed, day)
            }
            !work -> actions += R.string.action_add_ft to {
                prefs.extra = prefs.extra + d
                prefs.skipped = prefs.skipped - d
                toast(R.string.ft_added, 1)
            }
            skipped -> actions += R.string.action_unskip to { prefs.skipped = prefs.skipped - d }
            else -> actions += R.string.action_skip to { prefs.skipped = prefs.skipped + d }
        }
        AlertDialog.Builder(activity)
            .setTitle(title)
            .setItems(actions.map { activity.getString(it.first) }.toTypedArray()) { _, i ->
                actions[i].second()
                AlarmScheduler.reschedule(activity)
                onChanged()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
