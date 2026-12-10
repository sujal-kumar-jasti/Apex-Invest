package com.apexinvest.app.data.repository

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.apexinvest.app.api.CurrencyApiService
import com.apexinvest.app.api.TradingViewStockApiService
import com.apexinvest.app.api.YahooFinanceApiService
import com.apexinvest.app.api.models.CandlePointDto
import com.apexinvest.app.api.models.PriceUpdate
import com.apexinvest.app.api.models.StockLiveQuoteDto
import com.apexinvest.app.api.models.StockSearchResult
import com.apexinvest.app.api.util.YahooAuthManager
import com.apexinvest.app.api.util.YahooParser
import com.apexinvest.app.util.StockMetadataUtils
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

class MarketDataRepository(
    private val context: Context,
    private val yahooFinanceApiService: YahooFinanceApiService,
    private val tradingViewApiService: TradingViewStockApiService,
    private val currencyApiService: CurrencyApiService,
    private val gson: Gson
) {
    private val tag = "MarketDataRepository"
    val globalPriceUpdates = MutableSharedFlow<PriceUpdate>(extraBufferCapacity = 128)
    var lastPriceSyncTime = 0L
    private var cachedRatesMap: Map<String, Double> = loadPersistedRates()

    private fun loadPersistedRates(): Map<String, Double> {
        return try {
            val json = context.getSharedPreferences("currency_rates_cache", Context.MODE_PRIVATE)
                .getString("rates_json", null)
            if (!json.isNullOrBlank()) {
                val type = object : TypeToken<Map<String, Double>>() {}.type
                val map: Map<String, Double>? = gson.fromJson(json, type)
                if (!map.isNullOrEmpty() && map.containsKey("INR")) return map
            }
            mapOf("INR" to DEFAULT_INR_RATE, "USD" to 1.0)
        } catch (_: Exception) {
            mapOf("INR" to DEFAULT_INR_RATE, "USD" to 1.0)
        }
    }

    private fun persistRates(rates: Map<String, Double>) {
        try {
            context.getSharedPreferences("currency_rates_cache", Context.MODE_PRIVATE).edit {
                putString("rates_json", gson.toJson(rates))
            }
        } catch (_: Exception) {}
    }
    private val sparklineMemCache = ConcurrentHashMap<String, List<Double>>()

    fun getSparklineCache(): Map<String, List<Double>> = sparklineMemCache

    fun getCachedSparklineSync(symbol: String): List<Double> {
        return sparklineMemCache[symbol.uppercase().trim()] ?: emptyList()
    }

    fun updateSparklineCache(symbol: String, prices: List<Double>) {
        sparklineMemCache[symbol.uppercase().trim()] = prices
    }

    fun clearSparklineCache() {
        sparklineMemCache.clear()
    }

    suspend fun fetchMetadataCascading(symbol: String): Pair<String, String>? = withContext(Dispatchers.IO) {
        val info = StockMetadataUtils.getExchangeInfo(symbol)
        val tvPrefix = info.tvPrefix
        val region = StockMetadataUtils.getRegionForScanner(tvPrefix)
        val cleanSym = symbol.uppercase().split(".")[0]
        val tvTicker = "${tvPrefix.uppercase()}:$cleanSym"

        // Layer 1: TradingView Scanner (Deep Scan)
        try {
            val url = "https://scanner.tradingview.com/$region/scan"
            val request = com.apexinvest.app.api.TvScannerRequest(com.apexinvest.app.api.TvScannerSymbols(listOf(tvTicker)))
            val response = tradingViewApiService.scanSymbols(url, request)
            if (response.data.isNotEmpty()) {
                val d = response.data[0].d
                val name = d.getOrNull(0) ?: "Unknown"
                val sector = d.getOrNull(1) ?: "Unknown"
                if (name != "Unknown" || sector != "Unknown") {
                    return@withContext name to sector
                }
            }
        } catch (_: Exception) {}

        // Layer 2: TradingView Symbol Search (Fallback)
        try {
            val formattedSymbol = StockMetadataUtils.getFormattedSymbol(symbol)
            val results = tradingViewApiService.searchSymbols(text = formattedSymbol)
            val match = results.find { it.symbol == symbol || "${it.exchange}:${it.symbol}" == formattedSymbol } ?: results.firstOrNull()
            if (match != null) {
                return@withContext (match.description ?: symbol) to (match.sector ?: "Other")
            }
        } catch (_: Exception) {}

        // Layer 3: Yahoo Finance Search (Ultimate Fallback)
        try {
            val yahooResults = yahooFinanceApiService.searchStocks(symbol)
            val match = yahooResults.quotes.find { it.symbol.equals(symbol, ignoreCase = true) } ?: yahooResults.quotes.firstOrNull()
            if (match != null) {
                return@withContext (match.shortName ?: match.longName ?: symbol) to (match.typeDisp ?: "Asset")
            }
        } catch (_: Exception) {}

        null
    }

    suspend fun fetchLivePriceOnly(
        symbol: String,
        cachedCandlesJson: String,
        cachedTimestamp: Long,
        forceNetwork: Boolean = false
    ): StockLiveQuoteDto? = withContext(Dispatchers.IO) {
        val s = symbol.uppercase().trim()
        val now = System.currentTimeMillis()

        val isMarketActive = StockMetadataUtils.isExtendedMarketActive(s)
        val hasGoodSparkline = cachedCandlesJson.isNotBlank() && cachedCandlesJson != "[]" && cachedCandlesJson.length > 500

        // Only skip if NOT forced and market is truly closed (and we have cache)
        if (!isMarketActive && hasGoodSparkline && !forceNetwork && lastPriceSyncTime > 0) {
            return@withContext StockLiveQuoteDto(
                s, 0.0, 0.0, 0.0, // These will be filled from cache by caller or returned as is
                0.0, 0.0, 0.0, 0.0, 0.0, 0.0,
                candlesJson = cachedCandlesJson
            )
        }

        val isSessionOutdated = StockMetadataUtils.isNewSessionStarted(s, cachedTimestamp)

        if (!isSessionOutdated && cachedTimestamp > 0 && (now - cachedTimestamp < 4_000L) && !forceNetwork) {
            return@withContext StockLiveQuoteDto(
                s, 0.0, 0.0, 0.0,
                0.0, 0.0, 0.0, 0.0, 0.0, 0.0,
                candlesJson = cachedCandlesJson
            )
        }

        try {
            val isFirstSessionSync = lastPriceSyncTime == 0L
            val shouldFetchHeavyChart = cachedCandlesJson.isBlank() ||
                    cachedCandlesJson == "[]" || cachedCandlesJson.length < 300 ||
                    isSessionOutdated || (forceNetwork && isFirstSessionSync)

            val crumb = YahooAuthManager.getCrumb()

            val yahooResponse = if (shouldFetchHeavyChart) {
                // Initial load: Get 2 days of data with Pre/Post hours for chart + metadata
                yahooFinanceApiService.getLivePriceAndChart(s, interval = "5m", range = "2d", includePrePost = true, crumb = crumb, timestamp = now)
            } else {
                // Real-time Ticker: Use v7/quote for the absolute latest trade metadata.
                // This endpoint is much more responsive than the chart API for high-frequency polling.
                yahooFinanceApiService.getQuotes(s, crumb = crumb, timestamp = now)
            }

            val quoteData = if (yahooResponse is com.apexinvest.app.api.models.yahoo.YahooChartResponse) {
                YahooParser.parseToQuote(s, yahooResponse)
            } else {
                YahooParser.parseV7Response(yahooResponse as com.apexinvest.app.api.models.yahoo.YahooQuoteResponse)
                    .firstOrNull { it.symbol.equals(s, ignoreCase = true) } ?: return@withContext null
            }

            if (quoteData.price <= 0.0) return@withContext null

            var resultCandlesJson = cachedCandlesJson

            if (shouldFetchHeavyChart || forceNetwork) {
                if (yahooResponse is com.apexinvest.app.api.models.yahoo.YahooChartResponse) {
                    val fullCandles = YahooParser.parseToCandles(yahooResponse)
                    val regular = YahooParser.filterRegularHours(s, fullCandles)
                    val filtered = YahooParser.filterRollingWindow(s, regular, yahooResponse, forcedMarketState = quoteData.marketState)
                    if (filtered.isNotEmpty()) {
                        resultCandlesJson = gson.toJson(filtered)
                        sparklineMemCache[s] = filtered.map { it.close }
                    }
                }
            } else {
                // Background price sync logic
                val marketState = quoteData.marketState?.uppercase() ?: "CLOSED"
                val isRegularSession = marketState == "REGULAR" || marketState == "ACTIVE"

                if (isRegularSession) {
                    try {
                        val listType = object : com.google.gson.reflect.TypeToken<MutableList<CandlePointDto>>() {}.type
                        val existingCandles: MutableList<CandlePointDto> = if (resultCandlesJson.isNotBlank() && resultCandlesJson != "[]") {
                            gson.fromJson(resultCandlesJson, listType)
                        } else mutableListOf()

                        val newPoint = CandlePointDto(
                            time = (now / 1000).toString(),
                            open = quoteData.price,
                            high = quoteData.price,
                            low = quoteData.price,
                            close = quoteData.price,
                            volume = 0
                        )

                        existingCandles.add(newPoint)
                        val filtered = YahooParser.filterRollingWindow(s, existingCandles, forcedMarketState = quoteData.marketState)
                        resultCandlesJson = gson.toJson(filtered)
                        sparklineMemCache[s] = filtered.map { it.close }
                    } catch (e: Exception) {
                        Log.e(tag, "Incremental chart update failed for $s", e)
                    }
                }
            }

            quoteData.copy(candlesJson = resultCandlesJson)
        } catch (e: Exception) {
            Log.e(tag, "fetchLivePriceOnly failed for $s", e)
            null
        }
    }

    suspend fun syncLatestQuotesBatch(symbols: List<String>): List<StockLiveQuoteDto> = withContext(Dispatchers.IO) {
        if (symbols.isEmpty()) return@withContext emptyList()
        try {
            val symbolsString = symbols.joinToString(",")
            val crumb = YahooAuthManager.getCrumb()
            val yahooResponse = yahooFinanceApiService.getQuotes(symbolsString, crumb = crumb)
            YahooParser.parseV7Response(yahooResponse)
        } catch (e: Exception) {
            Log.e(tag, "Light batch sync failed", e)
            emptyList()
        }
    }

    suspend fun getConversionRates(forceRefresh: Boolean = false): Map<String, Double> = withContext(Dispatchers.IO) {
        if (!forceRefresh && cachedRatesMap.size > 2 && cachedRatesMap.containsKey("INR")) {
            return@withContext cachedRatesMap
        }
        try {
            val response = currencyApiService.getExchangeRates("USD")
            if (response.rates.isNotEmpty()) {
                cachedRatesMap = response.rates
                persistRates(response.rates)
            }
            cachedRatesMap
        } catch (_: Exception) {
            cachedRatesMap
        }
    }

    suspend fun searchStocks(query: String): List<StockSearchResult> = withContext(Dispatchers.IO) {
        try {
            val response = yahooFinanceApiService.searchStocks(query)
            response.quotes.map {
                StockSearchResult(
                    symbol = it.symbol,
                    name = it.shortName ?: it.longName ?: it.symbol,
                    type = it.typeDisp ?: it.quoteType ?: "Unknown",
                    exchange = it.exchange ?: ""
                )
            }
        } catch (e: Exception) {
            Log.e(tag, "Search failed for $query", e)
            emptyList()
        }
    }

    fun getUnifiedRates(): Map<String, Double> {
        if (cachedRatesMap.size <= 2) {
            cachedRatesMap = loadPersistedRates()
        }
        return cachedRatesMap
    }

    fun getConversionRate(): Double = cachedRatesMap["INR"] ?: DEFAULT_INR_RATE

    companion object {
        private const val DEFAULT_INR_RATE = 84.0
    }
}

