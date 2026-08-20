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
        val existingWatch = watchlistDao.getStockBySymbol(symbol)
        var companyName = existingWatch?.companyName ?: "Unknown"
        var sector = existingWatch?.sector ?: "Unknown"

        if (existingWatch == null || companyName == "Unknown" || companyName.isBlank() || sector == "Unknown" || sector.isBlank()) {
            marketDataRepository.fetchMetadataCascading(symbol)?.let { (name, sec) ->
                companyName = name.ifEmpty { companyName }
                sector = sec.ifEmpty { "Other" }
            }
        }

        watchlistDao.insertStock(
            WatchlistEntity(
                symbol,
                companyName,
                sector,
                marketData.price,
                marketData.change,
                marketData.changePercent,
                marketData.previousClose
            )
        )

        val authHeader = sessionManager.getAuthHeader()
        CoroutineScope(Dispatchers.IO).launch {
            if (authHeader != null) {
                try { authApiService.updateCloudWatchlist(authHeader, WatchlistItem(symbol)) } catch (_: Exception) {}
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
