package com.apexinvest.app.ui.widgets

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.*
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.*
import androidx.glance.appwidget.action.actionSendBroadcast
import androidx.glance.appwidget.action.actionRunCallback
import android.content.Intent
import androidx.glance.layout.*
import androidx.glance.text.*
import androidx.glance.unit.ColorProvider
import com.apexinvest.app.ui.theme.TrendGreen
import com.apexinvest.app.ui.theme.TrendRed
import com.apexinvest.app.ApexApplication
import com.apexinvest.app.MainActivity
import com.apexinvest.app.R
import kotlinx.coroutines.flow.first
import java.util.Locale

import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.currentState
import androidx.datastore.preferences.core.Preferences
import com.apexinvest.app.api.models.UnifiedPortfolioStats
import com.apexinvest.app.data.util.WidgetUpdaterService.Companion.WIDGET_SNAPSHOT_KEY
import com.google.gson.Gson

class PortfolioStatusWidget : GlanceAppWidget() {
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appContext = context.applicationContext as ApexApplication
        val statsRepository = appContext.container.portfolioStatsRepository

        provideContent {
            val prefs = currentState<Preferences>()
            val stateJson = prefs[WIDGET_SNAPSHOT_KEY]

            var stats: UnifiedPortfolioStats? = if (stateJson != null) {
                try { Gson().fromJson(stateJson, UnifiedPortfolioStats::class.java) } catch(_: Exception) { null }
            } else null

            // Fallback chain
            if (stats == null) {
                stats = statsRepository.getWidgetSnapshot()
            }
            
            if (stats == null) {
                // Emergency Calculation (Last resort)
                stats = kotlinx.coroutines.runBlocking { statsRepository.getUnifiedPortfolioStats() }
            }

            Log.d("PortfolioStatusWidget", "WIDGET_UI_DRAW: Value $[${stats.totalValue}] (State=${stateJson != null})")

            GlanceTheme {
                PortfolioWidgetContent(
                    totalValue = stats.totalValue,
                    dailyChange = stats.dailyGain,
                    currencySymbol = stats.currencySymbol,
                    topHoldings = stats.topHoldings.take(3)
                )
            }
        }
    }

    @Composable
    private fun PortfolioWidgetContent(
        totalValue: Double,
        dailyChange: Double,
        currencySymbol: String,
        topHoldings: List<com.apexinvest.app.viewmodel.StockAllocation>
    ) {
        val isPositive = dailyChange >= 0
        val trendColor = if (isPositive) TrendGreen else TrendRed

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.background)
                .padding(12.dp)
                .appWidgetBackground()
                .cornerRadius(28.dp)
                .clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.Top,
            horizontalAlignment = Alignment.Start
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = "Portfolio Total",
                        style = TextStyle(
                            color = GlanceTheme.colors.onSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                    Text(
                        text = "$currencySymbol${String.format(Locale.US, "%.2f", totalValue)}",
                        style = TextStyle(
                            color = GlanceTheme.colors.onSurface,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
                
                Image(
                    provider = ImageProvider(R.drawable.ic_refresh),
                    contentDescription = "Refresh",
                    modifier = GlanceModifier
                        .size(32.dp)
                        .padding(4.dp)
                        .clickable(actionRunCallback<RefreshPortfolioAction>()),
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.primary)
                )
            }

            Spacer(GlanceModifier.height(8.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                val sign = if (isPositive) "+" else ""
                Text(
                    text = "$sign$currencySymbol${String.format(Locale.US, "%.2f", dailyChange)} (24h)",
                    style = TextStyle(
                        color = ColorProvider(trendColor),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            Spacer(GlanceModifier.height(12.dp))

            // Premium Holdings Row with Doughnut Chart
            Row(
                modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val chartBitmap = WidgetUtils.drawDoughnutChart(
                    120, 120, 
                    topHoldings.map { it.value }.let { it.ifEmpty { listOf(0.0) } },
                    false
                )
                
                Image(
                    provider = ImageProvider(chartBitmap),
                    contentDescription = "Allocation Chart",
                    modifier = GlanceModifier.size(60.dp)
                )

                Spacer(GlanceModifier.width(12.dp))

                Column(modifier = GlanceModifier.defaultWeight()) {
                    topHoldings.forEach { holding ->
                        Row(
                            modifier = GlanceModifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = holding.symbol,
                                modifier = GlanceModifier.defaultWeight(),
                                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "${String.format(Locale.US, "%.1f", holding.percent * 100)}%",
                                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 10.sp)
                            )
                        }
                    }
                }
            }
        }
    }
}

class PortfolioStatusWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PortfolioStatusWidget()
}
