package com.example.sleepsounds

import android.app.*
import android.content.Intent
import android.media.MediaPlayer
import android.os.Binder
import android.os.Build
import android.os.CountDownTimer
import android.os.IBinder
import androidx.core.app.NotificationCompat

class SoundService : Service() {

    // ── Binder ───────────────────────────────────────────────
    inner class SoundBinder : Binder() {
        fun getService(): SoundService = this@SoundService
    }

    private val binder = SoundBinder()

    // ── State ────────────────────────────────────────────────
    private var mediaPlayer: MediaPlayer? = null
    private var sleepTimer: CountDownTimer? = null
    private var activeTimerMinutes: Int? = null

    var onTimerTick: ((String) -> Unit)? = null
    var onTimerFinish: (() -> Unit)? = null

    companion object {
        const val CHANNEL_ID = "sleep_sounds_channel"
        const val NOTIF_ID = 1
        const val ACTION_STOP = "ACTION_STOP"
    }

    // ── Lifecycle ────────────────────────────────────────────
    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onBind(intent: Intent): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSound()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        sleepTimer?.cancel()
        mediaPlayer?.release()
        mediaPlayer = null
        super.onDestroy()
    }

    // ── Public API ───────────────────────────────────────────
    fun playSound(soundResId: Int, soundName: String) {
        try {
            mediaPlayer?.release()
            mediaPlayer = null

            mediaPlayer = MediaPlayer()

            val afd = resources.openRawResourceFd(soundResId)
            mediaPlayer?.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()

            mediaPlayer?.prepare()
            mediaPlayer?.isLooping = true
            mediaPlayer?.start()

            startForegroundWithNotification(soundName)

        } catch (e: Exception) {
            android.util.Log.e("SoundService", "Playback crash", e)
        }
    }


    fun stopSound() {
        mediaPlayer?.pause()
        mediaPlayer?.seekTo(0)

        sleepTimer?.cancel()
        activeTimerMinutes = null

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    fun startSleepTimer(minutes: Int) {

        if (activeTimerMinutes == minutes) {
            sleepTimer?.cancel()
            activeTimerMinutes = null
            onTimerTick?.invoke("")
            return
        }

        sleepTimer?.cancel()
        activeTimerMinutes = minutes

        sleepTimer = object : CountDownTimer(minutes * 60 * 1000L, 1000) {

            override fun onTick(millisUntilFinished: Long) {
                val mins = (millisUntilFinished / 1000) / 60
                val secs = (millisUntilFinished / 1000) % 60
                onTimerTick?.invoke(String.format("%02d:%02d", mins, secs))
            }

            override fun onFinish() {
                fadeOutAndStop()
                onTimerTick?.invoke("")
                onTimerFinish?.invoke()
                activeTimerMinutes = null
            }
        }

        sleepTimer?.start()
    }

    // ── Fade out ─────────────────────────────────────────────
    private fun fadeOutAndStop() {
        val player = mediaPlayer ?: return

        Thread {
            for (i in 10 downTo 0) {
                player.setVolume(i / 10f, i / 10f)
                Thread.sleep(120)
            }
            player.pause()
            player.seekTo(0)

            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }.start()
    }

    // ── Notification ─────────────────────────────────────────
    private fun startForegroundWithNotification(soundName: String) {

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, SoundService::class.java).apply {
                action = ACTION_STOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Sleep Sounds")
            .setContentText("Playing: $soundName")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(openAppIntent)
            .addAction(R.mipmap.ic_launcher, "Stop", stopIntent)
            .setSilent(true)
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        startForeground(NOTIF_ID, notification)
    }

    // ── Channel ──────────────────────────────────────────────
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {

            val channel = NotificationChannel(
                CHANNEL_ID,
                "Sleep Sounds Playback",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows active sound playback"
                setShowBadge(false)
            }

            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }
    }
}