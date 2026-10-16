package com.ironlog.app.rest

import android.app.ActivityManager
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import com.ironlog.app.IronLogApplication
import com.ironlog.app.R
import com.ironlog.app.core.Haptics
import com.ironlog.app.ui.theme.Ember
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Runs the rest countdown while the app is in the background and shows it as an
 * Android 16 Live Update: a promoted, ongoing notification whose status-bar chip
 * counts down on its own, with a progress bar that fills as the rest runs out.
 * Older Android versions get the same notification without the promotion.
 *
 * It is a foreground service so the countdown (and the buzz at the end) survives a
 * locked screen between sets. It stops itself as soon as there is no rest running.
 */
class RestTimerService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var started = false
    private var lastStartId = 0

    private val timer: RestTimer
        get() = (application as IronLogApplication).container.restTimer

    private val notifications by lazy { NotificationManagerCompat.from(this) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        when (intent?.action) {
            ACTION_ADD -> timer.adjust(ADD_SECONDS)
            ACTION_SKIP -> timer.skip()
            else -> {
                // Started with startForegroundService: must go foreground even if the
                // rest was skipped in the meantime, then the loop below stops us.
                val ok = runCatching {
                    ServiceCompat.startForeground(
                        this,
                        ONGOING_ID,
                        ongoingNotification(timer.state.value),
                        if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
                    )
                }.isSuccess
                if (!ok) {
                    stopSelf()
                    return START_NOT_STICKY
                }
            }
        }
        if (!started) {
            started = true
            scope.launch { runTimer() }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun runTimer() {
        timer.state.collectLatest { state ->
            if (state == null) {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                // A newer start (a fresh rest) keeps the service alive.
                stopSelfResult(lastStartId)
                return@collectLatest
            }
            notifications.cancel(DONE_ID)

            var lastTick = -1L
            while (true) {
                val left = state.remainingMillis()
                if (left <= 0) break
                post(ONGOING_ID, ongoingNotification(state))

                val secondsLeft = (left + 999) / 1000
                if (secondsLeft <= COUNTDOWN_TICKS && secondsLeft != lastTick) {
                    lastTick = secondsLeft
                    Haptics.restCountdown(this)
                }
                // Wake exactly when the displayed second changes.
                delay(left - (secondsLeft - 1) * 1000)
            }

            Haptics.restOver(this)
            if (!isAppVisible()) post(DONE_ID, doneNotification(state))
            timer.complete(state)
        }
    }

    private fun ongoingNotification(state: RestState?): Notification {
        val builder = NotificationCompat.Builder(this, CHANNEL_REST)
            .setSmallIcon(R.drawable.ic_stat_rest)
            .setContentTitle("Resting")
            .setColor(Ember.toArgb())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setContentIntent(openAppIntent())
            // Android 16: ask for Live Update treatment (status bar chip, lock screen).
            .setRequestPromotedOngoing(true)

        if (state != null) {
            val left = state.remainingMillis()
            val elapsedSeconds = (state.totalSeconds - (left + 999) / 1000).toInt()
            val nextSetAt = LocalTime.now().plusNanos(left * 1_000_000)
                .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

            builder
                .setContentTitle("Resting · ${state.exerciseName}")
                .setContentText("Next set at $nextSetAt")
                // The chronometer ticks down by itself, in the shade and in the chip.
                .setWhen(System.currentTimeMillis() + left)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setStyle(
                    NotificationCompat.ProgressStyle()
                        .setProgressSegments(
                            listOf(
                                NotificationCompat.ProgressStyle.Segment(state.totalSeconds)
                                    .setColor(Ember.toArgb())
                            )
                        )
                        .setProgress(elapsedSeconds.coerceIn(0, state.totalSeconds))
                        .setProgressTrackerIcon(
                            IconCompat.createWithResource(this, R.drawable.ic_eq_dumbbell)
                        )
                )
                .addAction(0, "+${ADD_SECONDS}s", serviceIntent(ACTION_ADD))
                .addAction(0, "Skip", serviceIntent(ACTION_SKIP))
        }
        return builder.build()
    }

    private fun doneNotification(state: RestState): Notification =
        NotificationCompat.Builder(this, CHANNEL_DONE)
            .setSmallIcon(R.drawable.ic_stat_rest)
            .setContentTitle("Rest over")
            .setContentText("Time for your next ${state.exerciseName} set")
            .setColor(Ember.toArgb())
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setTimeoutAfter(DONE_TIMEOUT_MS)
            .setContentIntent(openAppIntent())
            .build()

    /** Silently does nothing without the notification permission; the timer still runs. */
    private fun post(id: Int, notification: Notification) {
        if (notifications.areNotificationsEnabled()) {
            @Suppress("MissingPermission")
            notifications.notify(id, notification)
        }
    }

    /** True while an IronLog screen is on show, where the in-app timer already says it's over. */
    private fun isAppVisible(): Boolean {
        val info = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(info)
        return info.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }

    private fun openAppIntent(): PendingIntent? {
        val launch = packageManager.getLaunchIntentForPackage(packageName) ?: return null
        return PendingIntent.getActivity(this, 0, launch, PendingIntent.FLAG_IMMUTABLE)
    }

    private fun serviceIntent(action: String): PendingIntent =
        PendingIntent.getService(
            this,
            action.hashCode(),
            Intent(this, RestTimerService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    companion object {
        private const val ACTION_START = "com.ironlog.app.rest.START"
        private const val ACTION_ADD = "com.ironlog.app.rest.ADD"
        private const val ACTION_SKIP = "com.ironlog.app.rest.SKIP"

        private const val CHANNEL_REST = "rest_timer"
        private const val CHANNEL_DONE = "rest_over"
        private const val ONGOING_ID = 1
        private const val DONE_ID = 2

        private const val ADD_SECONDS = 30
        private const val COUNTDOWN_TICKS = 3
        private const val DONE_TIMEOUT_MS = 60_000L

        fun start(context: Context) {
            createChannels(context)
            // If the app somehow isn't allowed to start it, the in-app timer still works.
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, RestTimerService::class.java).setAction(ACTION_START)
                )
            }
        }

        private fun createChannels(context: Context) {
            val manager = NotificationManagerCompat.from(context)
            manager.createNotificationChannel(
                NotificationChannelCompat.Builder(CHANNEL_REST, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                    .setName("Rest timer")
                    .setDescription("The countdown between sets")
                    .setVibrationEnabled(false)
                    .setSound(null, null)
                    .build()
            )
            manager.createNotificationChannel(
                NotificationChannelCompat.Builder(CHANNEL_DONE, NotificationManagerCompat.IMPORTANCE_HIGH)
                    .setName("Rest over")
                    .setDescription("Tells you when it is time for the next set")
                    // The service plays its own vibration, so the channel stays still.
                    .setVibrationEnabled(false)
                    .build()
            )
        }
    }
}
