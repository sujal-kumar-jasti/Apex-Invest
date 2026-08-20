package com.apexinvest.app.api.models

data class MarketData(
    val price: Double = 0.0,
    val change: Double = 0.0,
    val changePercent: Double = 0.0,
    val previousClose: Double = 0.0,
    val prePrice: Double? = null,
    val preChange: Double? = null,
    val postPrice: Double? = null,
    val postChange: Double? = null,
    val marketState: String? = null
)
