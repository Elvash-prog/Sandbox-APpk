package com.escala.despertador

import android.app.Activity
import android.content.Context
import android.util.TypedValue

/** Temas de cores. Cada um é uma paleta (Palette.* em themes.xml) aplicada por cima do tema base. */
object Themes {
    const val DEFAULT = "ambar"

    class Theme(val key: String, val name: String, val style: Int, val preview: IntArray)

    val all = listOf(
        Theme("ambar", "Âmbar", R.style.Palette_Ambar, intArrayOf(0xFF0D1117.toInt(), 0xFFFFB547.toInt())),
        Theme("oceano", "Oceano", R.style.Palette_Oceano, intArrayOf(0xFF0B1220.toInt(), 0xFF5EC8FF.toInt())),
        Theme("esmeralda", "Esmeralda", R.style.Palette_Esmeralda, intArrayOf(0xFF0B1311.toInt(), 0xFF4ADE80.toInt())),
        Theme("rosa", "Rosa", R.style.Palette_Rosa, intArrayOf(0xFF120D12.toInt(), 0xFFFB7AB8.toInt())),
        Theme("preto", "Preto total (AMOLED)", R.style.Palette_Preto, intArrayOf(0xFF000000.toInt(), 0xFFFFB547.toInt())),
        Theme("claro", "Claro", R.style.Palette_Claro, intArrayOf(0xFFF4F5F9.toInt(), 0xFFE8870E.toInt())),
    )

    fun current(context: Context): Theme = all.firstOrNull { it.key == Prefs(context).theme } ?: all[0]

    /** Chamar antes de super.onCreate / setContentView. */
    fun apply(activity: Activity) {
        activity.theme.applyStyle(current(activity).style, true)
    }
}

private val colorToAttr = mapOf(
    R.color.bg to R.attr.c_bg,
    R.color.surface to R.attr.c_surface,
    R.color.surface2 to R.attr.c_surface2,
    R.color.divider to R.attr.c_divider,
    R.color.text to R.attr.c_text,
    R.color.muted to R.attr.c_muted,
    R.color.faint to R.attr.c_faint,
    R.color.accent to R.attr.c_accent,
    R.color.accent2 to R.attr.c_accent2,
    R.color.accent_soft to R.attr.c_accent_soft,
    R.color.on_accent to R.attr.c_on_accent,
    R.color.on_accent_muted to R.attr.c_on_accent_muted,
    R.color.ft to R.attr.c_ft,
    R.color.ft_soft to R.attr.c_ft_soft,
    R.color.on_ft to R.attr.c_on_ft,
    R.color.skipped to R.attr.c_skipped,
    R.color.skipped_soft to R.attr.c_skipped_soft,
    R.color.card to R.attr.c_card,
)

/** Cor do tema atual. Recebe o nome da cor (R.color.x) e devolve a da paleta escolhida. */
fun Context.pc(colorRes: Int): Int {
    val attr = colorToAttr[colorRes] ?: return getColor(colorRes)
    val tv = TypedValue()
    return if (theme.resolveAttribute(attr, tv, true)) tv.data else getColor(colorRes)
}
