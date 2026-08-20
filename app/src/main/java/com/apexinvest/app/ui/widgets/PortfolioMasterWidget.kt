package com.apexinvest.app.ui.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.currentState
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.apexinvest.app.ApexApplication
import com.apexinvest.app.MainActivity
import com.apexinvest.app.R
import com.apexinvest.app.api.models.UnifiedPortfolioStats
import com.apexinvest.app.ui.theme.TrendGreen
import com.apexinvest.app.ui.theme.TrendRed
import com.apexinvest.app.data.util.WidgetUpdaterService.Companion.WIDGET_SNAPSHOT_KEY
import com.google.gson.Gson
import java.util.Locale

class PortfolioMasterWidget : GlanceAppWidget() {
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

            android.util.Log.d("PortfolioMasterWidget", "WIDGET_UI_DRAW: Value $[${stats.totalValue}] (State=${stateJson != null})")

            GlanceTheme {
                MasterWidgetContent(
                    totalValue = stats.totalValue,
                    dailyChange = stats.dailyGain,
                    currencySymbol = stats.currencySymbol,
                    topHoldings = stats.topHoldings,
                    dnaScore = stats.dnaScore,
                    mood = stats.marketMood
                )
            }
        }
    }

    @Composable
    private fun MasterWidgetContent(
        totalValue: Double,
        dailyChange: Double,
        currencySymbol: String,
        topHoldings: List<com.apexinvest.app.viewmodel.StockAllocation>,
        dnaScore: Double,
        mood: String
    ) {
        val isPositive = dailyChange >= 0
        val trendColor = if (isPositive) TrendGreen else TrendRed

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.background)
                .padding(16.dp)
                .appWidgetBackground()
                .cornerRadius(28.dp) // Material 3 XL
                .clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.Top,
            horizontalAlignment = Alignment.Start
        ) {
            // Header
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = "TOTAL PORTFOLIO",
                        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "$currencySymbol${String.format(Locale.US, "%.2f", totalValue)}",
                        style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "${if(isPositive) "+" else ""}$currencySymbol${String.format(Locale.US, "%.2f", dailyChange)} (Today)",
                        style = TextStyle(
                            color = ColorProvider(trendColor),
                            fontSize = 12.sp, 
                            fontWeight = FontWeight.Medium
                        )
                    )
                }
                
                Image(
                    provider = ImageProvider(R.drawable.ic_refresh),
                    contentDescription = "Refresh",
                    modifier = GlanceModifier.size(32.dp).clickable(actionRunCallback<RefreshPortfolioAction>()),
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.primary)
                )
            }

            Spacer(GlanceModifier.height(16.dp))

            // Body
            Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                // Left: Charts
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = GlanceModifier.width(130.dp)) {
                    val chartBitmap = WidgetUtils.drawDoughnutChart(
                        140, 140, 
                        topHoldings.map { it.value }.let { it.ifEmpty { listOf(0.0) } },
                        false
                    )
                    Image(
                        provider = ImageProvider(chartBitmap),
                        contentDescription = "Allocation",
                        modifier = GlanceModifier.size(80.dp)
                    )
                    
                    Spacer(GlanceModifier.height(12.dp))
                    
                    val gaugeBitmap = WidgetUtils.drawDnaGauge(100, 100, dnaScore, false)
                    Box(contentAlignment = Alignment.Center) {
                        Image(
                            provider = ImageProvider(gaugeBitmap),
                            contentDescription = "DNA",
                            modifier = GlanceModifier.size(50.dp)
                        )
                        Text(
                            text = "${(dnaScore * 100).toInt()}",
                            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        )
                    }
                    val moodColor = if (dnaScore > 0) TrendGreen else TrendRed

                    Text(
                        text = mood, 
                        style = TextStyle(
                            color = ColorProvider(moodColor), 
                            fontSize = 10.sp, 
                            fontWeight = FontWeight.Bold
                        )
                    )
                }

                Spacer(GlanceModifier.width(16.dp))

                // Right: Holdings (Portion %)
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = "PORTFOLIO MIX",
                        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    )
                    Spacer(GlanceModifier.height(4.dp))
                    topHoldings.forEach { stock ->
                        Row(
                            modifier = GlanceModifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stock.symbol,
                                modifier = GlanceModifier.defaultWeight(),
                                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "${String.format(Locale.US, "%.1f", stock.percent * 100)}%",
                                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 10.sp)
                            )
                        }
                    }
                }
            }
        }
    }
}

class PortfolioMasterWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PortfolioMasterWidget()
}
