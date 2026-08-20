package com.apexinvest.app.data.util

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.apexinvest.app.api.models.UnifiedPortfolioStats
import com.apexinvest.app.ui.widgets.AiAnalysisWidget
import com.apexinvest.app.ui.widgets.PortfolioMasterWidget
import com.apexinvest.app.ui.widgets.PortfolioStatusWidget
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class WidgetUpdaterService(
    private val context: Context,
    private val gson: Gson
) {
    private val tag = "WidgetUpdaterService"

    companion object {
        val WIDGET_SNAPSHOT_KEY = stringPreferencesKey("widget_snapshot")
    }

    suspend fun pushWidgetUpdate(stats: UnifiedPortfolioStats) = withContext(Dispatchers.IO) {
        try {
            Log.d(tag, "PUSHING instant widget update...")
            
            val snapshotJson = gson.toJson(stats)

            // 1. Update persistent SharedPreferences cache (Fallback)
            context.getSharedPreferences("widget_cache", Context.MODE_PRIVATE)
                .edit {
                    putString("last_snapshot", snapshotJson)
                }

            // 2. Update Glance State (System-level UI trigger)
            val manager = GlanceAppWidgetManager(context)
            
            // Update Status Widgets
            manager.getGlanceIds(PortfolioStatusWidget::class.java).forEach { id ->
                updateAppWidgetState(context, PreferencesGlanceStateDefinition, id) { prefs ->
                    prefs.toMutablePreferences().apply { set(WIDGET_SNAPSHOT_KEY, snapshotJson) }
                }
            }
            PortfolioStatusWidget().updateAll(context)

            // Update Master Widgets
            manager.getGlanceIds(PortfolioMasterWidget::class.java).forEach { id ->
                updateAppWidgetState(context, PreferencesGlanceStateDefinition, id) { prefs ->
                    prefs.toMutablePreferences().apply { set(WIDGET_SNAPSHOT_KEY, snapshotJson) }
                }
            }
            PortfolioMasterWidget().updateAll(context)

            // Update AI Widgets
            manager.getGlanceIds(AiAnalysisWidget::class.java).forEach { id ->
                updateAppWidgetState(context, PreferencesGlanceStateDefinition, id) { prefs ->
                    prefs.toMutablePreferences().apply { set(WIDGET_SNAPSHOT_KEY, snapshotJson) }
                }
            }
            AiAnalysisWidget().updateAll(context)

            Log.i(tag, "Widget update PUSHED successfully (Value: ${stats.totalValue})")
        } catch (e: Exception) {
            Log.e(tag, "Failed to push widget update", e)
        }
    }
}

