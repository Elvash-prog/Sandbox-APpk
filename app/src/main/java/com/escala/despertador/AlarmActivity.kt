package com.escala.despertador

import android.app.Activity
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Tela cheia que aparece por cima do bloqueio quando o alarme toca. */
class AlarmActivity : Activity() {
    private val closer = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_alarm)

        val prefs = Prefs(this)
        findViewById<TextView>(R.id.clock).text = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
        findViewById<TextView>(R.id.subtitle).text =
            getString(R.string.ringing_subtitle, prefs.shiftStart.format(DateTimeFormatter.ofPattern("HH:mm")))

        findViewById<Button>(R.id.snooze).apply {
            text = getString(R.string.snooze_minutes, prefs.snoozeMinutes)
            setOnClickListener { AlarmService.send(this@AlarmActivity, AlarmService.ACTION_SNOOZE); finish() }
        }
        findViewById<Button>(R.id.dismiss).setOnClickListener {
            AlarmService.send(this, AlarmService.ACTION_DISMISS)
            getSystemService(KeyguardManager::class.java).requestDismissKeyguard(this, null)
            finish()
        }

        val filter = IntentFilter(AlarmService.ACTION_CLOSE_SCREEN)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(closer, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(closer, filter)
        }
    }

    override fun onDestroy() {
        unregisterReceiver(closer)
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Voltar não desliga o alarme: tem que escolher soneca ou desligar.
    }
}
