package com.apexinvest.app.ui.widgets

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.currentState
import androidx.glance.appwidget.state.getAppWidgetState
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
import androidx.glance.text.FontStyle
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.apexinvest.app.ApexApplication
import com.apexinvest.app.MainActivity
import com.apexinvest.app.api.models.UnifiedPortfolioStats
import com.apexinvest.app.ui.theme.BrandPurple
import com.apexinvest.app.ui.theme.TrendGreen
import com.apexinvest.app.ui.theme.TrendRed
import com.apexinvest.app.data.util.WidgetUpdaterService.Companion.WIDGET_SNAPSHOT_KEY
import com.google.gson.Gson

class AiAnalysisWidget : GlanceAppWidget() {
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

            android.util.Log.d("AiAnalysisWidget", "WIDGET_UI_DRAW: DNA Score [${stats.dnaScore}] (State=${stateJson != null})")

            val mood = stats.marketMood
            val insight = if (mood == "BULLISH") "Market structure looks strong." else if (mood == "BEARISH") "Defensive positioning advised." else "Monitor risk levels."

            val intent = Intent(Intent.ACTION_VIEW, "apexinvest://predictions".toUri()).apply {
                component = ComponentName(context, MainActivity::class.java)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            GlanceTheme {
                AiWidgetContent(
                    dnaScore = stats.dnaScore,
                    mood = mood,
                    latestInsight = insight,
                    intent = intent
                )
            }
        }
    }

    @Composable
    private fun AiWidgetContent(
        dnaScore: Double,
        mood: String,
        latestInsight: String,
        intent: Intent
    ) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.background)
                .padding(12.dp)
                .appWidgetBackground()
                .cornerRadius(28.dp)
                .clickable(actionStartActivity(intent)),
            verticalAlignment = Alignment.Top,
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = "Portfolio DNA",
                style = TextStyle(
                    color = ColorProvider(BrandPurple),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            )

            Spacer(GlanceModifier.height(12.dp))

            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val gaugeBitmap = WidgetUtils.drawDnaGauge(120, 120, dnaScore, false)
                
                Box(contentAlignment = Alignment.Center) {
                    Image(
                        provider = ImageProvider(gaugeBitmap),
                        contentDescription = "DNA Gauge",
                        modifier = GlanceModifier.size(64.dp)
                    )
                    Text(
                        text = "${(dnaScore * 100).toInt()}",
                        style = TextStyle(
                            color = GlanceTheme.colors.onSurface,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }

                Spacer(GlanceModifier.width(16.dp))

                Column {
                    val moodColor = if (dnaScore > 0) TrendGreen else TrendRed
                    
                    Text(
                        text = mood,
                        style = TextStyle(
                            color = ColorProvider(moodColor),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = "MARKET MOOD",
                        style = TextStyle(
                            color = GlanceTheme.colors.onSurfaceVariant,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }
            }

            Spacer(GlanceModifier.height(16.dp))

            // Premium Insight Box
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(GlanceTheme.colors.secondaryContainer)
                    .padding(8.dp)
            ) {
                Text(
                    text = latestInsight,
                    style = TextStyle(
                        color = GlanceTheme.colors.onSecondaryContainer,
                        fontSize = 11.sp,
                        fontStyle = FontStyle.Italic
                    ),
                    maxLines = 2
                )
            }
        }
    }
}

class AiAnalysisWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AiAnalysisWidget()
}
