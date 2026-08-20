package com.apexinvest.app.api.util

import okhttp3.Interceptor
import okhttp3.Response

class TradingViewInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()
        
        // Add headers required by TradingView's symbol-search API
        val newRequest = originalRequest.newBuilder()
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36")
            .header("Origin", "https://www.tradingview.com")
            .header("Referer", "https://www.tradingview.com/")
            .header("Accept", "application/json")
            .build()

        return chain.proceed(newRequest)
    }
}
