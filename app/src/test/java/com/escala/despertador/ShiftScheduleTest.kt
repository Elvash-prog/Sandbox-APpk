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
}
