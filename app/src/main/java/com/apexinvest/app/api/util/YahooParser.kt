package com.apexinvest.app.api.util

import com.apexinvest.app.api.models.CandlePointDto
import com.apexinvest.app.api.models.StockLiveQuoteDto
import com.apexinvest.app.api.models.yahoo.YahooChartResponse
import com.apexinvest.app.api.models.yahoo.YahooQuoteResponse

object YahooParser {
    fun parseV7Response(response: YahooQuoteResponse): List<StockLiveQuoteDto> {
        return response.quoteResponse?.result?.map { data ->
            StockLiveQuoteDto(
                symbol = data.symbol,
                price = data.regularMarketPrice ?: 0.0,
                change = data.regularMarketChange ?: 0.0,
                changePercent = data.regularMarketChangePercent ?: 0.0,
                previousClose = data.regularMarketPreviousClose ?: 0.0,
                open = data.regularMarketOpen ?: 0.0,
                dayHigh = data.regularMarketDayHigh ?: 0.0,
                dayLow = data.regularMarketDayLow ?: 0.0,
                yearHigh = data.fiftyTwoWeekHigh ?: 0.0,
                yearLow = data.fiftyTwoWeekLow ?: 0.0,
                prePrice = data.preMarketPrice,
                preChange = data.preMarketChange,
                postPrice = data.postMarketPrice,
                postChange = data.postMarketChange,
                marketState = data.marketState ?: "CLOSED",
                hasPrePost = data.hasPrePostMarketData ?: true
            )
        } ?: emptyList()
    }

    fun parseToQuote(symbol: String, response: YahooChartResponse, candlesJson: String? = null): StockLiveQuoteDto {
        val result = response.chart?.result?.firstOrNull()
        val meta = result?.meta

        // Numerical data
        val quoteBlock = result?.indicators?.quote?.firstOrNull()

        // Latest close price
        val lastSequencePrice = quoteBlock?.close?.lastOrNull { it != null && it > 0.0 }

        // Current price fallback
        // Price must be regular market price only
        val price = meta?.regularMarketPrice ?: meta?.currentPrice ?: 0.0
        val prevClose = meta?.previousClose ?: meta?.chartPreviousClose ?: meta?.officialPreviousClose ?: 0.0

        val changePercent = if (meta?.percentageChange == 0.0 && price != 0.0 && prevClose != 0.0) {
            ((price - prevClose) / prevClose) * 100.0
        } else {
            meta?.percentageChange ?: 0.0
        }
        val change = if (price != 0.0 && prevClose != 0.0) price - prevClose else 0.0

        val dayHigh = meta?.regularMarketDayHigh ?: 0.0
        val dayLow = meta?.regularMarketDayLow ?: 0.0
        val yearHigh = meta?.fiftyTwoWeekHigh ?: 0.0
        val yearLow = meta?.fiftyTwoWeekLow ?: 0.0

        // Infer market state if missing from exchange hours
        val detectedState = meta?.marketState ?: run {
            val (isOpen, _) = com.apexinvest.app.util.StockMetadataUtils.isMarketOpen(symbol)
            if (isOpen) "REGULAR" else "CLOSED"
        }

        android.util.Log.d("YahooParser", "Meta for $symbol: price=$price, lastSequencePrice=$lastSequencePrice, state=$detectedState (was ${meta?.marketState})")

        val exactOpenPrice = meta?.regularMarketOpen
            ?: quoteBlock?.open?.firstOrNull { it != null && it > 0.0 }
            ?: prevClose

        val isPre = detectedState == "PRE" || detectedState == "PREPRE"
        val isPost = detectedState == "POST" || detectedState == "POSTPOST"
        val isClosed = detectedState == "CLOSED"

        // Extract pre/post market calculations from sequence data
        // ONLY use sequence data if market state explicitly says we are in that session
        // OR if it's CLOSED, we take the last sequence price as the final post-market trade
        val prePrice = meta?.preMarketPrice
            ?: (if (isPre) (lastSequencePrice ?: meta?.extendedMarketPrice) else null)
        val preChange = meta?.preMarketChange
            ?: (if (isPre && prePrice != null) prePrice - prevClose else null)

        val postPrice = meta?.postMarketPrice
            ?: (if (isPost || isClosed) (lastSequencePrice ?: meta?.extendedMarketPrice) else null)
        val postChange = meta?.postMarketChange
            ?: (if ((isPost || isClosed) && postPrice != null) postPrice - (meta?.regularMarketPrice ?: price) else null)

        android.util.Log.d("YahooParser", "Final Result for $symbol: price=$price, pre=$prePrice, post=$postPrice, state=$detectedState")

        return StockLiveQuoteDto(
            symbol = symbol,
            price = price,
            change = change,
            changePercent = changePercent,
            previousClose = prevClose,
            open = exactOpenPrice,
            dayHigh = dayHigh,
            dayLow = dayLow,
            yearHigh = yearHigh,
            yearLow = yearLow,
            prePrice = prePrice,
            preChange = preChange,
            postPrice = postPrice,
            postChange = postChange,
            marketState = detectedState,
            hasPrePost = meta?.hasPrePostMarketData ?: true,
            candlesJson = candlesJson
        )
    }

    fun parseToCandles(response: YahooChartResponse): List<CandlePointDto> {
        val result = response.chart?.result?.firstOrNull() ?: return emptyList()
        val timestamps = result.timestamp ?: return emptyList()
        val quote = result.indicators?.quote?.firstOrNull() ?: return emptyList()

        val candles = mutableListOf<CandlePointDto>()
        for (i in timestamps.indices) {
            val o = quote.open?.getOrNull(i) ?: continue
            val h = quote.high?.getOrNull(i) ?: o
            val l = quote.low?.getOrNull(i) ?: o
            val c = quote.close?.getOrNull(i) ?: o
            val v = quote.volume?.getOrNull(i) ?: 0L // Restored missing volume declaration

            candles.add(CandlePointDto(
                time = timestamps[i].toString(),
                open = o, high = h, low = l, close = c, volume = v
            ))
        }
        return candles
    }

    fun filterRollingWindow(symbol: String, candles: List<CandlePointDto>, response: YahooChartResponse? = null, forcedMarketState: String? = null): List<CandlePointDto> {
        if (candles.isEmpty()) return emptyList()

        val info = com.apexinvest.app.util.StockMetadataUtils.getExchangeInfo(symbol)
        val zoneId = try { java.time.ZoneId.of(info.timezone) } catch (_: Exception) { java.time.ZoneId.of("UTC") }
        
        val meta = response?.chart?.result?.firstOrNull()?.meta
        val detectedState = forcedMarketState?.uppercase() ?: meta?.marketState?.uppercase() ?: "CLOSED"
        
        // Markets are considered active for sliding window in these states
        // We also check our local metadata as Yahoo might say REGULAR during a lunch break
        val (isActuallyOpen, _) = com.apexinvest.app.util.StockMetadataUtils.isMarketOpen(symbol)
        
        val isMarketActive = isActuallyOpen && (detectedState == "REGULAR" || detectedState == "ACTIVE" || 
                           detectedState == "PRE" || detectedState == "POST")

        // Calculate the theoretical maximum window from our metadata (The source of truth for "Full Day")
        val metaOpen = try { java.time.LocalTime.parse(info.openTime) } catch (_: Exception) { java.time.LocalTime.of(9, 30) }
        val metaClose = try { java.time.LocalTime.parse(info.closeTime) } catch (_: Exception) { java.time.LocalTime.of(16, 0) }
        var metaDuration = java.time.Duration.between(metaOpen, metaClose).seconds
        
        if (info.lunchStart != null && info.lunchEnd != null) {
            val lStart = java.time.LocalTime.parse(info.lunchStart)
            val lEnd = java.time.LocalTime.parse(info.lunchEnd)
            metaDuration -= java.time.Duration.between(lStart, lEnd).seconds
        }

        // Window Seconds: Prioritize our metadata duration if it's a known exchange with breaks
        // as Yahoo's reported session duration is often just the current sub-session.
        val windowSeconds = if (info.lunchStart != null) metaDuration else {
            val regularSession = meta?.currentTradingPeriod?.regular
            val yahooDuration = if (regularSession != null && regularSession.end > regularSession.start) {
                regularSession.end - regularSession.start
            } else null

            if (yahooDuration != null && yahooDuration > 3600) {
                if (yahooDuration > metaDuration + 1800) metaDuration else yahooDuration
            } else {
                metaDuration
            }
        }

        // MODE 1: Market is CLOSED/POSTPOST -> Show the FULL LAST SESSION belong to the same local date
        if (!isMarketActive && detectedState != "PREPRE") {
            val lastTs = candles.last().time.toLongOrNull() ?: 0L
            val lastZdt = java.time.ZonedDateTime.ofInstant(java.time.Instant.ofEpochSecond(lastTs), zoneId)
            val lastDate = lastZdt.toLocalDate()
            
            val filtered = candles.filter {
                val ts = it.time.toLongOrNull() ?: 0L
                val zdt = java.time.ZonedDateTime.ofInstant(java.time.Instant.ofEpochSecond(ts), zoneId)
                zdt.toLocalDate() == lastDate
            }
            // If the filtered result is too small (e.g. market just opened or data is sparse), 
            // fallback to rolling window logic to show something useful.
            if (filtered.size > 10) return filtered
        }

        // MODE 2: Market is OPEN (or Fallback) -> Show ROLLING Window of exactly one trading day's accumulation
        var accumulated = 0L
        var startIndex = 0
        
        for (i in candles.size - 1 downTo 1) {
            val t2 = candles[i].time.toLongOrNull() ?: 0L
            val t1 = candles[i - 1].time.toLongOrNull() ?: 0L
            val diff = t2 - t1
            
            // 45 minutes gap threshold to skip lunch/overnight
            if (diff > 0 && diff < 2700) {
                accumulated += diff
            }
            
            if (accumulated >= windowSeconds) {
                startIndex = i - 1
                break
            }
        }

        val rollingFiltered = candles.subList(startIndex, candles.size)
        return rollingFiltered.ifEmpty { candles.takeLast(60.coerceAtMost(candles.size)) }
    }

    fun filterRegularHours(symbol: String, candles: List<CandlePointDto>): List<CandlePointDto> {
        if (candles.isEmpty()) return emptyList()

        val info = com.apexinvest.app.util.StockMetadataUtils.getExchangeInfo(symbol)
        val zoneId = try { java.time.ZoneId.of(info.timezone) } catch (_: Exception) { java.time.ZoneId.of("UTC") }
        val openTime = try { java.time.LocalTime.parse(info.openTime) } catch (_: Exception) { java.time.LocalTime.of(9, 30) }
        val closeTime = try { java.time.LocalTime.parse(info.closeTime) } catch (_: Exception) { java.time.LocalTime.of(16, 0) }
        
        val lunchStart = info.lunchStart?.let { java.time.LocalTime.parse(it) }
        val lunchEnd = info.lunchEnd?.let { java.time.LocalTime.parse(it) }

        return candles.filter { candle ->
            val timestamp = candle.time.toLongOrNull() ?: 0L
            val zdt = java.time.ZonedDateTime.ofInstant(java.time.Instant.ofEpochSecond(timestamp), zoneId)
            val day = zdt.dayOfWeek.value
            if (day > 5) return@filter false

            val time = zdt.toLocalTime()
            val isInRegular = time in openTime..closeTime
            
            if (isInRegular && lunchStart != null && lunchEnd != null) {
                // Exclude lunch break from regular hours chart
                time !in lunchStart..lunchEnd
            } else {
                isInRegular
            }
        }
    }
}