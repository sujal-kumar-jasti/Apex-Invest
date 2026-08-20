package com.apexinvest.app.data.repository

import android.util.Log
import com.apexinvest.app.api.ApexAuthApiService
import com.apexinvest.app.api.models.MarketData
import com.apexinvest.app.api.models.SyncResponse
import com.apexinvest.app.data.PortfolioRepository
import com.apexinvest.app.data.StockEntity
import com.apexinvest.app.data.StockPortfolioItem
import com.apexinvest.app.data.TransactionEntity
import com.apexinvest.app.data.TransactionType
import com.apexinvest.app.data.WatchlistEntity
import com.apexinvest.app.db.AnalysisCacheDao
import com.apexinvest.app.db.PortfolioDao
import com.apexinvest.app.db.StockCacheDao
import com.apexinvest.app.data.TransactionDao
import com.apexinvest.app.db.WatchlistDao
import com.apexinvest.app.utils.SessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext

class PortfolioSyncRepository(
    private val portfolioDao: PortfolioDao,
    private val watchlistDao: WatchlistDao,
    private val transactionDao: TransactionDao,
    private val stockCacheDao: StockCacheDao,
    private val analysisCacheDao: AnalysisCacheDao,
    private val sessionManager: SessionManager,
    private val authApiService: ApexAuthApiService,
    private val marketDataRepository: MarketDataRepository,
    private val portfolioRepository: PortfolioRepository,
    private val watchlistRepository: WatchlistRepository
) {
    private val TAG = "PortfolioSyncRepository"

    suspend fun fullCloudSync(forceLoginSync: Boolean = false) = withContext(Dispatchers.IO) {
        val hasLocalData = (portfolioDao.getPortfolioSize() > 0) ||
                (watchlistDao.getAllWatchlistStocks().firstOrNull()?.isNotEmpty() == true) ||
                (transactionDao.getAllTransactions().firstOrNull()?.isNotEmpty() == true)

        if (!forceLoginSync && hasLocalData) return@withContext

        val rawToken = sessionManager.getAuthHeader() ?: return@withContext
        try {
            val header = if (rawToken.startsWith("Bearer ")) rawToken else "Bearer $rawToken"
            val response = authApiService.syncUserData(header)

            if (response.isSuccessful && response.body() != null) {
                val cloudData: SyncResponse = response.body()!!
                val currentStocks = portfolioDao.getAllStocks().first().associateBy { it.symbol }
                val currentWatchlist = watchlistDao.getAllWatchlistStocks().first().associateBy { it.symbol }

                portfolioDao.clearPortfolio()
                watchlistDao.clearWatchlist()
                transactionDao.clearAllTransactions()

                cloudData.portfolio.forEach { item ->
                    val existing = currentStocks[item.symbol]
                    portfolioRepository.addStockToPortfolio(
                        StockPortfolioItem(item.symbol, item.quantity, item.averageBuyPrice, item.lastUpdated),
                        MarketData(
                            price = existing?.currentPrice ?: 0.0,
                            change = existing?.dailyChange ?: 0.0,
                            changePercent = existing?.changePercent ?: 0.0,
                            previousClose = existing?.previousClose ?: 0.0
                        )
                    )
                }

                cloudData.watchlist.forEach { item ->
                    val existing = currentWatchlist[item.symbol]
                    watchlistRepository.addStockToWatchlist(
                        item.symbol,
                        MarketData(
                            price = existing?.lastPrice ?: 0.0,
                            change = existing?.dailyChange ?: 0.0,
                            changePercent = existing?.changePercent ?: 0.0,
                            previousClose = existing?.previousClose ?: 0.0
                        )
                    )
                }

                cloudData.transactions.forEach { item ->
                    transactionDao.insertTransaction(
                        TransactionEntity(
                            cloudId = item.id,
                            symbol = item.symbol,
                            type = TransactionType.valueOf(item.type.uppercase()),
                            quantity = item.quantity,
                            price = item.price,
                            timestamp = item.timestamp,
                            fees = item.fees,
                            notes = item.notes ?: ""
                        )
                    )
                }

                analysisCacheDao.clearAll()
                refreshMissingStockMetadata()
                syncAllDataAndPrices()
            }
        } catch (e: Exception) { Log.e(TAG, "SYNC CRASHED", e) }
    }

    suspend fun syncAllDataAndPrices(forceFullRefresh: Boolean = false) = withContext(Dispatchers.IO) {
        if (!sessionManager.isLoggedIn()) return@withContext
        val allPortfolio = portfolioDao.getAllStocks().first()
        val allWatchlist = watchlistDao.getAllWatchlistStocks().first()
        val allSymbols = (allPortfolio.map { it.symbol } + allWatchlist.map { it.symbol }).distinct()

        if (allSymbols.isEmpty()) return@withContext

        // Check if this is the initial startup fetch
        val isInitialStartup = marketDataRepository.lastPriceSyncTime == 0L
        val shouldRefreshAll = forceFullRefresh || isInitialStartup

        if (shouldRefreshAll) {
            // STARTUP/FORCE: Fetch initial data for everything to populate charts and baseline prices
            marketDataRepository.getConversionRates()
            allSymbols.chunked(5).forEach { chunk ->
                chunk.map { symbol ->
                    async {
                        val cached = stockCacheDao.getStockCache(symbol)
                        marketDataRepository.fetchLivePriceOnly(
                            symbol,
                            cached?.candlesJson ?: "[]",
                            cached?.timestamp ?: 0L,
                            forceNetwork = true
                        )?.let { quote ->
                            portfolioRepository.updateStockPricesInDb(
                                quote.symbol, quote.price, quote.change, quote.changePercent, quote.previousClose,
                                quote.prePrice, quote.preChange, quote.postPrice, quote.postChange, quote.marketState,
                                quote.candlesJson
                            )
                        }
                    }
                }.awaitAll()
            }
        } else {
            // PERIODIC UPDATE (Dashboard): Filter symbols to ONLY those with an active REGULAR market session.
            // This prevents network calls for closed markets (e.g., at night/weekends).
            val activeSymbols = allSymbols.filter { 
                com.apexinvest.app.util.StockMetadataUtils.isMarketOpen(it).first 
            }
            
            if (activeSymbols.isNotEmpty()) {
                val quotes = marketDataRepository.syncLatestQuotesBatch(activeSymbols)
                portfolioRepository.updateStockPricesBatch(quotes)
            } else {
                Log.d(TAG, "syncAllDataAndPrices: Skipping periodic update as all markets are currently closed.")
            }
        }
        marketDataRepository.lastPriceSyncTime = System.currentTimeMillis()
    }

    suspend fun fetchAndUpdatePrice(symbol: String, forceNetwork: Boolean = true) = withContext(Dispatchers.IO) {
        val (isOpen, _) = com.apexinvest.app.util.StockMetadataUtils.isMarketOpen(symbol)
        val isExtended = com.apexinvest.app.util.StockMetadataUtils.isExtendedMarketActive(symbol)
        
        val cached = stockCacheDao.getStockCache(symbol)
        val hasGoodCache = cached != null && cached.candlesJson.length > 50

        // If market is CLOSED and we aren't forcing a network hit (startup), 
        // skip the call and use the cached data.
        if (!isOpen && !isExtended && hasGoodCache && !forceNetwork) {
            Log.d(TAG, "fetchAndUpdatePrice: Skipping network call for closed market stock: $symbol")
            return@withContext
        }

        marketDataRepository.fetchLivePriceOnly(
            symbol,
            cached?.candlesJson ?: "[]",
            cached?.timestamp ?: 0L,
            forceNetwork = forceNetwork
        )?.let { quote ->
            portfolioRepository.updateStockPricesInDb(
                quote.symbol, quote.price, quote.change, quote.changePercent, quote.previousClose,
                quote.prePrice, quote.preChange, quote.postPrice, quote.postChange, quote.marketState,
                quote.candlesJson
            )
        }
    }

    suspend fun prefetchSparklines(symbols: List<String>) = withContext(Dispatchers.IO) {
        symbols.chunked(10).forEach { chunk ->
            chunk.map { symbol ->
                async { fetchAndUpdatePrice(symbol, forceNetwork = false) }
            }.awaitAll()
        }
    }

    suspend fun refreshMissingStockMetadata() = withContext(Dispatchers.IO) {
        val currentPortfolio = portfolioDao.getAllStocks().firstOrNull() ?: emptyList()
        val currentWatchlist = watchlistDao.getAllWatchlistStocks().firstOrNull() ?: emptyList()

        val symbolsToFetch = (
                currentPortfolio.filter { it.companyName == "Unknown" || it.sector == "Unknown" || it.companyName.isBlank() || it.sector.isBlank() }.map { it.symbol } +
                        currentWatchlist.filter { it.companyName == "Unknown" || it.sector == "Unknown" || it.companyName.isBlank() || it.sector.isBlank() }.map { it.symbol }
                ).toSet()

        if (symbolsToFetch.isEmpty()) return@withContext

        val fetchedMetaMap = symbolsToFetch.chunked(10).flatMap { chunk ->
            coroutineScope {
                chunk.map { symbol ->
                    async {
                        marketDataRepository.fetchMetadataCascading(symbol)?.let { (name, sector) ->
                            symbol to (name to sector)
                        }
                    }
                }.awaitAll().filterNotNull()
            }
        }.toMap()

        if (fetchedMetaMap.isEmpty()) return@withContext

        val portfolioBatch = mutableListOf<StockEntity>()
        currentPortfolio.forEach { stock ->
            fetchedMetaMap[stock.symbol]?.let { (name, sector) ->
                if (stock.companyName == "Unknown" || stock.companyName.isBlank() || stock.sector == "Unknown" || stock.sector.isBlank()) {
                    portfolioBatch.add(stock.copy(companyName = name.ifEmpty { stock.companyName }, sector = sector.ifEmpty { "Other" }))
                }
            }
        }

        val watchlistBatch = mutableListOf<WatchlistEntity>()
        currentWatchlist.forEach { watchItem ->
            fetchedMetaMap[watchItem.symbol]?.let { (name, sector) ->
                if (watchItem.companyName == "Unknown" || watchItem.companyName.isBlank() || watchItem.sector == "Unknown" || watchItem.sector.isBlank()) {
                    watchlistBatch.add(watchItem.copy(companyName = name.ifEmpty { watchItem.companyName }, sector = sector.ifEmpty { "Other" }))
                }
            }
        }

        if (portfolioBatch.isNotEmpty()) portfolioDao.insertStocks(portfolioBatch)
        if (watchlistBatch.isNotEmpty()) watchlistDao.insertStocks(watchlistBatch)
    }
}
