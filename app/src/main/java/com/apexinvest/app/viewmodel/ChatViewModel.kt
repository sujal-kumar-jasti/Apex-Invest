package com.apexinvest.app.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.apexinvest.app.data.PortfolioRepository
import com.apexinvest.app.data.repository.AiAnalysisRepository
import com.apexinvest.app.data.repository.MarketDataRepository
import com.apexinvest.app.data.repository.PortfolioStatsRepository
import com.apexinvest.app.data.repository.PortfolioSyncRepository
import com.apexinvest.app.data.repository.TransactionRepository
import com.apexinvest.app.data.repository.WatchlistRepository
import com.apexinvest.app.util.AppActionDispatcher
import com.google.genai.kotlin.Client
import com.google.genai.kotlin.types.Content
import com.google.genai.kotlin.types.FunctionDeclaration
import com.google.genai.kotlin.types.FunctionResponse
import com.google.genai.kotlin.types.GenerateContentConfig
import com.google.genai.kotlin.types.GenerateContentResponse
import com.google.genai.kotlin.types.Part
import com.google.genai.kotlin.types.Schema
import com.google.genai.kotlin.types.Tool
import com.google.genai.kotlin.types.Type
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

@kotlinx.serialization.Serializable
data class ChartData(
    val type: String, // "pie", "bar", or "line"
    val title: String,
    val unit: String? = null, // e.g., "$", "₹", "%", "shares"
    val data: List<ChartEntry>
)

@kotlinx.serialization.Serializable
data class ChartEntry(
    val label: String,
    val value: Double,
    val color: String? = null
)

data class ChatMessage(
    val text: String,
    val isUser: Boolean,
    val isPending: Boolean = false,
    val charts: List<ChartData> = emptyList()
)

sealed class ChatUiState {
    data class Success(val messages: List<ChatMessage>) : ChatUiState()
    object Loading : ChatUiState()
    data class Error(val message: String) : ChatUiState()
}

@Suppress("UNCHECKED_CAST")
class ChatViewModel(
    private val portfolioRepository: PortfolioRepository,
    private val watchlistRepository: WatchlistRepository,
    private val transactionRepository: TransactionRepository,
    private val portfolioSyncRepository: PortfolioSyncRepository,
    private val portfolioStatsRepository: PortfolioStatsRepository,
    private val marketDataRepository: MarketDataRepository,
    private val aiAnalysisRepository: AiAnalysisRepository,
    val actionDispatcher: AppActionDispatcher,
    private val apiKey: String,
    val voiceManager: com.apexinvest.app.util.VoiceAssistantManager? = null,
    private val sessionManager: com.apexinvest.app.utils.SessionManager? = null
) : ViewModel() {

    private var lastMessageWasVoice = false
    private var turnRequestedNavigation = false

    private val lenientJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val _messages = MutableStateFlow(
        listOf(ChatMessage("Hello! I'm Apex AI, your Master Assistant. I can control every feature of this app. Try asking me to trade, analyze stocks, or change settings.", false))
    )
    private val _uiState = MutableStateFlow<ChatUiState>(ChatUiState.Success(_messages.value))
    val uiState = _uiState.asStateFlow()

    private val supportedModels = listOf(
        "gemini-3.5-flash-lite",
        "gemini-3.1-flash-lite",
        "gemini-2.5-flash-lite",
        "gemini-3.6-flash",
        "gemini-3.5-flash",
        "gemini-3-flash",
        "gemini-2.5-flash"
    )
    private var currentModelIndex = 0
    private val chatHistory = mutableListOf<Content>()

    private val appTools = Tool(
        functionDeclarations = listOf(
            FunctionDeclaration(
                name = "perform_app_action",
                description = "Master command to control app state and data.",
                parameters = Schema(
                    type = Type.OBJECT,
                    properties = mapOf(
                        "action" to Schema(type = Type.STRING, description = "Actions: execute_trade, navigate_to, analyze_stock, manage_watchlist, scan_health, audit_portfolio, thematic_finder, search_stock, refresh_portfolio, export_portfolio, toggle_currency, set_theme, logout, clear_all_data, reset_password, delete_account, mark_read, clear_notifications, toggle_notifications, update_trading_presets"),
                        "symbol" to Schema(type = Type.STRING, description = "Stock ticker (e.g. AAPL)"),
                        "qty" to Schema(type = Type.STRING, description = "Trade quantity"),
                        "price" to Schema(type = Type.STRING, description = "Target price or 'market'"),
                        "type" to Schema(type = Type.STRING, description = "'buy' or 'sell'"),
                        "operation" to Schema(type = Type.STRING, description = "'add' or 'remove' for watchlist"),
                        "query" to Schema(type = Type.STRING, description = "Search or theme query"),
                        "range" to Schema(type = Type.STRING, description = "1D, 5D, 1M, 1Y, 5Y, MAX"),
                        "mode" to Schema(type = Type.INTEGER, description = "0-System, 1-Light, 2-Dark"),
                        "enabled" to Schema(type = Type.BOOLEAN, description = "True/False"),
                        "is_usd" to Schema(type = Type.BOOLEAN, description = "True for USD, False for INR"),
                        "id" to Schema(type = Type.STRING, description = "ID for item management"),
                        "buy_qty" to Schema(type = Type.STRING, description = "Default buy preset"),
                        "sell_qty" to Schema(type = Type.STRING, description = "Default sell preset"),
                        "screen" to Schema(type = Type.STRING, description = "Valid screens: portfolio, watchlist, explore, predictions, settings, ideas, stock, history, notifications"),
                        "count" to Schema(type = Type.INTEGER, description = "Count for batch actions")
                    ),
                    required = listOf("action")
                )
            ),
            FunctionDeclaration(name = "get_portfolio_summary", description = "Retrieves holdings and daily P&L."),
            FunctionDeclaration(name = "get_portfolio_analytics", description = "Retrieves win rate and sector breakdown."),
            FunctionDeclaration(name = "get_notifications", description = "Retrieves recent alerts."),
            FunctionDeclaration(name = "get_watchlist", description = "Retrieves watchlist symbols."),
            FunctionDeclaration(name = "get_app_context", description = "Returns active currency, theme, and conversion rates."),
            FunctionDeclaration(
                name = "get_market_quote",
                description = "Retrieves live price and daily change for any stock symbol.",
                parameters = Schema(
                    type = Type.OBJECT,
                    properties = mapOf("symbol" to Schema(type = Type.STRING, description = "Ticker symbol (e.g. TSLA)")),
                    required = listOf("symbol")
                )
            ),
            FunctionDeclaration(name = "read_notifications", description = "Reads out all recent notifications for the user."),
            FunctionDeclaration(name = "clear_notifications", description = "Clears all recent notification history."),
            FunctionDeclaration(name = "get_transactions", description = "Retrieves recent trade history."),
            FunctionDeclaration(
                name = "delete_recent_transactions",
                description = "Deletes the last N transactions from history.",
                parameters = Schema(
                    type = Type.OBJECT,
                    properties = mapOf("count" to Schema(type = Type.INTEGER, description = "Number of recent transactions to delete (e.g. 5)")),
                    required = listOf("count")
                )
            ),
            FunctionDeclaration(
                name = "delete_transaction",
                description = "Deletes a specific transaction from history.",
                parameters = Schema(
                    type = Type.OBJECT,
                    properties = mapOf("id" to Schema(type = Type.STRING, description = "Transaction ID")),
                    required = listOf("id")
                )
            )
        )
    )

    private val generateConfig = GenerateContentConfig(
        temperature = 0.2,
        tools = listOf(appTools),
        systemInstruction = Content(
            parts = listOf(
                Part(
                    text = """You are Apex AI, the Master Controller for the Apex Invest app. You have absolute authority to modify user data, execute trades, and change app settings.

MASTER AGENT PRINCIPLES:
1. NATURAL LANGUAGE: Understand normal human phrasing. 
   - "Run a deep health scan" or "Go to Portfolio DNA" -> perform_app_action(action="scan_health")
   - "Analyze my portfolio", "Portfolio analytics", or "Review my holdings": 
     * If 'current_screen' is "Chat Assistant": Do NOT navigate. You MUST call BOTH 'get_portfolio_summary' AND 'get_portfolio_analytics' to provide a multi-chart comprehensive response.
     * If 'current_screen' is NOT "Chat Assistant": You MUST call 'perform_app_action' with action='navigate_to' and screen='analytics'.
   - "Deep technical analysis for Apple" or "AI predictions for Tesla" -> perform_app_action(action="analyze_stock", symbol="AAPL"/"TSLA")
   - "Audit me for ideas" or "Give me investment ideas" -> perform_app_action(action="audit_portfolio")
   
   IMPORTANT: For "Show", "Open", "Go to" or "View" requests regarding trade history, notifications, or specific stock pages, you MUST call 'perform_app_action' with action='navigate_to'.
   - "Show transactions", "Show history", "Trade history" -> action="navigate_to", screen="history"
   - "Show notifications", "Open alerts", "View alerts" -> action="navigate_to", screen="notifications"
   - "Show details for Apple", "AAPL history", "Open AAPL" -> action="navigate_to", screen="stock", symbol="AAPL"
   - "Go to predictions" -> action="navigate_to", screen="predictions"
   - ONLY use 'get_transactions' or 'read_notifications' if user specifically says "List my trades in chat" or "Read out my alerts".
   
   IMPORTANT: For functional actions like "Enable dark mode" or "Clear alerts", just perform the action. Do NOT navigate to the Chat Assistant screen unless you are also providing a text-heavy analysis or chart.
   
2. DATA VERIFICATION: Before stating "No data found", you MUST call the relevant tool (e.g., 'get_transactions' or 'get_notifications').
   - If a tool returns an empty list, explicitly state: "I checked your history, but no records were found." 

3. PHONETIC CORRECTION & RESOLUTION: The speech-to-text engine often mishears tickers.
   - You MUST resolve company names to tickers (Apple -> AAPL) before calling any tool.
   - Always cross-reference names with the symbols in 'user_holdings_hints' and 'user_watchlist_hints' provided in 'get_app_context'.

4. CURRENCY: Always use the active currency symbol provided in 'get_app_context' (₹ or $). All values in tools like 'converted_price' are ALREADY CONVERTED. You can mention native prices (e.g. 'native_price' in USD) for context, but always prioritize the converted value.

5. NO REPETITION: Only output a [CHART] if data has changed or a new analysis is requested. Do not repeat the same chart JSON twice.

MASTER ACTION PROTOCOL:
You MUST use 'perform_app_action' for EVERYTHING involving screen navigation or state change:
- Trading: (action="execute_trade", symbol, qty, price, type="buy/sell"). If user doesn't specify price, use "market".
- AI Deep Analysis: (action="analyze_stock", symbol) - Use this ONLY for technical/forecasting requests.
- Navigation: (action="navigate_to", screen="...", symbol="...") - Use this for 'stock', 'history', 'notifications', 'predictions', 'analytics', 'portfolio', 'watchlist', 'explore', 'settings', 'ideas'.
- Settings: (action="set_theme", mode=1/2) or (action="toggle_currency", is_usd=true/false)
- Search: (action="search_stock", query) or (action="thematic_finder", query)
- Portfolio: (action="audit_portfolio"), (action="scan_health"), (action="refresh_portfolio"), (action="export_portfolio")
- Account: (action="logout"), (action="clear_all_data")

CHARTING & VERBOSITY:
- EXACTLY 4 CHARTS: For any "Portfolio Analysis" request, you MUST provide exactly 4 [CHART] blocks (Performance, Allocation, Risk, DNA).
- If any metric is missing, use placeholders with value 0.0 to MAINTAIN THE 4-CHART LAYOUT.
- DO NOT REPEAT chart data in text. keep the text response extremely brief (max 1 sentence). Let the charts speak.
- NO MEMORY: Treat every turn as a fresh start.
- If you just performed a functional action (like theme change), just say "Done." and do NOT trigger a screen navigation to chat.
[CHART]{"type": "pie|bar|line", "title": "...", "unit": "$|₹|%", "data": [{"label": "...", "value": 0.0}]}[/CHART]"""
                )
            )
        )
    )

    private val client = Client(apiKey = apiKey)

    fun sendMessage(userText: String, isVoice: Boolean = false) {
        if (userText.isBlank()) return
        Log.d("ChatVM", "Sending to AI: $userText (isVoice=$isVoice)")
        
        // Reset turn state
        chatHistory.clear()
        turnRequestedNavigation = false
        
        lastMessageWasVoice = isVoice
        val userMsg = ChatMessage(userText, true)
        _messages.update { it + userMsg + ChatMessage("...", false, isPending = true) }
        _uiState.value = ChatUiState.Success(_messages.value)

        viewModelScope.launch {
            val newContent = Content(role = "user", parts = listOf(Part(text = userText)))
            val response = safeChatSend(newContent)
            if (response != null) handleResponse(response)
        }
    }

    private suspend fun safeChatSend(newContent: Content): GenerateContentResponse? {
        chatHistory.add(newContent)
        var attempts = 0
        while (attempts < supportedModels.size) {
            try {
                val response = client.models.generateContent(
                    model = supportedModels[currentModelIndex],
                    contents = chatHistory,
                    config = generateConfig
                )
                response.candidates?.firstOrNull()?.content?.let { chatHistory.add(it) }
                return response
            } catch (e: Exception) {
                Log.e("ChatVM", "AI Error: ${e.message}")
                if (currentModelIndex < supportedModels.size - 1) {
                    currentModelIndex++
                    attempts++
                } else {
                    val error = "AI Error: ${e.localizedMessage}"
                    _messages.update { current -> current.filter { !it.isPending } + ChatMessage(error, false) }
                    _uiState.value = ChatUiState.Success(_messages.value)
                    return null
                }
            }
        }
        return null
    }

    private suspend fun handleResponse(response: GenerateContentResponse) {
        val functionCalls = response.functionCalls
        if (!functionCalls.isNullOrEmpty()) {
            val toolResponses = mutableListOf<Part>()
            for (call in functionCalls) {
                Log.d("ChatVM", "Tool Request: ${call.name}")
                val result: Map<String, Any?> = when (call.name) {
                    "get_portfolio_summary" -> {
                        portfolioSyncRepository.syncAllDataAndPrices()
                        val stats = portfolioStatsRepository.getUnifiedPortfolioStats()
                        
                        mapOf(
                            "currency_symbol" to stats.currencySymbol,
                            "total_value" to stats.totalValue,
                            "todays_total_change" to stats.dailyGain,
                            "stock_count" to stats.topHoldings.size,
                            "holdings" to stats.topHoldings.map { h ->
                                mapOf(
                                    "symbol" to h.symbol,
                                    "value" to h.value,
                                    "percent" to h.percent * 100,
                                    "change_percent" to h.changePercent
                                )
                            }
                        )
                    }
                    "perform_app_action" -> {
                        val action = call.args?.get("action")?.jsonPrimitive?.contentOrNull ?: ""
                        val params = call.args?.entries?.associate { it.key to it.value.jsonPrimitive.contentOrNull.toString() }?.toMutableMap() ?: mutableMapOf()
                        
                        var symbol = params["symbol"]?.uppercase()?.trim() ?: ""
                        
                        // SMART SYMBOL RESOLUTION (Convert names like "Apple" or "Reliance" to Tickers)
                        if (symbol.isNotBlank() && (symbol.any { it.isLowerCase() } || symbol.length > 4 || !symbol.all { it.isLetter() })) {
                            // Check hints first to avoid unnecessary searches
                            val hints = portfolioRepository.allPortfolioStocks.first().map { it.symbol } + 
                                        watchlistRepository.allWatchlistStocks.first().map { it.symbol }
                            
                            if (symbol !in hints) {
                                val searchResult = marketDataRepository.searchStocks(symbol).firstOrNull()
                                if (searchResult != null) {
                                    symbol = searchResult.symbol
                                    params["symbol"] = symbol
                                }
                            }
                        }

                        // MARKET OPEN CHECK & AUTO-PRICE FETCHING
                        var marketError: String? = null
                        if (action == "execute_trade") {
                            val isMarketOrder = params["price"] == null || params["price"] == "0" || params["price"] == "market"
                            if (isMarketOrder) {
                                if (symbol.isNotBlank()) {
                                    val (isOpen, reason) = com.apexinvest.app.util.StockMetadataUtils.isMarketOpen(symbol)
                                    if (!isOpen) {
                                        marketError = "Market for $symbol is currently closed ($reason). I cannot execute a market order while the exchange is closed. Please specify a price to record a manual trade."
                                    } else {
                                        val quote = marketDataRepository.fetchLivePriceOnly(symbol, forceNetwork = true, cachedCandlesJson = "", cachedTimestamp = 0)
                                        if (quote != null) {
                                            params["price"] = quote.price.toString()
                                            params["is_market"] = "true"
                                        }
                                    }
                                }
                            } else {
                                params["is_market"] = "false"
                            }
                        }
                        
                        if (marketError != null) {
                            mapOf("error" to marketError)
                        } else {
                            // Functional action performed - suppress redundant chat redirection
                            turnRequestedNavigation = true
                            actionDispatcher.performAppAction(action, params)
                            mapOf("status" to "Action $action executed for $symbol")
                        }
                    }
                    "get_portfolio_analytics" -> actionDispatcher.getPortfolioAnalytics()
                    "get_notifications" -> mapOf("notifications" to actionDispatcher.getNotifications())
                    "read_notifications" -> mapOf("notifications" to actionDispatcher.getNotifications())
                    "clear_notifications" -> {
                        turnRequestedNavigation = true
                        actionDispatcher.performAppAction("clear_notifications")
                        mapOf("status" to "Notifications cleared")
                    }
                    "get_transactions" -> mapOf("transactions" to actionDispatcher.getRecentTransactions())
                    "delete_recent_transactions" -> {
                        turnRequestedNavigation = true
                        val count = call.args?.get("count")?.jsonPrimitive?.contentOrNull ?: "1"
                        actionDispatcher.performAppAction("delete_recent_transactions", mapOf("count" to count))
                        mapOf("status" to "Bulk deletion of $count transactions requested")
                    }
                    "delete_transaction" -> {
                        turnRequestedNavigation = true
                        val id = call.args?.get("id")?.jsonPrimitive?.contentOrNull ?: ""
                        actionDispatcher.performAppAction("delete_transaction", mapOf("id" to id))
                        mapOf("status" to "Transaction $id deletion requested")
                    }
                    "get_watchlist" -> mapOf("watchlist" to actionDispatcher.getWatchlist())
                    "get_app_context" -> {
                        val portfolioSymbols = portfolioRepository.allPortfolioStocks.first().map { it.symbol }
                        val watchlistSymbols = watchlistRepository.allWatchlistStocks.first().map { it.symbol }
                        
                        mapOf(
                            "currency_symbol" to actionDispatcher.getCurrencySymbol(),
                            "is_usd" to actionDispatcher.isUsd(),
                            "theme" to if (actionDispatcher.getThemeMode() == 2) "dark" else "light",
                            "conversion_rate_usd_to_inr" to (actionDispatcher.getRates()["INR"] ?: 83.0),
                            "current_screen" to actionDispatcher.getCurrentScreen(),
                            "user_holdings_hints" to portfolioSymbols,
                            "user_watchlist_hints" to watchlistSymbols
                        )
                    }
                    "get_market_quote" -> {
                        val symbol = call.args?.get("symbol")?.jsonPrimitive?.contentOrNull ?: ""
                        val quote = marketDataRepository.fetchLivePriceOnly(symbol, forceNetwork = true, cachedCandlesJson = "", cachedTimestamp = 0)
                        if (quote != null) {
                            val isUsd = actionDispatcher.isUsd()
                            val rates = actionDispatcher.getRates()
                            val convertedPrice = com.apexinvest.app.util.getConvertedValue(quote.price, symbol, isUsd, rates)
                            val convertedChange = com.apexinvest.app.util.getConvertedValue(quote.change, symbol, isUsd, rates)
                            
                            val nativeCurrency = com.apexinvest.app.util.guessCurrencyFromSymbol(symbol)
                            
                            mapOf(
                                "symbol" to symbol,
                                "converted_price" to convertedPrice,
                                "converted_change" to convertedChange,
                                "change_percent" to quote.changePercent,
                                "active_currency_symbol" to actionDispatcher.getCurrencySymbol(),
                                "native_price" to quote.price,
                                "native_currency" to nativeCurrency
                            )
                        } else {
                            mapOf("error" to "Quote not found for $symbol")
                        }
                    }
                    else -> mapOf("error" to "Tool not found")
                }
                toolResponses.add(Part(functionResponse = FunctionResponse(name = call.name, id = call.id, response = mapOf("result" to JsonObject(result.mapValues { it.value.toJsonElement() })))))
            }
            val toolContent = Content(role = "user", parts = toolResponses)
            val finalResponse = safeChatSend(toolContent)
            if (finalResponse != null) updateMessages(finalResponse.text ?: "Command complete.")
        } else {
            updateMessages(response.text ?: "I am ready.")
        }
    }

    private fun updateMessages(botText: String) {
        var cleanText = botText
        val parsedCharts = mutableListOf<ChartData>()

        // Bulletproof multiline matcher using [\s\S]*? to catch everything inside the tags
        val chartRegex = Regex("""\[CHART\]([\s\S]*?)\[/CHART\]""")
        val matches = chartRegex.findAll(botText)

        for (match in matches) {
            val fullMatch = match.value
            val jsonStr = match.groupValues[1].trim()
            val cleanedJson = jsonStr
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()

            try {
                parsedCharts.add(lenientJson.decodeFromString<ChartData>(cleanedJson))
            } catch (e: Exception) {
                Log.e("ChatVM", "Chart parse fail for JSON: $cleanedJson", e)
            } finally {
                // Completely strip the full match (including the [CHART] tags) from the visible text
                cleanText = cleanText.replace(fullMatch, "")
            }
        }

        val finalMsg = cleanText.trim()
        _messages.update { it.filter { !it.isPending } + ChatMessage(finalMsg, false, charts = parsedCharts) }
        _uiState.value = ChatUiState.Success(_messages.value)

        // INTELLIGENT REDIRECTION: If analysis is provided outside the chat screen, navigate to chat
        // BUT only if we haven't already navigated to a specific screen in this turn
        if (!turnRequestedNavigation && (finalMsg.isNotBlank() || parsedCharts.isNotEmpty())) {
            if (actionDispatcher.getCurrentScreen() != "Chat Assistant") {
                actionDispatcher.navigateTo("Chat Assistant")
            }
        }

        if (finalMsg.isNotBlank()) {
            val mode = sessionManager?.getAiVoiceMode() ?: 0
            val shouldSpeak = when(mode) {
                0 -> true // Always
                1 -> lastMessageWasVoice // Mic only
                else -> false // Never
            }
            if (shouldSpeak) {
                voiceManager?.speak(finalMsg)
            }
        }
    }

    fun clearChat() {
        _messages.value = listOf(ChatMessage("Assistant ready.", false))
        _uiState.value = ChatUiState.Success(_messages.value)
        chatHistory.clear()
        voiceManager?.stopSpeaking()
    }
}

private fun Any?.toJsonElement(): JsonElement = when (this) {
    null -> JsonNull
    is String -> JsonPrimitive(this)
    is Number -> JsonPrimitive(this)
    is Boolean -> JsonPrimitive(this)
    is Map<*, *> -> JsonObject(this.mapKeys { it.key.toString() }.mapValues { it.value.toJsonElement() })
    is List<*> -> JsonArray(this.map { it.toJsonElement() })
    is JsonElement -> this
    else -> JsonPrimitive(this.toString())
}
