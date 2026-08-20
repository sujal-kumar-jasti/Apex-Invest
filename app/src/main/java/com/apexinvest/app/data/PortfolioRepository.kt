package com.apexinvest.app.data

import android.content.Context
import com.apexinvest.app.api.models.CandlePointDto
import com.apexinvest.app.api.models.MarketData
import com.apexinvest.app.api.models.PriceUpdate
import com.apexinvest.app.api.models.StockLiveQuoteDto
import com.apexinvest.app.data.repository.MarketDataRepository
import com.apexinvest.app.data.util.SessionPriceCache
import com.apexinvest.app.db.AnalysisCacheDao
import com.apexinvest.app.db.NotificationDao
import com.apexinvest.app.db.PortfolioDao
import com.apexinvest.app.db.StockCacheDao
import com.apexinvest.app.db.StockCacheEntity
import com.apexinvest.app.db.WatchlistDao
import com.apexinvest.app.utils.SessionManager
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class PortfolioRepository(
    private val context: Context,
    private val portfolioDao: PortfolioDao,
    private val watchlistDao: WatchlistDao,
    private val transactionDao: TransactionDao,
    private val stockCacheDao: StockCacheDao,
    private val analysisCacheDao: AnalysisCacheDao,
    private val notificationDao: NotificationDao,
    private val sessionManager: SessionManager,
    private val marketDataRepository: MarketDataRepository,
    private val gson: Gson
) {
    val allPortfolioStocks: Flow<List<StockEntity>> = portfolioDao.getAllStocks()

    val globalPriceUpdates = marketDataRepository.globalPriceUpdates

    fun getCachedSparklineSync(symbol: String): List<Double> {
        return marketDataRepository.getCachedSparklineSync(symbol)
    }

    suspend fun addStockToPortfolio(item: StockPortfolioItem, marketData: MarketData = MarketData()) = withContext(Dispatchers.IO) {
        val existingStock = portfolioDao.getStockBySymbol(item.symbol)
        var companyName = existingStock?.companyName ?: "Unknown"
        var sector = existingStock?.sector ?: "Unknown"

        if (existingStock == null || companyName == "Unknown" || companyName.isBlank() || sector == "Unknown" || sector.isBlank()) {
            marketDataRepository.fetchMetadataCascading(item.symbol)?.let { (name, sec) ->
                companyName = name.ifEmpty { companyName }
                sector = sec.ifEmpty { "Other" }
            }
        }

        portfolioDao.insertStock(
            item.toEntity(
                marketData.price,
                marketData.change,
                marketData.changePercent,
                marketData.previousClose,
                companyName,
                sector
            ).copy(
                timestamp = System.currentTimeMillis(),
                lastUpdated = item.buyDate.ifEmpty { LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE) }
            )
        )
    }

    suspend fun hydrateSparklineCache() = withContext(Dispatchers.IO) {
        val allPortfolio = portfolioDao.getAllStocks().firstOrNull() ?: emptyList()
        val allWatchlist = watchlistDao.getAllWatchlistStocks().firstOrNull() ?: emptyList()
        val allSymbols = (allPortfolio.map { it.symbol.uppercase().trim() } +
                allWatchlist.map { it.symbol.uppercase().trim() }).distinct()

        if (allSymbols.isEmpty()) return@withContext

        val cachedList = stockCacheDao.getStocksCache(allSymbols)

        cachedList.chunked(15).forEach { chunk ->
            chunk.map { cached ->
                async {
                    val s = cached.symbol.uppercase().trim()
                    if (cached.candlesJson != "[]" && cached.candlesJson.isNotEmpty()) {
                        try {
                            val candles = gson.fromJson<List<CandlePointDto>>(cached.candlesJson, object : com.google.gson.reflect.TypeToken<List<CandlePointDto>>() {}.type)
                            marketDataRepository.updateSparklineCache(s, candles.map { it.close })
                        } catch (_: Exception) {}
                    }
                }
            }.awaitAll()
        }
    }

    fun getCachedSparklineDtoSync(symbol: String): List<CandlePointDto> {
        val s = symbol.uppercase().trim()
        
        // Priority 1: Check RAM Cache (Fastest)
        val ram = marketDataRepository.getSparklineCache()[s]
        if (!ram.isNullOrEmpty()) {
            return ram.map { CandlePointDto(close = it, open = it, high = it, low = it, time = "", volume = 0) }
        }

        // Priority 2: Check DB
        val cachedJson = stockCacheDao.getCachedCandlesSync(s)
        return if (cachedJson != null && cachedJson != "[]") {
            try {
                gson.fromJson(cachedJson, object : com.google.gson.reflect.TypeToken<List<CandlePointDto>>() {}.type)
            } catch (_: Exception) {
                emptyList()
            }
        } else {
            emptyList()
        }
    }

    suspend fun updateStockPricesInDb(
        symbol: String, price: Double, change: Double, changePercent: Double = 0.0, prevClose: Double = 0.0,
        prePrice: Double? = null, preChange: Double? = null, postPrice: Double? = null, postChange: Double? = null,
        marketState: String? = null, candlesJson: String? = null
    ) {
        val s = symbol.uppercase().trim()
        updatePriceRAM(s, price, change, changePercent, prevClose, marketState)

        val portfolio = portfolioDao.getStockBySymbol(s)
        val watchlist = watchlistDao.getStockBySymbol(s)
        val cache = stockCacheDao.getStockCache(s)

        if (portfolio != null) portfolioDao.insertStock(
            portfolio.copy(
                currentPrice = price, dailyChange = change, changePercent = changePercent, previousClose = prevClose,
                preMarketPrice = prePrice ?: portfolio.preMarketPrice, preMarketChange = preChange ?: portfolio.preMarketChange,
                postMarketPrice = postPrice ?: portfolio.postMarketPrice, postMarketChange = postChange ?: portfolio.postMarketChange,
                marketState = marketState ?: portfolio.marketState
            )
        )
        if (watchlist != null) watchlistDao.insertStock(
            watchlist.copy(
                lastPrice = price, dailyChange = change, changePercent = changePercent, previousClose = prevClose,
                preMarketPrice = prePrice ?: watchlist.preMarketPrice, preMarketChange = preChange ?: watchlist.preMarketChange,
                postMarketPrice = postPrice ?: watchlist.postMarketPrice, postMarketChange = postChange ?: watchlist.postMarketChange,
                marketState = marketState ?: watchlist.marketState
            )
        )
        if (cache != null) stockCacheDao.insertStockCache(
            cache.copy(
                price = price, change = change, changePercent = changePercent, previousClose = prevClose,
                preMarketPrice = prePrice ?: cache.preMarketPrice, preMarketChange = preChange ?: cache.preMarketChange,
                postMarketPrice = postPrice ?: cache.postMarketPrice, postMarketChange = postChange ?: cache.postMarketChange,
                marketState = marketState ?: cache.marketState,
                candlesJson = candlesJson ?: cache.candlesJson,
                timestamp = System.currentTimeMillis()
            )
        )
    }

    suspend fun updatePriceRAM(
        symbol: String, price: Double, change: Double, pct: Double, prevClose: Double = 0.0, 
        marketState: String? = null,
        prePrice: Double? = null, preChange: Double? = null, postPrice: Double? = null, postChange: Double? = null
    ) {
        val s = symbol.uppercase().trim()
        SessionPriceCache.update(s, price, change, pct, prevClose)

        val isRegularSession = marketState == null || marketState == "REGULAR" || marketState == "ACTIVE"
        if (isRegularSession) {
            val chart = marketDataRepository.getSparklineCache()[s]?.toMutableList()
            if (!chart.isNullOrEmpty()) {
                chart[chart.size - 1] = price
                marketDataRepository.updateSparklineCache(s, chart)
            }
        }
        
        marketDataRepository.globalPriceUpdates.emit(
            PriceUpdate(
                symbol = s, price = price, change = change, changePercent = pct, previousClose = prevClose,
                prePrice = prePrice, preChange = preChange, postPrice = postPrice, postChange = postChange,
                marketState = marketState
            )
        )
    }

    suspend fun updateStockPricesBatch(quotes: List<StockLiveQuoteDto>) = withContext(Dispatchers.IO) {
        if (quotes.isEmpty()) return@withContext
        val symbols = quotes.map { it.symbol.uppercase().trim() }

        val allPortfolio = portfolioDao.getAllStocks().firstOrNull()?.associateBy { it.symbol.uppercase().trim() } ?: emptyMap()
        val allWatchlist = watchlistDao.getAllWatchlistStocks().firstOrNull()?.associateBy { it.symbol.uppercase().trim() } ?: emptyMap()
        val allCache = stockCacheDao.getStocksCache(symbols).associateBy { it.symbol.uppercase().trim() }

        val portfolioBatch = mutableListOf<StockEntity>()
        val watchlistBatch = mutableListOf<WatchlistEntity>()
        val cacheBatch = mutableListOf<StockCacheEntity>()

        quotes.forEach { quote ->
            val s = quote.symbol.uppercase().trim()
            updatePriceRAM(s, quote.price, quote.change, quote.changePercent, quote.previousClose, quote.marketState)

            allPortfolio[s]?.let { 
                portfolioBatch.add(it.copy(
                    currentPrice = quote.price, dailyChange = quote.change, changePercent = quote.changePercent, previousClose = quote.previousClose,
                    preMarketPrice = quote.prePrice ?: it.preMarketPrice, preMarketChange = quote.preChange ?: it.preMarketChange,
                    postMarketPrice = quote.postPrice ?: it.postMarketPrice, postMarketChange = quote.postChange ?: it.postMarketChange,
                    marketState = quote.marketState ?: it.marketState
                )) 
            }
            allWatchlist[s]?.let { 
                watchlistBatch.add(it.copy(
                    lastPrice = quote.price, dailyChange = quote.change, changePercent = quote.changePercent, previousClose = quote.previousClose,
                    preMarketPrice = quote.prePrice ?: it.preMarketPrice, preMarketChange = quote.preChange ?: it.preMarketChange,
                    postMarketPrice = quote.postPrice ?: it.postMarketPrice, postMarketChange = quote.postChange ?: it.postMarketChange,
                    marketState = quote.marketState ?: it.marketState
                )) 
            }

            val existingCache = allCache[s]
            cacheBatch.add(
                StockCacheEntity(
                    symbol = s, price = quote.price, change = quote.change,
                    changePercent = quote.changePercent, previousClose = quote.previousClose,
                    preMarketPrice = quote.prePrice ?: existingCache?.preMarketPrice,
                    preMarketChange = quote.preChange ?: existingCache?.preMarketChange,
                    postMarketPrice = quote.postPrice ?: existingCache?.postMarketPrice,
                    postMarketChange = quote.postChange ?: existingCache?.postMarketChange,
                    marketState = quote.marketState ?: existingCache?.marketState,
                    candlesJson = quote.candlesJson ?: existingCache?.candlesJson ?: "[]",
                    timestamp = System.currentTimeMillis()
                )
            )
        }

        if (portfolioBatch.isNotEmpty()) portfolioDao.insertStocks(portfolioBatch)
        if (watchlistBatch.isNotEmpty()) watchlistDao.insertStocks(watchlistBatch)
        if (cacheBatch.isNotEmpty()) stockCacheDao.insertStocksCache(cacheBatch)
    }

    suspend fun clearAllLocalData() = withContext(Dispatchers.IO) {
        portfolioDao.clearPortfolio()
        watchlistDao.clearWatchlist()
        transactionDao.clearAllTransactions()
        stockCacheDao.clearAll()
        analysisCacheDao.clearAll()
        notificationDao.clearAllNotifications()
        sessionManager.clearSession()
        marketDataRepository.lastPriceSyncTime = 0L
        marketDataRepository.clearSparklineCache()
    }
}
