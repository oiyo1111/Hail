package com.aistra.hail.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.aistra.hail.HailApp.Companion.app
import com.aistra.hail.app.HailApi
import com.aistra.hail.app.HailData
import com.aistra.hail.work.AutoFreezeWorker
import com.aistra.hail.work.HWork
import java.util.concurrent.TimeUnit

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.intent.action.QUICKBOOT_POWERON" -> {
                runCatching { app.setAutoFreezeService() }
                if (HailData.getTempUnfrozenPkgs().isNotEmpty()) {
                    WorkManager.getInstance(context).enqueueUniqueWork(
                        HailApi.ACTION_FREEZE_ALL,
                        ExistingWorkPolicy.REPLACE,
                        OneTimeWorkRequestBuilder<AutoFreezeWorker>()
                            .setInitialDelay(30L, TimeUnit.SECONDS)
                            .setInputData(workDataOf(HailData.ACTION_LOCK to false))
                            .build()
                    )
                }
                if (HailData.scheduledFreezeEnabled) {
                    HWork.updateScheduledFreeze()
                }
            }
        }
    }
}
