package com.apexinvest.app.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.apexinvest.app.ApexApplication
import com.apexinvest.app.R
import com.apexinvest.app.util.MarketCheck
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.seconds

@Keep
class MarketUpdateWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val channelId = "apex_sync_channel"
        val notificationManager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        
        val channel = NotificationChannel(channelId, "Live Price Sync", NotificationManager.IMPORTANCE_LOW)
        notificationManager.createNotificationChannel(channel)

        val notification = NotificationCompat.Builder(applicationContext, channelId)
            .setContentTitle("Apex Invest")
            .setContentText("Syncing live prices...")
            .setSmallIcon(R.drawable.ic_trending_up)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        return ForegroundInfo(1001, notification)
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val isStrict = inputData.getBoolean("is_strict", false)
        try {
            Log.d("MarketUpdateWorker", "Worker triggered (strict=$isStrict)")

            val application = applicationContext as ApexApplication
            val container = application.container
            
            // Set a hard timeout of 15 seconds for background sync to ensure process ends
            kotlinx.coroutines.withTimeout(15.seconds) {
                if (isStrict) {
                    // Strict Widget Refresh: Use ultra-light batch sync for speed and process termination
                    Log.d("MarketUpdateWorker", "Performing STRICT LIGHT sync for widgets...")
                    val allStocks = container.portfolioRepository.allPortfolioStocks.first().map { it.symbol }
                    val allWatch = container.watchlistRepository.allWatchlistStocks.first().map { it.symbol }
                    val allSymbols = (allStocks + allWatch).distinct()
                    
                    // Filter to ONLY symbols that are currently TRADING
                    val activeSymbols = allSymbols.filter { 
                        com.apexinvest.app.util.StockMetadataUtils.isMarketOpen(it).first 
                    }

                    if (activeSymbols.isNotEmpty()) {
                        Log.d("MarketUpdateWorker", "Symbols to refresh: $activeSymbols")
                        val quotes = container.marketDataRepository.syncLatestQuotesBatch(activeSymbols)
                        if (quotes.isNotEmpty()) {
                            container.portfolioRepository.updateStockPricesBatch(quotes)
                        }
                    } else {
                        Log.d("MarketUpdateWorker", "Skipping sync: All markets are closed.")
                    }
                } else {
                    // Background Periodic: Just check notifications and light update
                    MarketCheck.checkAndNotify(applicationContext, container)
                }
                
                // Unified Push: Calculates fresh stats and pushes to all widgets
                container.portfolioStatsRepository.pushWidgetUpdate()
            }

            Log.d("MarketUpdateWorker", "Worker finished successfully - process can now exit")
            Result.success()
        } catch (e: Exception) {
            Log.e("MarketUpdateWorker", "Worker failed to execute", e)
            Result.retry()
        }
    }
}
