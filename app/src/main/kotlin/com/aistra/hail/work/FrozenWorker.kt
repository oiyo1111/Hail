package com.aistra.hail.work

import android.app.ActivityManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.aistra.hail.HailApp.Companion.app
import com.aistra.hail.app.AppManager
import com.aistra.hail.app.HailData

class FrozenWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        inputData.getString(HailData.KEY_PACKAGE)?.let { pkg ->
            val frozen = inputData.getBoolean(HailData.KEY_FROZEN, true)
            if (frozen && isAppInForeground(pkg)) {
                HWork.setDeferredFrozen(pkg, true, 5L)
                return Result.success()
            }
            AppManager.setAppFrozen(pkg, frozen)
            if (frozen) {
                HailData.removeTempUnfrozenPkg(pkg)
                app.setAutoFreezeService()
            }
            return Result.success()
        }
        return Result.failure()
    }

    private fun isAppInForeground(pkg: String): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1) {
            val usm = applicationContext.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            val now = System.currentTimeMillis()
            val events = runCatching { usm?.queryEvents(now - 10_000L, now) }.getOrNull()
            if (events != null) {
                val event = UsageEvents.Event()
                var lastPkg: String? = null
                while (events.hasNextEvent()) {
                    events.getNextEvent(event)
                    if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) lastPkg = event.packageName
                }
                if (lastPkg != null) return lastPkg == pkg
            }
        }
        val am = applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        return am?.runningAppProcesses?.any {
            it.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND && pkg in it.pkgList
        } == true
    }
}
