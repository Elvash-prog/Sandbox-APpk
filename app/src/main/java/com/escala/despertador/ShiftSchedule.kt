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
 * @param extra FTs: dias de folga em que a pessoa vai trabalhar mesmo assim
 *              (cobrir férias, plantão extra). Tocam no mesmo horário.
 */
data class ShiftSchedule(
    val referenceDate: LocalDate,
    val shiftStart: LocalTime,
    val alarmTime: LocalTime,
    val skipped: Set<LocalDate> = emptySet(),
    val extra: Set<LocalDate> = emptySet(),
    val cycleDays: Int = 2,
) {
    data class Shift(
        val date: LocalDate,
        val start: LocalDateTime,
        val alarm: LocalDateTime,
        val skipped: Boolean,
        /** true = FT (plantão extra num dia que seria folga). */
        val extra: Boolean,
    )

    /** Dia de plantão pela escala normal (sem contar FTs). */
    fun isWorkDay(date: LocalDate): Boolean =
        Math.floorMod(ChronoUnit.DAYS.between(referenceDate, date), cycleDays.toLong()) == 0L

    /** Tem plantão nesse dia (escala normal ou FT)? */
    fun hasShift(date: LocalDate): Boolean = isWorkDay(date) || date in extra

    /** Primeiro dia de plantão da escala normal em [date] ou depois. */
    fun firstWorkDayOnOrAfter(date: LocalDate): LocalDate {
        val offset = Math.floorMod(ChronoUnit.DAYS.between(referenceDate, date), cycleDays.toLong())
        return if (offset == 0L) date else date.plusDays(cycleDays - offset)
    }

    fun alarmFor(shiftDate: LocalDate): LocalDateTime {
        val alarmDay = if (alarmTime.isAfter(shiftStart)) shiftDate.minusDays(1) else shiftDate
        return alarmDay.atTime(alarmTime)
    }

    fun shiftOn(date: LocalDate): Shift =
        Shift(date, date.atTime(shiftStart), alarmFor(date), date in skipped, !isWorkDay(date) && date in extra)

    /** Plantões (normais e FTs) a partir de [now], em ordem, com o alarme ainda por tocar. */
    private fun shiftsFrom(now: LocalDateTime): Sequence<Shift> =
        // Começa um dia antes porque o alarme pode ser na véspera.
        generateSequence(now.toLocalDate().minusDays(1)) { it.plusDays(1) }
            .take(MAX_DAYS)
            .filter(::hasShift)
            .map(::shiftOn)
            .filter { it.alarm.isAfter(now) }

    fun upcoming(now: LocalDateTime, count: Int): List<Shift> = shiftsFrom(now).take(count).toList()

    /** Próximo alarme que deve tocar (ignora os plantões pulados), ou null. */
    fun nextAlarm(now: LocalDateTime): Shift? = shiftsFrom(now).firstOrNull { !it.skipped }

    /**
     * Próximo aviso de véspera: no dia anterior ao plantão, em [reminderTime].
     * Só vale se o aviso vier antes do próprio alarme (alarme na véspera à noite, por exemplo,
     * pode acontecer antes do horário do aviso; aí não avisa).
     */
    fun nextReminder(now: LocalDateTime, reminderTime: LocalTime): Pair<LocalDateTime, Shift>? =
        generateSequence(now.toLocalDate()) { it.plusDays(1) }
            .take(MAX_DAYS)
            .filter(::hasShift)
            .map(::shiftOn)
            .filter { !it.skipped }
            .map { it.date.minusDays(1).atTime(reminderTime) to it }
            .firstOrNull { (at, s) -> at.isAfter(now) && at.isBefore(s.alarm) }

    /** Todos os plantões do mês (normais e FTs, incluindo os pulados), para o mês inteiro. */
    fun shiftsInMonth(month: java.time.YearMonth): List<Shift> =
        (1..month.lengthOfMonth()).map { month.atDay(it) }.filter(::hasShift).map(::shiftOn)

    companion object {
        private const val MAX_DAYS = 2000
    }
}
