package com.aistra.hail.work

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.aistra.hail.HailApp.Companion.app
import com.aistra.hail.app.AppManager
import com.aistra.hail.app.HailData

class FrozenWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        inputData.getString(HailData.KEY_PACKAGE)?.let {
            val frozen = inputData.getBoolean(HailData.KEY_FROZEN, true)
            AppManager.setAppFrozen(it, frozen)
            if (frozen) {
                HailData.removeTempUnfrozenPkg(it)
                app.setAutoFreezeService()
            }
            return Result.success()
        }
        return Result.failure()
    }
}
