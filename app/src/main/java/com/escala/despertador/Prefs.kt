package com.escala.despertador

import android.content.Context
import android.net.Uri
import android.provider.Settings
import java.time.LocalDate
import java.time.LocalTime

/** Configurações salvas no aparelho. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("despertador", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = sp.getBoolean("enabled", false)
        set(v) = sp.edit().putBoolean("enabled", v).apply()

    /** Já configurou a data de um plantão? */
    val configured: Boolean get() = sp.contains("refDate")

    var referenceDate: LocalDate
        get() = LocalDate.ofEpochDay(sp.getLong("refDate", LocalDate.now().toEpochDay()))
        set(v) = sp.edit().putLong("refDate", v.toEpochDay()).apply()

    var shiftStart: LocalTime
        get() = LocalTime.ofSecondOfDay(sp.getInt("shiftStart", 7 * 3600).toLong())
        set(v) = sp.edit().putInt("shiftStart", v.toSecondOfDay()).apply()

    var alarmTime: LocalTime
        get() = LocalTime.ofSecondOfDay(sp.getInt("alarmTime", 5 * 3600 + 30 * 60).toLong())
        set(v) = sp.edit().putInt("alarmTime", v.toSecondOfDay()).apply()

    var snoozeMinutes: Int
        get() = sp.getInt("snooze", 10)
        set(v) = sp.edit().putInt("snooze", v).apply()

    var vibrate: Boolean
        get() = sp.getBoolean("vibrate", true)
        set(v) = sp.edit().putBoolean("vibrate", v).apply()

    var ringtone: Uri
        get() = sp.getString("ringtone", null)?.let(Uri::parse) ?: Settings.System.DEFAULT_ALARM_ALERT_URI
        set(v) = sp.edit().putString("ringtone", v.toString()).apply()

    /** Plantões em que o alarme não toca. */
    var skipped: Set<LocalDate>
        get() = getDates("skipped")
        set(v) = putDates("skipped", v)

    /** FTs: dias de folga em que vai trabalhar (plantão extra). */
    var extra: Set<LocalDate>
        get() = getDates("extra")
        set(v) = putDates("extra", v)

    private fun getDates(key: String): Set<LocalDate> =
        sp.getStringSet(key, emptySet())!!.map { LocalDate.ofEpochDay(it.toLong()) }.toSet()

    private fun putDates(key: String, v: Set<LocalDate>) {
        // Guarda só os que ainda não passaram, para a lista não crescer sem fim.
        val limit = LocalDate.now().minusDays(3)
        sp.edit().putStringSet(key, v.filter { it.isAfter(limit) }.map { it.toEpochDay().toString() }.toSet()).apply()
    }

    /** Hora (epoch ms) de uma soneca pendente, ou 0. */
    var snoozeAt: Long
        get() = sp.getLong("snoozeAt", 0)
        set(v) = sp.edit().putLong("snoozeAt", v).apply()

    fun schedule() = ShiftSchedule(referenceDate, shiftStart, alarmTime, skipped, extra)
}
