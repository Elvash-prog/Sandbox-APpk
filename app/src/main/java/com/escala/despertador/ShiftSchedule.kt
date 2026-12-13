package com.escala.despertador

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/**
 * Regras da escala 12x36: trabalha 12h, folga 36h, ou seja, um plantão a cada 2 dias,
 * sempre no mesmo horário. [cycleDays] fica parametrizado para outras escalas
 * (ex.: 24x48 = 3 dias), mas o app usa 2.
 *
 * @param referenceDate qualquer dia em que a pessoa tem (ou teve) plantão.
 * @param shiftStart horário em que o plantão começa (ex.: 07:00 ou 19:00).
 * @param alarmTime horário do alarme. Se for depois do início do plantão
 *                  (ex.: alarme 23:00 para plantão 07:00), toca na véspera.
 * @param skipped plantões (pela data de início) em que o alarme NÃO deve tocar:
 *                férias, trocas, atestado...
 */
data class ShiftSchedule(
    val referenceDate: LocalDate,
    val shiftStart: LocalTime,
    val alarmTime: LocalTime,
    val skipped: Set<LocalDate> = emptySet(),
    val cycleDays: Int = 2,
) {
    data class Shift(val date: LocalDate, val start: LocalDateTime, val alarm: LocalDateTime, val skipped: Boolean)

    fun isWorkDay(date: LocalDate): Boolean =
        Math.floorMod(ChronoUnit.DAYS.between(referenceDate, date), cycleDays.toLong()) == 0L

    /** Primeiro dia de plantão em [date] ou depois. */
    fun firstWorkDayOnOrAfter(date: LocalDate): LocalDate {
        val offset = Math.floorMod(ChronoUnit.DAYS.between(referenceDate, date), cycleDays.toLong())
        return if (offset == 0L) date else date.plusDays(cycleDays - offset)
    }

    fun alarmFor(shiftDate: LocalDate): LocalDateTime {
        val alarmDay = if (alarmTime.isAfter(shiftStart)) shiftDate.minusDays(1) else shiftDate
        return alarmDay.atTime(alarmTime)
    }

    fun shiftOn(date: LocalDate): Shift =
        Shift(date, date.atTime(shiftStart), alarmFor(date), date in skipped)

    /** Plantões cujo alarme ainda não passou, a partir de [now], em ordem. */
    fun upcoming(now: LocalDateTime, count: Int): List<Shift> {
        // Começa um dia antes porque o alarme pode ser na véspera.
        var d = firstWorkDayOnOrAfter(now.toLocalDate().minusDays(1))
        val out = ArrayList<Shift>(count)
        while (out.size < count) {
            val s = shiftOn(d)
            if (s.alarm.isAfter(now)) out += s
            d = d.plusDays(cycleDays.toLong())
        }
        return out
    }

    /** Próximo alarme que deve tocar (ignora os plantões pulados), ou null. */
    fun nextAlarm(now: LocalDateTime): Shift? {
        var d = firstWorkDayOnOrAfter(now.toLocalDate().minusDays(1))
        repeat(1000) {
            val s = shiftOn(d)
            if (!s.skipped && s.alarm.isAfter(now)) return s
            d = d.plusDays(cycleDays.toLong())
        }
        return null
    }
}
