package com.apexinvest.app.util

import android.util.Log
import com.apexinvest.app.data.repository.AiAnalysisRepository
import com.apexinvest.app.ui.navigation.Screen
import com.apexinvest.app.ui.navigation.TAB_EXPLORE
import com.apexinvest.app.ui.navigation.TAB_HOME
import com.apexinvest.app.ui.navigation.TAB_IDEAS
import com.apexinvest.app.ui.navigation.TAB_PROFILE
import com.apexinvest.app.viewmodel.PortfolioViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first

sealed class AppAction {
    data class Navigate(val route: String) : AppAction()
    data class ChangeTheme(val mode: Int) : AppAction()
    data class ToggleCurrency(val isUsd: Boolean) : AppAction()
    data class ShowMessage(val message: String) : AppAction()
    
    // Portfolio & Trading
    object StartPortfolioAudit : AppAction()
    data class StartThematicFinder(val theme: String) : AppAction()
    object StartPortfolioHealthScan : AppAction()
    data class ExecuteTrade(val symbol: String, val isBuy: Boolean, val qty: String, val price: String, val isMarketOrder: Boolean = false) : AppAction()
    data class PresetTrade(val isBuy: Boolean, val symbol: String) : AppAction()
    data class ManageWatchlist(val symbol: String, val isAdding: Boolean) : AppAction()
    object RefreshPortfolio : AppAction()
    object RefreshWidgets : AppAction()
    object ClearAllData : AppAction()
    data class DeleteTransaction(val id: Int) : AppAction()
    data class DeleteRecentTransactions(val count: Int) : AppAction()
    
    // Notifications
    data class MarkNotificationRead(val id: Int) : AppAction()
    object ClearAllNotifications : AppAction()
    data class ToggleNotifications(val enabled: Boolean) : AppAction()
    data class SetSearchActive(val active: Boolean) : AppAction()
    
    // Market & Analysis
    data class GlobalSearch(val query: String) : AppAction()
    data class StartMarketScout(val symbol: String) : AppAction()
    data class AnalyzeStock(val symbol: String) : AppAction()
    data class LoadFinancials(val symbol: String) : AppAction()
    data class SetChartRange(val symbol: String, val range: String) : AppAction()
    
    // Account
    object Logout : AppAction()
    object DeleteAccount : AppAction()
    data class RequestPasswordReset(val email: String) : AppAction()
    
    // Trading Presets
    data class UpdateTradingPresets(val buyQty: Double, val sellQty: Double) : AppAction()
    
    // CSV Export
    object ExportPortfolio : AppAction()
}

class AppActionDispatcher(
    private val portfolioViewModel: PortfolioViewModel
) {
    private val _actions = MutableSharedFlow<AppAction>(extraBufferCapacity = 30)
    val actions = _actions.asSharedFlow()

    suspend fun emitAction(action: AppAction) {
        _actions.emit(action)
    }

    fun getAiInvestmentIdeas(): Map<String, Any> {
        val state = portfolioViewModel.aiState.value
        if (state is com.apexinvest.app.viewmodel.AiUiState.Success) {
            return mapOf(
                "insights" to state.insights.map { it.description },
                "suggestions" to state.suggestions.map { "${it.symbol} (${it.sector}): ${it.reason}" }
            )
        }
        return mapOf("status" to "No AI ideas generated yet.")
    }

    suspend fun getPortfolioHealth(aiAnalysisRepository: AiAnalysisRepository): Map<String, Any> {
        val cached = aiAnalysisRepository.getCachedAiInsights("PORTFOLIO_SUMMARY")
        return if (cached != null) {
            mapOf("health_report" to cached)
        } else {
            mapOf("status" to "No portfolio health scan found. Start a scan first.")
        }
    }

    fun navigateTo(screenName: String) = navigateTo(screenName, null)

    fun navigateTo(screenName: String, params: Map<String, String>?) {
        val route = when (screenName.lowercase()) {
            "dashboard", "home" -> TAB_HOME
            "portfolio" -> Screen.Portfolio.route
            "watchlist" -> Screen.Watchlist.route
            "analytics", "stats", "portfolio analysis" -> Screen.Analytics.route
            "ideas", "ai ideas", "audit" -> TAB_IDEAS
            "predictions" -> {
                val symbol = params?.get("symbol") ?: params?.get("query")
                if (symbol != null && symbol != "null") {
                    Screen.Predictions.createRoute(symbol)
                } else {
                    Screen.Predictions.createRoute(null)
                }
            }
            "dna", "health", "analysis" -> {
                val symbol = params?.get("symbol") ?: params?.get("query")
                Screen.Predictions.createRoute(symbol)
            }
            "chat", "assistant", "chat assistant" -> Screen.ChatAssistant.route
            "profile", "settings" -> TAB_PROFILE
            "explore", "markets" -> TAB_EXPLORE
            "notifications" -> Screen.Notifications.route
            "history", "transactions", "transaction history" -> Screen.TransactionHistory.route
            "stock", "detail" -> {
                val symbol = params?.get("symbol") ?: params?.get("query") ?: return
                Screen.StockDetail.createRoute(symbol.uppercase(), "USD")
            }
            else -> return
        }
        Log.d("AppActionDispatcher", "AI Navigation Request: $screenName -> $route")
        _actions.tryEmit(AppAction.Navigate(route))
    }

    fun setTheme(mode: Int) {
        portfolioViewModel.setThemeMode(mode)
    }

    fun setCurrency(isUsd: Boolean) {
        if (portfolioViewModel.uiState.value.isUsd != isUsd) {
            portfolioViewModel.toggleCurrency()
        }
    }

    fun getNotifications(): List<String> {
        val list = portfolioViewModel.notifications.value.take(10).map { "[ID:${it.id}] ${it.message}" }
        return list.ifEmpty { listOf("NO_NOTIFICATIONS_FOUND") }
    }

    fun getWatchlist(): List<String> {
        val list = portfolioViewModel.watchlistStocks.value.map { it.symbol }
        return list.ifEmpty { listOf("WATCHLIST_EMPTY") }
    }

    fun getWatchlistDetails(): List<Map<String, Any>> {
        val list = portfolioViewModel.watchlistStocks.value
        val isUsd = isUsd()
        val rates = getRates()
        val currencySym = getCurrencySymbol()

        return list.map { stock ->
            val price = if (stock.lastPrice > 0.0) stock.lastPrice else com.apexinvest.app.data.util.SessionPriceCache.get(stock.symbol)?.price ?: 0.0
            val changePct = if (stock.lastPrice > 0.0) stock.changePercent else com.apexinvest.app.data.util.SessionPriceCache.get(stock.symbol)?.changePercent ?: 0.0
            val convertedPrice = com.apexinvest.app.util.getConvertedValue(price, stock.symbol, isUsd, rates)

            mapOf(
                "symbol" to stock.symbol,
                "company_name" to stock.companyName,
                "price" to convertedPrice,
                "price_formatted" to "$currencySym${String.format(java.util.Locale.US, "%,.2f", convertedPrice)}",
                "change_percent" to changePct,
                "change_percent_formatted" to String.format(java.util.Locale.US, "%+.2f%%", changePct)
            )
        }
    }

    suspend fun getRecentTransactions(): List<String> {
        val list = try {
            val liveList = portfolioViewModel.transactions.value
            if (liveList.isNotEmpty()) liveList
            else portfolioViewModel.transactionRepository.getAllTransactionHistory().first()
        } catch (_: Exception) {
            emptyList()
        }
        val mapped = list.take(15).map { "[ID:${it.id}] ${it.type} ${it.quantity} ${it.symbol} @ $${it.price}" }
        return mapped.ifEmpty { listOf("NO_TRANSACTIONS_FOUND") }
    }

    fun getPortfolioAnalytics(): Map<String, Any> {
        val state = portfolioViewModel.analyticsState.value
        val stats = portfolioViewModel.portfolioStats.value
        if (state is com.apexinvest.app.viewmodel.AnalyticsUiState.Success) {
            return mapOf(
                "performance" to mapOf(
                    "total_value" to state.totalValue,
                    "total_invested" to (stats?.totalInvested ?: 0.0),
                    "total_gain" to (stats?.totalGain ?: 0.0),
                    "total_percent" to (stats?.totalPercent ?: 0.0),
                    "daily_gain" to (stats?.dailyGain ?: 0.0),
                    "daily_percent" to (stats?.dailyPercent ?: 0.0)
                ),
                "risk_and_impact" to mapOf(
                    "win_rate" to state.winRate,
                    "top_gainer" to (state.topGainer?.symbol ?: "None"),
                    "top_loser" to (state.topLoser?.symbol ?: "None"),
                    "top_impact_drivers" to state.topDrivers.map { 
                        mapOf(
                            "symbol" to it.symbol,
                            "impact_score" to it.impactScore,
                            "allocation" to it.allocationPercent,
                            "return_percent" to it.changePercent
                        )
                    }
                ),
                "allocation" to mapOf(
                    "sector_breakdown" to state.sectors,
                    "holdings_count" to (portfolioViewModel.portfolioStocks.value.size)
                ),
                "sentiment" to mapOf(
                    "dna_score" to (portfolioViewModel.portfolioStats.value?.dailyPercent ?: 0.0), // Using daily as proxy or similar
                    "market_mood" to (if ((stats?.dailyPercent ?: 0.0) > 0.5) "BULLISH" else if ((stats?.dailyPercent ?: 0.0) < -0.5) "BEARISH" else "NEUTRAL")
                )
            )
        }
        return mapOf("error" to "No analytics data available.")
    }

    fun getCurrencySymbol(): String = if (portfolioViewModel.uiState.value.isUsd) "$" else "₹"
    fun isUsd(): Boolean = portfolioViewModel.uiState.value.isUsd
    fun getRates(): Map<String, Double> = portfolioViewModel.uiState.value.rates
    fun getThemeMode(): Int = portfolioViewModel.themeMode.value
    
    private var currentScreenName: String = "Dashboard"

    fun setCurrentScreen(name: String) {
        currentScreenName = name
    }

    fun getCurrentScreen(): String = currentScreenName

    fun performAppAction(actionName: String) = performAppAction(actionName, null)

    fun performAppAction(actionName: String, params: Map<String, String>?) {
        val normalizedAction = actionName.lowercase()
        Log.d("AppActionDispatcher", "performAppAction: $normalizedAction with params: $params")
        
        when (normalizedAction) {
            "audit_portfolio" -> { _actions.tryEmit(AppAction.StartPortfolioAudit) }
            "scan_health", "portfolio_dna" -> { _actions.tryEmit(AppAction.StartPortfolioHealthScan) }
            "thematic_finder" -> {
                val theme = params?.get("query") ?: params?.get("theme") ?: ""
                _actions.tryEmit(AppAction.StartThematicFinder(theme))
            }
            "search_stock" -> {
                val query = params?.get("query") ?: params?.get("symbol") ?: ""
                _actions.tryEmit(AppAction.GlobalSearch(query))
            }
            "market_scout" -> {
                val symbol = params?.get("symbol") ?: params?.get("query") ?: ""
                _actions.tryEmit(AppAction.StartMarketScout(symbol))
            }
            "execute_trade" -> {
                val symbol = params?.get("symbol") ?: ""
                val isBuy = params?.get("type")?.lowercase() == "buy"
                val qty = params?.get("qty") ?: "1"
                val price = params?.get("price") ?: "0"
                val isMarket = params?.get("is_market")?.toBoolean() ?: false
                _actions.tryEmit(AppAction.ExecuteTrade(symbol, isBuy, qty, price, isMarket))
            }
            "preset_trade" -> {
                val symbol = params?.get("symbol") ?: ""
                val isBuy = params?.get("type")?.lowercase() == "buy"
                _actions.tryEmit(AppAction.PresetTrade(isBuy, symbol))
            }
            "manage_watchlist" -> {
                val symbol = params?.get("symbol") ?: ""
                val isAdding = params?.get("operation")?.lowercase() != "remove"
                _actions.tryEmit(AppAction.ManageWatchlist(symbol, isAdding))
            }
            "delete_transaction" -> {
                val id = params?.get("id")?.toIntOrNull() ?: -1
                if (id != -1) _actions.tryEmit(AppAction.DeleteTransaction(id))
            }
            "delete_recent_transactions" -> {
                val count = params?.get("count")?.toIntOrNull() ?: 1
                _actions.tryEmit(AppAction.DeleteRecentTransactions(count))
            }
            "refresh_portfolio" -> _actions.tryEmit(AppAction.RefreshPortfolio)
            "clear_all_data" -> _actions.tryEmit(AppAction.ClearAllData)
            "analyze_stock" -> {
                val symbol = params?.get("symbol") ?: params?.get("query") ?: ""
                _actions.tryEmit(AppAction.AnalyzeStock(symbol))
            }
            "load_financials" -> {
                val symbol = params?.get("symbol") ?: params?.get("query") ?: ""
                _actions.tryEmit(AppAction.LoadFinancials(symbol))
            }
            "set_chart_range" -> {
                val symbol = params?.get("symbol") ?: ""
                val range = params?.get("range") ?: "1D"
                _actions.tryEmit(AppAction.SetChartRange(symbol, range))
            }
            "set_theme" -> {
                val mode = params?.get("mode")?.toIntOrNull() ?: 0
                setTheme(mode)
            }
            "toggle_currency" -> {
                val isUsd = params?.get("is_usd")?.toBoolean() ?: true
                setCurrency(isUsd)
            }
            "logout" -> _actions.tryEmit(AppAction.Logout)
            "delete_account" -> _actions.tryEmit(AppAction.DeleteAccount)
            "reset_password" -> {
                val email = params?.get("email") ?: ""
                _actions.tryEmit(AppAction.RequestPasswordReset(email))
            }
            "mark_read" -> {
                val id = params?.get("id")?.toIntOrNull() ?: -1
                _actions.tryEmit(AppAction.MarkNotificationRead(id))
            }
            "clear_notifications", "clear_notification" -> _actions.tryEmit(AppAction.ClearAllNotifications)
            "toggle_notifications" -> {
                val enabled = params?.get("enabled")?.toBoolean() ?: true
                _actions.tryEmit(AppAction.ToggleNotifications(enabled))
            }
            "update_trading_presets" -> {
                val b = params?.get("buy_qty")?.toDoubleOrNull() ?: 10.0
                val s = params?.get("sell_qty")?.toDoubleOrNull() ?: 10.0
                _actions.tryEmit(AppAction.UpdateTradingPresets(b, s))
            }
            "export_portfolio" -> _actions.tryEmit(AppAction.ExportPortfolio)
            "navigate_to" -> {
                val screen = params?.get("screen") ?: ""
                navigateTo(screen, params)
            }
        }
    }
}
