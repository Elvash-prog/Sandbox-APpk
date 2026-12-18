package com.escala.despertador

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.LocalDateTime
import java.time.ZoneId

/** Agenda no sistema o próximo alarme, a soneca, o reforço e o aviso de véspera. */
object AlarmScheduler {
    // Tipos de disparo (também são os request codes dos PendingIntents).
    const val KIND_ALARM = 1
    const val KIND_SNOOZE = 2
    const val KIND_CHECK = 4 // reforço: toca de novo se não confirmou que acordou
    const val KIND_REMIND = 5 // aviso na véspera
    const val KIND_LEAVE = 6 // aviso de "hora de sair"
    private const val REQ_SHOW = 3

    fun canScheduleExact(context: Context): Boolean {
        val am = context.getSystemService(AlarmManager::class.java)
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
    }

    /** Recalcula tudo a partir das configurações. Retorna o próximo plantão agendado. */
    fun reschedule(context: Context): ShiftSchedule.Shift? {
        val prefs = Prefs(context)
        val am = context.getSystemService(AlarmManager::class.java)
        am.cancel(intent(context, KIND_ALARM))
        am.cancel(intent(context, KIND_REMIND))
        am.cancel(intent(context, KIND_LEAVE))
        Widget.updateAll(context)

        restorePending(context, prefs.snoozeAt, KIND_SNOOZE) { prefs.snoozeAt = 0 }
        restorePending(context, prefs.checkAt, KIND_CHECK) { prefs.checkAt = 0 }

        if (!prefs.enabled || !prefs.configured) return null
        val sched = prefs.schedule()
        val now = LocalDateTime.now()

        if (prefs.remindEnabled) {
            sched.nextReminder(now, prefs.remindTime)?.let { (at, _) ->
                setQuiet(context, millis(at), KIND_REMIND)
            }
        }

        if (prefs.leaveMinutes > 0) {
            sched.nextLeave(now, prefs.leaveMinutes.toLong())?.let { (at, _) ->
                setQuiet(context, millis(at), KIND_LEAVE)
            }
        }

        val next = sched.nextAlarm(now) ?: return null
        setAlarmClock(context, millis(next.alarm), KIND_ALARM)
        return next
    }

    private fun restorePending(context: Context, at: Long, kind: Int, clear: () -> Unit) {
        if (at > System.currentTimeMillis()) {
            setAlarmClock(context, at, kind)
        } else {
            clear()
            context.getSystemService(AlarmManager::class.java).cancel(intent(context, kind))
        }
    }

    fun snooze(context: Context, minutes: Int) {
        val at = System.currentTimeMillis() + minutes * 60_000L
        Prefs(context).snoozeAt = at
        setAlarmClock(context, at, KIND_SNOOZE)
    }

    /** Agenda o reforço: toca de novo daqui a [minutes] se a pessoa não confirmar que acordou. */
    fun scheduleCheck(context: Context, minutes: Int) {
        val at = System.currentTimeMillis() + minutes * 60_000L
        Prefs(context).checkAt = at
        setAlarmClock(context, at, KIND_CHECK)
    }

    fun cancelCheck(context: Context) {
        Prefs(context).checkAt = 0
        context.getSystemService(AlarmManager::class.java).cancel(intent(context, KIND_CHECK))
    }

    private fun millis(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** Alarme "de verdade": o mais confiável, ignora economia de bateria e mostra o reloginho na barra. */
    private fun setAlarmClock(context: Context, atMillis: Long, kind: Int) {
        val am = context.getSystemService(AlarmManager::class.java)
        val op = intent(context, kind)
        if (canScheduleExact(context)) {
            val show = PendingIntent.getActivity(
                context, REQ_SHOW, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            am.setAlarmClock(AlarmManager.AlarmClockInfo(atMillis, show), op)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, op)
        }
    }

    /** Disparo silencioso (para o aviso): não aparece como "próximo alarme" no sistema. */
    private fun setQuiet(context: Context, atMillis: Long, kind: Int) {
        val am = context.getSystemService(AlarmManager::class.java)
        val op = intent(context, kind)
        if (canScheduleExact(context)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, op)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, op)
        }
    }

    private fun intent(context: Context, kind: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, kind,
            Intent(context, AlarmReceiver::class.java).putExtra(AlarmReceiver.EXTRA_KIND, kind),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}
