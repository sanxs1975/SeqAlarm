package com.sanx.seqalarm.alarm

import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.sanx.seqalarm.R
import com.sanx.seqalarm.SeqAlarmApp
import com.sanx.seqalarm.domain.DurationFormatter
import com.sanx.seqalarm.ui.AlarmAlertActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class AlarmRingingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var rampJob: Job? = null
    private var timeoutJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopAlarmAndSelf()
            return START_NOT_STICKY
        }

        if (intent?.getBooleanExtra(AlarmScheduler.EXTRA_IS_ANTI_FORGET, false) == true) {
            startAntiForgetAlert(intent)
            return START_NOT_STICKY
        }

        val planName = intent?.getStringExtra(AlarmScheduler.EXTRA_PLAN_NAME).orEmpty().ifBlank { "时序闹钟" }
        val stepIndex = intent?.getIntExtra(AlarmScheduler.EXTRA_STEP_INDEX, 0) ?: 0
        val totalSteps = intent?.getIntExtra(AlarmScheduler.EXTRA_TOTAL_STEPS, 1) ?: 1
        val stepMinutes = intent?.getIntExtra(AlarmScheduler.EXTRA_STEP_DURATION_MINUTES, 30) ?: 30
        val stepLabel = intent?.getStringExtra(AlarmScheduler.EXTRA_STEP_LABEL).orEmpty()
        val nextPreview = intent?.getStringExtra(AlarmScheduler.EXTRA_NEXT_PREVIEW).orEmpty()
        val actionNote = intent?.getStringExtra(AlarmScheduler.EXTRA_ACTION_NOTE).orEmpty()
        val nextActionNote = intent?.getStringExtra(AlarmScheduler.EXTRA_NEXT_ACTION_NOTE).orEmpty()
        val dismissMode = intent?.getStringExtra(AlarmScheduler.EXTRA_DISMISS_MODE).orEmpty()
        val ringStartedMs = intent?.getLongExtra(AlarmScheduler.EXTRA_RING_STARTED_MS, 0L)
            ?.takeIf { it > 0L } ?: System.currentTimeMillis()
        val isTest = intent?.getBooleanExtra(AlarmScheduler.EXTRA_IS_TEST, false) ?: false

        acquireWakeLock()

        val alertIntent = Intent(this, AlarmAlertActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(AlarmScheduler.EXTRA_PLAN_NAME, planName)
            putExtra(AlarmScheduler.EXTRA_STEP_INDEX, stepIndex)
            putExtra(AlarmScheduler.EXTRA_TOTAL_STEPS, totalSteps)
            putExtra(AlarmScheduler.EXTRA_STEP_DURATION_MINUTES, stepMinutes)
            putExtra(AlarmScheduler.EXTRA_STEP_LABEL, stepLabel)
            putExtra(AlarmScheduler.EXTRA_NEXT_PREVIEW, nextPreview)
            putExtra(AlarmScheduler.EXTRA_ACTION_NOTE, actionNote)
            putExtra(AlarmScheduler.EXTRA_NEXT_ACTION_NOTE, nextActionNote)
            putExtra(AlarmScheduler.EXTRA_DISMISS_MODE, dismissMode)
            putExtra(AlarmScheduler.EXTRA_RING_STARTED_MS, ringStartedMs)
            putExtra(AlarmScheduler.EXTRA_IS_TEST, isTest)
        }

        val fullScreenPi = PendingIntent.getActivity(
            this,
            201,
            alertIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val ackPi = TimerActionReceiver.actionPendingIntent(
            this,
            if (isTest) TimerActionReceiver.ACTION_STOP_TEST else TimerActionReceiver.ACTION_ACKNOWLEDGE,
            reqCode = 202
        )

        val durationText = DurationFormatter.formatMinutes(stepMinutes)
        val stepTitle = if (stepLabel.isNotBlank()) {
            "第 ${stepIndex + 1}/$totalSteps 段 · $stepLabel"
        } else {
            "第 ${stepIndex + 1}/$totalSteps 段"
        }

        val notificationBuilder = NotificationCompat.Builder(this, NotificationChannels.CHANNEL_ALARM)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("$planName · 到点提醒")
            .setContentText("$stepTitle（$durationText）已结束")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullScreenPi, true)
            .setContentIntent(fullScreenPi)
            .addAction(0, "知道了", ackPi)

        if (!isTest) {
            val snoozePi = TimerActionReceiver.actionPendingIntent(
                this,
                TimerActionReceiver.ACTION_SNOOZE_5M,
                reqCode = 203
            )
            notificationBuilder.addAction(0, "延后 5 分钟", snoozePi)
        }

        val notification = notificationBuilder.build()

        startForeground(
            NotificationChannels.NOTIF_ID_ALARM,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        )

        // Launch full-screen activity directly for Xiaomi/Huawei lockscreen reliability
        runCatching { startActivity(alertIntent) }

        timeoutJob?.cancel()
        timeoutJob = serviceScope.launch {
            val settings = (application as SeqAlarmApp).repository.getSettingsSnapshot()
            startAudio(
                ringtoneUri = settings.ringtoneUri,
                targetVolume = (settings.volumePercent.coerceIn(20, 100) / 100f),
                rampUp = settings.rampUpVolume
            )
            if (settings.vibrateEnabled) {
                startVibration()
            }
            val maxRingingMs = settings.maxRingingMinutes.coerceIn(1, 30) * 60_000L
            delay(maxRingingMs)
            // Timeout fallback: silence audio/vibration while keeping the notification for user confirmation
            stopAudio()
            stopVibration()
            wakeLock?.let { if (it.isHeld) runCatching { it.release() } }
            wakeLock = null
        }

        return START_NOT_STICKY
    }

    private fun startAntiForgetAlert(intent: Intent) {
        val title = intent.getStringExtra(AlarmScheduler.EXTRA_ANTI_FORGET_TITLE)
            .orEmpty()
            .ifBlank { "别忘了继续计时" }
        val text = intent.getStringExtra(AlarmScheduler.EXTRA_ANTI_FORGET_TEXT).orEmpty()

        acquireWakeLock()
        wakeScreenBriefly()

        val openIntent = TimerActionReceiver.mainActivityPendingIntent(this, silenceAntiForget = true)
        val continueIntent = TimerActionReceiver.actionPendingIntent(
            this,
            TimerActionReceiver.ACTION_CONTINUE_NEXT,
            reqCode = 301
        )
        val silenceIntent = TimerActionReceiver.actionPendingIntent(
            this,
            TimerActionReceiver.ACTION_SILENCE_ANTI_FORGET,
            reqCode = 303
        )
        val cancelIntent = TimerActionReceiver.actionPendingIntent(
            this,
            TimerActionReceiver.ACTION_CANCEL_RUN,
            reqCode = 302
        )

        val notification = NotificationCompat.Builder(this, NotificationChannels.CHANNEL_ALARM)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(openIntent)
            .addAction(0, "继续下一段", continueIntent)
            .addAction(0, "停止响铃", silenceIntent)
            .addAction(0, "取消本轮", cancelIntent)
            .build()

        startForeground(
            NotificationChannels.NOTIF_ID_ANTI_FORGET,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        )

        timeoutJob?.cancel()
        timeoutJob = serviceScope.launch {
            val settings = (application as SeqAlarmApp).repository.getSettingsSnapshot()
            startAudio(
                ringtoneUri = settings.ringtoneUri,
                targetVolume = (settings.volumePercent.coerceIn(20, 100) / 100f),
                rampUp = settings.rampUpVolume
            )
            if (settings.vibrateEnabled) {
                startVibration()
            }
            delay(60_000L)

            stopAudio()
            stopVibration()
            wakeLock?.let { if (it.isHeld) runCatching { it.release() } }
            wakeLock = null

            val followUpNotification = NotificationCompat.Builder(
                this@AlarmRingingService,
                NotificationChannels.CHANNEL_ANTI_FORGET
            )
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title)
                .setContentText(text)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setSilent(true)
                .setOngoing(false)
                .setAutoCancel(true)
                .setContentIntent(openIntent)
                .addAction(0, "继续下一段", continueIntent)
                .addAction(0, "取消本轮", cancelIntent)
                .build()

            stopForeground(STOP_FOREGROUND_REMOVE)
            runCatching {
                getSystemService(NotificationManager::class.java)
                    ?.notify(NotificationChannels.NOTIF_ID_ANTI_FORGET, followUpNotification)
            }
            stopSelf()
        }
    }

    @Suppress("DEPRECATION")
    private fun wakeScreenBriefly() {
        runCatching {
            val pm = getSystemService(PowerManager::class.java) ?: return
            if (!pm.isInteractive) {
                val screenLock = pm.newWakeLock(
                    PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                    "seqalarm:antiforget_screen"
                )
                screenLock.setReferenceCounted(false)
                screenLock.acquire(5_000L)
            }
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(PowerManager::class.java) ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "seqalarm:ringing").apply {
            setReferenceCounted(false)
            acquire(10 * 60 * 1000L)
        }
    }

    private fun startAudio(ringtoneUri: String?, targetVolume: Float, rampUp: Boolean) {
        stopAudio()
        val candidateUris = buildList {
            if (!ringtoneUri.isNullOrBlank()) {
                add(Uri.parse(ringtoneUri))
            }
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)?.let { add(it) }
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)?.let { add(it) }
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)?.let { add(it) }
        }

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        for (uri in candidateUris) {
            val player = MediaPlayer()
            val prepared = runCatching {
                player.setAudioAttributes(attrs)
                player.setDataSource(this, uri)
                player.isLooping = true
                player.prepare()
                val startVol = if (rampUp) (targetVolume * 0.15f) else targetVolume
                player.setVolume(startVol, startVol)
                player.start()
                true
            }.getOrElse {
                runCatching { player.release() }
                false
            }
            if (prepared) {
                mediaPlayer = player
                if (rampUp) {
                    rampJob = serviceScope.launch {
                        val steps = 20
                        val startVol = targetVolume * 0.15f
                        for (i in 1..steps) {
                            delay(250L)
                            val vol = startVol + (targetVolume - startVol) * (i.toFloat() / steps)
                            runCatching { mediaPlayer?.setVolume(vol, vol) }
                        }
                    }
                }
                break
            }
        }
    }

    private fun startVibration() {
        val vibratorManager = getSystemService(VibratorManager::class.java) ?: return
        val vibrator = vibratorManager.defaultVibrator
        if (!vibrator.hasVibrator()) return

        val pattern = longArrayOf(0, 600, 260, 600, 260, 900, 500)
        val effect = VibrationEffect.createWaveform(pattern, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attrs = VibrationAttributes.Builder()
                .setUsage(VibrationAttributes.USAGE_ALARM)
                .build()
            vibrator.vibrate(effect, attrs)
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect)
        }
    }

    private fun stopAudio() {
        rampJob?.cancel()
        rampJob = null
        mediaPlayer?.let { player ->
            runCatching {
                if (player.isPlaying) player.stop()
                player.release()
            }
        }
        mediaPlayer = null
    }

    private fun stopVibration() {
        val vibratorManager = getSystemService(VibratorManager::class.java) ?: return
        runCatching { vibratorManager.defaultVibrator.cancel() }
    }

    private fun stopAlarmAndSelf() {
        timeoutJob?.cancel()
        timeoutJob = null
        stopAudio()
        stopVibration()
        wakeLock?.let { if (it.isHeld) runCatching { it.release() } }
        wakeLock = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        timeoutJob?.cancel()
        timeoutJob = null
        stopAudio()
        stopVibration()
        wakeLock?.let { if (it.isHeld) runCatching { it.release() } }
        wakeLock = null
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.sanx.seqalarm.ACTION_STOP_RINGING"
    }
}
