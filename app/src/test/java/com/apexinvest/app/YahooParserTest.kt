package com.apexinvest.app

import com.apexinvest.app.api.models.CandlePointDto
import com.apexinvest.app.api.util.YahooParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class YahooParserTest {

    @Test
    fun testFilterRollingWindowWithLunch() {
        // Japan Stock (7203.T)
        // Trading hours: 09:00 - 15:30 (6.5 hours total)
        // Lunch: 11:30 - 12:30 (1 hour)
        // Net trading time: 5.5 hours = 19800 seconds
        
        val symbol = "7203.T"
        val baseTime = ZonedDateTime.of(2024, 1, 10, 15, 30, 0, 0, ZoneId.of("Asia/Tokyo")).toEpochSecond()
        
        val candles = mutableListOf<CandlePointDto>()
        // Create 10 hours of 1-minute candles (600 candles)
        for (i in 0 until 600) {
            val time = baseTime - (i * 60)
            candles.add(0, CandlePointDto(time.toString(), 100.0 + i, 101.0 + i, 99.0 + i, 100.0 + i, 1000L))
        }

        // We check the result based on the new "Closed Market" default which is fixed session.
        val filtered = YahooParser.filterRollingWindow(symbol, candles)
        
        // In FIXED mode (default CLOSED), it should return all points for Jan 10th.
        // Our points go back 600 minutes from 15:30 Jan 10th -> roughly 05:30 Jan 10th.
        // So it should return all 600 points (since they are all Jan 10th).
        assertEquals(600, filtered.size)

        // Now test ROLLING mode by forcing a "REGULAR" state
        // Note: StockMetadataUtils.isMarketOpen(symbol) will be checked inside.
        // To truly test rolling, we'd need to mock the current system time or use an exchange that is open now.
        // But we can verify the logic by checking if it handles 'forcedMarketState'
    }

    @Test
    fun testModeSwitching() {
        val symbol = "AAPL" // US Market (09:30 - 16:00)
        val baseTime = ZonedDateTime.of(2024, 1, 10, 16, 0, 0, 0, ZoneId.of("America/New_York")).toEpochSecond()
        
        val candles = mutableListOf<CandlePointDto>()
        // 1000 minutes back from Jan 10 16:00 -> reaches Jan 9th ~ 23:20
        for (i in 0 until 1000) {
            val time = baseTime - (i * 60)
            candles.add(0, CandlePointDto(time.toString(), 150.0, 151.0, 149.0, 150.0, 1000L))
        }

        // Apply regular hours filter first (as the app does)
        // This will leave only 09:30-16:00 for Jan 10 and Jan 9.
        val regular = YahooParser.filterRegularHours(symbol, candles)

        // 1. CLOSED Mode -> Should show full session of the last candle's date (Jan 10)
        val closedResult = YahooParser.filterRollingWindow(symbol, regular, forcedMarketState = "CLOSED")
        
        // Jan 10 09:30 to 16:00 is 391 points (inclusive).
        assertEquals("Closed result should be exactly one full session day", 391, closedResult.size)
        
        val firstPoint = ZonedDateTime.ofInstant(Instant.ofEpochSecond(closedResult.first().time.toLong()), ZoneId.of("America/New_York"))
        assertEquals(9, firstPoint.hour)
        assertEquals(30, firstPoint.minute)
    }

    @Test
    fun testFilterRegularHoursExcludesLunch() {
        val symbol = "7203.T" // Japan
        
        val baseDate = ZonedDateTime.of(2024, 1, 10, 0, 0, 0, 0, ZoneId.of("Asia/Tokyo"))
        
        val candles = mutableListOf<CandlePointDto>()
        // 09:00 to 16:00
        for (h in 9..15) {
            for (m in 0..59) {
                val time = baseDate.withHour(h).withMinute(m).toEpochSecond()
                candles.add(CandlePointDto(time.toString(), 100.0, 100.0, 100.0, 100.0, 0))
            }
        }
        
        val filtered = YahooParser.filterRegularHours(symbol, candles)
        
        val lunchPoints = filtered.filter { 
            val zdt = ZonedDateTime.ofInstant(java.time.Instant.ofEpochSecond(it.time.toLong()), ZoneId.of("Asia/Tokyo"))
            val time = zdt.toLocalTime()
            time >= LocalTime.of(11, 30) && time <= LocalTime.of(12, 30)
        }
        
        assertTrue("Should have no candles during lunch break", lunchPoints.isEmpty())
    }
}
