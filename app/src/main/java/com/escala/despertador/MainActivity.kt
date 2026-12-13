package com.escala.despertador

import android.Manifest
import android.app.Activity
import android.app.DatePickerDialog
import android.app.NotificationManager
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private val br = Locale("pt", "BR")
    private val hhmm = DateTimeFormatter.ofPattern("HH:mm")
    private val dayFmt = DateTimeFormatter.ofPattern("EEE, dd/MM", br)
    private val fullDayFmt = DateTimeFormatter.ofPattern("EEEE, dd/MM/yyyy", br)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)

        findViewById<Switch>(R.id.enabled).setOnCheckedChangeListener { _, on ->
            if (on != prefs.enabled) { prefs.enabled = on; changed() }
        }
        findViewById<Switch>(R.id.vibrate).setOnCheckedChangeListener { _, on -> prefs.vibrate = on }

        findViewById<View>(R.id.rowRef).setOnClickListener { pickReferenceDate() }
        findViewById<View>(R.id.todayWork).setOnClickListener { setReference(LocalDate.now()) }
        findViewById<View>(R.id.tomorrowWork).setOnClickListener { setReference(LocalDate.now().plusDays(1)) }
        findViewById<View>(R.id.rowShift).setOnClickListener {
            pickTime(prefs.shiftStart) { prefs.shiftStart = it; changed() }
        }
        findViewById<View>(R.id.rowAlarm).setOnClickListener {
            pickTime(prefs.alarmTime) { prefs.alarmTime = it; changed() }
        }
        findViewById<View>(R.id.rowSnooze).setOnClickListener { pickSnooze() }
        findViewById<View>(R.id.rowRingtone).setOnClickListener { pickRingtone() }
        findViewById<View>(R.id.test).setOnClickListener {
            AlarmService.start(this)
            startActivity(Intent(this, AlarmActivity::class.java))
        }

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF)
        }
    }

    override fun onResume() {
        super.onResume()
        changed()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        changed()
    }

    private fun setReference(date: LocalDate) {
        prefs.referenceDate = date
        if (!prefs.enabled) prefs.enabled = true
        changed()
    }

    /** Reagenda o alarme e redesenha a tela. */
    private fun changed() {
        val next = AlarmScheduler.reschedule(this)
        render(next)
    }

    private fun render(next: ShiftSchedule.Shift?) {
        val sched = prefs.schedule()
        findViewById<Switch>(R.id.enabled).isChecked = prefs.enabled
        findViewById<Switch>(R.id.vibrate).isChecked = prefs.vibrate

        val bigText = findViewById<TextView>(R.id.nextAlarm)
        val detail = findViewById<TextView>(R.id.nextDetail)
        when {
            !prefs.configured -> { bigText.text = "--:--"; detail.text = getString(R.string.not_configured) }
            !prefs.enabled || next == null -> { bigText.text = getString(R.string.alarm_off); detail.text = "" }
            else -> {
                bigText.text = next.alarm.format(hhmm)
                detail.text = getString(
                    R.string.next_detail,
                    next.alarm.format(dayFmt),
                    next.start.format(hhmm),
                    getString(R.string.in_time, untilText(next.alarm)),
                )
            }
        }

        findViewById<TextView>(R.id.rowRef).text =
            if (prefs.configured) getString(R.string.row_ref, sched.firstWorkDayOnOrAfter(LocalDate.now()).format(fullDayFmt))
            else getString(R.string.row_ref_unset)
        findViewById<TextView>(R.id.rowShift).text = getString(R.string.row_shift, prefs.shiftStart.format(hhmm))
        findViewById<TextView>(R.id.rowAlarm).text = getString(
            if (prefs.alarmTime.isAfter(prefs.shiftStart)) R.string.row_alarm_eve else R.string.row_alarm,
            prefs.alarmTime.format(hhmm),
        )
        findViewById<TextView>(R.id.rowSnooze).text = getString(R.string.row_snooze, prefs.snoozeMinutes)
        val toneName = RingtoneManager.getRingtone(this, prefs.ringtone)?.getTitle(this) ?: "Padrão"
        findViewById<TextView>(R.id.rowRingtone).text = getString(R.string.row_ringtone, toneName)

        renderWarnings()
        renderUpcoming(sched)
    }

    private fun untilText(t: LocalDateTime): String {
        val d = Duration.between(LocalDateTime.now(), t)
        val h = d.toHours()
        val m = d.toMinutes() % 60
        return when {
            h >= 24 -> "${h / 24}d ${h % 24}h"
            h > 0 -> "${h}h ${m}min"
            else -> "${m}min"
        }
    }

    private fun renderUpcoming(sched: ShiftSchedule) {
        val box = findViewById<LinearLayout>(R.id.upcoming)
        box.removeAllViews()
        if (!prefs.configured) return
        val list = sched.upcoming(LocalDateTime.now(), 12)
        list.forEachIndexed { i, s ->
            if (i > 0) box.addView(View(this).apply {
                setBackgroundColor(getColor(R.color.divider))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1))
            })
            val row = TextView(this).apply {
                val alarmPart = if (s.alarm.toLocalDate() != s.date) "alarme ${s.alarm.format(dayFmt)} ${s.alarm.format(hhmm)}"
                else "alarme ${s.alarm.format(hhmm)}"
                text = if (s.skipped) "${s.date.format(dayFmt)}  ·  ${getString(R.string.skipped_tag)}"
                else "${s.date.format(dayFmt)}  ·  plantão ${s.start.format(hhmm)}  ·  $alarmPart"
                setTextColor(getColor(if (s.skipped) R.color.skipped else R.color.text))
                textSize = 15f
                setPadding(dp(16), dp(14), dp(16), dp(14))
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                setBackgroundResource(android.R.drawable.list_selector_background)
                setOnClickListener {
                    val set = prefs.skipped.toMutableSet()
                    if (!set.remove(s.date)) set.add(s.date)
                    prefs.skipped = set
                    changed()
                }
            }
            box.addView(row)
        }
    }

    private fun renderWarnings() {
        val box = findViewById<LinearLayout>(R.id.warnings)
        box.removeAllViews()
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            addWarning(box, R.string.warn_notif) { openAppNotificationSettings() }
        }
        if (!AlarmScheduler.canScheduleExact(this) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            addWarning(box, R.string.warn_exact) {
                startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
            }
        }
        if (Build.VERSION.SDK_INT >= 34 && !getSystemService(NotificationManager::class.java).canUseFullScreenIntent()) {
            addWarning(box, R.string.warn_fullscreen) {
                startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$packageName")))
            }
        }
    }

    private fun addWarning(box: LinearLayout, textRes: Int, fix: () -> Unit) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.card)
            setPadding(dp(16), dp(14), dp(16), dp(6))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(12) }
        }
        card.addView(TextView(this).apply {
            setText(textRes); setTextColor(getColor(R.color.skipped)); textSize = 14f
        })
        card.addView(Button(this, null, 0, android.R.style.Widget_Material_Button_Borderless_Colored).apply {
            setText(R.string.fix); isAllCaps = false
            setOnClickListener { fix() }
        })
        box.addView(card)
    }

    private fun openAppNotificationSettings() {
        startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
    }

    private fun pickReferenceDate() {
        val d = if (prefs.configured) prefs.referenceDate else LocalDate.now()
        DatePickerDialog(this, { _, y, m, day -> setReference(LocalDate.of(y, m + 1, day)) }, d.year, d.monthValue - 1, d.dayOfMonth)
            .apply { setTitle(R.string.pick_ref_title) }
            .show()
    }

    private fun pickTime(current: LocalTime, done: (LocalTime) -> Unit) {
        TimePickerDialog(this, { _, h, m -> done(LocalTime.of(h, m)) }, current.hour, current.minute, true).show()
    }

    private fun pickSnooze() {
        val options = intArrayOf(5, 10, 15, 20, 30)
        android.app.AlertDialog.Builder(this)
            .setTitle("Soneca")
            .setItems(options.map { "$it minutos" }.toTypedArray()) { _, i ->
                prefs.snoozeMinutes = options[i]; changed()
            }
            .show()
    }

    @Suppress("DEPRECATION")
    private fun pickRingtone() {
        val i = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, prefs.ringtone)
        startActivityForResult(i, REQ_TONE)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_TONE && resultCode == RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri = data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            if (uri != null) prefs.ringtone = uri
            changed()
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object {
        private const val REQ_NOTIF = 1
        private const val REQ_TONE = 2
    }
}
