package com.apexinvest.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.apexinvest.app.api.models.DeepAnalysisResponse
import com.apexinvest.app.api.models.PortfolioSummary
import com.apexinvest.app.data.PortfolioRepository
import com.apexinvest.app.data.repository.AiAnalysisRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

// --- UI STATES (STALE-WHILE-REVALIDATE) ---

sealed class AnalysisState {
    object Idle : AnalysisState()
    data class Loading(val message: String, val data: DeepAnalysisResponse? = null) : AnalysisState()
    data class Success(val data: DeepAnalysisResponse) : AnalysisState()
    data class Error(val message: String, val data: DeepAnalysisResponse? = null) : AnalysisState()
}

sealed class PortfolioHealthState {
    object Idle : PortfolioHealthState()
    data class Loading(val message: String, val summary: PortfolioSummary? = null) : PortfolioHealthState()
    data class Success(val summary: PortfolioSummary) : PortfolioHealthState()
    data class Error(val message: String, val summary: PortfolioSummary? = null) : PortfolioHealthState()
}

// --- VIEW MODEL ---

class PredictionViewModel(
    private val aiAnalysisRepository: AiAnalysisRepository,
    private val portfolioRepository: PortfolioRepository
) : ViewModel() {

    private val _analysisState = MutableStateFlow<AnalysisState>(AnalysisState.Idle)
    val analysisState: StateFlow<AnalysisState> = _analysisState.asStateFlow()

    private val _portfolioHealthState = MutableStateFlow<PortfolioHealthState>(PortfolioHealthState.Idle)
    val portfolioHealthState: StateFlow<PortfolioHealthState> = _portfolioHealthState.asStateFlow()

    // Remembers last queried symbol for auto-retry
    private var lastAnalyzedSymbol: String? = null

    // --- FUNCTION 1: Analyze Single Stock ---
    fun analyzeStock(symbol: String, forceRefresh: Boolean = false) {
        val cleanSymbol = symbol.uppercase().trim()
        lastAnalyzedSymbol = cleanSymbol
        val currentState = _analysisState.value

        // Skip network call if data is already present and fresh
        if (!forceRefresh && currentState is AnalysisState.Success && currentState.data.symbol == cleanSymbol) {
            return
        }

        // OPTIMIZATION: Instant Memory Cache Check (Synchronous on Main Thread)
        val memCached = aiAnalysisRepository.getCachedDeepAnalysisSync(cleanSymbol)
        if (memCached != null && !forceRefresh) {
            _analysisState.value = AnalysisState.Success(memCached)
            return
        }

        // If we have data for a DIFFERENT symbol, clear it immediately to avoid showing wrong data
        val isDifferentSymbol = when (currentState) {
            is AnalysisState.Success -> currentState.data.symbol != cleanSymbol
            is AnalysisState.Error -> currentState.data?.symbol != cleanSymbol
            is AnalysisState.Loading -> currentState.data?.symbol != cleanSymbol
            else -> false
        }

        if (isDifferentSymbol) {
            _analysisState.value = AnalysisState.Idle 
        }

        viewModelScope.launch(Dispatchers.IO) {
            // Re-read cache from DB (Async)
            val updatedState = _analysisState.value
            val existingData = when (updatedState) {
                is AnalysisState.Success -> if (updatedState.data.symbol == cleanSymbol) updatedState.data else null
                is AnalysisState.Error -> if (updatedState.data?.symbol == cleanSymbol) updatedState.data else null
                is AnalysisState.Loading -> if (updatedState.data?.symbol == cleanSymbol) updatedState.data else null
                else -> null
            }

            // Still nothing? Try DB lookup directly
            var finalExistingData = existingData
            if (finalExistingData == null) {
                val dbCached = aiAnalysisRepository.getCachedAiInsights("DEEP_$cleanSymbol")
                if (!dbCached.isNullOrEmpty()) {
                    try {
                        finalExistingData = com.google.gson.Gson().fromJson(dbCached, DeepAnalysisResponse::class.java)
                        if (finalExistingData != null) {
                            // Found it! Post success immediately to stop loading spinner
                            _analysisState.value = AnalysisState.Success(finalExistingData)
                        }
                    } catch (_: Exception) {}
                }
            }

            // Only enter Loading state if we have absolutely NO data or it's a forced refresh
            if (finalExistingData == null || forceRefresh) {
                val msg = if (forceRefresh) "Refreshing analysis..." else "Starting analysis..."
                _analysisState.value = AnalysisState.Loading(msg, finalExistingData)
            } else {
                // STABILITY FIX: Ensure we are in SUCCESS state before starting flow to prevent blinks
                if (_analysisState.value !is AnalysisState.Success || (_analysisState.value as AnalysisState.Success).data.symbol != cleanSymbol) {
                    _analysisState.value = AnalysisState.Success(finalExistingData)
                }
            }

            aiAnalysisRepository.getDeepAnalysisFlow(cleanSymbol, forceRefresh).collect { (status, data) ->
                when (status) {
                    "COMPLETED" -> {
                        if (data != null) {
                            _analysisState.value = AnalysisState.Success(data)
                        } else {
                            _analysisState.value = AnalysisState.Error("Failed to parse data.", finalExistingData)
                        }
                    }
                    else -> {
                        if (status.startsWith("Error", ignoreCase = true) || status.startsWith("Connection Error", ignoreCase = true)) {
                            val cleanMsg = sanitizeErrorMessage(status)
                            _analysisState.value = AnalysisState.Error(cleanMsg, data ?: finalExistingData)
                        } else {
                            // DONT emit generic Loading if we already have Success or finalExistingData
                            // This is the primary fix for the "double blink"
                            if (finalExistingData == null || forceRefresh) {
                                _analysisState.value = AnalysisState.Loading(status, data ?: finalExistingData)
                            }
                        }
                    }
                }
            }
        }
    }

    // --- FUNCTION 2: Scan Full Portfolio ---
    fun scanPortfolio(forceRefresh: Boolean = false) {
        val currentState = _portfolioHealthState.value
        if (currentState is PortfolioHealthState.Loading) return
        if (!forceRefresh && currentState is PortfolioHealthState.Success) return

        val existingSummary = when (currentState) {
            is PortfolioHealthState.Success -> currentState.summary
            is PortfolioHealthState.Error -> currentState.summary
            else -> null
        }

        _portfolioHealthState.value = PortfolioHealthState.Loading("Gathering Portfolio Data...", existingSummary)

        viewModelScope.launch(Dispatchers.IO) {
            val stocks = portfolioRepository.allPortfolioStocks.first()
            val symbols = stocks.map { it.symbol }
            val currentSignature = stocks.sortedBy { it.symbol }.joinToString("|") { "${it.symbol}:${it.quantity}" }

            aiAnalysisRepository.getPortfolioAnalysisFlow(
                symbols = symbols,
                currentSignature = currentSignature,
                forceRefresh = forceRefresh,
                onUpdate = {}
            ).collect { (status, summary) ->
                when (status) {
                    "COMPLETED" -> {
                        if (summary != null) {
                            _portfolioHealthState.value = PortfolioHealthState.Success(summary)
                        } else {
                            _portfolioHealthState.value = PortfolioHealthState.Error("Failed to parse portfolio data.", existingSummary)
                        }
                    }
                    "EMPTY_PORTFOLIO" -> {
                        // Treat an empty tracking list as an explicit clean Error/Idle state
                        _portfolioHealthState.value = PortfolioHealthState.Error("Your portfolio is empty. Add stocks to view predictions.", null)
                    }
                    else -> {
                        if (status.startsWith("Error", ignoreCase = true)) {
                            // Make exceptions human-readable
                            val cleanMsg = sanitizeErrorMessage(status)
                            _portfolioHealthState.value = PortfolioHealthState.Error(cleanMsg, summary ?: existingSummary)
                        } else {
                            _portfolioHealthState.value = PortfolioHealthState.Loading(status, summary ?: existingSummary)
                        }
                    }
                }
            }
        }
    }

    // Sanitize technical errors into clean UI states
    private fun sanitizeErrorMessage(rawError: String): String {
        val lower = rawError.lowercase()
        return when {
            lower.contains("unable to resolve host") || lower.contains("unknownhost") || lower.contains("timeout") || lower.contains("network") ->
                "Currently offline. Waiting for connection..."
            lower.contains("backend failure") || lower.contains("500") || lower.contains("502") ->
                "Server is temporarily unavailable. Retrying..."
            else -> "Analysis interrupted. Tap to retry."
        }
    }

    fun setAnalysisData(data: DeepAnalysisResponse) {
        _analysisState.value = AnalysisState.Success(data)
    }

    fun clearAnalysisState() {
        _analysisState.value = AnalysisState.Idle
        lastAnalyzedSymbol = null
    }

    fun clearAllData() {
        _analysisState.value = AnalysisState.Idle
        _portfolioHealthState.value = PortfolioHealthState.Idle
        lastAnalyzedSymbol = null
    }
}