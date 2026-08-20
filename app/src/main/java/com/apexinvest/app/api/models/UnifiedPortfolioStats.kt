package com.apexinvest.app.api.models

import com.apexinvest.app.viewmodel.StockAllocation

@androidx.annotation.Keep
data class UnifiedPortfolioStats(
    val totalValue: Double,
    val totalInvested: Double,
    val totalGain: Double,
    val totalPercent: Double,
    val dailyGain: Double,
    val dailyPercent: Double,
    val dnaScore: Double,
    val marketMood: String,
    val currencySymbol: String,
    val topHoldings: List<StockAllocation>
)
