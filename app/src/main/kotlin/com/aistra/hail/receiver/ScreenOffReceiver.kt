package com.aistra.hail.receiver

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.aistra.hail.app.AppManager
import com.aistra.hail.app.HailData
import com.aistra.hail.work.HWork

class ScreenOffReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_SCREEN_OFF) {
            if (HailData.getTempUnfrozenPkgs().isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1) {
                val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                val now = System.currentTimeMillis()
                val events = runCatching { usm?.queryEvents(now - 120_000L, now) }.getOrNull()
                if (events != null) {
                    val ev = UsageEvents.Event()
                    while (events.hasNextEvent()) {
                        events.getNextEvent(ev)
                        if (ev.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                            val p = ev.packageName
                            if (HailData.isChecked(p) && !AppManager.isAppFrozen(p) && HailData.checkedList.none { it.packageName == p && it.whitelisted }) {
                                HailData.addTempUnfrozenPkg(p)
                            }
                        }
                    }
                }
            }
            HWork.setAutoFreeze(true)
        }
    }
}
