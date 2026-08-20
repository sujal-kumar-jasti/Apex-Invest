package com.apexinvest.app.api

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query
import retrofit2.http.Url

// Micro-metadata DTOs

@Keep
data class TvSearchItem(
    @SerializedName("symbol") val symbol: String,
    @SerializedName("description") val description: String?,
    @SerializedName("type") val type: String?,
    @SerializedName("exchange") val exchange: String?,
    @SerializedName("provider_id") val providerId: String?,
    @SerializedName("sector") val sector: String?,
    @SerializedName("industry") val industry: String?
)

@Keep
data class TvScannerRequest(
    @SerializedName("symbols") val symbols: TvScannerSymbols,
    @SerializedName("columns") val columns: List<String> = listOf("description", "sector", "industry"),
    @SerializedName("query") val query: Map<String, List<String>> = mapOf("types" to emptyList())
)

@Keep
data class TvScannerSymbols(
    @SerializedName("tickers") val tickers: List<String>
)

@Keep
data class TvScannerResponse(
    @SerializedName("data") val data: List<TvScannerDataItem> = emptyList()
)

@Keep
data class TvScannerDataItem(
    @SerializedName("s") val s: String,
    @SerializedName("d") val d: List<String?>
)

// Retrofit interface
interface TradingViewStockApiService {

    @POST
    suspend fun scanSymbols(
        @Url url: String,
        @Body request: TvScannerRequest
    ): TvScannerResponse

    @GET("symbol_search/")
    suspend fun searchSymbols(
        @Query("text") text: String,
        @Query("type") type: String? = null,
        @Query("exchange") exchange: String? = null
    ): List<TvSearchItem>

}