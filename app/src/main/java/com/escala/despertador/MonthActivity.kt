package com.escala.despertador

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** O mês inteiro numa tela, com plantões/FTs coloridos e botão para compartilhar como imagem. */
class MonthActivity : Activity() {
    private lateinit var prefs: Prefs
    private val br = Locale("pt", "BR")
    private val monthFmt = DateTimeFormatter.ofPattern("MMMM 'de' yyyy", br)
    private var month = YearMonth.now()
    private lateinit var cardBox: FrameLayout
    private lateinit var monthLabel: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(28))
        }

        // Barra de cima: ← Minha escala
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_back)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            isClickable = true
            contentDescription = "Voltar"
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(dp(44), dp(44)))
        top.addView(TextView(this).apply {
            setText(R.string.month_title)
            textSize = 22f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(getColor(R.color.text))
            setPadding(dp(8), 0, 0, 0)
        })
        root.addView(top)

        // ‹ mês ›
        val nav = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(14), 0, dp(10))
        }
        nav.addView(navButton("‹") { month = month.minusMonths(1); render() })
        monthLabel = TextView(this).apply {
            gravity = Gravity.CENTER
            textSize = 18f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(getColor(R.color.text))
        }
        nav.addView(monthLabel, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        nav.addView(navButton("›") { month = month.plusMonths(1); render() })
        root.addView(nav)

        cardBox = FrameLayout(this)
        root.addView(cardBox)

        root.addView(TextView(this).apply {
            setText(R.string.month_hint)
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(getColor(R.color.muted))
            setPadding(0, dp(14), 0, dp(14))
        })

        root.addView(Button(this, null, 0, R.style.BigButton).apply {
            setText(R.string.month_share)
            setBackgroundResource(R.drawable.pill_solid)
            setTextColor(getColor(R.color.on_accent))
            textSize = 17f
            setOnClickListener { share() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)))

        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(root)
        })
        render()
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        monthLabel.text = month.format(monthFmt).replaceFirstChar { it.titlecase(br) }
        cardBox.removeAllViews()
        cardBox.addView(buildCard(forShare = false))
    }

    /** O cartão do mês. Na versão para compartilhar ganha título e rodapé, e não é clicável. */
    private fun buildCard(forShare: Boolean): View {
        val sched = prefs.schedule()
        val today = LocalDate.now()
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(14), dp(12), dp(16))
            background = GradientDrawable().apply {
                cornerRadius = dp(22).toFloat()
                setColor(getColor(R.color.surface))
            }
        }

        if (forShare) {
            card.addView(TextView(this).apply {
                text = "${getString(R.string.month_title)} · 12x36"
                textSize = 14f
                setTextColor(getColor(R.color.accent))
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setPadding(dp(8), 0, 0, 0)
            })
            card.addView(TextView(this).apply {
                text = month.format(monthFmt).replaceFirstChar { it.titlecase(br) }
                textSize = 24f
                setTextColor(getColor(R.color.text))
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setPadding(dp(8), dp(2), 0, dp(10))
            })
        }

        // Dias da semana
        val week = LinearLayout(this)
        listOf("dom", "seg", "ter", "qua", "qui", "sex", "sáb").forEach {
            week.addView(TextView(this).apply {
                text = it; gravity = Gravity.CENTER; textSize = 12f
                setTextColor(getColor(R.color.muted))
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
            val row = LinearLayout(this)
            repeat(7) {
                row.addView(cell(day, sched, today, forShare), LinearLayout.LayoutParams(0, dp(58), 1f))
                day = day.plusDays(1)
            }
            card.addView(row)
        }

        // Legenda + resumo
        val legend = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, dp(4))
        }
        listOf(
            R.color.accent to R.string.legend_shift,
            R.color.ft to R.string.legend_ft,
            R.color.skipped to R.string.legend_skipped,
        ).forEach { (c, label) ->
            legend.addView(View(this).apply {
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(getColor(c)) }
            }, LinearLayout.LayoutParams(dp(10), dp(10)).apply { marginEnd = dp(6) })
            legend.addView(TextView(this).apply {
                setText(label); textSize = 12f; setTextColor(getColor(R.color.muted))
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(14) })
        }
        card.addView(legend)

        val shifts = sched.shiftsInMonth(month)
        card.addView(TextView(this).apply {
            text = getString(
                R.string.month_summary,
                shifts.count { !it.extra && !it.skipped },
                shifts.count { it.extra && !it.skipped },
                shifts.count { it.skipped },
            )
            gravity = Gravity.CENTER
            textSize = 14f
            setTextColor(getColor(R.color.text))
            setPadding(0, dp(6), 0, 0)
        })

        if (forShare) {
            card.addView(TextView(this).apply {
                setText(R.string.month_footer)
                gravity = Gravity.CENTER
                textSize = 11f
                setTextColor(getColor(R.color.faint))
                setPadding(0, dp(10), 0, 0)
            })
        }
        return card
    }

    private fun cell(date: LocalDate, sched: ShiftSchedule, today: LocalDate, forShare: Boolean): View {
        val box = FrameLayout(this)
        if (YearMonth.from(date) != month) return box

        val work = sched.isWorkDay(date)
        val ft = !work && date in sched.extra
        val skipped = (work || ft) && date in sched.skipped
        val bg: Int
        val fg: Int
        val label: String
        when {
            skipped -> { bg = R.color.skipped_soft; fg = R.color.skipped; label = getString(R.string.label_skipped) }
            ft -> { bg = R.color.ft; fg = R.color.on_ft; label = getString(R.string.label_ft) }
            work -> { bg = R.color.accent; fg = R.color.on_accent; label = getString(R.string.label_shift) }
            else -> { bg = R.color.surface2; fg = R.color.muted; label = "" }
        }

        val inner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(getColor(bg))
                if (date == today && !forShare) setStroke(dp(2), getColor(R.color.text))
            }
        }
        inner.addView(TextView(this).apply {
            text = date.dayOfMonth.toString()
            textSize = 17f
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(getColor(if (!work && !ft) R.color.text else fg))
        })
        if (label.isNotEmpty()) {
            inner.addView(TextView(this).apply {
                text = label
                textSize = 9f
                gravity = Gravity.CENTER
                setTextColor(getColor(fg))
            })
        }
        box.addView(inner, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
            setMargins(dp(3), dp(3), dp(3), dp(3))
        })
        if (!forShare) {
            box.setOnClickListener { DayActions.show(this, date) { render() } }
        }
        return box
    }

    /** Desenha o cartão (versão para compartilhar) numa imagem e abre o "Compartilhar" do Android. */
    private fun share() {
        runCatching {
            val width = resources.displayMetrics.widthPixels
            val pad = dp(20)
            val frame = FrameLayout(this).apply {
                setPadding(pad, pad, pad, pad)
                setBackgroundColor(getColor(R.color.bg))
                addView(buildCard(forShare = true))
            }
            frame.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            )
            frame.layout(0, 0, frame.measuredWidth, frame.measuredHeight)
            val bmp = Bitmap.createBitmap(frame.measuredWidth, frame.measuredHeight, Bitmap.Config.ARGB_8888)
            frame.draw(Canvas(bmp))

            val dir = File(cacheDir, "compartilhar").apply { mkdirs() }
            val file = File(dir, "escala-${month}.png")
            file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val uri = FileProvider.getUriForFile(this, "$packageName.arquivos", file)

            val send = Intent(Intent.ACTION_SEND)
                .setType("image/png")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_TEXT, "Minha escala de " + month.format(monthFmt))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            send.clipData = ClipData.newRawUri("escala", uri)
            startActivity(Intent.createChooser(send, getString(R.string.month_share_chooser)))
        }.onFailure {
            Toast.makeText(this, getString(R.string.backup_error, it.message ?: ""), Toast.LENGTH_LONG).show()
        }
    }

    private fun navButton(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 28f
        gravity = Gravity.CENTER
        setTextColor(getColor(R.color.accent))
        setPadding(dp(18), 0, dp(18), dp(4))
        isClickable = true
        setOnClickListener { onClick() }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
