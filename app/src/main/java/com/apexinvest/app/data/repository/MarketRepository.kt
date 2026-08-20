package com.apexinvest.app.data.repository

import com.apexinvest.app.api.YahooFinanceApiService
import com.apexinvest.app.data.model.CommodityDto
import com.apexinvest.app.data.model.SearchResultDto
import com.apexinvest.app.data.model.TrendingStockDto
import com.apexinvest.app.data.remote.ApexInvestApiService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MarketRepository(
    private val api: ApexInvestApiService,
    private val yahooFinanceApiService: YahooFinanceApiService
) {

    // Search Stocks
    suspend fun search(query: String): List<SearchResultDto> = withContext(Dispatchers.IO) {
        try {
            val response = yahooFinanceApiService.searchStocks(query)
            response.quotes.map {
                SearchResultDto(
                    symbol = it.symbol,
                    name = it.shortName ?: it.longName,
                    exchange = it.exchange,
                    type = it.typeDisp ?: it.quoteType
                )
            }
        } catch (e: Exception) {
            // Fallback to existing API if Yahoo fails
            api.searchStocks(query)
        }
    }

    // Get Trending
    suspend fun getTrending(): List<TrendingStockDto> = withContext(Dispatchers.IO) {
        api.getTrendingStocks()
    }

    // Get Commodities
    suspend fun getCommodities(): List<CommodityDto> = withContext(Dispatchers.IO) {
        api.getCommodities()
    }

    // Get Global Indices
    suspend fun getGlobalIndices(): List<CommodityDto> = withContext(Dispatchers.IO) {
        api.getGlobalIndices()
    }
}