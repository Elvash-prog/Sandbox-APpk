package com.escala.despertador

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Chamado pelo sistema na hora do alarme. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.getBooleanExtra(EXTRA_SNOOZE, false)) Prefs(context).snoozeAt = 0
        AlarmService.start(context)
        // Já deixa agendado o próximo plantão.
        AlarmScheduler.reschedule(context)
    }

    companion object {
        const val EXTRA_SNOOZE = "snooze"
    }
}

/** Reagenda depois de reiniciar o celular, atualizar o app ou mudar a hora/fuso. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AlarmScheduler.reschedule(context)
    }
}
