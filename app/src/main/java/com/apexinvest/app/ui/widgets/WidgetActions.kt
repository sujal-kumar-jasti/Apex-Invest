package com.apexinvest.app.ui.widgets

import android.content.Context
import android.util.Log
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.annotation.Keep
import androidx.work.ExistingWorkPolicy
import com.apexinvest.app.worker.MarketUpdateWorker

@Keep
class RefreshPortfolioAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        Log.d("RefreshPortfolioAction", "Expedited unique widget refresh started")
        
        val inputData = Data.Builder()
            .putBoolean("is_strict", true)
            .build()

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        // Use Unique Expedited Work to ensure it runs immediately and replaces any pending sync
        val workRequest = OneTimeWorkRequestBuilder<MarketUpdateWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setConstraints(constraints)
            .setInputData(inputData)
            .addTag("WIDGET_REFRESH_STRICT")
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            "STRICT_WIDGET_REFRESH",
            ExistingWorkPolicy.REPLACE,
            workRequest
        )
    }
}
