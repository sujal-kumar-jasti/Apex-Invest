package com.apexinvest.app.api.models

data class PriceUpdate(
    val symbol: String,
    val price: Double,
    val change: Double,
    val changePercent: Double,
    val previousClose: Double = 0.0,
    val prePrice: Double? = null,
    val preChange: Double? = null,
    val postPrice: Double? = null,
    val postChange: Double? = null,
    val marketState: String? = null
)
