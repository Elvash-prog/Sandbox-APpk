package com.escala.despertador

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Toca o som/vibração e mantém a notificação de tela cheia enquanto o alarme está tocando. */
class AlarmService : Service() {
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())
    private var mode = Mode.NORMAL
    private var savedAlarmVolume = -1

    /** NORMAL = alarme/soneca; REINFORCE = reforço ("Já levantou?"); TEST = botão Testar. */
    enum class Mode { NORMAL, REINFORCE, TEST }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISMISS -> {
                // Reforço: depois de desligar, toca de novo em X min se não confirmar que acordou.
                val minutes = Prefs(this).reinforceMinutes
                if (mode == Mode.NORMAL && minutes > 0) {
                    AlarmScheduler.scheduleCheck(this, minutes)
                    Notifications.showCheck(this, Notifications.checkTimeFrom(minutes))
                }
                finishRinging(); return START_NOT_STICKY
            }
            ACTION_SCREEN_SHOWN -> {
                // A tela do alarme já está aberta: troca a notificação por uma discreta,
                // para não ficar o aviso flutuante por cima dos botões.
                if (player == null) { stopSelf(); return START_NOT_STICKY }
                getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotification(quiet = true))
                return START_NOT_STICKY
            }
            ACTION_SNOOZE -> {
                AlarmScheduler.snooze(this, Prefs(this).snoozeMinutes)
                finishRinging(); return START_NOT_STICKY
            }
        }
        if (player == null) {
            mode = runCatching { Mode.valueOf(intent?.getStringExtra(EXTRA_MODE) ?: "") }.getOrDefault(Mode.NORMAL)
            current = mode
        }
        startForegroundCompat()
        if (player == null) startRinging()
        return START_NOT_STICKY
    }

    private fun startForegroundCompat() {
        val n = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    private fun startRinging() {
        val prefs = Prefs(this)
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "despertador:tocando")
            .apply { acquire(MAX_RING_MS + 60_000) }

        player = createPlayer(prefs.ringtone)
            ?: createPlayer(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
            ?: createPlayer(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))

        // Sobe o volume de alarme do celular enquanto toca (e devolve como estava depois).
        val pct = prefs.alarmVolume
        if (pct > 0) {
            runCatching {
                val am = getSystemService(AudioManager::class.java)
                val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
                val target = ((max * pct + 99) / 100).coerceIn(1, max)
                val now = am.getStreamVolume(AudioManager.STREAM_ALARM)
                if (now < target) {
                    savedAlarmVolume = now
                    am.setStreamVolume(AudioManager.STREAM_ALARM, target, 0)
                }
            }
        }

        // Volume crescente: começa em ~25% (-12 dB) e chega ao máximo em RAMP_MS,
        // subindo por igual ao ouvido (linear em decibéis).
        if (prefs.rampVolume && mode != Mode.REINFORCE) {
            val startAt = System.currentTimeMillis()
            fun gain(f: Float) = Math.pow(10.0, (RAMP_START_DB * (1f - f)) / 20.0).toFloat()
            player?.setVolume(gain(0f), gain(0f))
            handler.post(object : Runnable {
                override fun run() {
                    val p = player ?: return
                    val f = ((System.currentTimeMillis() - startAt).toFloat() / RAMP_MS).coerceIn(0f, 1f)
                    val v = gain(f)
                    runCatching { p.setVolume(v, v) }
                    if (f < 1f) handler.postDelayed(this, 250)
                }
            })
        }

        if (prefs.vibrate) {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java).defaultVibrator
            } else {
                @Suppress("DEPRECATION") getSystemService(Vibrator::class.java)
            }
            val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
            @Suppress("DEPRECATION")
            vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 800, 600), 0), attrs)
        }

        // Se ninguém mexer, para sozinho e cai na soneca.
        handler.postDelayed({
            AlarmScheduler.snooze(this, Prefs(this).snoozeMinutes)
            finishRinging()
        }, MAX_RING_MS)
    }

    private fun createPlayer(uri: android.net.Uri?): MediaPlayer? {
        if (uri == null) return null
        return try {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                setDataSource(this@AlarmService, uri)
                isLooping = true
                prepare()
                start()
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun finishRinging() {
        handler.removeCallbacksAndMessages(null)
        sendBroadcast(Intent(ACTION_CLOSE_SCREEN).setPackage(packageName))
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        current = null
        handler.removeCallbacksAndMessages(null)
        player?.run { try { stop() } catch (_: Exception) {}; release() }
        player = null
        vibrator?.cancel()
        if (savedAlarmVolume >= 0) {
            runCatching {
                getSystemService(AudioManager::class.java)
                    .setStreamVolume(AudioManager.STREAM_ALARM, savedAlarmVolume, 0)
            }
            savedAlarmVolume = -1
        }
        wakeLock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    private fun buildNotification(quiet: Boolean = false): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (quiet && nm.getNotificationChannel(CHANNEL_QUIET) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_QUIET, getString(R.string.channel_quiet_name), NotificationManager.IMPORTANCE_LOW).apply {
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
            )
        }
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, getString(R.string.channel_name), NotificationManager.IMPORTANCE_HIGH).apply {
                    setSound(null, null) // o som é tocado pelo próprio serviço
                    enableVibration(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
            )
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val screen = PendingIntent.getActivity(
            this, 10,
            Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            flags,
        )
        val snooze = PendingIntent.getService(this, 11, Intent(this, AlarmService::class.java).setAction(ACTION_SNOOZE), flags)
        val dismiss = PendingIntent.getService(this, 12, Intent(this, AlarmService::class.java).setAction(ACTION_DISMISS), flags)

        return Notification.Builder(this, if (quiet) CHANNEL_QUIET else CHANNEL)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(getString(R.string.ringing_title))
            .setContentText(getString(R.string.ringing_text))
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .apply { if (!quiet) setFullScreenIntent(screen, true) }
            .setContentIntent(screen)
            .addAction(Notification.Action.Builder(null, getString(R.string.snooze), snooze).build())
            .addAction(Notification.Action.Builder(null, getString(R.string.dismiss), dismiss).build())
            .build()
    }

    companion object {
        const val ACTION_SNOOZE = "com.escala.despertador.SNOOZE"
        const val ACTION_DISMISS = "com.escala.despertador.DISMISS"
        const val ACTION_CLOSE_SCREEN = "com.escala.despertador.CLOSE_SCREEN"
        const val ACTION_SCREEN_SHOWN = "com.escala.despertador.SCREEN_SHOWN"
        private const val CHANNEL = "alarme"
        private const val CHANNEL_QUIET = "alarme_tela"
        private const val NOTIF_ID = 42
        private const val MAX_RING_MS = 10 * 60_000L
        private const val RAMP_MS = 20_000L
        private const val RAMP_START_DB = -12f
        private const val EXTRA_MODE = "mode"

        /** Modo do alarme tocando agora (para a tela mostrar "Já levantou?"), ou null. */
        @Volatile var current: Mode? = null

        fun start(context: Context, mode: Mode = Mode.NORMAL) {
            context.startForegroundService(
                Intent(context, AlarmService::class.java).putExtra(EXTRA_MODE, mode.name),
            )
        }

        fun send(context: Context, action: String) {
            context.startService(Intent(context, AlarmService::class.java).setAction(action))
        }
    }
}
