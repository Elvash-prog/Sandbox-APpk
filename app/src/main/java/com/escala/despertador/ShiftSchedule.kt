package com.escala.despertador

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/**
 * Regras da escala, sempre no mesmo horário de início.
 * [pattern] diz quais dias são de trabalho: um ciclo (ex.: 12x36 = 1 dia sim, 1 não;
 * 24x48 = 1 sim, 2 não; 4x4 = 4 sim, 4 não) ou dias fixos da semana (ex.: segunda a sexta).
 *
 * @param referenceDate num ciclo, o primeiro dia de uma sequência de trabalho
 *                      (em 12x36, qualquer dia de plantão). Não é usado em dias da semana.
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
    val pattern: Pattern = Pattern.Cycle(1, 1),
    /**
     * Horários próprios de alguns dias (ex.: 6x2 em turnos: 2 dias 06:00, 2 dias 14:00, 2 dias 22:00).
     * Chave = posição do dia (ver [slotOf]); valor = (início do plantão, alarme).
     * Dias sem entrada (e as FTs) usam [shiftStart] e [alarmTime].
     */
    val slotTimes: Map<Int, Pair<LocalTime, LocalTime>> = emptyMap(),
    /** Horário próprio de uma FT/troca (início, alarme). Vale mais que tudo para aquele dia. */
    val extraTimes: Map<LocalDate, Pair<LocalTime, LocalTime>> = emptyMap(),
) {
    sealed class Pattern {
        /** [on] dias trabalhando seguidos, depois [off] dias de folga, e repete. */
        data class Cycle(val on: Int, val off: Int) : Pattern() {
            init { require(on >= 1 && off >= 0) }
            val length get() = on + off
        }

        /** Trabalha sempre nos mesmos dias da semana. */
        data class Weekly(val days: Set<java.time.DayOfWeek>) : Pattern()
    }

    data class Shift(
        val date: LocalDate,
        val start: LocalDateTime,
        val alarm: LocalDateTime,
        val skipped: Boolean,
        /** true = FT (plantão extra num dia que seria folga). */
        val extra: Boolean,
    )

    /** Dia de plantão pela escala normal (sem contar FTs). */
    fun isWorkDay(date: LocalDate): Boolean = when (pattern) {
        is Pattern.Cycle ->
            Math.floorMod(ChronoUnit.DAYS.between(referenceDate, date), pattern.length.toLong()) < pattern.on
        is Pattern.Weekly -> date.dayOfWeek in pattern.days
    }

    /**
     * Posição do dia na escala: num ciclo, 0 = 1º dia trabalhado da sequência, 1 = 2º...;
     * em dias da semana, 0 = segunda ... 6 = domingo. null = folga.
     */
    fun slotOf(date: LocalDate): Int? = when (pattern) {
        is Pattern.Cycle -> Math.floorMod(ChronoUnit.DAYS.between(referenceDate, date), pattern.length.toLong())
            .toInt().takeIf { it < pattern.on }
        is Pattern.Weekly -> if (date.dayOfWeek in pattern.days) date.dayOfWeek.value - 1 else null
    }

    /** (início do plantão, alarme) desse dia. */
    fun timesOn(date: LocalDate): Pair<LocalTime, LocalTime> =
        extraTimes[date]?.takeIf { date in extra && !isWorkDay(date) }
            ?: slotOf(date)?.let { slotTimes[it] } ?: (shiftStart to alarmTime)

    /** Tem plantão nesse dia (escala normal ou FT)? */
    fun hasShift(date: LocalDate): Boolean = isWorkDay(date) || date in extra

    /** Primeiro dia de plantão da escala normal em [date] ou depois. */
    fun firstWorkDayOnOrAfter(date: LocalDate): LocalDate =
        generateSequence(date) { it.plusDays(1) }.take(400).firstOrNull(::isWorkDay) ?: date

    fun alarmFor(shiftDate: LocalDate): LocalDateTime {
        val (start, alarm) = timesOn(shiftDate)
        val alarmDay = if (alarm.isAfter(start)) shiftDate.minusDays(1) else shiftDate
        return alarmDay.atTime(alarm)
    }

    fun shiftOn(date: LocalDate): Shift =
        Shift(date, date.atTime(timesOn(date).first), alarmFor(date), date in skipped, !isWorkDay(date) && date in extra)

    /** Plantões (normais e FTs) a partir de [now], em ordem, com o alarme ainda por tocar. */
    private fun shiftsFrom(now: LocalDateTime): Sequence<Shift> =
        // Começa um dia antes porque o alarme pode ser na véspera.
        generateSequence(now.toLocalDate().minusDays(1)) { it.plusDays(1) }
            .take(MAX_DAYS)
            .filter(::hasShift)
            .map(::shiftOn)
            .filter { it.alarm.isAfter(now) }

    // Com horários diferentes por dia, o alarme de um dia pode vir antes do de um dia anterior
    // (ex.: alarme na véspera); por isso olha uns a mais e ordena pelo alarme.
    fun upcoming(now: LocalDateTime, count: Int): List<Shift> =
        shiftsFrom(now).take(count + 2).sortedBy { it.alarm }.take(count).toList()

    /** Próximo alarme que deve tocar (ignora os plantões pulados), ou null. */
    fun nextAlarm(now: LocalDateTime): Shift? =
        shiftsFrom(now).filter { !it.skipped }.take(3).minByOrNull { it.alarm }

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

    /**
     * Próximo aviso de "hora de sair": [minutesBefore] minutos antes do início do plantão,
     * só se for depois do alarme (senão não faz sentido) e o plantão não estiver pulado.
     */
    fun nextLeave(now: LocalDateTime, minutesBefore: Long): Pair<LocalDateTime, Shift>? =
        generateSequence(now.toLocalDate().minusDays(1)) { it.plusDays(1) }
            .take(MAX_DAYS)
            .filter(::hasShift)
            .map(::shiftOn)
            .filter { !it.skipped }
            .map { it.start.minusMinutes(minutesBefore) to it }
            .filter { (at, s) -> at.isAfter(now) && at.isAfter(s.alarm) }
            .take(3)
            .minByOrNull { it.first }

    /** Todos os plantões do mês (normais e FTs, incluindo os pulados), para o mês inteiro. */
    fun shiftsInMonth(month: java.time.YearMonth): List<Shift> =
        (1..month.lengthOfMonth()).map { month.atDay(it) }.filter(::hasShift).map(::shiftOn)

    companion object {
        private const val MAX_DAYS = 2000
    }
}
