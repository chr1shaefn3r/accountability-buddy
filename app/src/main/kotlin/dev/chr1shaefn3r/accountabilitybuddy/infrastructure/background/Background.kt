package dev.chr1shaefn3r.accountabilitybuddy.infrastructure.background

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import android.widget.Toast
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.chr1shaefn3r.accountabilitybuddy.AccountabilityBuddyApp
import dev.chr1shaefn3r.accountabilitybuddy.buddies.domain.DeliverySchedule
import dev.chr1shaefn3r.accountabilitybuddy.infrastructure.notifications.Notifications
import dev.chr1shaefn3r.accountabilitybuddy.limits.application.SessionOffer
import dev.chr1shaefn3r.accountabilitybuddy.limits.domain.Session
import dev.chr1shaefn3r.accountabilitybuddy.limits.domain.SessionId
import dev.chr1shaefn3r.accountabilitybuddy.ui.sessionNotStartedText
import dev.chr1shaefn3r.accountabilitybuddy.ui.sessionStartedText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** Sends the outbox whenever there is a network, retrying with growing pauses. */
class DeliveryWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result =
        if ((applicationContext as AccountabilityBuddyApp).buddies.deliver()) Result.success() else Result.retry()
}

class WorkManagerDeliverySchedule(
    private val context: Context,
) : DeliverySchedule {
    override fun deliverSoon() {
        val request =
            OneTimeWorkRequestBuilder<DeliveryWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, RETRY_AFTER_SECONDS, TimeUnit.SECONDS)
                .build()
        WorkManager.getInstance(context).enqueueUniqueWork("deliver", ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    private companion object {
        const val RETRY_AFTER_SECONDS = 30L
    }
}

/** Twice a day: looks for senders that have gone silent and tidies up old history. */
class SilenceWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        (applicationContext as AccountabilityBuddyApp).buddies.checkSilence()
        return Result.success()
    }

    companion object {
        private const val EVERY_HOURS = 12L

        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "silence",
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<SilenceWorker>(EVERY_HOURS, TimeUnit.HOURS).build(),
            )
        }
    }
}

/**
 * Watches app usage while the screen is on, so that a reached limit is noticed within
 * seconds. Runs as a foreground service with a permanent notification.
 */
class TrackingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val app = application as AccountabilityBuddyApp
        startForeground(
            Notifications.TRACKING_ID,
            app.notifications.tracking(offerSessions = false),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
        )
        // The notifications follow the sessions: a running one is shown with a way to stop it,
        // and the permanent notification offers to start one only while one can be started.
        val running = app.limits.sessionStatuses.map { statuses -> statuses.firstOrNull { it.session.isRunning } }
        scope.launch { running.collect { app.notifications.showSession(it) } }
        scope.launch {
            app.limits.sessionOffer.map { it == SessionOffer.AVAILABLE }.distinctUntilChanged().collect {
                app.notifications.showTracking(offerSessions = it)
            }
        }
        val power = getSystemService(PowerManager::class.java)
        scope.launch {
            var wasInteractive = true
            while (isActive) {
                // One more check after the screen went off settles the last seconds of use.
                val interactive = power.isInteractive
                if (interactive || wasInteractive) app.limits.check()
                wasInteractive = interactive
                if (app.limitRepository.all().isEmpty()) {
                    stopSelf()
                    break
                }
                delay(CHECK_EVERY_MILLIS)
            }
        }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int = START_STICKY

    override fun onDestroy() {
        scope.cancel()
        (application as AccountabilityBuddyApp).notifications.showSession(null)
        super.onDestroy()
    }

    companion object {
        private const val CHECK_EVERY_MILLIS = 20_000L

        /** Starts the service if Android currently allows it. Returns false otherwise. */
        fun start(context: Context): Boolean =
            try {
                context.startForegroundService(Intent(context, TrackingService::class.java))
                true
            } catch (_: IllegalStateException) {
                // Android forbids starting from the background; the next app start or alarm will do it.
                false
            }
    }
}

/**
 * Starts and stops sessions from the buttons on the notifications, and starts one of the
 * default length from the widget. A start without a length comes from the widget: it is
 * confirmed with a short message, or the message says why no session was started.
 */
class SessionReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val app = context.applicationContext as AccountabilityBuddyApp
        val minutes = intent.getLongExtra(MINUTES, 0)
        val sessionId = intent.getStringExtra(SESSION_ID)
        when {
            intent.action == START && minutes == 0L -> startFromWidget(app, app.preferences.defaultSessionLength.value)
            intent.action == START && Duration.ofMinutes(minutes) in Session.MIN_LENGTH..Session.MAX_LENGTH ->
                app.background.launch { app.limits.startSession(Duration.ofMinutes(minutes)) }
            intent.action == STOP && sessionId != null ->
                app.background.launch { app.limits.stopSession(SessionId(sessionId)) }
        }
    }

    private fun startFromWidget(
        app: AccountabilityBuddyApp,
        length: Duration,
    ) {
        // Keeps the receiver alive until the session is started. Absent when called outside the system.
        val pending: PendingResult? = goAsync()
        app.background.launch {
            try {
                val started = app.limits.startSession(length)
                if (started) app.wakeUp()
                val message =
                    if (started) {
                        sessionStartedText(
                            length,
                        )
                    } else {
                        sessionNotStartedText(app.limits.sessionOffer.value)
                    }
                withContext(Dispatchers.Main) { Toast.makeText(app, message, Toast.LENGTH_SHORT).show() }
            } finally {
                pending?.finish()
            }
        }
    }

    companion object {
        private const val START = "dev.chr1shaefn3r.accountabilitybuddy.START_SESSION"
        private const val STOP = "dev.chr1shaefn3r.accountabilitybuddy.STOP_SESSION"
        private const val MINUTES = "minutes"
        private const val SESSION_ID = "sessionId"
        private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

        fun startIntent(
            context: Context,
            minutes: Int,
        ): PendingIntent {
            val intent =
                Intent(
                    context,
                    SessionReceiver::class.java,
                ).setAction(START).putExtra(MINUTES, minutes.toLong())
            return PendingIntent.getBroadcast(context, minutes, intent, FLAGS)
        }

        /** Starts a session of the default length; for the widget. */
        fun startDefaultIntent(context: Context): Intent = Intent(context, SessionReceiver::class.java).setAction(START)

        fun stopIntent(
            context: Context,
            id: SessionId,
        ): PendingIntent {
            val intent = Intent(context, SessionReceiver::class.java).setAction(STOP).putExtra(SESSION_ID, id.value)
            return PendingIntent.getBroadcast(context, 0, intent, FLAGS)
        }
    }
}

/**
 * Brings the limits up to date when the app is not open: closes days that are over and
 * detects limits that were hit. Started by [WakeUpReceiver].
 */
class CheckWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        (applicationContext as AccountabilityBuddyApp).limits.check()
        return Result.success()
    }

    companion object {
        /** Queues one check. While one is waiting or running, asking again changes nothing. */
        fun runSoon(context: Context) {
            val request =
                OneTimeWorkRequestBuilder<CheckWorker>()
                    .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    .build()
            WorkManager.getInstance(context).enqueueUniqueWork("check", ExistingWorkPolicy.KEEP, request)
        }
    }
}

/**
 * Wakes the app at moments when it must act without being open: after a reboot, at
 * midnight, and when the clock or time zone changes.
 */
class WakeUpReceiver : BroadcastReceiver() {
    // Not exported, and every wake-up does the same harmless thing whatever the action is.
    @SuppressLint("UnsafeProtectedBroadcastReceiver")
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        // A receiver must be done within seconds, or the system reports the app as not responding.
        // So the work is handed to a job, which may take as long as it needs, and the receiver returns.
        CheckWorker.runSoon(context)
        (context.applicationContext as AccountabilityBuddyApp).wakeUp()
    }

    companion object {
        private val AFTER_MIDNIGHT: Duration = Duration.ofSeconds(5)
        private val AFTER_DUE: Duration = Duration.ofSeconds(1)
        private const val MIDNIGHT = 0
        private const val REPORT = 1

        /** Sets an exact alarm for just after the next midnight, to close the day on time. */
        fun scheduleMidnight(
            context: Context,
            clock: Clock,
        ) {
            val midnight =
                LocalDate
                    .now(clock)
                    .plusDays(1)
                    .atStartOfDay(clock.zone)
                    .toInstant()
            wakeAt(context, MIDNIGHT, midnight + AFTER_MIDNIGHT)
        }

        /** Sets an exact alarm for the moment a report to the buddies is due. */
        fun scheduleReport(
            context: Context,
            due: Instant,
        ) = wakeAt(context, REPORT, due + AFTER_DUE)

        /** Sets one exact alarm per [purpose]; setting it again moves it. */
        @SuppressLint("MissingPermission") // The manifest declares USE_EXACT_ALARM, which lint does not know.
        private fun wakeAt(
            context: Context,
            purpose: Int,
            instant: Instant,
        ) {
            val intent =
                PendingIntent.getBroadcast(
                    context,
                    purpose,
                    Intent(context, WakeUpReceiver::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            val alarms = context.getSystemService(AlarmManager::class.java)
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, instant.toEpochMilli(), intent)
            } catch (_: SecurityException) {
                // Exact alarms were taken away: the app then acts a little later.
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, instant.toEpochMilli(), intent)
            }
        }
    }
}
