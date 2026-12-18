package com.escala.despertador

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Notificações que não são o alarme tocando: aviso de véspera e reforço. */
object Notifications {
    private const val CHANNEL = "lembretes"
    private const val ID_REMIND = 50
    private const val ID_CHECK = 51
    private const val ID_LEAVE = 52
    private const val CHANNEL_LEAVE = "sair"
    private val hhmm = DateTimeFormatter.ofPattern("HH:mm")

    private fun channel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.channel_reminders), NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
    }

    private fun openApp(context: Context) = PendingIntent.getActivity(
        context, 20, Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** "Amanhã tem plantão às 07:00 · alarme às 05:30", com botão para não tocar. */
    fun showReminder(context: Context) {
        val prefs = Prefs(context)
        val tomorrow = LocalDate.now().plusDays(1)
        val sched = prefs.schedule()
        if (!sched.hasShift(tomorrow) || tomorrow in sched.skipped) return
        val shift = sched.shiftOn(tomorrow)
        channel(context)

        val title = context.getString(
            if (shift.extra) R.string.remind_title_ft else R.string.remind_title_shift,
            shift.start.format(hhmm),
        )
        val alarmDay = if (shift.alarm.toLocalDate() == LocalDate.now()) context.getString(R.string.remind_today) else ""
        val text = context.getString(R.string.remind_text, alarmDay + shift.alarm.format(hhmm))

        val skip = PendingIntent.getBroadcast(
            context, 21,
            Intent(context, SkipTomorrowReceiver::class.java).putExtra("date", tomorrow.toEpochDay()),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
            .addAction(Notification.Action.Builder(null, context.getString(R.string.remind_skip), skip).build())
            .build()
        context.getSystemService(NotificationManager::class.java).notify(ID_REMIND, n)
    }

    /** Fica na tela depois de desligar: "Reforço às 05:40 — confirme que acordou". */
    fun showCheck(context: Context, at: LocalTime) {
        channel(context)
        val awake = PendingIntent.getBroadcast(
            context, 22, Intent(context, AwakeReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(context.getString(R.string.check_title, at.format(hhmm)))
            .setContentText(context.getString(R.string.check_text))
            .setContentIntent(openApp(context))
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, context.getString(R.string.check_awake), awake).build())
            .build()
        context.getSystemService(NotificationManager::class.java).notify(ID_CHECK, n)
    }

    /** "Hora de sair! Plantão às 07:00" — toca como alarme curto (som de notificação no volume do alarme). */
    fun showLeave(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_LEAVE) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_LEAVE, context.getString(R.string.channel_leave), NotificationManager.IMPORTANCE_HIGH).apply {
                    setSound(
                        android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION),
                        android.media.AudioAttributes.Builder()
                            .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 500, 300, 500, 300, 500)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
            )
        }
        val sched = Prefs(context).schedule()
        val now = LocalDateTime.now()
        val shift = (0L..1L).map { LocalDate.now().plusDays(it) }.filter { sched.hasShift(it) }
            .map { sched.shiftOn(it) }.filter { it.start.isAfter(now) && !it.skipped }.minByOrNull { it.start } ?: return
        val n = Notification.Builder(context, CHANNEL_LEAVE)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(context.getString(R.string.leave_title))
            .setContentText(
                context.getString(
                    if (shift.extra) R.string.leave_text_ft else R.string.leave_text,
                    shift.start.format(hhmm),
                ),
            )
            .setCategory(Notification.CATEGORY_ALARM)
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
            .build()
        nm.notify(ID_LEAVE, n)
    }

    fun cancelCheck(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(ID_CHECK)
    }

    fun cancelReminder(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(ID_REMIND)
    }

    /** Hora do reforço, para mostrar ao desligar. */
    fun checkTimeFrom(nowPlusMinutes: Int): LocalTime = LocalDateTime.now().plusMinutes(nowPlusMinutes.toLong()).toLocalTime()
}

/** Botão "Não tocar amanhã" do aviso de véspera. */
class SkipTomorrowReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val day = intent.getLongExtra("date", -1)
        if (day < 0) return
        val prefs = Prefs(context)
        prefs.skipped = prefs.skipped + LocalDate.ofEpochDay(day)
        Notifications.cancelReminder(context)
        AlarmScheduler.reschedule(context)
        android.widget.Toast.makeText(context, R.string.remind_skipped, android.widget.Toast.LENGTH_LONG).show()
    }
}
