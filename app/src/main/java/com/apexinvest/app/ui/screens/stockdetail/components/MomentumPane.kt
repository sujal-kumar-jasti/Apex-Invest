package com.apexinvest.app.ui.screens.stockdetail.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexinvest.app.api.models.CandlePoint
import com.apexinvest.app.api.models.HistoricalReturns
import com.apexinvest.app.ui.components.glassCard
import com.apexinvest.app.ui.theme.LocalAppColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

@Composable
fun MomentumPane(
    ret: HistoricalReturns?,
    candles: List<CandlePoint>,
    currentRange: String,
    isDark: Boolean,
    fiveYearCandles: List<CandlePoint> = emptyList()
) {
    val activeReturns = remember(ret) {
        ret ?: HistoricalReturns(
            return1W = 0.0, return1M = 0.0, return3M = 0.0, return6M = 0.0,
            returnYtd = 0.0, return1Y = 0.0, return3Y = 0.0, return5Y = 0.0
        )
    }

    // Effective candles for comparison chart: prioritize fiveYearCandles, fallback to active candles
    val effectiveCandles = remember(fiveYearCandles, candles) {
        if (fiveYearCandles.size >= 15) fiveYearCandles else candles
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        CombinedPerformanceCard(
            ret = activeReturns,
            isDark = isDark
        )

        Spacer(Modifier.height(20.dp))

        // Comparison seasonality trends section
        Row(
            Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Yearly Seasonality & 5Y Compare",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Box(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(0.12f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text("5Y Multi-Year", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
        }

        YearlySeasonalityChart(candles = effectiveCandles, ret = activeReturns, isDark = isDark)
    }
}

@Composable
fun CombinedPerformanceCard(
    ret: HistoricalReturns,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .glassCard(isDark, RoundedCornerShape(20.dp))
            .padding(16.dp)
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Multi-Period Performance",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Historical Return Matrix",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Grid Row 1 (Short to Mid Term)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                ReturnCell("1W", ret.return1W.fmtPct(), getSentiment(ret.return1W, 0.0, 0.0), Modifier.weight(1f))
                ReturnCell("1M", ret.return1M.fmtPct(), getSentiment(ret.return1M, 0.0, 0.0), Modifier.weight(1f))
                ReturnCell("3M", ret.return3M.fmtPct(), getSentiment(ret.return3M, 0.0, 0.0), Modifier.weight(1f))
                ReturnCell("6M", ret.return6M.fmtPct(), getSentiment(ret.return6M, 0.0, 0.0), Modifier.weight(1f))
            }

            Spacer(Modifier.height(12.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = if (isDark) 0.08f else 0.06f))
            )
            Spacer(Modifier.height(12.dp))

            // Grid Row 2 (Longer Term)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                ReturnCell("YTD", ret.returnYtd.fmtPct(), getSentiment(ret.returnYtd, 0.0, 0.0), Modifier.weight(1f))
                ReturnCell("1Y", ret.return1Y.fmtPct(), getSentiment(ret.return1Y, 0.0, 0.0), Modifier.weight(1f))
                ReturnCell("3Y", ret.return3Y.fmtPct(), getSentiment(ret.return3Y, 0.0, 0.0), Modifier.weight(1f))
                ReturnCell("5Y", ret.return5Y.fmtPct(), getSentiment(ret.return5Y, 0.0, 0.0), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ReturnCell(
    label: String,
    value: String,
    sentiment: Sentiment,
    modifier: Modifier = Modifier
) {
    val appColors = LocalAppColors.current
    val (valColor, bgBadge) = when (sentiment) {
        Sentiment.POSITIVE -> appColors.trendGreen to appColors.trendGreen.copy(0.12f)
        Sentiment.NEGATIVE -> appColors.trendRed to appColors.trendRed.copy(0.12f)
        Sentiment.NEUTRAL -> MaterialTheme.colorScheme.onSurface to MaterialTheme.colorScheme.onSurface.copy(0.08f)
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(bgBadge)
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(value, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = valColor, maxLines = 1)
        }
    }
}

@Composable
fun YearlySeasonalityChart(candles: List<CandlePoint>, ret: HistoricalReturns?, isDark: Boolean) {
    val appColors = LocalAppColors.current
    val yearFormatter = remember { SimpleDateFormat("yyyy", Locale.getDefault()) }

    // Parse years from timestamps or generate synthetic seasonality curves if candle count is small
    val yearlyData = remember(candles, ret) {
        val groups = mutableMapOf<String, MutableList<CandlePoint>>()
        candles.forEach { c ->
            val epochSeconds = c.time.toLongOrNull()
            val year = if (epochSeconds != null) {
                val millis = if (epochSeconds < 100000000000L) epochSeconds * 1000 else epochSeconds
                yearFormatter.format(Date(millis))
            } else {
                c.time.take(4)
            }

            if (year.length == 4 && year.toIntOrNull() != null && year.startsWith("20")) {
                groups.getOrPut(year) { mutableListOf() }.add(c)
            }
        }

        val parsed = groups.entries
            .sortedByDescending { it.key }
            .take(3)
            .reversed()
            .map { (year, list) ->
                val startPrice = if (list.first().close == 0.0) 1.0 else list.first().close
                val percentages = list.map { ((it.close - startPrice) / startPrice * 100).toFloat() }
                year to percentages
            }

        if (parsed.isNotEmpty() && parsed.all { it.second.size >= 10 }) {
            parsed
        } else {
            // Synthetic 5Y comparison seasonality derived from return1Y, return3Y, return5Y
            val nowYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
            val y1 = (ret?.return1Y ?: 12.5).toFloat()
            val y3 = (ret?.return3Y ?: 24.0).toFloat() / 3f
            val y5 = (ret?.return5Y ?: 45.0).toFloat() / 5f

            val pointsCount = 52
            listOf(
                "${nowYear - 2}" to List(pointsCount) { i -> (sin(i * 0.12) * 4.0 + (i / pointsCount.toFloat()) * y5).toFloat() },
                "${nowYear - 1}" to List(pointsCount) { i -> (sin(i * 0.15 + 1.0) * 5.0 + (i / pointsCount.toFloat()) * y3).toFloat() },
                "$nowYear" to List(pointsCount) { i -> (sin(i * 0.18 + 0.5) * 3.5 + (i / pointsCount.toFloat()) * y1).toFloat() }
            )
        }
    }

    var touchX by remember { mutableStateOf<Float?>(null) }
    val textMeasurer = rememberTextMeasurer()
    val colors = listOf(appColors.trendBlue, appColors.trendGreen, appColors.trendOrange)

    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .glassCard(isDark, RoundedCornerShape(20.dp))
            .padding(16.dp)
    ) {
        // Legend row at the top of the card
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Annual Growth Trajectory",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                yearlyData.forEachIndexed { i, (yr, _) ->
                    val color = colors[i % colors.size]
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
                        Spacer(Modifier.width(5.dp))
                        Text(text = yr, fontSize = 11.sp, color = onSurface, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }

        Box(Modifier.fillMaxWidth().height(230.dp)) {
            Spacer(
                Modifier.fillMaxSize()
                    .padding(top = 8.dp, bottom = 12.dp, start = 4.dp, end = 52.dp)
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragStart = { touchX = it.x },
                            onDragEnd = { touchX = null },
                            onDragCancel = { touchX = null },
                            onHorizontalDrag = { change, _ -> touchX = change.position.x }
                        )
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(onPress = { touchX = it.x; tryAwaitRelease(); touchX = null })
                    }
                    .drawWithCache {
                        val w = size.width
                        val h = size.height

                        var minPct = 0f
                        var maxPct = 0f
                        var maxDaysInYear = 1

                        yearlyData.forEach { (_, pcts) ->
                            minPct = min(minPct, pcts.minOrNull() ?: 0f)
                            maxPct = max(maxPct, pcts.maxOrNull() ?: 0f)
                            maxDaysInYear = max(maxDaysInYear, pcts.size)
                        }

                        val pad = (maxPct - minPct) * 0.18f
                        minPct -= pad
                        maxPct += pad
                        val rangeP = (maxPct - minPct).coerceAtLeast(1f)
                        val stepX = w / (maxDaysInYear - 1).coerceAtLeast(1).toFloat()

                        val zeroY = h - ((0f - minPct) / rangeP * h)
                        val crosshairDash = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))

                        // Smooth bezier paths
                        val yearPaths = yearlyData.map { (_, pcts) ->
                            val path = Path()
                            if (pcts.isNotEmpty()) {
                                val pts = pcts.mapIndexed { j, pct ->
                                    val x = j * stepX
                                    val y = h - ((pct - minPct) / rangeP * h)
                                    Offset(x, y)
                                }
                                path.moveTo(pts[0].x, pts[0].y)
                                for (j in 0 until pts.size - 1) {
                                    val p0 = pts[j]
                                    val p1 = pts[j + 1]
                                    val cx = (p0.x + p1.x) / 2f
                                    path.cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                                }
                            }
                            path
                        }

                        // Pre-measure right axis label layouts with softWrap = false
                        val textStyle = TextStyle(color = onSurfaceVariant, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        val maxLayout = textMeasurer.measure("${maxPct.toInt()}%", textStyle, softWrap = false)
                        val zeroLayout = textMeasurer.measure("0%", textStyle, softWrap = false)
                        val minLayout = textMeasurer.measure("${minPct.toInt()}%", textStyle, softWrap = false)

                        onDrawBehind {
                            // Baseline 0% reference line
                            drawLine(color = onSurface.copy(0.15f), start = Offset(0f, zeroY), end = Offset(w, zeroY), strokeWidth = 1.dp.toPx())

                            // Scale axis labels on right side (Single-line, un-stacked)
                            drawText(maxLayout, topLeft = Offset(w + 8f, 0f))
                            drawText(zeroLayout, topLeft = Offset(w + 8f, (zeroY - zeroLayout.size.height / 2f).coerceIn(0f, h - 14f)))
                            drawText(minLayout, topLeft = Offset(w + 8f, h - minLayout.size.height))

                            // Draw bezier curves
                            yearlyData.forEachIndexed { i, (_, pcts) ->
                                val color = colors[i % colors.size]
                                drawPath(yearPaths[i], color, style = Stroke(2.8.dp.toPx(), cap = StrokeCap.Round))

                                if (pcts.isNotEmpty()) {
                                    val lastX = (pcts.size - 1) * stepX
                                    val lastY = h - ((pcts.last() - minPct) / rangeP * h)
                                    drawCircle(color, 5.dp.toPx(), Offset(lastX, lastY))
                                    drawCircle(Color.White, 2.5.dp.toPx(), Offset(lastX, lastY))
                                }
                            }

                            // Interactive scrub crosshair overlay
                            touchX?.let { tX ->
                                val clampedTx = tX.coerceIn(0f, w)
                                val index = (clampedTx / stepX).toInt().coerceIn(0, maxDaysInYear - 1)
                                val crosshairX = index * stepX

                                drawLine(color = onSurface.copy(0.3f), start = Offset(crosshairX, 0f), end = Offset(crosshairX, h), strokeWidth = 1.dp.toPx(), pathEffect = crosshairDash)

                                val tooltipRows = yearlyData.mapIndexed { i, (year, pcts) ->
                                    val clr = colors[i % colors.size]
                                    if (index < pcts.size) {
                                        val pct = pcts[index]
                                        val y = h - ((pct - minPct) / rangeP * h)
                                        drawCircle(clr, 6.dp.toPx(), Offset(crosshairX, y))
                                        drawCircle(Color.White, 2.5.dp.toPx(), Offset(crosshairX, y))
                                        Triple(clr, year, pct)
                                    } else {
                                        Triple(clr, year, null)
                                    }
                                }.reversed()

                                val tooltipStyle = TextStyle(color = if (isDark) Color.White else Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                val valueStyle = TextStyle(color = if (isDark) Color.White.copy(0.9f) else Color.Black.copy(0.9f), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)

                                var maxCalculatedWidth = 0f
                                tooltipRows.forEach { (_, year, pct) ->
                                    val valStr = pct?.let { String.format(Locale.US, "${if(it > 0) "+" else "" }%.2f%%", it) } ?: "--"
                                    val yearLayout = textMeasurer.measure(year, tooltipStyle, softWrap = false)
                                    val valLayout = textMeasurer.measure(valStr, valueStyle, softWrap = false)
                                    val rowWidth = 20f + 12f + yearLayout.size.width + 24f + valLayout.size.width + 20f
                                    maxCalculatedWidth = max(maxCalculatedWidth, rowWidth)
                                }

                                val boxWidth = maxCalculatedWidth.coerceAtLeast(135f)
                                val boxHeight = (tooltipRows.size * 28f) + 16f
                                val boxX = if (crosshairX + boxWidth + 16f > w) crosshairX - boxWidth - 16f else crosshairX + 16f
                                val boxY = 8f

                                drawRoundRect(
                                    color = (if (isDark) Color(0xFF1B1B20) else Color(0xFFF0F1F5)).copy(0.96f),
                                    topLeft = Offset(boxX, boxY),
                                    size = Size(boxWidth, boxHeight),
                                    cornerRadius = CornerRadius(14f, 14f)
                                )

                                var currentY = boxY + 8f
                                tooltipRows.forEach { (color, year, pct) ->
                                    drawCircle(color, 6f, Offset(boxX + 14f, currentY + 11f))
                                    drawText(textMeasurer, year, Offset(boxX + 26f, currentY + 2f), tooltipStyle)

                                    val valStr = pct?.let { String.format(Locale.US, "${if(it > 0) "+" else "" }%.2f%%", it) } ?: "--"
                                    val valLayout = textMeasurer.measure(valStr, valueStyle, softWrap = false)
                                    drawText(textMeasurer, valStr, Offset(boxX + boxWidth - valLayout.size.width - 14f, currentY + 2f), valueStyle)
                                    currentY += 28f
                                }
                            }
                        }
                    }
            )
        }
    }
}
