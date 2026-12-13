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

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISMISS -> { finishRinging(); return START_NOT_STICKY }
            ACTION_SNOOZE -> {
                AlarmScheduler.snooze(this, Prefs(this).snoozeMinutes)
                finishRinging(); return START_NOT_STICKY
            }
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
        handler.removeCallbacksAndMessages(null)
        player?.run { try { stop() } catch (_: Exception) {}; release() }
        player = null
        vibrator?.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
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

        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(getString(R.string.ringing_title))
            .setContentText(getString(R.string.ringing_text))
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setFullScreenIntent(screen, true)
            .setContentIntent(screen)
            .addAction(Notification.Action.Builder(null, getString(R.string.snooze), snooze).build())
            .addAction(Notification.Action.Builder(null, getString(R.string.dismiss), dismiss).build())
            .build()
    }

    companion object {
        const val ACTION_SNOOZE = "com.escala.despertador.SNOOZE"
        const val ACTION_DISMISS = "com.escala.despertador.DISMISS"
        const val ACTION_CLOSE_SCREEN = "com.escala.despertador.CLOSE_SCREEN"
        private const val CHANNEL = "alarme"
        private const val NOTIF_ID = 42
        private const val MAX_RING_MS = 10 * 60_000L

        fun start(context: Context) {
            context.startForegroundService(Intent(context, AlarmService::class.java))
        }

        fun send(context: Context, action: String) {
            context.startService(Intent(context, AlarmService::class.java).setAction(action))
        }
    }
}
