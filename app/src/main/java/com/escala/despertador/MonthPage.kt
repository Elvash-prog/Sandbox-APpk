package com.escala.despertador

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Aba "Mês": o mês inteiro, com plantões/FTs coloridos e botão para compartilhar como imagem. */
class MonthPage(private val activity: Activity, private val root: LinearLayout) {
    private val prefs = Prefs(activity)
    private val br = Locale("pt", "BR")
    private val monthFmt = DateTimeFormatter.ofPattern("MMMM 'de' yyyy", br)
    private var month = YearMonth.now()
    private lateinit var cardBox: FrameLayout
    private lateinit var monthLabel: TextView

    private var built = false

    /** Monta a aba na primeira vez e redesenha nas seguintes. */
    fun show() {
        if (!built) build()
        render()
    }

    private fun build() {
        built = true
        root.addView(TextView(activity).apply {
            setText(R.string.tab_month)
            textSize = 24f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(activity.getColor(R.color.text))
            setPadding(dp(4), 0, 0, 0)
        })

        // ‹ mês ›
        val nav = LinearLayout(activity).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(12), 0, dp(10))
        }
        nav.addView(navButton("‹") { month = month.minusMonths(1); render() })
        monthLabel = TextView(activity).apply {
            gravity = Gravity.CENTER
            textSize = 18f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(activity.getColor(R.color.text))
        }
        nav.addView(monthLabel, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        nav.addView(navButton("›") { month = month.plusMonths(1); render() })
        root.addView(nav)

        cardBox = FrameLayout(activity)
        root.addView(cardBox)

        root.addView(TextView(activity).apply {
            setText(R.string.month_hint)
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(activity.getColor(R.color.muted))
            setPadding(0, dp(14), 0, dp(14))
        })

        root.addView(Button(activity, null, 0, R.style.BigButton).apply {
            setText(R.string.month_share)
            setBackgroundResource(R.drawable.pill_solid)
            setTextColor(activity.getColor(R.color.on_accent))
            textSize = 17f
            setOnClickListener { share() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)))
    }

    fun render() {
        if (!built) return
        monthLabel.text = month.format(monthFmt).replaceFirstChar { it.titlecase(br) }
        cardBox.removeAllViews()
        cardBox.addView(buildCard(forShare = false))
    }

    /** O cartão do mês. Na versão para compartilhar ganha título e rodapé, e não é clicável. */
    private fun buildCard(forShare: Boolean): View {
        val sched = prefs.schedule()
        val today = LocalDate.now()
        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(14), dp(12), dp(16))
            background = GradientDrawable().apply {
                cornerRadius = dp(22).toFloat()
                setColor(activity.getColor(R.color.surface))
            }
        }

        if (forShare) {
            card.addView(TextView(activity).apply {
                text = "${activity.getString(R.string.month_title)} · 12x36"
                textSize = 14f
                setTextColor(activity.getColor(R.color.accent))
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setPadding(dp(8), 0, 0, 0)
            })
            card.addView(TextView(activity).apply {
                text = month.format(monthFmt).replaceFirstChar { it.titlecase(br) }
                textSize = 24f
                setTextColor(activity.getColor(R.color.text))
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setPadding(dp(8), dp(2), 0, dp(10))
            })
        }

        // Dias da semana
        val week = LinearLayout(activity)
        listOf("dom", "seg", "ter", "qua", "qui", "sex", "sáb").forEach {
            week.addView(TextView(activity).apply {
                text = it; gravity = Gravity.CENTER; textSize = 12f
                setTextColor(activity.getColor(R.color.muted))
                setPadding(0, 0, 0, dp(8))
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        card.addView(week)

        // Grade
        val first = month.atDay(1)
        val lead = first.dayOfWeek.value % 7
        var day = first.minusDays(lead.toLong())
        val weeks = (lead + month.lengthOfMonth() + 6) / 7
        repeat(weeks) {
            val row = LinearLayout(activity)
            repeat(7) {
                row.addView(cell(day, sched, today, forShare), LinearLayout.LayoutParams(0, dp(58), 1f))
                day = day.plusDays(1)
            }
            card.addView(row)
        }

        // Legenda + resumo
        val legend = LinearLayout(activity).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, dp(4))
        }
        listOf(
            R.color.accent to R.string.legend_shift,
            R.color.ft to R.string.legend_ft,
            R.color.skipped to R.string.legend_skipped,
        ).forEach { (c, label) ->
            legend.addView(View(activity).apply {
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(activity.getColor(c)) }
            }, LinearLayout.LayoutParams(dp(10), dp(10)).apply { marginEnd = dp(6) })
            legend.addView(TextView(activity).apply {
                setText(label); textSize = 12f; setTextColor(activity.getColor(R.color.muted))
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(14) })
        }
        card.addView(legend)

        val shifts = sched.shiftsInMonth(month)
        card.addView(TextView(activity).apply {
            text = activity.getString(
                R.string.month_summary,
                shifts.count { !it.extra && !it.skipped },
                shifts.count { it.extra && !it.skipped },
                shifts.count { it.skipped },
            )
            gravity = Gravity.CENTER
            textSize = 14f
            setTextColor(activity.getColor(R.color.text))
            setPadding(0, dp(6), 0, 0)
        })

        if (forShare) {
            card.addView(TextView(activity).apply {
                setText(R.string.month_footer)
                gravity = Gravity.CENTER
                textSize = 11f
                setTextColor(activity.getColor(R.color.faint))
                setPadding(0, dp(10), 0, 0)
            })
        }
        return card
    }

    private fun cell(date: LocalDate, sched: ShiftSchedule, today: LocalDate, forShare: Boolean): View {
        val box = FrameLayout(activity)
        if (YearMonth.from(date) != month) return box

        val work = sched.isWorkDay(date)
        val ft = !work && date in sched.extra
        val skipped = (work || ft) && date in sched.skipped
        val bg: Int
        val fg: Int
        val label: String
        when {
            skipped -> { bg = R.color.skipped_soft; fg = R.color.skipped; label = activity.getString(R.string.label_skipped) }
            ft -> { bg = R.color.ft; fg = R.color.on_ft; label = activity.getString(R.string.label_ft) }
            work -> { bg = R.color.accent; fg = R.color.on_accent; label = activity.getString(R.string.label_shift) }
            else -> { bg = R.color.surface2; fg = R.color.muted; label = "" }
        }

        val inner = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(activity.getColor(bg))
                if (date == today && !forShare) setStroke(dp(2), activity.getColor(R.color.text))
            }
        }
        inner.addView(TextView(activity).apply {
            text = date.dayOfMonth.toString()
            textSize = 17f
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(activity.getColor(if (!work && !ft) R.color.text else fg))
        })
        if (label.isNotEmpty()) {
            inner.addView(TextView(activity).apply {
                text = label
                textSize = 9f
                gravity = Gravity.CENTER
                setTextColor(activity.getColor(fg))
            })
        }
        box.addView(inner, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
            setMargins(dp(3), dp(3), dp(3), dp(3))
        })
        if (!forShare) {
            box.setOnClickListener { DayActions.show(activity, date) { render() } }
        }
        return box
    }

    /** Desenha o cartão (versão para compartilhar) numa imagem e abre o "Compartilhar" do Android. */
    private fun share() {
        runCatching {
            val width = activity.resources.displayMetrics.widthPixels
            val pad = dp(20)
            val frame = FrameLayout(activity).apply {
                setPadding(pad, pad, pad, pad)
                setBackgroundColor(activity.getColor(R.color.bg))
                addView(buildCard(forShare = true))
            }
            frame.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            )
            frame.layout(0, 0, frame.measuredWidth, frame.measuredHeight)
            val bmp = Bitmap.createBitmap(frame.measuredWidth, frame.measuredHeight, Bitmap.Config.ARGB_8888)
            frame.draw(Canvas(bmp))

            val dir = File(activity.cacheDir, "compartilhar").apply { mkdirs() }
            val file = File(dir, "escala-${month}.png")
            file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.arquivos", file)

            val send = Intent(Intent.ACTION_SEND)
                .setType("image/png")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_TEXT, "Minha escala de " + month.format(monthFmt))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            send.clipData = ClipData.newRawUri("escala", uri)
            activity.startActivity(Intent.createChooser(send, activity.getString(R.string.month_share_chooser)))
        }.onFailure {
            Toast.makeText(activity, activity.getString(R.string.backup_error, it.message ?: ""), Toast.LENGTH_LONG).show()
        }
    }

    private fun navButton(label: String, onClick: () -> Unit) = TextView(activity).apply {
        text = label
        textSize = 28f
        gravity = Gravity.CENTER
        setTextColor(activity.getColor(R.color.accent))
        setPadding(dp(18), 0, dp(18), dp(4))
        isClickable = true
        setOnClickListener { onClick() }
    }

    private fun dp(v: Int) = (v * activity.resources.displayMetrics.density).toInt()
}
