package com.cortex.engine.stub

import android.app.Service
import android.content.Intent
import android.content.res.Configuration
import android.os.IBinder
import com.cortex.engine.core.ProxyBridge

/**
 * Service host for slot N. Every callback is forwarded; the engine decides
 * whether the guest service actually exists.
 */
abstract class ProxyService : Service() {

    override fun onBind(intent: Intent?): IBinder? = ProxyBridge.onBindService(intent)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ProxyBridge.onBindService(intent)
        return START_NOT_STICKY
    }

    override fun onUnbind(intent: Intent?): Boolean = false

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
    }

    override fun onLowMemory() {
        super.onLowMemory()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
    }

    override fun onDestroy() {
        super.onDestroy()
    }

    class P0 : ProxyService()
    class P1 : ProxyService()
    class P2 : ProxyService()
    class P3 : ProxyService()
}

/** JobScheduler host for slot N. */
abstract class ProxyJobService : android.app.job.JobService() {

    override fun onStartJob(params: android.app.job.JobParameters?): Boolean =
        ProxyBridge.onStartJob(params)

    override fun onStopJob(params: android.app.job.JobParameters?): Boolean = false

    class P0 : ProxyJobService()
    class P1 : ProxyJobService()
    class P2 : ProxyJobService()
    class P3 : ProxyJobService()
}
