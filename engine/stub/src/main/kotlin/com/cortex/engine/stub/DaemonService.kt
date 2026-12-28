package com.cortex.engine.stub

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log

/**
 * Keeps the `:engine` process resident.
 *
 * Two mechanisms, because neither is reliable alone: a low-priority foreground
 * service (survives most OEM killers) and an AlarmManager wake-up that restarts
 * it after a kill. The inner service exists to hold the foreground notification
 * on API 34+, where the start type must be declared per component.
 *
 * Alarm correctness: `ELAPSED_REALTIME_WAKEUP` is an *elapsed realtime* clock,
 * so the trigger time must come from [SystemClock.elapsedRealtime], not
 * `currentTimeMillis()` — mixing the two silently schedules the restart at a
 * wildly wrong moment (the bug this rewrite fixes).
 */
class DaemonService : Service() {

    private val tag = "Cortex.Daemon"

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Log.i(tag, "daemon started in ${applicationInfo.processName}")
        startForegroundInternal()
        scheduleRestart(ALARM_INTERVAL_MS)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundInternal()
        scheduleRestart(ALARM_INTERVAL_MS)
        return START_STICKY
    }

    private fun startForegroundInternal() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Cortex Engine", NotificationManager.IMPORTANCE_MIN)
                    .apply { description = "Keeps the sandbox engine alive" }
            )
        }

        val notification: Notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("Cortex Engine")
            .setContentText("Sandbox running")
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, foregroundType())
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    /**
     * API 34+ requires every foreground-service start type to be declared, and
     * a type that is not one of the well-known ones needs a property explaining
     * the use. `dataSync` is the honest type for a keep-alive, but it is not
     * always granted on every OEM build — the manifest declares `specialUse`
     * as the fallback, and the property keeps the Play policy check honest.
     */
    private fun foregroundType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        }

    private fun scheduleRestart(delayMs: Long) {
        val alarms = getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(applicationContext, DaemonService::class.java)
            .setPackage(packageName)
        val pending = PendingIntent.getService(
            this,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // ELAPSED_REALTIME_WAKEUP is an elapsed-realtime clock: schedule against
        // elapsedRealtime(), never against wall-clock time.
        val triggerAt = SystemClock.elapsedRealtime() + delayMs
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarms.canScheduleExactAlarms()) {
                alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pending)
            } else {
                alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pending)
            }
        } catch (e: SecurityException) {
            Log.w(tag, "exact alarm denied, falling back to inexact", e)
            alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pending)
        }
    }

    /** Foreground holder for API 34+, where each start type needs its own service. */
    class DaemonInnerService : Service() {
        private val channelId = "com.cortex.engine.daemon.inner"
        private val notificationId = 10002

        override fun onBind(intent: Intent?): IBinder? = null

        override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(
                NotificationChannel(channelId, "Cortex Engine Inner", NotificationManager.IMPORTANCE_MIN)
            )
            val notification = Notification.Builder(this, channelId)
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle("Cortex Engine")
                .build()
            startForeground(notificationId, notification, foregroundType())
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        private fun foregroundType(): Int =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            }
    }

    companion object {
        private const val CHANNEL_ID = "com.cortex.engine.daemon"
        private const val NOTIFICATION_ID = 10001
        private const val REQUEST_CODE = 1001
        private const val ALARM_INTERVAL_MS = 15 * 60 * 1000L

        fun start(context: Context) {
            val intent = Intent(context, DaemonService::class.java)
            context.startService(intent)
        }
    }
}
