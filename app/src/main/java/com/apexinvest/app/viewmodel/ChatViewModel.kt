package com.apexinvest.app.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.apexinvest.app.api.GeminiClient
import com.apexinvest.app.api.GeminiContent
import com.apexinvest.app.api.GeminiFunctionDeclaration
import com.apexinvest.app.api.GeminiFunctionResponse
import com.apexinvest.app.api.GeminiGenerateContentResponse
import com.apexinvest.app.api.GeminiPart
import com.apexinvest.app.api.GeminiSchema
import com.apexinvest.app.api.GeminiSchemaProperty
import com.apexinvest.app.api.GeminiTool
import com.apexinvest.app.data.PortfolioRepository
import com.apexinvest.app.data.repository.AiAnalysisRepository
import com.apexinvest.app.data.repository.MarketDataRepository
import com.apexinvest.app.data.repository.PortfolioStatsRepository
import com.apexinvest.app.data.repository.PortfolioSyncRepository
import com.apexinvest.app.data.repository.TransactionRepository
import com.apexinvest.app.data.repository.WatchlistRepository
import com.apexinvest.app.util.AppActionDispatcher
import com.apexinvest.app.util.StockMetadataUtils
import com.apexinvest.app.util.VoiceAssistantManager
import com.apexinvest.app.util.getConvertedValue
import com.apexinvest.app.util.guessCurrencyFromSymbol
import com.apexinvest.app.utils.SessionManager
import com.google.gson.Gson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class ChartData(
    val type: String, // "pie", "bar", or "line"
    val title: String,
    val unit: String? = null, // e.g., "$", "₹", "%", "shares"
    val data: List<ChartEntry>
)

@Serializable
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
    val voiceManager: VoiceAssistantManager? = null,
    private val sessionManager: SessionManager? = null
) : ViewModel() {

    private var lastMessageWasVoice = false
    private var turnRequestedNavigation = false

    private val lenientJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val gson = Gson()

    private val _messages = MutableStateFlow(
        listOf(ChatMessage("Hello! I'm Apex AI, your Master Assistant. I can control every feature of this app. Try asking me to trade, analyze stocks, or change settings.", false))
    )
    private val _uiState = MutableStateFlow<ChatUiState>(ChatUiState.Success(_messages.value))
    val uiState = _uiState.asStateFlow()

    // Active Gemini Models available for your API Key
    private val supportedModels = listOf(
        "gemini-3.8-flash",
        "gemini-3.7-flash",
        "gemini-3.6-flash",
        "gemini-3.5-flash",
        "gemini-3.5-flash-lite",
        "gemini-3.1-flash-lite",
        "gemini-3.1-flash-lite-preview",
        "gemini-3-flash-preview",
        "gemini-2.5-flash",
        "gemini-2.5-flash-lite",
        "gemini-flash-latest",
        "gemini-flash-lite-latest",
        "gemini-3.1-pro-preview",
        "gemini-2.5-pro",
        "gemini-pro-latest",
        "gemini-4-hydrogen"
    )
    private var currentModelIndex = 0
    private val chatHistory = mutableListOf<GeminiContent>()

    private val appTools = GeminiTool(
        functionDeclarations = listOf(
            GeminiFunctionDeclaration(
                name = "perform_app_action",
                description = "Master command to control app state and data.",
                parameters = GeminiSchema(
                    type = "OBJECT",
                    properties = mapOf(
                        "action" to GeminiSchemaProperty("STRING", "Actions: execute_trade, navigate_to, analyze_stock, manage_watchlist, scan_health, audit_portfolio, thematic_finder, search_stock, refresh_portfolio, export_portfolio, toggle_currency, set_theme, logout, clear_all_data, reset_password, delete_account, mark_read, clear_notifications, toggle_notifications, update_trading_presets"),
                        "symbol" to GeminiSchemaProperty("STRING", "Stock ticker (e.g. AAPL)"),
                        "qty" to GeminiSchemaProperty("STRING", "Trade quantity"),
                        "price" to GeminiSchemaProperty("STRING", "Target price or 'market'"),
                        "type" to GeminiSchemaProperty("STRING", "'buy' or 'sell'"),
                        "operation" to GeminiSchemaProperty("STRING", "'add' or 'remove' for watchlist"),
                        "query" to GeminiSchemaProperty("STRING", "Search or theme query"),
                        "range" to GeminiSchemaProperty("STRING", "1D, 5D, 1M, 1Y, 5Y, MAX"),
                        "mode" to GeminiSchemaProperty("INTEGER", "0-System, 1-Light, 2-Dark"),
                        "enabled" to GeminiSchemaProperty("BOOLEAN", "True/False"),
                        "is_usd" to GeminiSchemaProperty("BOOLEAN", "True for USD, False for INR"),
                        "id" to GeminiSchemaProperty("STRING", "ID for item management"),
                        "buy_qty" to GeminiSchemaProperty("STRING", "Default buy preset"),
                        "sell_qty" to GeminiSchemaProperty("STRING", "Default sell preset"),
                        "screen" to GeminiSchemaProperty("STRING", "Valid screens: portfolio, watchlist, explore, predictions, settings, ideas, stock, history, notifications"),
                        "count" to GeminiSchemaProperty("INTEGER", "Count for batch actions")
                    ),
                    required = listOf("action")
                )
            ),
            GeminiFunctionDeclaration(name = "get_portfolio_summary", description = "Retrieves holdings and daily P&L."),
            GeminiFunctionDeclaration(name = "get_portfolio_analytics", description = "Retrieves win rate and sector breakdown."),
            GeminiFunctionDeclaration(name = "get_notifications", description = "Retrieves recent alerts."),
            GeminiFunctionDeclaration(name = "get_watchlist", description = "Retrieves live prices and symbols for all stocks in the user's watchlist."),
            GeminiFunctionDeclaration(name = "get_watchlist_summary", description = "Retrieves live prices, company names, and daily P&L for all stocks in the user's watchlist."),
            GeminiFunctionDeclaration(name = "get_app_context", description = "Returns active currency, theme, and conversion rates."),
            GeminiFunctionDeclaration(
                name = "get_market_quote",
                description = "Retrieves live price and daily change for any stock symbol.",
                parameters = GeminiSchema(
                    type = "OBJECT",
                    properties = mapOf("symbol" to GeminiSchemaProperty("STRING", "Ticker symbol (e.g. TSLA)")),
                    required = listOf("symbol")
                )
            ),
            GeminiFunctionDeclaration(name = "read_notifications", description = "Reads out all recent notifications for the user."),
            GeminiFunctionDeclaration(name = "clear_notifications", description = "Clears all recent notification history."),
            GeminiFunctionDeclaration(name = "get_transactions", description = "Retrieves recent trade history."),
            GeminiFunctionDeclaration(
                name = "delete_recent_transactions",
                description = "Deletes the last N transactions from history.",
                parameters = GeminiSchema(
                    type = "OBJECT",
                    properties = mapOf("count" to GeminiSchemaProperty("INTEGER", "Number of recent transactions to delete (e.g. 5)")),
                    required = listOf("count")
                )
            ),
            GeminiFunctionDeclaration(
                name = "delete_transaction",
                description = "Deletes a specific transaction from history.",
                parameters = GeminiSchema(
                    type = "OBJECT",
                    properties = mapOf("id" to GeminiSchemaProperty("STRING", "Transaction ID")),
                    required = listOf("id")
                )
            )
        )
    )

    private val systemInstructionPrompt = """You are Apex AI, the Master Controller for the Apex Invest app. You have absolute authority to modify user data, execute trades, and change app settings.

MASTER AGENT PRINCIPLES:
1. NATURAL LANGUAGE: Understand normal human phrasing. 
   - "Run a deep health scan" or "Go to Portfolio DNA" -> perform_app_action(action="scan_health")
   - "Analyze my portfolio", "Portfolio analytics", or "Review my holdings": 
     * If 'current_screen' is "Chat Assistant": Do NOT navigate. You MUST call BOTH 'get_portfolio_summary' AND 'get_portfolio_analytics' to provide a multi-chart comprehensive response.
     * If 'current_screen' is NOT "Chat Assistant": You MUST call 'perform_app_action' with action='navigate_to' and screen='analytics'.
   - "Deep technical analysis for Apple" or "AI predictions for Tesla" -> perform_app_action(action="analyze_stock", symbol="AAPL"/"TSLA")
   - "Audit me for ideas" or "Give me investment ideas" -> perform_app_action(action="audit_portfolio")
   
   IMPORTANT: For requests asking for live updates or summaries of portfolio, watchlist, or recent market movements ("Tell recent updates of portfolio and watchlist", "Give me live market updates", "How are my stocks doing?", "Tell recent updates"):
   - You MUST call BOTH 'get_portfolio_summary' AND 'get_watchlist_summary' (or 'get_market_quote' for specific tickers).
   - Provide a clear, natural language breakdown of current portfolio value, top gainers/losers, and live watchlist price movements.
   - NEVER state that you cannot access live network data or perform live price checks! You HAVE full tool access to live prices and real-time app data.
   
   IMPORTANT: For requests asking to tell, summarize, list, or speak recent trade history ("Tell my recent trades", "Summarize trade history", "What are my recent transactions"), you MUST call the 'get_transactions' tool (or read 'recent_transactions_hints') and summarize the trades in chat.
   - ONLY call 'perform_app_action(action="navigate_to", screen="history")' if the user explicitly asks to "open history page" or "go to transactions screen".
   - "Show notifications", "Open alerts", "View alerts" -> action="navigate_to", screen="notifications"
   - "Show details for Apple", "AAPL history", "Open AAPL" -> action="navigate_to", screen="stock", symbol="AAPL"
   - "Go to predictions" -> action="navigate_to", screen="predictions"
   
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

    private val client = GeminiClient(apiKey = apiKey)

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
            val newContent = GeminiContent(role = "user", parts = listOf(GeminiPart(text = userText)))
            val response = safeChatSend(newContent)
            if (response != null) handleResponse(response)
        }
    }

    private suspend fun safeChatSend(newContent: GeminiContent): GeminiGenerateContentResponse? {
        if (apiKey.isBlank() || apiKey == "YOUR_CHAT_API_KEY_HERE") {
            val error = "AI Configuration Error: Gemini API key is missing or unconfigured. Please add a valid Gemini API key to your local.properties file (e.g., CHAT_API_KEY=AIzaSy...)."
            _messages.update { current -> current.filter { !it.isPending } + ChatMessage(error, false) }
            _uiState.value = ChatUiState.Success(_messages.value)
            return null
        }

        chatHistory.add(newContent)
        var attempts = 0
        var lastException: Exception? = null

        while (attempts < supportedModels.size) {
            val modelToTry = supportedModels[(currentModelIndex + attempts) % supportedModels.size]
            try {
                val response = client.generateContent(
                    model = modelToTry,
                    contents = chatHistory,
                    systemInstructionText = systemInstructionPrompt,
                    tools = listOf(appTools),
                    temperature = 0.2
                )
                currentModelIndex = (currentModelIndex + attempts) % supportedModels.size
                response.candidates?.firstOrNull()?.content?.let { chatHistory.add(it) }
                return response
            } catch (e: Exception) {
                lastException = e
                Log.e("ChatVM", "AI Error with model $modelToTry: ${e.message}")
                attempts++
            }
        }

        val eMsg = lastException?.message ?: ""
        val error = if (eMsg.contains("403") || eMsg.contains("API_KEY") || eMsg.contains("PERMISSION_DENIED") || eMsg.contains("API key not valid")) {
            "AI Error (403): Invalid or unauthorized Gemini API key. Please verify CHAT_API_KEY in local.properties and ensure Google Generative AI API is enabled in Google AI Studio."
        } else {
            "AI Error: ${lastException?.localizedMessage ?: "Failed to connect to Gemini AI API."}"
        }

        _messages.update { current -> current.filter { !it.isPending } + ChatMessage(error, false) }
        _uiState.value = ChatUiState.Success(_messages.value)
        return null
    }

    private suspend fun handleResponse(response: GeminiGenerateContentResponse) {
        val functionCalls = response.functionCalls
        if (!functionCalls.isNullOrEmpty()) {
            val toolResponses = mutableListOf<GeminiPart>()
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
                        val action = call.getArgString("action") ?: ""
                        val params = mutableMapOf<String, String>()
                        call.args?.entrySet()?.forEach { entry ->
                            val valueStr = if (entry.value.isJsonPrimitive) entry.value.asString else entry.value.toString()
                            params[entry.key] = valueStr
                        }
                        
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
                                    val (isOpen, reason) = StockMetadataUtils.isMarketOpen(symbol)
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
                        val count = call.getArgString("count") ?: "1"
                        actionDispatcher.performAppAction("delete_recent_transactions", mapOf("count" to count))
                        mapOf("status" to "Bulk deletion of $count transactions requested")
                    }
                    "delete_transaction" -> {
                        turnRequestedNavigation = true
                        val id = call.getArgString("id") ?: ""
                        actionDispatcher.performAppAction("delete_transaction", mapOf("id" to id))
                        mapOf("status" to "Transaction $id deletion requested")
                    }
                    "get_watchlist_summary" -> mapOf("watchlist" to actionDispatcher.getWatchlistDetails())
                    "get_watchlist" -> mapOf("watchlist" to actionDispatcher.getWatchlistDetails())
                    "get_app_context" -> {
                        val portfolioSymbols = portfolioRepository.allPortfolioStocks.first().map { it.symbol }
                        val watchlistEntities = watchlistRepository.allWatchlistStocks.first()
                        val isUsd = actionDispatcher.isUsd()
                        val rates = actionDispatcher.getRates()
                        val currencySym = actionDispatcher.getCurrencySymbol()

                        val watchlistHints = watchlistEntities.map { item ->
                            val price = if (item.lastPrice > 0.0) item.lastPrice else com.apexinvest.app.data.util.SessionPriceCache.get(item.symbol)?.price ?: 0.0
                            val convertedPrice = getConvertedValue(price, item.symbol, isUsd, rates)
                            "${item.symbol} (${item.companyName}): $currencySym${String.format(java.util.Locale.US, "%,.2f", convertedPrice)} (${String.format(java.util.Locale.US, "%+.2f%%", item.changePercent)})"
                        }
                        val recentTrades = transactionRepository.getRecentTransactions(10).first().map { 
                            "[ID:${it.id}] ${it.type} ${it.quantity} ${it.symbol} @ $${it.price}" 
                        }
                        
                        mapOf(
                            "currency_symbol" to currencySym,
                            "is_usd" to isUsd,
                            "theme" to if (actionDispatcher.getThemeMode() == 2) "dark" else "light",
                            "conversion_rate_usd_to_inr" to (rates["INR"] ?: 83.0),
                            "current_screen" to actionDispatcher.getCurrentScreen(),
                            "user_holdings_hints" to portfolioSymbols,
                            "user_watchlist_hints" to watchlistHints,
                            "recent_transactions_hints" to recentTrades
                        )
                    }
                    "get_market_quote" -> {
                        val symbol = call.getArgString("symbol") ?: ""
                        val quote = marketDataRepository.fetchLivePriceOnly(symbol, forceNetwork = true, cachedCandlesJson = "", cachedTimestamp = 0)
                        if (quote != null) {
                            val isUsd = actionDispatcher.isUsd()
                            val rates = actionDispatcher.getRates()
                            val convertedPrice = getConvertedValue(quote.price, symbol, isUsd, rates)
                            val convertedChange =
                                getConvertedValue(quote.change, symbol, isUsd, rates)
                            
                            val nativeCurrency = guessCurrencyFromSymbol(symbol)
                            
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

                val jsonResult = gson.toJsonTree(mapOf("result" to result)).asJsonObject
                toolResponses.add(
                    GeminiPart(
                        functionResponse = GeminiFunctionResponse(
                            name = call.name,
                            id = call.id,
                            response = jsonResult
                        )
                    )
                )
            }
            val toolContent = GeminiContent(role = "user", parts = toolResponses)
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
        _messages.update { it.filter { it -> !it.isPending } + ChatMessage(finalMsg, false, charts = parsedCharts) }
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
