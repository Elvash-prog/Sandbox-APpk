package com.escala.despertador

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.app.Activity
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Tela cheia que aparece por cima do bloqueio quando o alarme toca. */
class AlarmActivity : Activity() {
    private var preview = false
    private val closer = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        Themes.apply(this)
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
        preview = intent.getBooleanExtra(EXTRA_PREVIEW, false)
        val hhmm = DateTimeFormatter.ofPattern("HH:mm")
        val br = Locale("pt", "BR")
        findViewById<TextView>(R.id.clock).text = LocalTime.now().format(hhmm)
        findViewById<TextView>(R.id.date).text =
            LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", br)).replaceFirstChar { it.titlecase(br) }
        findViewById<TextView>(R.id.subtitle).text =
            getString(R.string.ringing_subtitle, (currentShift(prefs)?.start?.toLocalTime() ?: prefs.shiftStart).format(hhmm))
        findViewById<TextView>(R.id.kind).setText(
            when {
                AlarmService.current == AlarmService.Mode.REINFORCE -> R.string.ringing_kind_reinforce
                isFt(prefs) -> R.string.ringing_kind_ft
                else -> R.string.ringing_kind_shift
            },
        )

        showImage(prefs)

        pulse(findViewById(R.id.pulseOuter), 0L)
        pulse(findViewById(R.id.pulseInner), 600L)
        ObjectAnimator.ofFloat(findViewById(R.id.bell), View.ROTATION, -12f, 12f).apply {
            duration = 140; repeatMode = ValueAnimator.REVERSE; repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }

        findViewById<Button>(R.id.snooze).apply {
            text = getString(R.string.snooze_minutes, prefs.snoozeMinutes)
            setOnClickListener {
                if (!preview) AlarmService.send(this@AlarmActivity, AlarmService.ACTION_SNOOZE)
                finish()
            }
        }
        findViewById<Button>(R.id.dismiss).setOnClickListener {
            if (preview) { finish(); return@setOnClickListener }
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

    /** Imagem/GIF escolhido: na tela inteira (com um véu para ler o texto) ou num quadro no lugar do sino. */
    private fun showImage(prefs: Prefs) {
        if (!AlarmImage.exists(this)) return
        val dm = resources.displayMetrics
        val full = prefs.imageMode != "frame"
        val maxSide = if (full) maxOf(dm.widthPixels, dm.heightPixels) else (320 * dm.density).toInt()
        AlarmImage.load(this, maxSide) { d ->
            if (d == null || isFinishing) return@load
            val pulseBox = findViewById<View>(R.id.pulseBox)
            if (full) {
                findViewById<ImageView>(R.id.bgImage).apply { setImageDrawable(d); visibility = View.VISIBLE }
                val bg = pc(R.color.bg)
                fun a(alpha: Int) = (bg and 0x00FFFFFF) or (alpha shl 24)
                findViewById<View>(R.id.scrim).apply {
                    background = GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        intArrayOf(a(0x55), a(0x40), a(0xB3), a(0xF0)),
                    )
                    visibility = View.VISIBLE
                }
                pulseBox.visibility = View.INVISIBLE
            } else {
                val boxW = (dm.widthPixels - 56 * dm.density).toInt()
                val boxH = (300 * dm.density).toInt()
                val iw = d.intrinsicWidth.coerceAtLeast(1)
                val ih = d.intrinsicHeight.coerceAtLeast(1)
                val scale = minOf(boxW.toFloat() / iw, boxH.toFloat() / ih)
                findViewById<ImageView>(R.id.frameImage).apply {
                    layoutParams = layoutParams.apply { width = (iw * scale).toInt(); height = (ih * scale).toInt() }
                    setImageDrawable(d)
                    clipToOutline = true
                    outlineProvider = object : ViewOutlineProvider() {
                        override fun getOutline(view: View, outline: Outline) =
                            outline.setRoundRect(0, 0, view.width, view.height, 24 * dm.density)
                    }
                    visibility = View.VISIBLE
                }
                pulseBox.visibility = View.GONE
            }
        }
    }

    /** É FT? Procura o plantão cujo alarme acabou de tocar (até 1h atrás). */
    private fun isFt(prefs: Prefs): Boolean = currentShift(prefs)?.extra ?: false

    /** O plantão cujo alarme acabou de tocar (até 1h atrás; com soneca/reforço pode ser mais). */
    private fun currentShift(prefs: Prefs): ShiftSchedule.Shift? {
        val sched = prefs.schedule()
        val now = LocalDateTime.now()
        val near = (-1L..2L).map { LocalDate.now().plusDays(it) }.filter { sched.hasShift(it) }.map { sched.shiftOn(it) }
        return near.firstOrNull { !it.alarm.isAfter(now.plusMinutes(1)) && it.alarm.isAfter(now.minusHours(1)) }
            ?: near.filter { it.start.isAfter(now) }.minByOrNull { it.start }
    }

    private fun pulse(v: View, delay: Long) {
        val sx = PropertyValuesHolder.ofFloat(View.SCALE_X, 0.6f, 1.15f)
        val sy = PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.6f, 1.15f)
        val a = PropertyValuesHolder.ofFloat(View.ALPHA, 1f, 0f)
        ObjectAnimator.ofPropertyValuesHolder(v, sx, sy, a).apply {
            duration = 1600; startDelay = delay; repeatCount = ValueAnimator.INFINITE
            start()
        }
    }

    override fun onResume() {
        super.onResume()
        if (AlarmService.current != null) AlarmService.send(this, AlarmService.ACTION_SCREEN_SHOWN)
    }

    override fun onDestroy() {
        unregisterReceiver(closer)
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Voltar não desliga o alarme: tem que escolher soneca ou desligar.
        if (preview) finish()
    }

    companion object {
        /** Só mostra a tela (sem som), para ver como fica a imagem/tema. */
        const val EXTRA_PREVIEW = "preview"
    }
}
