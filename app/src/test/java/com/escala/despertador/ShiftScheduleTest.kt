package com.escala.despertador

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class ShiftScheduleTest {
    private val ref = LocalDate.of(2026, 12, 14) // segunda: dia de plantão
    private val day = ShiftSchedule(ref, LocalTime.of(7, 0), LocalTime.of(5, 30))

    @Test
    fun diasAlternados() {
        assertTrue(day.isWorkDay(ref))
        assertFalse(day.isWorkDay(ref.plusDays(1)))
        assertTrue(day.isWorkDay(ref.plusDays(2)))
        assertTrue(day.isWorkDay(ref.minusDays(2)))
        assertFalse(day.isWorkDay(ref.minusDays(1)))
        assertTrue(day.isWorkDay(ref.plusDays(366)))
    }

    @Test
    fun proximoAlarmeMesmoDia() {
        val now = LocalDateTime.of(2026, 12, 14, 4, 0)
        assertEquals(LocalDateTime.of(2026, 12, 14, 5, 30), day.nextAlarm(now)!!.alarm)
    }

    @Test
    fun depoisDoAlarmePulaParaOProximoPlantao() {
        val now = LocalDateTime.of(2026, 12, 14, 5, 31)
        assertEquals(LocalDateTime.of(2026, 12, 16, 5, 30), day.nextAlarm(now)!!.alarm)
    }

    @Test
    fun alarmeNaVesperaParaPlantaoCedo() {
        val s = ShiftSchedule(ref, LocalTime.of(6, 0), LocalTime.of(23, 0))
        val now = LocalDateTime.of(2026, 12, 13, 12, 0)
        val next = s.nextAlarm(now)!!
        assertEquals(ref, next.date)
        assertEquals(LocalDateTime.of(2026, 12, 13, 23, 0), next.alarm)
    }

    @Test
    fun plantaoNoturno() {
        val s = ShiftSchedule(ref, LocalTime.of(19, 0), LocalTime.of(17, 0))
        val now = LocalDateTime.of(2026, 12, 15, 10, 0) // folga
        assertEquals(LocalDateTime.of(2026, 12, 16, 17, 0), s.nextAlarm(now)!!.alarm)
    }

    @Test
    fun plantaoPuladoNaoToca() {
        val s = day.copy(skipped = setOf(ref))
        val now = LocalDateTime.of(2026, 12, 14, 1, 0)
        assertEquals(ref.plusDays(2), s.nextAlarm(now)!!.date)
        val list = s.upcoming(now, 3)
        assertEquals(listOf(ref, ref.plusDays(2), ref.plusDays(4)), list.map { it.date })
        assertTrue(list[0].skipped)
    }

    @Test
    fun ftNoDiaSeguinteEDepoisVoltaAoNormal() {
        // Plantão dia 14, FT dia 15 (seria folga), depois segue 16, 18, 20...
        val s = day.copy(extra = setOf(ref.plusDays(1)))
        val now = LocalDateTime.of(2026, 12, 14, 6, 0)
        val list = s.upcoming(now, 4)
        assertEquals(listOf(15, 16, 18, 20), list.map { it.date.dayOfMonth })
        assertTrue(list[0].extra)
        assertFalse(list[1].extra)
        assertEquals(LocalDateTime.of(2026, 12, 15, 5, 30), s.nextAlarm(now)!!.alarm)
    }

    @Test
    fun ftNumPeriodoTodoDia() {
        // Cobrindo férias de 01/01 a 31/01: todo dia, sem duplicar os plantões normais.
        val jan = (0L until 31L).map { LocalDate.of(2027, 1, 1).plusDays(it) }.toSet()
        val s = day.copy(extra = jan)
        val now = LocalDateTime.of(2026, 12, 31, 12, 0)
        val list = s.upcoming(now, 33)
        assertEquals(jan.sorted(), list.take(31).map { it.date })
        // Depois de janeiro, volta ao dia sim, dia não.
        assertEquals(2, daysBetween(list[31].date, list[32].date))
        assertTrue(list.take(31).filter { s.isWorkDay(it.date) }.none { it.extra })
    }

    @Test
    fun ftPuladoNaoToca() {
        val ft = ref.plusDays(1)
        val s = day.copy(extra = setOf(ft), skipped = setOf(ft))
        val now = LocalDateTime.of(2026, 12, 14, 6, 0)
        assertEquals(ref.plusDays(2), s.nextAlarm(now)!!.date)
    }

    @Test
    fun avisoNaVespera() {
        // Plantão dia 14 às 07:00, alarme 05:30. Aviso 20:00 do dia 13.
        val now = LocalDateTime.of(2026, 12, 13, 10, 0)
        val (at, shift) = day.nextReminder(now, LocalTime.of(20, 0))!!
        assertEquals(LocalDateTime.of(2026, 12, 13, 20, 0), at)
        assertEquals(ref, shift.date)
        // Depois do aviso, o próximo é o do plantão seguinte.
        val (at2, _) = day.nextReminder(LocalDateTime.of(2026, 12, 13, 20, 1), LocalTime.of(20, 0))!!
        assertEquals(LocalDateTime.of(2026, 12, 15, 20, 0), at2)
    }

    @Test
    fun avisoNaoVemDepoisDoAlarme() {
        // Alarme 19:00 na véspera (plantão 06:00): aviso 20:00 seria depois do alarme -> não avisa.
        val s = ShiftSchedule(ref, LocalTime.of(6, 0), LocalTime.of(19, 0))
        val r = s.nextReminder(LocalDateTime.of(2026, 12, 13, 10, 0), LocalTime.of(20, 0))
        assertEquals(null, r)
        // Aviso 18:00 vem antes do alarme das 19:00 -> avisa.
        val r2 = s.nextReminder(LocalDateTime.of(2026, 12, 13, 10, 0), LocalTime.of(18, 0))!!
        assertEquals(LocalDateTime.of(2026, 12, 13, 18, 0), r2.first)
    }

    @Test
    fun avisoPulaPlantaoSemAlarme() {
        val s = day.copy(skipped = setOf(ref))
        val (_, shift) = s.nextReminder(LocalDateTime.of(2026, 12, 13, 10, 0), LocalTime.of(20, 0))!!
        assertEquals(ref.plusDays(2), shift.date)
    }

    @Test
    fun resumoDoMes() {
        val s = day.copy(extra = setOf(LocalDate.of(2026, 12, 15)))
        val list = s.shiftsInMonth(java.time.YearMonth.of(2026, 12))
        // Dezembro/2026 com plantão no dia 14 (par a partir do 2): 2,4,...,30 = 15 plantões + 1 FT
        assertEquals(16, list.size)
        assertEquals(1, list.count { it.extra })
    }

    @Test
    fun escala24x48() {
        val s = day.copy(pattern = ShiftSchedule.Pattern.Cycle(1, 2))
        assertTrue(s.isWorkDay(ref))
        assertFalse(s.isWorkDay(ref.plusDays(1)))
        assertFalse(s.isWorkDay(ref.plusDays(2)))
        assertTrue(s.isWorkDay(ref.plusDays(3)))
        assertTrue(s.isWorkDay(ref.minusDays(3)))
        assertEquals(ref.plusDays(3), s.firstWorkDayOnOrAfter(ref.plusDays(1)))
    }

    @Test
    fun escala4x4() {
        val s = day.copy(pattern = ShiftSchedule.Pattern.Cycle(4, 4))
        val work = (0 until 16).map { s.isWorkDay(ref.plusDays(it.toLong())) }
        assertEquals(listOf(true, true, true, true, false, false, false, false).let { it + it }, work)
        assertFalse(s.isWorkDay(ref.minusDays(1)))
        assertTrue(s.isWorkDay(ref.minusDays(5)))
        // 4 dias seguidos: 4 alarmes em dias seguidos
        val next = s.upcoming(ref.atTime(0, 0), 5).map { it.date }
        assertEquals(listOf(ref, ref.plusDays(1), ref.plusDays(2), ref.plusDays(3), ref.plusDays(8)), next)
    }

    @Test
    fun segundaASexta() {
        val wk = java.time.DayOfWeek.values().take(5).toSet()
        val s = day.copy(referenceDate = LocalDate.of(2000, 1, 1), pattern = ShiftSchedule.Pattern.Weekly(wk))
        val sexta = LocalDate.of(2026, 12, 18)
        assertTrue(s.isWorkDay(sexta))
        assertFalse(s.isWorkDay(sexta.plusDays(1)))
        assertFalse(s.isWorkDay(sexta.plusDays(2)))
        // Sexta depois do alarme: o próximo é segunda
        assertEquals(sexta.plusDays(3), s.nextAlarm(sexta.atTime(6, 0))!!.date)
        // FT no sábado
        val ft = s.copy(extra = setOf(sexta.plusDays(1)))
        assertEquals(sexta.plusDays(1), ft.nextAlarm(sexta.atTime(6, 0))!!.date)
        assertEquals(23, s.shiftsInMonth(java.time.YearMonth.of(2026, 12)).size)
    }

    @Test
    fun seisPorDoisEmTurnos() {
        val t = { h: Int, m: Int -> LocalTime.of(h, m) }
        val manha = t(6, 0) to t(4, 30)
        val tarde = t(14, 0) to t(12, 30)
        val noite = t(22, 0) to t(20, 30)
        val s = day.copy(
            pattern = ShiftSchedule.Pattern.Cycle(6, 2),
            slotTimes = mapOf(0 to manha, 1 to manha, 2 to tarde, 3 to tarde, 4 to noite, 5 to noite),
        )
        val list = s.upcoming(ref.atTime(0, 0), 7)
        assertEquals(
            listOf(t(6, 0), t(6, 0), t(14, 0), t(14, 0), t(22, 0), t(22, 0), t(6, 0)),
            list.map { it.start.toLocalTime() },
        )
        assertEquals(listOf(0L, 1, 2, 3, 4, 5, 8), list.map { daysBetween(ref, it.date).toLong() })
        assertEquals(ref.plusDays(4).atTime(20, 30), list[4].alarm)
        // Depois do alarme da tarde do 3º dia, o próximo é o da tarde do 4º
        assertEquals(ref.plusDays(3).atTime(12, 30), s.nextAlarm(ref.plusDays(2).atTime(13, 0))!!.alarm)
        // FT numa folga usa o horário padrão
        val ft = s.copy(extra = setOf(ref.plusDays(6)))
        assertEquals(ref.plusDays(6).atTime(7, 0), ft.shiftOn(ref.plusDays(6)).start)
    }

    @Test
    fun alarmeNaVesperaAntesDoDiaAnterior() {
        // dia 1: plantão 22:00 (alarme 21:00); dia 2: plantão 06:00 com alarme na véspera às 23:00?
        // Não faz sentido dois plantões assim, mas a ordem dos alarmes tem que ser respeitada.
        val s = day.copy(
            pattern = ShiftSchedule.Pattern.Cycle(2, 2),
            slotTimes = mapOf(0 to (LocalTime.of(23, 30) to LocalTime.of(23, 0)), 1 to (LocalTime.of(6, 0) to LocalTime.of(22, 0))),
        )
        val list = s.upcoming(ref.atTime(0, 0), 2)
        assertEquals(listOf(ref.atTime(22, 0), ref.atTime(23, 0)), list.map { it.alarm })
        assertEquals(ref.atTime(22, 0), s.nextAlarm(ref.atTime(0, 0))!!.alarm)
    }

    @Test
    fun ftComHorarioProprio() {
        val d = ref.plusDays(1) // folga
        val s = day.copy(extra = setOf(d), extraTimes = mapOf(d to (LocalTime.of(22, 0) to LocalTime.of(20, 0))))
        assertEquals(d.atTime(22, 0), s.shiftOn(d).start)
        assertEquals(d.atTime(20, 0), s.shiftOn(d).alarm)
        // Horário de FT não vale se o dia deixar de ser FT
        val semFt = s.copy(extra = emptySet())
        assertEquals(LocalTime.of(5, 30), semFt.timesOn(d).second)
    }

    @Test
    fun avisoDeSair() {
        // Plantão 07:00, alarme 05:30, sair 45 min antes = 06:15
        val (at, shift) = day.nextLeave(ref.atTime(5, 0), 45)!!
        assertEquals(ref.atTime(6, 15), at)
        assertEquals(ref, shift.date)
        // Depois das 06:15, o próximo é no plantão seguinte
        assertEquals(ref.plusDays(2).atTime(6, 15), day.nextLeave(ref.atTime(6, 20), 45)!!.first)
        // Se o aviso cairia antes do alarme, não avisa
        assertEquals(null, day.nextLeave(ref.atTime(0, 0), 120)?.takeIf { it.second.date == ref })
        // Plantão pulado não avisa
        val pulado = day.copy(skipped = setOf(ref))
        assertEquals(ref.plusDays(2), pulado.nextLeave(ref.atTime(5, 0), 45)!!.second.date)
    }

    @Test
    fun feriados() {
        assertEquals(LocalDate.of(2026, 4, 5), Holidays.easter(2026))
        assertEquals(LocalDate.of(2027, 3, 28), Holidays.easter(2027))
        assertEquals("Natal", Holidays.name(LocalDate.of(2026, 12, 25)))
        assertEquals("Sexta-feira Santa", Holidays.name(LocalDate.of(2026, 4, 3)))
        assertEquals("Carnaval", Holidays.name(LocalDate.of(2026, 2, 17)))
        assertEquals("Corpus Christi", Holidays.name(LocalDate.of(2026, 6, 4)))
        assertEquals(null, Holidays.name(LocalDate.of(2026, 12, 24)))
    }

    private fun daysBetween(a: LocalDate, b: LocalDate) =
        java.time.temporal.ChronoUnit.DAYS.between(a, b).toInt()
}
