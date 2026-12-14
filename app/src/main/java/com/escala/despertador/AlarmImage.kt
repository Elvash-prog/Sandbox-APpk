package com.escala.despertador

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.io.File

/** Imagem ou GIF escolhido para a tela do alarme (copiado para dentro do app). */
object AlarmImage {
    private const val MAX_BYTES = 40L * 1024 * 1024

    fun file(context: Context) = File(context.filesDir, "alarm_image")

    fun exists(context: Context) = file(context).let { it.exists() && it.length() > 0 }

    fun remove(context: Context) {
        file(context).delete()
    }

    /** Copia a imagem escolhida. Lança exceção se for grande demais ou não abrir como imagem. */
    fun save(context: Context, uri: Uri) {
        val tmp = File(context.filesDir, "alarm_image.tmp")
        context.contentResolver.openInputStream(uri)!!.use { input ->
            tmp.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > MAX_BYTES) { tmp.delete(); throw IllegalArgumentException("arquivo maior que 40 MB") }
                    out.write(buf, 0, n)
                }
            }
        }
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(tmp.path, opts)
        if (opts.outWidth <= 0) { tmp.delete(); throw IllegalArgumentException("não é uma imagem") }
        tmp.renameTo(file(context))
    }

    /** Abre a imagem fora da tela principal; GIF animado já começa tocando (Android 9+). */
    fun load(context: Context, maxSide: Int, done: (Drawable?) -> Unit) {
        val f = file(context)
        val main = Handler(Looper.getMainLooper())
        Thread {
            val d = runCatching { decode(context, f, maxSide) }.getOrNull()
            main.post {
                if (d is AnimatedImageDrawable) d.start()
                done(d)
            }
        }.start()
    }

    private fun decode(context: Context, f: File, maxSide: Int): Drawable? {
        if (!f.exists()) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return ImageDecoder.decodeDrawable(ImageDecoder.createSource(f)) { decoder, info, _ ->
                val big = maxOf(info.size.width, info.size.height)
                var sample = 1
                while (big / (sample * 2) >= maxSide) sample *= 2
                if (sample > 1) decoder.setTargetSampleSize(sample)
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val bmp = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        return BitmapDrawable(context.resources, bmp)
    }
}
