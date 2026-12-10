package com.apexinvest.app.data.repository

import com.apexinvest.app.api.ApexAuthApiService
import com.apexinvest.app.api.models.MarketData
import com.apexinvest.app.api.models.WatchlistItem
import com.apexinvest.app.data.WatchlistEntity
import com.apexinvest.app.db.WatchlistDao
import com.apexinvest.app.utils.SessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class WatchlistRepository(
    private val watchlistDao: WatchlistDao,
    private val marketDataRepository: MarketDataRepository,
    private val authApiService: ApexAuthApiService,
    private val sessionManager: SessionManager
) {
    val allWatchlistStocks: Flow<List<WatchlistEntity>> = watchlistDao.getAllWatchlistStocks()

    suspend fun addStockToWatchlist(symbol: String, marketData: MarketData = MarketData()) = withContext(Dispatchers.IO) {
        val s = symbol.uppercase().trim()
        val existingWatch = watchlistDao.getStockBySymbol(s)
        var companyName = existingWatch?.companyName ?: "Unknown"
        var sector = existingWatch?.sector ?: "Unknown"

        if (existingWatch == null || companyName == "Unknown" || companyName.isBlank() || sector == "Unknown" || sector.isBlank()) {
            marketDataRepository.fetchMetadataCascading(s)?.let { (name, sec) ->
                companyName = name.ifEmpty { companyName }
                sector = sec.ifEmpty { "Other" }
            }
        }

        // Price resolution: 1. Passed MarketData -> 2. SessionPriceCache -> 3. Fetch Live Price
        var price = marketData.price
        var change = marketData.change
        var changePercent = marketData.changePercent
        var prevClose = marketData.previousClose

        if (price <= 0.0) {
            val session = com.apexinvest.app.data.util.SessionPriceCache.get(s)
            if (session != null && session.price > 0.0) {
                price = session.price
                change = session.change
                changePercent = session.changePercent
                prevClose = session.previousClose
            } else {
                try {
                    val liveQuote = marketDataRepository.fetchLivePriceOnly(s, "[]", 0L, forceNetwork = true)
                    if (liveQuote != null && liveQuote.price > 0.0) {
                        price = liveQuote.price
                        change = liveQuote.change
                        changePercent = liveQuote.changePercent
                        prevClose = liveQuote.previousClose
                    }
                } catch (_: Exception) {}
            }
        }

        watchlistDao.insertStock(
            WatchlistEntity(
                s,
                companyName,
                sector,
                price,
                change,
                changePercent,
                prevClose
            )
        )

        if (price > 0.0) {
            com.apexinvest.app.data.util.SessionPriceCache.update(s, price, change, changePercent, prevClose)
        }

        val authHeader = sessionManager.getAuthHeader()
        CoroutineScope(Dispatchers.IO).launch {
            if (authHeader != null) {
                try { authApiService.updateCloudWatchlist(authHeader, WatchlistItem(s)) } catch (_: Exception) {}
            }
        }
    }

    suspend fun deleteWatchlistStock(symbol: String) = withContext(Dispatchers.IO) {
        val s = symbol.uppercase().trim()
        val authHeader = sessionManager.getAuthHeader()

        watchlistDao.getStockBySymbol(s)?.let { watchlistDao.deleteStock(it) }

        CoroutineScope(Dispatchers.IO).launch {
            if (authHeader != null) {
                try { authApiService.deleteFromCloudWatchlist(authHeader, WatchlistItem(s)) } catch (_: Exception) {}
            }
        }
    }

    fun getLocalWatchlist() = watchlistDao.getAllWatchlistStocks()
}
