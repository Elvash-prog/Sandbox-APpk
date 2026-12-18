package com.escala.despertador

import android.content.Context
import android.net.Uri
import android.provider.Settings
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject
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

    /** Nome da música escolhida do celular (vazio = toque do sistema). */
    var ringtoneName: String
        get() = sp.getString("ringtoneName", "")!!
        set(v) = sp.edit().putString("ringtoneName", v).apply()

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

    /** Aviso na véspera ("Amanhã tem plantão..."). */
    var remindEnabled: Boolean
        get() = sp.getBoolean("remind", true)
        set(v) = sp.edit().putBoolean("remind", v).apply()

    var remindTime: LocalTime
        get() = LocalTime.ofSecondOfDay(sp.getInt("remindTime", 20 * 3600).toLong())
        set(v) = sp.edit().putInt("remindTime", v.toSecondOfDay()).apply()

    /** Alarme de reforço: minutos depois de desligar (0 = desligado). */
    var reinforceMinutes: Int
        get() = sp.getInt("reinforce", 5)
        set(v) = sp.edit().putInt("reinforce", v).apply()

    /** Volume começa baixo e sobe aos poucos. */
    var rampVolume: Boolean
        get() = sp.getBoolean("ramp", true)
        set(v) = sp.edit().putBoolean("ramp", v).apply()

    /** Volume do alarme em % do máximo (0 = usa o volume que estiver no celular). */
    var alarmVolume: Int
        get() = sp.getInt("alarmVolume", 100)
        set(v) = sp.edit().putInt("alarmVolume", v).apply()

    /** Escala: "cycle" (X dias sim, Y não) ou "weekly" (dias fixos da semana). Padrão: 12x36. */
    var scaleType: String
        get() = sp.getString("scaleType", "cycle")!!
        set(v) = sp.edit().putString("scaleType", v).apply()

    var onDays: Int
        get() = sp.getInt("onDays", 1)
        set(v) = sp.edit().putInt("onDays", v).apply()

    var offDays: Int
        get() = sp.getInt("offDays", 1)
        set(v) = sp.edit().putInt("offDays", v).apply()

    /** Dias da semana (1 = segunda ... 7 = domingo). Padrão: segunda a sexta. */
    var weekDays: Set<java.time.DayOfWeek>
        get() = sp.getStringSet("weekDays", setOf("1", "2", "3", "4", "5"))!!
            .map { java.time.DayOfWeek.of(it.toInt()) }.toSet()
        set(v) = sp.edit().putStringSet("weekDays", v.map { it.value.toString() }.toSet()).apply()

    /** Horários por dia da escala: "posição:início:alarme" (segundos do dia), separados por vírgula. */
    var slotTimes: Map<Int, Pair<LocalTime, LocalTime>>
        get() = sp.getString("slotTimes", "")!!.split(',').filter { it.isNotBlank() }.mapNotNull { e ->
            val p = e.split(':')
            runCatching {
                p[0].toInt() to (LocalTime.ofSecondOfDay(p[1].toLong()) to LocalTime.ofSecondOfDay(p[2].toLong()))
            }.getOrNull()
        }.toMap()
        set(v) = sp.edit().putString(
            "slotTimes",
            v.entries.joinToString(",") { (k, t) -> "$k:${t.first.toSecondOfDay()}:${t.second.toSecondOfDay()}" },
        ).apply()

    /** Horário próprio de FTs/trocas: "epochDay:início:alarme", separados por vírgula. */
    var extraTimes: Map<LocalDate, Pair<LocalTime, LocalTime>>
        get() = sp.getString("extraTimes", "")!!.split(',').filter { it.isNotBlank() }.mapNotNull { e ->
            val p = e.split(':')
            runCatching {
                LocalDate.ofEpochDay(p[0].toLong()) to
                    (LocalTime.ofSecondOfDay(p[1].toLong()) to LocalTime.ofSecondOfDay(p[2].toLong()))
            }.getOrNull()
        }.toMap()
        set(v) {
            val limit = LocalDate.now().minusDays(3)
            sp.edit().putString(
                "extraTimes",
                v.filterKeys { it.isAfter(limit) }.entries
                    .joinToString(",") { (d, t) -> "${d.toEpochDay()}:${t.first.toSecondOfDay()}:${t.second.toSecondOfDay()}" },
            ).apply()
        }

    /** Trocas de plantão: dia que deu → dia que vai trabalhar no lugar. */
    var swaps: Map<LocalDate, LocalDate>
        get() = sp.getStringSet("swaps", emptySet())!!.mapNotNull { e ->
            val p = e.split(':')
            runCatching { LocalDate.ofEpochDay(p[0].toLong()) to LocalDate.ofEpochDay(p[1].toLong()) }.getOrNull()
        }.toMap()
        set(v) {
            val limit = LocalDate.now().minusDays(3)
            sp.edit().putStringSet(
                "swaps",
                v.filter { (a, b) -> a.isAfter(limit) || b.isAfter(limit) }
                    .map { (a, b) -> "${a.toEpochDay()}:${b.toEpochDay()}" }.toSet(),
            ).apply()
        }

    /** Aviso de "hora de sair": minutos antes do início do plantão (0 = desligado). */
    var leaveMinutes: Int
        get() = sp.getInt("leave", 0)
        set(v) = sp.edit().putInt("leave", v).apply()

    /** Duração de um plantão, em horas (para o resumo do mês). */
    var shiftHours: Int
        get() = sp.getInt("shiftHours", 12)
        set(v) = sp.edit().putInt("shiftHours", v).apply()

    /** Quanto paga uma FT, em centavos (0 = não mostra valores). */
    var ftValueCents: Int
        get() = sp.getInt("ftValue", 0)
        set(v) = sp.edit().putInt("ftValue", v).apply()

    val pattern: ShiftSchedule.Pattern
        get() = if (scaleType == "weekly") ShiftSchedule.Pattern.Weekly(weekDays)
        else ShiftSchedule.Pattern.Cycle(onDays.coerceAtLeast(1), offDays.coerceAtLeast(0))

    /** Tema de cores (ver [Themes]). */
    var theme: String
        get() = sp.getString("theme", Themes.DEFAULT)!!
        set(v) = sp.edit().putString("theme", v).apply()

    /** Imagem/GIF da tela do alarme: "full" = tela inteira, "frame" = num quadro no lugar do sino. */
    var imageMode: String
        get() = sp.getString("imageMode", "full")!!
        set(v) = sp.edit().putString("imageMode", v).apply()

    /** Hora (epoch ms) do reforço pendente, ou 0. */
    var checkAt: Long
        get() = sp.getLong("checkAt", 0)
        set(v) = sp.edit().putLong("checkAt", v).apply()

    /** Hora (epoch ms) de uma soneca pendente, ou 0. */
    var snoozeAt: Long
        get() = sp.getLong("snoozeAt", 0)
        set(v) = sp.edit().putLong("snoozeAt", v).apply()

    /** Cópia de todas as configurações em JSON (para salvar num arquivo). */
    fun exportJson(): String {
        val data = JSONObject()
        for ((k, v) in sp.all) {
            when (v) {
                is Boolean -> data.put(k, JSONObject().put("t", "b").put("v", v))
                is Int -> data.put(k, JSONObject().put("t", "i").put("v", v))
                is Long -> data.put(k, JSONObject().put("t", "l").put("v", v))
                is String -> data.put(k, JSONObject().put("t", "s").put("v", v))
                is Set<*> -> data.put(k, JSONObject().put("t", "set").put("v", JSONArray(v.map { it.toString() })))
            }
        }
        return JSONObject().put("app", "despertador-12x36").put("formato", 1).put("dados", data).toString(2)
    }

    /** Restaura uma cópia feita por [exportJson]. Lança exceção se o arquivo não for válido. */
    fun importJson(text: String) {
        val root = JSONObject(text)
        require(root.optString("app") == "despertador-12x36") { "Arquivo não é um backup do Despertador CLT" }
        val data = root.getJSONObject("dados")
        val e = sp.edit().clear()
        for (k in data.keys()) {
            val item = data.getJSONObject(k)
            when (item.getString("t")) {
                "b" -> e.putBoolean(k, item.getBoolean("v"))
                "i" -> e.putInt(k, item.getInt("v"))
                "l" -> e.putLong(k, item.getLong("v"))
                "s" -> e.putString(k, item.getString("v"))
                "set" -> {
                    val arr = item.getJSONArray("v")
                    e.putStringSet(k, (0 until arr.length()).map { arr.getString(it) }.toSet())
                }
            }
        }
        e.commit()
    }

    fun schedule() = ShiftSchedule(referenceDate, shiftStart, alarmTime, skipped, extra, pattern, slotTimes, extraTimes)
}
