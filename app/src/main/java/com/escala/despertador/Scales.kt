package com.escala.despertador

import java.time.DayOfWeek

/** Nomes e modelos prontos de escala. */
object Scales {
    /** [starts]: início do plantão em cada dia da sequência (null = mesmo horário todo dia). */
    class Preset(
        val title: String,
        val detail: String,
        val pattern: ShiftSchedule.Pattern,
        val starts: List<java.time.LocalTime>? = null,
    )

    private fun h(hour: Int) = java.time.LocalTime.of(hour, 0)

    private val weekdays = DayOfWeek.values().take(5).toSet()
    private val monSat = DayOfWeek.values().take(6).toSet()

    val presets = listOf(
        Preset("12x36", "Dia sim, dia não", ShiftSchedule.Pattern.Cycle(1, 1)),
        Preset("24x48", "1 dia sim, 2 de folga", ShiftSchedule.Pattern.Cycle(1, 2)),
        Preset("24x72", "1 dia sim, 3 de folga", ShiftSchedule.Pattern.Cycle(1, 3)),
        Preset("2x2", "2 dias sim, 2 de folga", ShiftSchedule.Pattern.Cycle(2, 2)),
        Preset("4x4", "4 dias sim, 4 de folga", ShiftSchedule.Pattern.Cycle(4, 4)),
        Preset("6x2", "6 dias sim, 2 de folga", ShiftSchedule.Pattern.Cycle(6, 2)),
        Preset(
            "6x2 em turnos", "2 dias 06h, 2 dias 14h, 2 dias 22h", ShiftSchedule.Pattern.Cycle(6, 2),
            listOf(h(6), h(6), h(14), h(14), h(22), h(22)),
        ),
        Preset("5x2", "Segunda a sexta", ShiftSchedule.Pattern.Weekly(weekdays)),
        Preset("6x1", "Segunda a sábado", ShiftSchedule.Pattern.Weekly(monSat)),
    )

    private val short = listOf("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom")

    fun shortDay(d: DayOfWeek) = short[d.value - 1]

    private val long = listOf("Segunda", "Terça", "Quarta", "Quinta", "Sexta", "Sábado", "Domingo")

    /** Os dias de trabalho da escala, com o nome de cada um ("1º dia", "2º dia"... ou "Segunda"...). */
    fun slots(p: ShiftSchedule.Pattern): List<Pair<Int, String>> = when (p) {
        is ShiftSchedule.Pattern.Cycle -> (0 until p.on).map { it to "${it + 1}º dia" }
        is ShiftSchedule.Pattern.Weekly -> p.days.sorted().map { (it.value - 1) to long[it.value - 1] }
    }

    /** "12x36", "4x4", "5x2"... */
    fun name(p: ShiftSchedule.Pattern): String = when (p) {
        is ShiftSchedule.Pattern.Cycle -> when {
            p.on == 1 && p.off == 1 -> "12x36"
            p.on == 1 && p.off == 2 -> "24x48"
            p.on == 1 && p.off == 3 -> "24x72"
            else -> "${p.on}x${p.off}"
        }
        is ShiftSchedule.Pattern.Weekly -> when (p.days) {
            weekdays -> "5x2"
            monSat -> "6x1"
            else -> "${p.days.size}x${7 - p.days.size}"
        }
    }

    /** "Dia sim, dia não", "4 dias sim, 4 de folga", "Seg, Qua, Sex"... */
    fun detail(p: ShiftSchedule.Pattern): String = when (p) {
        is ShiftSchedule.Pattern.Cycle -> when {
            p.on == 1 && p.off == 1 -> "Dia sim, dia não"
            else -> "${p.on} ${if (p.on == 1) "dia" else "dias"} sim, ${p.off} de folga"
        }
        is ShiftSchedule.Pattern.Weekly -> when (p.days) {
            weekdays -> "Segunda a sexta"
            monSat -> "Segunda a sábado"
            else -> p.days.sorted().joinToString(", ") { shortDay(it) }
        }
    }
}
