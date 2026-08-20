package com.apexinvest.app.api

import androidx.annotation.Keep
import com.apexinvest.app.api.models.yahoo.YahooChartResponse
import com.apexinvest.app.api.models.yahoo.YahooQuoteResponse
import com.google.gson.annotations.SerializedName
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

@Keep
data class YahooSearchResponse(
    @SerializedName("count") val count: Int,
    @SerializedName("quotes") val quotes: List<YahooSearchQuote> = emptyList()
)

@Keep
data class YahooSearchQuote(
    @SerializedName("symbol") val symbol: String,
    @SerializedName("shortname") val shortName: String?,
    @SerializedName("longname") val longName: String?,
    @SerializedName("exchange") val exchange: String?,
    @SerializedName("quoteType") val quoteType: String?,
    @SerializedName("typeDisp") val typeDisp: String?
)

interface YahooFinanceApiService {

    @GET("v1/finance/search")
    suspend fun searchStocks(
        @Query("q") query: String,
        @Query("quotesCount") quotesCount: Int = 10,
        @Query("newsCount") newsCount: Int = 0,
        @Query("enableFuzzyQuery") enableFuzzy: Boolean = true
    ): YahooSearchResponse

    @retrofit2.http.Headers("Cache-Control: no-cache", "Pragma: no-cache")
    @GET("v8/finance/chart/{symbol}")
    suspend fun getLivePriceAndChart(
        @Path("symbol") symbol: String,
        @Query("interval") interval: String = "1m",
        @Query("range") range: String = "1d",
        @Query("includePrePost") includePrePost: Boolean = false,
        @Query("crumb") crumb: String? = null,
        @Query("nocache") timestamp: Long = System.currentTimeMillis()
    ): YahooChartResponse

    /**
     * Fetch live quotes for multiple symbols.
     */
    @retrofit2.http.Headers("Cache-Control: no-cache", "Pragma: no-cache")
    @GET("v7/finance/quote")
    suspend fun getQuotes(
        @Query("symbols") symbols: String,
        @Query("crumb") crumb: String? = null,
        @Query("nocache") timestamp: Long = System.currentTimeMillis()
    ): YahooQuoteResponse

    /**
     * Fetch current quote only.
     */
    @Deprecated("Use getQuotes(symbol) for more efficient price updates")
    @GET("v8/finance/chart/{symbol}")
    suspend fun getLivePriceOnly(
        @Path("symbol") symbol: String,
        @Query("interval") interval: String = "1m",
        @Query("range") range: String = "1d",
        @Query("includePrePost") includePrePost: Boolean = true
    ): YahooChartResponse
}
