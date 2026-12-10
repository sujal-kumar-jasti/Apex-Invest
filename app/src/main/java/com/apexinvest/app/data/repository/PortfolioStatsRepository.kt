package com.apexinvest.app.data.repository

import android.content.Context
import android.util.Log
import com.apexinvest.app.api.models.PortfolioSummary
import com.apexinvest.app.api.models.UnifiedPortfolioStats
import com.apexinvest.app.data.util.WidgetUpdaterService
import com.apexinvest.app.db.AnalysisCacheDao
import com.apexinvest.app.db.PortfolioDao
import com.apexinvest.app.utils.SessionManager
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.Locale

class PortfolioStatsRepository(
    private val context: Context,
    private val portfolioDao: PortfolioDao,
    private val analysisCacheDao: AnalysisCacheDao,
    private val sessionManager: SessionManager,
    private val marketDataRepository: MarketDataRepository,
    private val widgetUpdaterService: WidgetUpdaterService,
    private val gson: Gson
) {
    val portfolioStatsFlow = MutableStateFlow<UnifiedPortfolioStats?>(null)

    suspend fun getUnifiedPortfolioStats(): UnifiedPortfolioStats = withContext(Dispatchers.IO) {
        val portfolio = portfolioDao.getAllStocks().first()
        val isUsd = sessionManager.isUsdPreferred()
        val rates = marketDataRepository.getConversionRates()
        val currencySymbol = com.apexinvest.app.util.getCurrencySymbol(if (isUsd) "USD" else "INR")

        val stats = com.apexinvest.app.util.MathUtils.calculatePortfolioStats(
            portfolio, isUsd, rates, emptyMap()
        )

        val cachedDNA = analysisCacheDao.getAnalysisCache("PORTFOLIO_SUMMARY")
        val aiData = cachedDNA?.let {
            try { gson.fromJson(it.dataJson, PortfolioSummary::class.java) } catch (_: Exception) { null }
        }

        val (allocations, _) = com.apexinvest.app.util.MathUtils.calculateAllocations(
            portfolio, stats.totalValue, isUsd, rates
        ) { _ -> "Unknown" }

        UnifiedPortfolioStats(
            totalValue = stats.totalValue,
            totalInvested = stats.totalInvested,
            totalGain = stats.totalGain,
            totalPercent = stats.totalPercent,
            dailyGain = stats.dailyGain,
            dailyPercent = stats.dailyPercent,
            dnaScore = aiData?.totalSentimentScore ?: 0.5,
            marketMood = aiData?.marketMood ?: "NEUTRAL",
            currencySymbol = currencySymbol,
            topHoldings = allocations.take(5)
        )
    }

    suspend fun pushWidgetUpdate() = withContext(Dispatchers.IO) {
        try {
            val stats = getUnifiedPortfolioStats()
            widgetUpdaterService.pushWidgetUpdate(stats)
            portfolioStatsFlow.emit(stats)
        } catch (e: Exception) {
            Log.e("StatsRepo", "Failed to push widget update", e)
        }
    }

    fun getWidgetSnapshot(): UnifiedPortfolioStats? {
        return try {
            val json = context.getSharedPreferences("widget_cache", Context.MODE_PRIVATE)
                .getString("last_snapshot", null)
            if (json != null) {
                gson.fromJson(json, UnifiedPortfolioStats::class.java)
            } else null
        } catch (e: Exception) {
            null
        }
    }

    suspend fun generatePortfolioCsv(): String = withContext(Dispatchers.IO) {
        val stocks = portfolioDao.getAllStocks().first()
        val sb = StringBuilder()
        sb.append("\uFEFF")
        sb.append("Symbol,Shares,Currency,Buy Price,Current Price,Total Invested,Total Value,Gain/Loss\n")

        stocks.forEach { stock ->
            val code = com.apexinvest.app.util.guessCurrencyFromSymbol(stock.symbol)
            val inv = stock.buyPrice * stock.quantity
            val currentVal = stock.currentPrice * stock.quantity
            val gain = currentVal - inv

            val qtyFormat = String.format(Locale.US, "%.4f", stock.quantity)
            val buyFormat = String.format(Locale.US, "%.2f", stock.buyPrice)
            val curFormat = String.format(Locale.US, "%.2f", stock.currentPrice)
            val invFormat = String.format(Locale.US, "%.2f", inv)
            val valFormat = String.format(Locale.US, "%.2f", currentVal)
            val gainFormat = String.format(Locale.US, "%.2f", gain)

            sb.append("${stock.symbol},$qtyFormat,$code(${com.apexinvest.app.util.getCurrencySymbol(code)}),$buyFormat,$curFormat,$invFormat,$valFormat,$gainFormat\n")
        }
        sb.toString()
    }
}
