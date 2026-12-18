package com.escala.despertador

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private val br = Locale("pt", "BR")
    private val hhmm = DateTimeFormatter.ofPattern("HH:mm")
    private val weekdayFmt = DateTimeFormatter.ofPattern("EEE", br)
    private val longDayFmt = DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", br)
    private val ddmm = DateTimeFormatter.ofPattern("dd/MM")
    private val ticker = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            changed()
            ticker.postDelayed(this, 30_000)
        }
    }

    // Linhas de configuração (criadas uma vez, atualizadas em render()).
    private lateinit var rowRef: View
    private lateinit var rowScale: View
    private lateinit var rowTimes: View
    private lateinit var rowHours: View
    private lateinit var rowFtValue: View
    private lateinit var rowLeave: View
    private lateinit var timesDivider: View
    private lateinit var rowTheme: View
    private lateinit var rowImage: View
    private lateinit var rowShift: View
    private lateinit var rowAlarm: View
    private lateinit var rowTone: View
    private lateinit var rowSnooze: View
    private lateinit var vibrateSwitch: Switch
    private lateinit var rampSwitch: Switch
    private lateinit var rowVolume: View
    private lateinit var remindSwitch: Switch
    private lateinit var rowReinforce: View
    private lateinit var rowRemind: View

    // Abas: 0 = Início, 1 = Mês, 2 = Ajustes
    private lateinit var monthPage: MonthPage
    private var tab = 0
    private val tabs = listOf(R.id.tabHome, R.id.tabMonth, R.id.tabSettings)
    private val navItems = mutableListOf<LinearLayout>()

    override fun onCreate(savedInstanceState: Bundle?) {
        Themes.apply(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)

        buildRows()
        buildLegend()
        monthPage = MonthPage(this, findViewById(R.id.monthPage))
        buildNav()
        selectTab(savedInstanceState?.getInt("tab") ?: 0)
        findViewById<TextView>(R.id.version).text =
            "Despertador CLT · versão " + packageManager.getPackageInfo(packageName, 0).versionName

        findViewById<Switch>(R.id.enabled).setOnCheckedChangeListener { _, on ->
            if (on != prefs.enabled) { prefs.enabled = on; changed() }
        }

        findViewById<View>(R.id.setupScale).setOnClickListener { pickScale() }
        findViewById<View>(R.id.setupToday).setOnClickListener { setReference(LocalDate.now()) }
        findViewById<View>(R.id.setupTomorrow).setOnClickListener { setReference(LocalDate.now().plusDays(1)) }
        findViewById<View>(R.id.setupOther).setOnClickListener { pickReferenceDate() }

        findViewById<View>(R.id.openMonth).setOnClickListener { selectTab(1) }
        findViewById<View>(R.id.ftTomorrow).setOnClickListener { addFt(LocalDate.now().plusDays(1)) }
        findViewById<View>(R.id.ftDay).setOnClickListener { openFtCalendar() }
        findViewById<View>(R.id.ftPeriod).setOnClickListener { pickFtPeriod() }
        findViewById<View>(R.id.ftClear).setOnClickListener { confirmClearFt() }
        findViewById<View>(R.id.offPeriod).setOnClickListener { pickOffPeriod() }
        findViewById<View>(R.id.offClear).setOnClickListener { confirmClearOff() }

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF)
        }

        // Só para os prints automáticos: mostra o widget como ele aparece na tela inicial.
        if (intent.getBooleanExtra("previewWidget", false)) {
            val frame = android.widget.FrameLayout(this)
            val w = Widget.build(this).apply(this, frame)
            frame.addView(w, android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(150)))
            AlertDialog.Builder(this).setView(frame).show()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", tab)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Voltar numa aba que não é o Início volta para o Início.
        if (tab != 0) selectTab(0) else @Suppress("DEPRECATION") super.onBackPressed()
    }

    // ---------------------------------------------------------------- abas

    private fun buildNav() {
        val bar = findViewById<LinearLayout>(R.id.navBar)
        listOf(
            R.drawable.ic_home to R.string.tab_home,
            R.drawable.ic_event to R.string.tab_month,
            R.drawable.ic_settings to R.string.tab_settings,
        ).forEachIndexed { i, (icon, label) ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                contentDescription = getString(label)
                setOnClickListener { selectTab(i) }
            }
            item.addView(ImageView(this).apply {
                setImageResource(icon)
                setPadding(dp(18), dp(4), dp(18), dp(4))
            }, LinearLayout.LayoutParams(dp(64), dp(32)))
            item.addView(TextView(this).apply {
                setText(label)
                textSize = 12f
                gravity = Gravity.CENTER
                setPadding(0, dp(4), 0, 0)
            })
            bar.addView(item, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
            navItems += item
        }
    }

    private fun selectTab(i: Int) {
        tab = i
        tabs.forEachIndexed { k, id -> findViewById<View>(id).visibility = if (k == i) View.VISIBLE else View.GONE }
        navItems.forEachIndexed { k, item ->
            val on = k == i
            val icon = item.getChildAt(0) as ImageView
            val text = item.getChildAt(1) as TextView
            icon.imageTintList = ColorStateList.valueOf(pc(if (on) R.color.on_accent else R.color.muted))
            icon.background = if (on) GradientDrawable().apply {
                cornerRadius = dp(100).toFloat()
                setColor(pc(R.color.accent))
            } else null
            text.setTextColor(pc(if (on) R.color.text else R.color.muted))
            text.typeface = Typeface.create(if (on) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
        }
        if (i == 1) monthPage.show()
        findViewById<View>(tabs[i]).scrollTo(0, 0)
    }

    override fun onResume() {
        super.onResume()
        ticker.removeCallbacks(tick)
        tick.run() // reagenda, redesenha e atualiza a contagem a cada 30 s
    }

    override fun onPause() {
        ticker.removeCallbacks(tick)
        super.onPause()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        changed()
    }

    /** Reagenda o alarme e redesenha a tela. */
    private fun changed() = render(AlarmScheduler.reschedule(this))

    private fun setReference(date: LocalDate) {
        prefs.referenceDate = date
        if (!prefs.enabled) prefs.enabled = true
        changed()
    }

    // ---------------------------------------------------------------- montagem

    private fun buildRows() {
        val scale = findViewById<LinearLayout>(R.id.scaleCard)
        rowScale = settingRow(scale, R.drawable.ic_repeat, R.string.row_scale) { pickScale() }
        divider(scale)
        rowRef = settingRow(scale, R.drawable.ic_event, R.string.row_ref) { pickReferenceDate() }
        divider(scale)
        rowShift = settingRow(scale, R.drawable.ic_work, R.string.row_shift) {
            pickTime(R.string.row_shift, prefs.shiftStart) { prefs.shiftStart = it; changed() }
        }
        divider(scale)
        rowAlarm = settingRow(scale, R.drawable.ic_alarm_tint, R.string.row_alarm) {
            pickTime(R.string.row_alarm, prefs.alarmTime) { prefs.alarmTime = it; changed() }
        }
        timesDivider = View(this).apply {
            setBackgroundColor(pc(R.color.divider))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply { marginStart = dp(70) }
        }
        scale.addView(timesDivider)
        rowTimes = settingRow(scale, R.drawable.ic_clock, R.string.row_times) { editSlotTimes() }
        divider(scale)
        rowHours = settingRow(scale, R.drawable.ic_work, R.string.row_hours) { pickHours() }
        divider(scale)
        rowFtValue = settingRow(scale, R.drawable.ic_money, R.string.row_ft_value) { pickFtValue() }

        val sound = findViewById<LinearLayout>(R.id.soundCard)
        rowTone = settingRow(sound, R.drawable.ic_music, R.string.row_ringtone) { pickRingtone() }
        divider(sound)
        rowSnooze = settingRow(sound, R.drawable.ic_snooze, R.string.row_snooze) { pickSnooze() }
        divider(sound)
        vibrateSwitch = Switch(this).apply {
            setOnCheckedChangeListener { _, on -> prefs.vibrate = on }
        }
        val rowVibrate = settingRow(sound, R.drawable.ic_vibrate, R.string.vibrate, vibrateSwitch) { vibrateSwitch.toggle() }
        rowVibrate.findViewById<TextView>(R.id.value).setText(R.string.vibrate_value)
        divider(sound)
        rowVolume = settingRow(sound, R.drawable.ic_volume, R.string.volume) { pickVolume() }
        divider(sound)
        rampSwitch = Switch(this).apply { setOnCheckedChangeListener { _, on -> prefs.rampVolume = on } }
        settingRow(sound, R.drawable.ic_volume, R.string.ramp, rampSwitch) { rampSwitch.toggle() }
            .findViewById<TextView>(R.id.value).setText(R.string.ramp_value)
        divider(sound)
        rowReinforce = settingRow(sound, R.drawable.ic_repeat, R.string.reinforce) { pickReinforce() }
        divider(sound)
        rowLeave = settingRow(sound, R.drawable.ic_leave, R.string.leave) { pickLeave() }
        divider(sound)
        remindSwitch = Switch(this).apply {
            setOnCheckedChangeListener { _, on -> if (on != prefs.remindEnabled) { prefs.remindEnabled = on; changed() } }
        }
        rowRemind = settingRow(sound, R.drawable.ic_bell, R.string.remind, remindSwitch) {
            pickTime(R.string.remind, prefs.remindTime) { prefs.remindTime = it; prefs.remindEnabled = true; changed() }
        }
        divider(sound)
        settingRow(sound, R.drawable.ic_play, R.string.test_alarm) {
            AlarmService.start(this, AlarmService.Mode.TEST)
            startActivity(Intent(this, AlarmActivity::class.java))
        }.findViewById<TextView>(R.id.value).setText(R.string.test_alarm_value)

        val look = findViewById<LinearLayout>(R.id.lookCard)
        rowTheme = settingRow(look, R.drawable.ic_palette, R.string.row_theme) { pickTheme() }
        divider(look)
        rowImage = settingRow(look, R.drawable.ic_image, R.string.row_image) { imageMenu() }

        val backup = findViewById<LinearLayout>(R.id.backupCard)
        settingRow(backup, R.drawable.ic_save, R.string.backup_save) {
            @Suppress("DEPRECATION")
            startActivityForResult(
                Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/json")
                    .putExtra(Intent.EXTRA_TITLE, "despertador-clt-backup.json"),
                REQ_EXPORT,
            )
        }.findViewById<TextView>(R.id.value).setText(R.string.backup_save_value)
        divider(backup)
        settingRow(backup, R.drawable.ic_restore, R.string.backup_restore) {
            @Suppress("DEPRECATION")
            startActivityForResult(
                Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),
                REQ_IMPORT,
            )
        }.findViewById<TextView>(R.id.value).setText(R.string.backup_restore_value)
    }

    private fun settingRow(parent: LinearLayout, icon: Int, title: Int, end: View? = null, onClick: () -> Unit): View {
        val row = layoutInflater.inflate(R.layout.item_setting, parent, false)
        row.findViewById<ImageView>(R.id.icon).setImageResource(icon)
        row.findViewById<TextView>(R.id.title).setText(title)
        if (end != null) {
            val box = row.findViewById<ViewGroup>(R.id.end)
            box.removeAllViews()
            box.addView(end)
        }
        row.setOnClickListener { onClick() }
        parent.addView(row)
        return row
    }

    private fun divider(parent: LinearLayout) {
        parent.addView(View(this).apply {
            setBackgroundColor(pc(R.color.divider))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply {
                marginStart = dp(70)
            }
        })
    }

    private fun buildLegend() {
        val box = findViewById<LinearLayout>(R.id.legend)
        listOf(
            R.color.accent to R.string.legend_shift,
            R.color.ft to R.string.legend_ft,
            R.color.surface2 to R.string.legend_off,
            R.color.skipped to R.string.legend_skipped,
        ).forEach { (color, label) ->
            box.addView(View(this).apply {
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(pc(color)) }
                layoutParams = LinearLayout.LayoutParams(dp(10), dp(10)).apply {
                    gravity = Gravity.CENTER_VERTICAL; marginEnd = dp(6)
                }
            })
            box.addView(TextView(this).apply {
                setText(label); textSize = 12f; setTextColor(pc(R.color.muted))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { marginEnd = dp(16) }
            })
        }
    }

    // ---------------------------------------------------------------- desenho

    private fun render(next: ShiftSchedule.Shift?) {
        val sched = prefs.schedule()
        val configured = prefs.configured
        val today = LocalDate.now()

        findViewById<TextView>(R.id.greeting).setText(
            when {
                !configured -> R.string.greeting_setup
                today in sched.skipped -> R.string.greeting_off
                sched.isWorkDay(today) -> R.string.greeting_work
                today in sched.extra -> R.string.greeting_ft
                else -> R.string.greeting_off
            },
        )

        findViewById<View>(R.id.setupCard).visibility = if (configured) View.GONE else View.VISIBLE
        val weekly = prefs.pattern is ShiftSchedule.Pattern.Weekly
        findViewById<Button>(R.id.setupScale).text =
            getString(R.string.setup_scale, "${Scales.name(prefs.pattern)} · ${Scales.detail(prefs.pattern)}")
        listOf(R.id.setupDayLabel, R.id.setupTomorrow, R.id.setupOther).forEach {
            findViewById<View>(it).visibility = if (weekly) View.GONE else View.VISIBLE
        }
        findViewById<Button>(R.id.setupToday).setText(if (weekly) R.string.setup_weekly_go else R.string.today)
        listOf(R.id.hero, R.id.daysBlock, R.id.ftTitle, R.id.ftCard, R.id.offTitle, R.id.offCard, R.id.upcomingTitle, R.id.upcoming).forEach {
            findViewById<View>(it).visibility = if (configured) View.VISIBLE else View.GONE
        }

        renderHero(next)
        renderRows(sched)
        renderFt(sched)
        renderOff(sched)
        renderWarnings()
        if (tab == 1) monthPage.render()
        if (configured) {
            renderStrip(sched)
            renderUpcoming(sched)
        }
    }

    private fun renderHero(next: ShiftSchedule.Shift?) {
        val on = prefs.enabled && next != null
        findViewById<View>(R.id.hero).setBackgroundResource(if (on) R.drawable.hero_on else R.drawable.hero_off)
        val main = pc(if (on) R.color.on_accent else R.color.text)
        val soft = pc(if (on) R.color.on_accent_muted else R.color.muted)

        findViewById<Switch>(R.id.enabled).apply {
            isChecked = prefs.enabled
            val thumbOn = pc(if (on) R.color.on_accent else R.color.accent)
            thumbTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(thumbOn, pc(R.color.muted)),
            )
            trackTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(if (on) 0x55000000 else pc(R.color.accent_soft), pc(R.color.faint)),
            )
        }
        val label = findViewById<TextView>(R.id.heroLabel)
        val time = findViewById<TextView>(R.id.heroTime)
        val date = findViewById<TextView>(R.id.heroDate)
        val chip = findViewById<TextView>(R.id.heroChip)
        label.setTextColor(soft); time.setTextColor(main); date.setTextColor(main); chip.setTextColor(main)

        if (!on || next == null) {
            time.setText(if (prefs.enabled) R.string.no_alarm else R.string.alarm_off)
            time.textSize = 44f
            date.setText(R.string.alarm_off_hint)
            date.setTextColor(soft)
            chip.visibility = View.GONE
            return
        }
        time.textSize = 64f
        time.text = next.alarm.format(hhmm)
        date.text = getString(R.string.hero_date, shortDay(next.alarm), untilText(next.alarm))
        chip.visibility = View.VISIBLE
        chip.text = if (next.extra) getString(R.string.chip_ft, next.start.format(hhmm))
        else getString(R.string.chip_shift, if (next.start.hour !in 5..16) "🌙" else "☀️", next.start.format(hhmm))
    }

    private fun renderRows(sched: ShiftSchedule) {
        val nextShift = sched.firstWorkDayOnOrAfter(LocalDate.now())
        val nextShiftText = when (nextShift) {
            LocalDate.now() -> getString(R.string.today)
            LocalDate.now().plusDays(1) -> getString(R.string.tomorrow)
            else -> cap(nextShift.format(longDayFmt))
        }
        val pattern = prefs.pattern
        setValue(rowScale, "${Scales.name(pattern)}  ·  ${Scales.detail(pattern)}")
        val slots = Scales.slots(pattern)
        val custom = prefs.slotTimes.filterKeys { k -> slots.any { it.first == k } }
        val manySlots = slots.size > 1
        rowTimes.visibility = if (manySlots) View.VISIBLE else View.GONE
        timesDivider.visibility = rowTimes.visibility
        setValue(
            rowTimes,
            if (custom.isEmpty()) getString(R.string.times_same)
            else getString(
                R.string.times_custom,
                slots.map { (k, _) -> (custom[k]?.first ?: prefs.shiftStart).format(hhmm) }.distinct().joinToString(", "),
            ),
        )
        rowShift.findViewById<TextView>(R.id.title)
            .setText(if (custom.isEmpty()) R.string.row_shift else R.string.row_shift_default)
        rowAlarm.findViewById<TextView>(R.id.title)
            .setText(if (custom.isEmpty()) R.string.row_alarm else R.string.row_alarm_default)
        val block = pattern is ShiftSchedule.Pattern.Cycle && pattern.on > 1
        rowRef.visibility = if (pattern is ShiftSchedule.Pattern.Weekly) View.GONE else View.VISIBLE
        rowRef.findViewById<TextView>(R.id.title).setText(if (block) R.string.row_ref_first else R.string.row_ref)
        val nextStartText = if (block) {
            val c = pattern as ShiftSchedule.Pattern.Cycle
            val off = Math.floorMod(ChronoUnit.DAYS.between(prefs.referenceDate, LocalDate.now()), c.length.toLong())
            val start = if (off == 0L) LocalDate.now() else LocalDate.now().plusDays(c.length - off)
            when (start) {
                LocalDate.now() -> getString(R.string.today)
                LocalDate.now().plusDays(1) -> getString(R.string.tomorrow)
                else -> cap(start.format(longDayFmt))
            }
        } else nextShiftText
        setValue(
            rowRef,
            when {
                !prefs.configured -> getString(R.string.row_ref_unset)
                block -> getString(R.string.row_ref_first_value, nextStartText)
                else -> getString(R.string.row_ref_value, nextShiftText)
            },
        )
        setValue(rowTheme, Themes.current(this).name)
        setValue(
            rowImage,
            when {
                !AlarmImage.exists(this) -> getString(R.string.image_none)
                prefs.imageMode == "frame" -> getString(R.string.image_frame)
                else -> getString(R.string.image_full)
            },
        )
        setValue(rowShift, "${prefs.shiftStart.format(hhmm)}  ·  ${getString(if (isNight()) R.string.night_shift else R.string.day_shift)}")

        val eve = prefs.alarmTime.isAfter(prefs.shiftStart)
        var gap = Duration.between(prefs.alarmTime, prefs.shiftStart)
        if (eve) gap = gap.plusDays(1)
        setValue(
            rowAlarm,
            "${prefs.alarmTime.format(hhmm)}  ·  " +
                getString(if (eve) R.string.alarm_eve else R.string.alarm_before, durationText(gap)),
        )

        val toneName = prefs.ringtoneName.takeIf { it.isNotEmpty() }?.let { "🎵 $it" }
            ?: runCatching { RingtoneManager.getRingtone(this, prefs.ringtone)?.getTitle(this) }.getOrNull() ?: "Padrão"
        setValue(
            rowLeave,
            if (prefs.leaveMinutes == 0) getString(R.string.leave_off) else getString(R.string.leave_value, prefs.leaveMinutes),
        )
        setValue(rowHours, getString(R.string.hours_value, prefs.shiftHours))
        setValue(
            rowFtValue,
            if (prefs.ftValueCents == 0) getString(R.string.ft_value_none)
            else getString(R.string.ft_value_value, money(prefs.ftValueCents.toLong())),
        )
        setValue(rowTone, toneName)
        setValue(rowSnooze, getString(R.string.snooze_value, prefs.snoozeMinutes))
        vibrateSwitch.isChecked = prefs.vibrate
        rampSwitch.isChecked = prefs.rampVolume
        setValue(
            rowVolume,
            if (prefs.alarmVolume == 0) getString(R.string.volume_phone) else getString(R.string.volume_value, prefs.alarmVolume),
        )
        remindSwitch.isChecked = prefs.remindEnabled
        setValue(
            rowReinforce,
            if (prefs.reinforceMinutes == 0) getString(R.string.reinforce_off)
            else getString(R.string.reinforce_value, prefs.reinforceMinutes),
        )
        setValue(
            rowRemind,
            if (prefs.remindEnabled) getString(R.string.remind_value, prefs.remindTime.format(hhmm))
            else getString(R.string.remind_off),
        )
    }

    private fun setValue(row: View, text: String) {
        row.findViewById<TextView>(R.id.value).text = text
    }

    private enum class DayState { SHIFT, FT, OFF, SKIPPED }

    private fun dayState(sched: ShiftSchedule, d: LocalDate) = when {
        !sched.hasShift(d) -> DayState.OFF
        d in sched.skipped -> DayState.SKIPPED
        sched.isWorkDay(d) -> DayState.SHIFT
        else -> DayState.FT
    }

    /** Faixa horizontal com os próximos 14 dias (plantão / FT / folga / sem alarme). */
    private fun renderStrip(sched: ShiftSchedule) {
        val strip = findViewById<LinearLayout>(R.id.strip)
        strip.removeAllViews()
        val today = LocalDate.now()
        val swapDays = prefs.swaps.values.toSet()
        for (i in 0 until 14) {
            val d = today.plusDays(i.toLong())
            val state = dayState(sched, d)
            val holiday = Holidays.name(d) != null
            val bg: Int
            val fg: Int
            val label: Int
            when (state) {
                DayState.SHIFT -> { bg = R.color.accent; fg = R.color.on_accent; label = R.string.label_shift }
                DayState.FT -> { bg = R.color.ft; fg = R.color.on_ft; label = if (d in swapDays) R.string.label_swap else R.string.label_ft }
                DayState.SKIPPED -> { bg = R.color.skipped_soft; fg = R.color.skipped; label = R.string.label_skipped }
                DayState.OFF -> { bg = R.color.surface; fg = R.color.muted; label = if (holiday) R.string.label_holiday else R.string.label_off }
            }
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(0, dp(10), 0, dp(10))
                background = GradientDrawable().apply {
                    cornerRadius = dp(18).toFloat()
                    setColor(pc(bg))
                    if (i == 0) setStroke(dp(2), pc(R.color.text))
                }
                layoutParams = LinearLayout.LayoutParams(dp(58), ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) }
                isClickable = true
                setOnClickListener { dayActions(d) }
            }
            val numberColor = pc(if (state == DayState.OFF) R.color.text else fg)
            cell.addView(label((if (i == 0) "hoje" else d.format(weekdayFmt).trimEnd('.')) + if (holiday) " 🎉" else "", 11f, pc(fg)))
            cell.addView(label(d.dayOfMonth.toString(), 22f, numberColor, bold = true))
            cell.addView(label(getString(label), 10f, pc(fg)))
            strip.addView(cell)
        }
    }

    private fun label(s: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color); gravity = Gravity.CENTER
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    /** Menu de ações de um dia: pular/voltar o alarme, marcar/desmarcar FT. */
    private fun dayActions(d: LocalDate) = DayActions.show(this, d) { changed() }

    private fun renderUpcoming(sched: ShiftSchedule) {
        val box = findViewById<LinearLayout>(R.id.upcoming)
        box.removeAllViews()
        val swapDays = prefs.swaps.values.toSet()
        sched.upcoming(LocalDateTime.now(), 6).forEachIndexed { i, s ->
            val swap = s.date in swapDays
            if (i > 0) box.addView(View(this).apply {
                setBackgroundColor(pc(R.color.divider))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply { marginStart = dp(76) }
            })
            val accent = pc(
                when {
                    s.skipped -> R.color.skipped
                    s.extra -> R.color.ft
                    else -> R.color.accent
                },
            )
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(12), dp(16), dp(12))
                isClickable = true
                setOnClickListener { dayActions(s.date) }
            }
            // Bloco com o dia
            val dateBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(pc(R.color.surface2))
                }
                layoutParams = LinearLayout.LayoutParams(dp(46), dp(50))
            }
            dateBox.addView(label(s.date.dayOfMonth.toString(), 18f, accent, bold = true))
            dateBox.addView(label(s.date.format(weekdayFmt).trimEnd('.'), 11f, pc(R.color.muted)))
            row.addView(dateBox)

            val texts = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(14) }
            }
            texts.addView(TextView(this).apply {
                text = getString(
                    when {
                        swap -> R.string.up_swap
                        s.extra -> R.string.up_ft
                        else -> R.string.up_shift
                    },
                    s.start.format(hhmm),
                ) + (Holidays.name(s.date)?.let { "  🎉 $it" } ?: "")
                textSize = 15f
                setTextColor(pc(R.color.text))
            })
            texts.addView(TextView(this).apply {
                text = if (s.skipped) getString(R.string.up_skipped)
                else getString(
                    R.string.up_alarm,
                    if (s.alarm.toLocalDate() != s.date) "${shortDay(s.alarm)} às ${s.alarm.format(hhmm)}"
                    else "às ${s.alarm.format(hhmm)}",
                )
                textSize = 13f
                setTextColor(pc(if (s.skipped) R.color.skipped else R.color.muted))
            })
            row.addView(texts)

            row.addView(TextView(this).apply {
                setText(
                    when {
                        s.skipped -> R.string.label_skipped
                        swap -> R.string.label_swap
                        s.extra -> R.string.label_ft
                        else -> R.string.label_shift
                    },
                )
                textSize = 11f
                setTextColor(accent)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setPadding(dp(10), dp(4), dp(10), dp(4))
                background = GradientDrawable().apply {
                    cornerRadius = dp(100).toFloat()
                    setColor((accent and 0x00FFFFFF) or 0x26000000)
                }
            })
            box.addView(row)
        }
    }

    private fun renderFt(sched: ShiftSchedule) {
        val today = LocalDate.now()
        val swapDays = prefs.swaps.values.toSet()
        val fts = prefs.extra.filter { !it.isBefore(today) && !sched.isWorkDay(it) && it !in swapDays }.sorted()
        findViewById<TextView>(R.id.ftSummary).text =
            if (fts.isEmpty()) getString(R.string.ft_none)
            else getString(R.string.ft_summary, fts.size, describeDates(fts, sched))
        findViewById<View>(R.id.ftClear).visibility = if (fts.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun renderWarnings() {
        val box = findViewById<LinearLayout>(R.id.warnings)
        box.removeAllViews()
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            addWarning(box, R.string.warn_notif) {
                startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            }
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
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(pc(R.color.skipped_soft))
            }
            setPadding(dp(14), dp(8), dp(4), dp(8))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(12) }
        }
        card.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_warning)
            imageTintList = ColorStateList.valueOf(pc(R.color.skipped))
            layoutParams = LinearLayout.LayoutParams(dp(22), dp(22))
        })
        card.addView(TextView(this).apply {
            setText(textRes)
            setTextColor(pc(R.color.text))
            textSize = 13f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12) }
        })
        card.addView(Button(this, null, 0, android.R.style.Widget_Material_Button_Borderless).apply {
            setText(R.string.fix)
            isAllCaps = false
            setTextColor(pc(R.color.skipped))
            setOnClickListener { fix() }
        })
        box.addView(card)
    }

    // ---------------------------------------------------------------- FT

    /** "15/12, 20/12 e 01/01 a 31/01": junta dias seguidos (só com plantão no meio) em períodos. */
    private fun describeDates(
        dates: List<LocalDate>,
        sched: ShiftSchedule,
        gapOk: (LocalDate) -> Boolean = { sched.isWorkDay(it) },
    ): String {
        val groups = mutableListOf<MutableList<LocalDate>>()
        for (d in dates) {
            val last = groups.lastOrNull()?.last()
            val contiguous = last != null && generateSequence(last.plusDays(1)) { it.plusDays(1) }
                .takeWhile { it.isBefore(d) }.all(gapOk)
            if (contiguous) groups.last().add(d) else groups.add(mutableListOf(d))
        }
        val parts = groups.map { g ->
            if (g.size == 1) g.first().format(ddmm) else "${g.first().format(ddmm)} a ${g.last().format(ddmm)}"
        }
        val shown = parts.take(4)
        val text = if (shown.size == 1) shown[0] else shown.dropLast(1).joinToString(", ") + " e " + shown.last()
        return if (parts.size > 4) "$text…" else text
    }

    private fun addFt(date: LocalDate) {
        if (!prefs.configured) { toast(getString(R.string.not_configured)); return }
        if (prefs.schedule().isWorkDay(date)) {
            toast(getString(R.string.ft_already_shift, shortDay(date)))
            return
        }
        prefs.extra = prefs.extra + date
        prefs.skipped = prefs.skipped - date
        toast(getString(R.string.ft_added, 1))
        changed()
    }

    /** Calendário para marcar/desmarcar várias FTs separadas de uma vez. */
    private fun openFtCalendar() {
        if (!prefs.configured) { toast(getString(R.string.not_configured)); return }
        CalendarDialog(this, prefs.schedule(), CalendarDialog.Mode.Multi(prefs.extra) { chosen ->
            val added = chosen - prefs.extra
            prefs.extra = chosen
            prefs.skipped = prefs.skipped - added
            changed()
        }).show()
    }

    private fun pickFtPeriod() {
        if (!prefs.configured) { toast(getString(R.string.not_configured)); return }
        CalendarDialog(this, prefs.schedule(), CalendarDialog.Mode.Range { start, end -> addFtPeriod(start, end) }).show()
    }

    private fun addFtPeriod(start: LocalDate, end: LocalDate) {
        val days = ChronoUnit.DAYS.between(start, end)
        if (days < 0 || days > 366) { toast(getString(R.string.ft_period_invalid)); return }
        val sched = prefs.schedule()
        val newFts = (0..days).map { start.plusDays(it) }.filter { !sched.isWorkDay(it) }
        if (newFts.isEmpty()) { toast(getString(R.string.ft_period_none)); return }
        prefs.extra = prefs.extra + newFts
        // Se algum plantão do período estava sem alarme, volta a tocar: vai trabalhar todo dia.
        prefs.skipped = prefs.skipped.filter { it.isBefore(start) || it.isAfter(end) }.toSet()
        toast(getString(R.string.ft_added, newFts.size))
        changed()
    }

    private fun confirmClearFt() {
        AlertDialog.Builder(this)
            .setMessage(R.string.ft_clear_confirm)
            .setPositiveButton(R.string.yes_remove) { _, _ ->
                // Mantém as trocas de plantão (são FTs "por baixo", mas não são FTs).
                val swapDays = prefs.swaps.values.toSet()
                prefs.extra = prefs.extra.filter { it in swapDays }.toSet()
                prefs.extraTimes = prefs.extraTimes.filterKeys { it in swapDays }
                changed()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // ---------------------------------------------------------------- seletores

    private fun pickReferenceDate() {
        val p = prefs.pattern
        val block = p is ShiftSchedule.Pattern.Cycle && p.on > 1
        val d = if (prefs.configured) prefs.referenceDate else LocalDate.now()
        pickDate(if (block) R.string.pick_first_title else R.string.pick_ref_title, d) { setReference(it) }
    }

    // ---------------------------------------------------------------- escala

    private fun pickScale() {
        val current = prefs.pattern
        val labels = Scales.presets.map { "${it.title}  ·  ${it.detail}" } +
            getString(R.string.scale_custom) + getString(R.string.scale_week)
        val hasTimes = prefs.slotTimes.isNotEmpty()
        val checked = Scales.presets.indexOfFirst { it.pattern == current && (it.starts != null) == hasTimes }.let {
            when {
                it >= 0 -> it
                current is ShiftSchedule.Pattern.Cycle -> labels.size - 2
                else -> labels.size - 1
            }
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.row_scale)
            .setSingleChoiceItems(labels.toTypedArray(), checked) { d, i ->
                d.dismiss()
                when {
                    i < Scales.presets.size -> applyScale(Scales.presets[i].pattern, Scales.presets[i].starts, preset = true)
                    i == Scales.presets.size -> pickCustomCycle()
                    else -> pickWeekDays()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun applyScale(p: ShiftSchedule.Pattern, starts: List<LocalTime>? = null, preset: Boolean = false) {
        val before = prefs.pattern
        // Modelo pronto: usa os horários dele (alarme com a mesma antecedência do padrão) ou nenhum.
        // Personalizada/dias da semana: mantém os horários por dia que já tinha.
        if (preset) {
            prefs.slotTimes = starts?.withIndex()?.associate { (i, st) -> i to (st to st.minusMinutes(alarmGapMinutes())) }
                ?: emptyMap()
        }
        when (p) {
            is ShiftSchedule.Pattern.Cycle -> { prefs.scaleType = "cycle"; prefs.onDays = p.on; prefs.offDays = p.off }
            is ShiftSchedule.Pattern.Weekly -> { prefs.scaleType = "weekly"; prefs.weekDays = p.days }
        }
        changed()
        // Num ciclo diferente, o dia de referência precisa ser conferido.
        if (p is ShiftSchedule.Pattern.Cycle && prefs.configured && p != before) pickReferenceDate()
    }

    private fun pickCustomCycle() {
        val cur = prefs.pattern as? ShiftSchedule.Pattern.Cycle ?: ShiftSchedule.Pattern.Cycle(1, 1)
        var on = cur.on
        var off = cur.off.coerceAtLeast(1)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(12), dp(24), 0) }
        val preview = TextView(this).apply { textSize = 15f; setTextColor(pc(R.color.accent)); setPadding(0, dp(14), 0, 0) }
        fun update() { preview.text = "${on}x${off}  ·  ${Scales.detail(ShiftSchedule.Pattern.Cycle(on, off))}" }
        fun stepper(title: Int, get: () -> Int, set: (Int) -> Unit) {
            val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(6), 0, dp(6)) }
            row.addView(TextView(this).apply {
                setText(title); textSize = 15f; setTextColor(pc(R.color.text))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            val value = TextView(this).apply {
                textSize = 20f; setTextColor(pc(R.color.text)); gravity = Gravity.CENTER
                typeface = Typeface.DEFAULT_BOLD; minWidth = dp(44); text = get().toString()
            }
            fun btn(label: String, delta: Int) = TextView(this).apply {
                text = label; textSize = 22f; gravity = Gravity.CENTER; setTextColor(pc(R.color.accent))
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(pc(R.color.surface2)) }
                layoutParams = LinearLayout.LayoutParams(dp(42), dp(42))
                setOnClickListener { set((get() + delta).coerceIn(1, 30)); value.text = get().toString(); update() }
            }
            row.addView(btn("−", -1)); row.addView(value); row.addView(btn("+", 1))
            box.addView(row)
        }
        stepper(R.string.scale_on, { on }, { on = it })
        stepper(R.string.scale_off, { off }, { off = it })
        box.addView(preview)
        update()
        AlertDialog.Builder(this)
            .setTitle(R.string.scale_custom)
            .setView(box)
            .setPositiveButton(R.string.save) { _, _ -> applyScale(ShiftSchedule.Pattern.Cycle(on, off)) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun pickWeekDays() {
        val all = java.time.DayOfWeek.values()
        val names = arrayOf("Segunda", "Terça", "Quarta", "Quinta", "Sexta", "Sábado", "Domingo")
        val cur = (prefs.pattern as? ShiftSchedule.Pattern.Weekly)?.days ?: prefs.weekDays
        val checked = BooleanArray(7) { all[it] in cur }
        AlertDialog.Builder(this)
            .setTitle(R.string.scale_week)
            .setMultiChoiceItems(names, checked) { _, i, on -> checked[i] = on }
            .setPositiveButton(R.string.save) { _, _ ->
                val days = all.filterIndexed { i, _ -> checked[i] }.toSet()
                if (days.isEmpty()) toast(getString(R.string.scale_need_day))
                else applyScale(ShiftSchedule.Pattern.Weekly(days))
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** Quantos minutos antes do plantão o alarme toca (pelo horário padrão). */
    private fun alarmGapMinutes(start: LocalTime = prefs.shiftStart, alarm: LocalTime = prefs.alarmTime): Long =
        Math.floorMod(Duration.between(alarm, start).toMinutes(), 24 * 60L).let { if (it == 0L) 90L else it }

    /** Horários diferentes para cada dia da sequência (ex.: 2 de manhã, 2 à tarde, 2 à noite). */
    private fun editSlotTimes() {
        val slots = Scales.slots(prefs.pattern)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(4), dp(12), dp(4)) }
        fun refresh() {
            box.removeAllViews()
            box.addView(TextView(this).apply {
                setText(R.string.times_hint); textSize = 13f; setTextColor(pc(R.color.muted))
                setPadding(dp(12), 0, dp(12), dp(8))
            })
            val custom = prefs.slotTimes
            for ((slot, label) in slots) {
                val own = custom[slot]
                val (start, alarm) = own ?: (prefs.shiftStart to prefs.alarmTime)
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), dp(10), dp(14), dp(10))
                    background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(pc(R.color.surface2)) }
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                        .apply { bottomMargin = dp(8) }
                }
                row.addView(TextView(this).apply {
                    text = label; textSize = 15f; setTextColor(pc(R.color.text)); typeface = Typeface.DEFAULT_BOLD
                })
                row.addView(TextView(this).apply {
                    text = getString(R.string.times_row, start.format(hhmm), alarm.format(hhmm)) +
                        if (own == null) "  " + getString(R.string.times_default_tag) else ""
                    textSize = 14f; setTextColor(pc(if (own == null) R.color.muted else R.color.accent))
                })
                row.setOnClickListener {
                    TimeDialog(this, R.string.row_shift, start) { st ->
                        val suggested = st.minusMinutes(alarmGapMinutes(start, alarm))
                        TimeDialog(this, R.string.row_alarm, suggested) { al ->
                            prefs.slotTimes = prefs.slotTimes + (slot to (st to al))
                            changed()
                            refresh()
                        }.show()
                    }.show()
                }
                box.addView(row)
            }
        }
        refresh()
        val scroll = android.widget.ScrollView(this).apply { addView(box) }
        AlertDialog.Builder(this)
            .setTitle(R.string.row_times)
            .setView(scroll)
            .setPositiveButton(R.string.ok, null)
            .setNeutralButton(R.string.times_reset) { _, _ -> prefs.slotTimes = emptyMap(); changed() }
            .show()
    }

    // ---------------------------------------------------------------- mais opções

    private fun money(cents: Long): String = java.text.NumberFormat.getCurrencyInstance(br).format(cents / 100.0)

    private fun pickLeave() {
        val options = intArrayOf(0, 15, 30, 45, 60, 90, 120)
        AlertDialog.Builder(this)
            .setTitle(R.string.leave)
            .setSingleChoiceItems(
                options.map { if (it == 0) getString(R.string.reinforce_off_short) else getString(R.string.leave_option, it) }
                    .toTypedArray(),
                options.indexOf(prefs.leaveMinutes),
            ) { d, i -> prefs.leaveMinutes = options[i]; changed(); d.dismiss() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun pickHours() {
        val options = intArrayOf(6, 8, 9, 10, 12, 24)
        AlertDialog.Builder(this)
            .setTitle(R.string.row_hours)
            .setSingleChoiceItems(
                options.map { getString(R.string.hours_option, it) }.toTypedArray(),
                options.indexOf(prefs.shiftHours),
            ) { d, i -> prefs.shiftHours = options[i]; changed(); d.dismiss() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun pickFtValue() {
        val input = android.widget.EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
            hint = "150,00"
            setTextColor(pc(R.color.text))
            setHintTextColor(pc(R.color.faint))
            if (prefs.ftValueCents > 0) setText("%.2f".format(br, prefs.ftValueCents / 100.0))
        }
        val box = android.widget.FrameLayout(this).apply { setPadding(dp(24), dp(8), dp(24), 0); addView(input) }
        AlertDialog.Builder(this)
            .setTitle(R.string.row_ft_value)
            .setMessage(R.string.ft_value_hint)
            .setView(box)
            .setPositiveButton(R.string.save) { _, _ ->
                val raw = input.text.toString().trim().replace("R$", "").replace(" ", "")
                // "1.500,50" ou "150,5" (vírgula = centavos); "150.5" sem vírgula também vale.
                val v = (if (',' in raw) raw.replace(".", "").replace(',', '.') else raw).toDoubleOrNull()
                prefs.ftValueCents = if (v == null || v < 0) 0 else Math.round(v * 100).toInt()
                changed()
            }
            .setNeutralButton(R.string.ft_value_clear) { _, _ -> prefs.ftValueCents = 0; changed() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // ---------------------------------------------------------------- férias / atestado

    private fun renderOff(sched: ShiftSchedule) {
        val today = LocalDate.now()
        val given = prefs.swaps.keys
        val off = prefs.skipped.filter { !it.isBefore(today) && sched.hasShift(it) && it !in given }.sorted()
        findViewById<TextView>(R.id.offSummary).text =
            if (off.isEmpty()) getString(R.string.off_none)
            else getString(R.string.off_summary, off.size, describeDates(off, sched) { !sched.hasShift(it) })
        findViewById<View>(R.id.offClear).visibility = if (off.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun pickOffPeriod() {
        if (!prefs.configured) { toast(getString(R.string.not_configured)); return }
        CalendarDialog(this, prefs.schedule(), CalendarDialog.Mode.Range { start, end -> addOffPeriod(start, end) }).show()
    }

    /** Férias/atestado: nenhum plantão nem FT do período toca. */
    private fun addOffPeriod(start: LocalDate, end: LocalDate) {
        val days = ChronoUnit.DAYS.between(start, end)
        if (days < 0 || days > 366) { toast(getString(R.string.ft_period_invalid)); return }
        val sched = prefs.schedule()
        val inRange = (0..days).map { start.plusDays(it) }.filter { sched.hasShift(it) }
        if (inRange.isEmpty()) { toast(getString(R.string.off_none_in_period)); return }
        prefs.skipped = prefs.skipped + inRange
        toast(getString(R.string.off_added, inRange.size))
        changed()
    }

    private fun confirmClearOff() {
        AlertDialog.Builder(this)
            .setMessage(R.string.off_clear_confirm)
            .setPositiveButton(R.string.off_clear_yes) { _, _ ->
                val given = prefs.swaps.keys
                val today = LocalDate.now()
                prefs.skipped = prefs.skipped.filter { it in given || it.isBefore(today) }.toSet()
                changed()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // ---------------------------------------------------------------- aparência

    private fun pickTheme() {
        lateinit var dialog: AlertDialog
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(8)) }
        val current = Themes.current(this).key
        for (t in Themes.all) {
            val row = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(if (t.key == current) pc(R.color.accent_soft) else 0)
                }
            }
            val swatch = android.widget.FrameLayout(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL; setColor(t.preview[0]); setStroke(dp(1), pc(R.color.divider))
                }
                layoutParams = LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(14) }
                addView(View(this@MainActivity).apply {
                    background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(t.preview[1]) }
                    layoutParams = android.widget.FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER)
                })
            }
            row.addView(swatch)
            row.addView(TextView(this).apply {
                text = t.name; textSize = 16f; setTextColor(pc(R.color.text))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            if (t.key == current) row.addView(TextView(this).apply { text = "✔"; textSize = 16f; setTextColor(pc(R.color.accent)) })
            row.setOnClickListener {
                dialog.dismiss()
                if (t.key != current) { prefs.theme = t.key; Widget.updateAll(this); recreate() }
            }
            box.addView(row)
        }
        dialog = AlertDialog.Builder(this).setTitle(R.string.row_theme).setView(box)
            .setNegativeButton(R.string.cancel, null).create()
        dialog.show()
    }

    private fun imageMenu() {
        if (!AlarmImage.exists(this)) { chooseImage(); return }
        val full = prefs.imageMode != "frame"
        val items = arrayOf(
            getString(R.string.image_change),
            (if (full) "✔ " else "") + getString(R.string.image_show_full),
            (if (!full) "✔ " else "") + getString(R.string.image_show_frame),
            getString(R.string.image_preview),
            getString(R.string.image_remove),
        )
        AlertDialog.Builder(this)
            .setTitle(R.string.row_image)
            .setItems(items) { _, i ->
                when (i) {
                    0 -> chooseImage()
                    1 -> { prefs.imageMode = "full"; changed() }
                    2 -> { prefs.imageMode = "frame"; changed() }
                    3 -> startActivity(Intent(this, AlarmActivity::class.java).putExtra(AlarmActivity.EXTRA_PREVIEW, true))
                    4 -> { AlarmImage.remove(this); changed() }
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun chooseImage() {
        @Suppress("DEPRECATION")
        startActivityForResult(
            Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"),
            REQ_IMAGE,
        )
    }

    private fun pickDate(titleRes: Int, initial: LocalDate, done: (LocalDate) -> Unit) {
        CalendarDialog(this, null, CalendarDialog.Mode.Single(titleRes, initial, done)).show()
    }

    private fun pickTime(title: Int, current: LocalTime, done: (LocalTime) -> Unit) {
        TimeDialog(this, title, current, done).show()
    }

    private fun pickSnooze() {
        val options = intArrayOf(5, 10, 15, 20, 30)
        AlertDialog.Builder(this)
            .setTitle(R.string.row_snooze)
            .setSingleChoiceItems(
                options.map { getString(R.string.snooze_value, it) }.toTypedArray(),
                options.indexOf(prefs.snoozeMinutes),
            ) { d, i ->
                prefs.snoozeMinutes = options[i]
                changed()
                d.dismiss()
            }
            .show()
    }

    private fun pickVolume() {
        val options = intArrayOf(100, 80, 60, 0)
        AlertDialog.Builder(this)
            .setTitle(R.string.volume)
            .setSingleChoiceItems(
                options.map { if (it == 0) getString(R.string.volume_phone_short) else getString(R.string.volume_option, it) }
                    .toTypedArray(),
                options.indexOf(prefs.alarmVolume).coerceAtLeast(0),
            ) { d, i ->
                prefs.alarmVolume = options[i]
                changed()
                d.dismiss()
            }
            .show()
    }

    private fun pickReinforce() {
        val options = intArrayOf(0, 3, 5, 10, 15)
        AlertDialog.Builder(this)
            .setTitle(R.string.reinforce)
            .setSingleChoiceItems(
                options.map { if (it == 0) getString(R.string.reinforce_off_short) else getString(R.string.reinforce_option, it) }
                    .toTypedArray(),
                options.indexOf(prefs.reinforceMinutes),
            ) { d, i ->
                prefs.reinforceMinutes = options[i]
                changed()
                d.dismiss()
            }
            .show()
    }

    @Suppress("DEPRECATION")
    private fun pickRingtone() {
        AlertDialog.Builder(this)
            .setTitle(R.string.row_ringtone)
            .setItems(arrayOf(getString(R.string.tone_system), getString(R.string.tone_music))) { _, i ->
                if (i == 0) pickSystemTone() else {
                    @Suppress("DEPRECATION")
                    startActivityForResult(
                        Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*"),
                        REQ_MUSIC,
                    )
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    @Suppress("DEPRECATION")
    private fun pickSystemTone() {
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
        val uri = data?.data
        if (requestCode == REQ_EXPORT && resultCode == RESULT_OK && uri != null) {
            runCatching {
                contentResolver.openOutputStream(uri, "wt")!!.use { it.write(prefs.exportJson().toByteArray()) }
            }.onSuccess { toast(getString(R.string.backup_saved)) }
                .onFailure { toast(getString(R.string.backup_error, it.message ?: "")) }
            return
        }
        if (requestCode == REQ_IMPORT && resultCode == RESULT_OK && uri != null) {
            runCatching {
                val text = contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
                prefs.importJson(text)
            }.onSuccess { toast(getString(R.string.backup_restored)); changed() }
                .onFailure { toast(getString(R.string.backup_error, it.message ?: "")) }
            return
        }
        if (requestCode == REQ_IMAGE && resultCode == RESULT_OK && uri != null) {
            Thread {
                val r = runCatching { AlarmImage.save(this, uri) }
                runOnUiThread {
                    r.onSuccess { toast(getString(R.string.image_saved)) }
                        .onFailure { toast(getString(R.string.image_error, it.message ?: "")) }
                    changed()
                }
            }.start()
            return
        }
        if (requestCode == REQ_MUSIC && resultCode == RESULT_OK && uri != null) {
            runCatching {
                // Guarda a permissão de ler o arquivo para sempre (senão some ao reiniciar o celular).
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                val name = contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "Música"
                prefs.ringtone = uri
                prefs.ringtoneName = name.substringBeforeLast('.')
            }.onSuccess { toast(getString(R.string.tone_music_ok)) }
                .onFailure { toast(getString(R.string.image_error, it.message ?: "")) }
            changed()
            return
        }
        if (requestCode == REQ_TONE && resultCode == RESULT_OK) {
            prefs.ringtoneName = ""
            @Suppress("DEPRECATION")
            val uri = data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            if (uri != null) prefs.ringtone = uri
            changed()
        }
    }

    // ---------------------------------------------------------------- utilidades

    private fun isNight() = prefs.shiftStart.hour !in 5..16

    private fun untilText(t: LocalDateTime): String = durationText(Duration.between(LocalDateTime.now(), t))

    private fun durationText(d: Duration): String {
        val totalMin = d.toMinutes().coerceAtLeast(0)
        val days = totalMin / (24 * 60)
        val h = (totalMin / 60) % 24
        val m = totalMin % 60
        return when {
            days > 0 -> if (h > 0) "${days}d ${h}h" else "${days}d"
            h > 0 -> if (m > 0) "${h}h${"%02d".format(m)}" else "${h}h"
            else -> "${m}min"
        }
    }

    private fun cap(s: String) = s.replaceFirstChar { it.titlecase(br) }

    /** "Ter, 15/12" (sem o ponto que o Java põe na abreviação). */
    private fun shortDay(d: java.time.temporal.TemporalAccessor) =
        cap(weekdayFmt.format(d).trimEnd('.')) + ", " + ddmm.format(d)

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object {
        private const val REQ_NOTIF = 1
        private const val REQ_TONE = 2
        private const val REQ_EXPORT = 3
        private const val REQ_IMPORT = 4
        private const val REQ_IMAGE = 5
        private const val REQ_MUSIC = 6
    }
}
