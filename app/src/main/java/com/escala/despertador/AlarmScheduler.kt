package com.escala.despertador

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.LocalDateTime
import java.time.ZoneId

/** Agenda no sistema o próximo alarme (e a soneca, se houver). */
object AlarmScheduler {
    private const val REQ_ALARM = 1
    private const val REQ_SNOOZE = 2
    private const val REQ_SHOW = 3

    fun canScheduleExact(context: Context): Boolean {
        val am = context.getSystemService(AlarmManager::class.java)
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
    }

    /** Recalcula tudo a partir das configurações. Retorna o próximo plantão agendado. */
    fun reschedule(context: Context): ShiftSchedule.Shift? {
        val prefs = Prefs(context)
        val am = context.getSystemService(AlarmManager::class.java)
        am.cancel(alarmIntent(context, REQ_ALARM))

        val snooze = prefs.snoozeAt
        if (snooze > System.currentTimeMillis()) {
            set(context, snooze, REQ_SNOOZE)
        } else {
            prefs.snoozeAt = 0
            am.cancel(alarmIntent(context, REQ_SNOOZE))
        }

        if (!prefs.enabled || !prefs.configured) return null
        val next = prefs.schedule().nextAlarm(LocalDateTime.now()) ?: return null
        set(context, next.alarm.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), REQ_ALARM)
        return next
    }

    fun snooze(context: Context, minutes: Int) {
        val at = System.currentTimeMillis() + minutes * 60_000L
        Prefs(context).snoozeAt = at
        set(context, at, REQ_SNOOZE)
    }

    fun cancelSnooze(context: Context) {
        Prefs(context).snoozeAt = 0
        context.getSystemService(AlarmManager::class.java).cancel(alarmIntent(context, REQ_SNOOZE))
    }

    private fun set(context: Context, atMillis: Long, req: Int) {
        val am = context.getSystemService(AlarmManager::class.java)
        val op = alarmIntent(context, req)
        if (canScheduleExact(context)) {
            // setAlarmClock: o mais confiável, ignora economia de bateria e mostra o reloginho na barra.
            val show = PendingIntent.getActivity(
                context, REQ_SHOW, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            am.setAlarmClock(AlarmManager.AlarmClockInfo(atMillis, show), op)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, op)
        }
    }

    private fun alarmIntent(context: Context, req: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, req,
            Intent(context, AlarmReceiver::class.java).putExtra(AlarmReceiver.EXTRA_SNOOZE, req == REQ_SNOOZE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}
