package com.aistra.hail.work

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.aistra.hail.HailApp.Companion.app
import com.aistra.hail.app.AppInfo
import com.aistra.hail.app.AppManager
import com.aistra.hail.app.HailData
import com.aistra.hail.services.AutoFreezeService
import com.aistra.hail.utils.HSystem

class AutoFreezeWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        if ((inputData.getBoolean(HailData.ACTION_LOCK, true)
                    && HSystem.isInteractive(applicationContext))
            || isSkipWhileCharging(applicationContext)
        ) return Result.success() // Not stopping the AutoFreezeService here. The worker will run at some point. Then we'll stop the Service
        val tempPkgs = HailData.getTempUnfrozenPkgs()
        val isScheduled = inputData.getBoolean("scheduled", false)
        val checkedList = if (HailData.autoFreezeAfterLock || isScheduled) {
            HailData.checkedList.filter { !isSkipApp(applicationContext, it) }
        } else {
            HailData.checkedList.filter { it.packageName in tempPkgs && !AppManager.isAppFrozen(it.packageName) }
        }
        HailData.clearTempUnfrozenPkgs()
        val result = if (checkedList.isEmpty()) "0" else AppManager.setListFrozen(true, *checkedList.toTypedArray())
        return if (result == null) {
            Result.failure()
        } else {
            app.setAutoFreezeService()
            Result.success()
        }
    }

    private fun isSkipWhileCharging(context: Context): Boolean =
        HailData.skipWhileCharging && HSystem.isCharging(context)

    private fun isSkipApp(context: Context, appInfo: AppInfo): Boolean {
        val activeNotes = if (AutoFreezeService.isRunning) runCatching { AutoFreezeService.instance.activeNotifications }.getOrNull() else null
        return AppManager.isAppFrozen(appInfo.packageName) || (HailData.skipForegroundApp && HSystem.isForegroundApp(
            context, appInfo.packageName
        )) || (HailData.skipNotifyingApp && activeNotes?.any { it.packageName == appInfo.packageName } == true) || appInfo.whitelisted
    }
}