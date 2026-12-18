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
    private val hhmm = DateTimeFormatter.ofPattern("HH:mm")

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

        val swaps = prefs.swaps
        val swapGiven = swaps[d] // este plantão foi dado; trabalha em swapGiven no lugar
        val swapFor = swaps.entries.firstOrNull { it.value == d }?.key // este dia é a troca de swapFor
        val holiday = Holidays.name(d)
        val title = activity.getString(
            when {
                swapFor != null -> R.string.day_title_swap
                work -> R.string.day_title_shift
                ft -> R.string.day_title_ft
                else -> R.string.day_title_off
            },
            day,
        ) + (holiday?.let { " · 🎉 $it" } ?: "")
        val actions = mutableListOf<Pair<String, () -> Unit>>()
        fun add(res: Int, vararg args: Any, run: () -> Unit) { actions += activity.getString(res, *args) to run }

        fun undoSwap(given: LocalDate, taken: LocalDate) {
            prefs.swaps = prefs.swaps - given
            prefs.skipped = prefs.skipped - given
            prefs.extra = prefs.extra - taken
            prefs.extraTimes = prefs.extraTimes - taken
            toast(R.string.swap_undone)
        }

        when {
            swapFor != null -> add(R.string.action_undo_swap, shortDay(swapFor)) { undoSwap(swapFor, d) }
            swapGiven != null -> add(R.string.action_undo_swap, shortDay(swapGiven)) { undoSwap(d, swapGiven) }
        }
        if (ft || swapFor != null) {
            val (start, alarm) = sched.timesOn(d)
            add(R.string.action_ft_time, start.format(hhmm), alarm.format(hhmm)) {
                TimeDialog(activity, R.string.row_shift, start) { st ->
                    val gap = Math.floorMod(java.time.Duration.between(alarm, start).toMinutes(), 24 * 60L)
                    TimeDialog(activity, R.string.row_alarm, st.minusMinutes(gap)) { al ->
                        prefs.extraTimes = prefs.extraTimes + (d to (st to al))
                        AlarmScheduler.reschedule(activity)
                        onChanged()
                    }.show()
                }.show()
            }
        }
        if (work && !skipped && swapGiven == null) {
            add(R.string.action_swap) {
                CalendarDialog(
                    activity, sched,
                    CalendarDialog.Mode.Single(R.string.swap_pick_title, d.plusDays(1)) { other ->
                        when {
                            other.isBefore(LocalDate.now()) || other == d -> toast(R.string.swap_invalid)
                            sched.hasShift(other) -> toast(R.string.swap_already, shortDay(other))
                            else -> {
                                // Trabalha no outro dia com o mesmo horário do plantão que deu.
                                prefs.swaps = prefs.swaps + (d to other)
                                prefs.skipped = prefs.skipped + d - other
                                prefs.extra = prefs.extra + other
                                prefs.extraTimes = prefs.extraTimes + (other to sched.timesOn(d))
                                toast(R.string.swap_done, day, shortDay(other))
                            }
                        }
                        AlarmScheduler.reschedule(activity)
                        onChanged()
                    },
                ).show()
            }
        }
        when {
            swapFor != null -> {}
            ft -> add(R.string.action_remove_ft) {
                prefs.extra = prefs.extra - d
                prefs.skipped = prefs.skipped - d
                prefs.extraTimes = prefs.extraTimes - d
                toast(R.string.ft_removed, day)
            }
            !work -> add(R.string.action_add_ft) {
                prefs.extra = prefs.extra + d
                prefs.skipped = prefs.skipped - d
                toast(R.string.ft_added, 1)
            }
            swapGiven != null -> {}
            skipped -> add(R.string.action_unskip) { prefs.skipped = prefs.skipped - d }
            else -> add(R.string.action_skip) { prefs.skipped = prefs.skipped + d }
        }
        AlertDialog.Builder(activity)
            .setTitle(title)
            .setItems(actions.map { it.first }.toTypedArray()) { _, i ->
                actions[i].second()
                AlarmScheduler.reschedule(activity)
                onChanged()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
