package com.escala.despertador

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Chamado pelo sistema na hora do alarme, da soneca, do reforço ou do aviso de véspera. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prefs = Prefs(context)
        when (intent.getIntExtra(EXTRA_KIND, AlarmScheduler.KIND_ALARM)) {
            AlarmScheduler.KIND_REMIND -> Notifications.showReminder(context)
            AlarmScheduler.KIND_LEAVE -> Notifications.showLeave(context)
            AlarmScheduler.KIND_CHECK -> {
                prefs.checkAt = 0
                Notifications.cancelCheck(context)
                AlarmService.start(context, AlarmService.Mode.REINFORCE)
            }
            AlarmScheduler.KIND_SNOOZE -> {
                prefs.snoozeAt = 0
                AlarmService.start(context, AlarmService.Mode.NORMAL)
            }
            else -> AlarmService.start(context, AlarmService.Mode.NORMAL)
        }
        // Já deixa agendado o próximo plantão e o próximo aviso.
        AlarmScheduler.reschedule(context)
    }

    companion object {
        const val EXTRA_KIND = "kind"
    }
}

/** Botão "Estou acordado" da notificação do reforço: cancela o reforço. */
class AwakeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AlarmScheduler.cancelCheck(context)
        Notifications.cancelCheck(context)
    }
}

/** Reagenda depois de reiniciar o celular, atualizar o app ou mudar a hora/fuso. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AlarmScheduler.reschedule(context)
    }
}
