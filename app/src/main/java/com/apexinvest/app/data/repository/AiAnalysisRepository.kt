package com.apexinvest.app.data.repository

import com.apexinvest.app.api.IdeasApi
import com.apexinvest.app.api.PortfolioAnalysisRequest
import com.apexinvest.app.api.PredictionApiService
import com.apexinvest.app.api.models.DeepAnalysisResponse
import com.apexinvest.app.api.models.PortfolioSummary
import com.apexinvest.app.db.AnalysisCacheDao
import com.apexinvest.app.db.AnalysisCacheEntity
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext
import kotlin.time.Duration.Companion.milliseconds

class AiAnalysisRepository(
    private val predictionApiService: PredictionApiService,
    private val ideasApi: IdeasApi,
    private val analysisCacheDao: AnalysisCacheDao,
    private val gson: Gson
) {
    private val deepCache = ConcurrentHashMap<String, DeepAnalysisResponse>()
    private val portfolioCache = ConcurrentHashMap<String, PortfolioSummary>()

    fun getDeepAnalysisFlow(symbol: String, forceRefresh: Boolean = false): Flow<Pair<String, DeepAnalysisResponse?>> = flow {
        val s = symbol.uppercase().trim()
        val cacheKey = "DEEP_$s"
        
        // 1. Check Memory Cache
        val memCached = deepCache[s]
        if (memCached != null && !forceRefresh) {
            emit("COMPLETED" to memCached)
            return@flow
        }

        // 2. Check DB Cache
        val cached = analysisCacheDao.getAnalysisCache(cacheKey)
        val data = cached?.let { gson.fromJson(it.dataJson, DeepAnalysisResponse::class.java) }
        
        if (data != null) {
            deepCache[s] = data // Promote to memory
        }

        val isExpired = cached == null || (System.currentTimeMillis() - cached.timestamp > 86_400_000L)

        if (data != null && !forceRefresh && !isExpired) {
            emit("COMPLETED" to data)
            return@flow
        }

        try {
            emit((if (data != null) "Refreshing AI Data..." else "Initializing AI Engine...") to data)
            val jobId = predictionApiService.analyzeStock(s).jobId
            while(coroutineContext.isActive) {
                val status = predictionApiService.checkJobStatus(jobId)
                if (status.status == "COMPLETED") {
                    val res = gson.fromJson(gson.toJson(status.data), DeepAnalysisResponse::class.java)
                    analysisCacheDao.insertAnalysisCache(AnalysisCacheEntity(cacheKey, gson.toJson(res), "", System.currentTimeMillis()))
                    deepCache[s] = res // Update memory
                    emit("COMPLETED" to res)
                    break
                }
                else if (status.status == "FAILED") {
                    emit("Error: Analysis failed" to data)
                    break
                } else emit(status.status to data)
                delay(3000.milliseconds)
            }
        } catch (e: Exception) {
            emit("Error: ${e.localizedMessage}" to data)
        }
    }

    suspend fun getCachedDeepAnalysisSync(symbol: String): DeepAnalysisResponse? {
        val clean = symbol.uppercase().trim()
        val mem = deepCache[clean]
        if (mem != null) return mem

        // Check Room DB
        try {
            val dbCached = analysisCacheDao.getAnalysisCache("DEEP_$clean")
            if (dbCached != null && dbCached.dataJson.isNotEmpty()) {
                val data = gson.fromJson(dbCached.dataJson, DeepAnalysisResponse::class.java)
                if (data != null) {
                    deepCache[clean] = data
                    return data
                }
            }
        } catch (_: Exception) {}

        return null
    }

    fun getPortfolioAnalysisFlow(
        symbols: List<String>,
        currentSignature: String,
        forceRefresh: Boolean = false,
        onUpdate: suspend () -> Unit
    ): Flow<Pair<String, PortfolioSummary?>> = flow {
        val cacheKey = "PORTFOLIO_SUMMARY"
        val cached = analysisCacheDao.getAnalysisCache(cacheKey)

        val data = cached?.let {
            try { 
                val summary = gson.fromJson(it.dataJson, PortfolioSummary::class.java)
                summary?.stockBreakdowns?.forEach { breakdown ->
                    val k = breakdown.symbol.uppercase().trim()
                    if (k.isNotEmpty()) deepCache[k] = breakdown
                }
                summary
            } catch (_: Exception) { null }
        }

        val isExpired = cached == null || (System.currentTimeMillis() - cached.timestamp > 86_400_000L)
        val signatureMatches = cached?.signature == currentSignature

        if (data != null && !forceRefresh && !isExpired && signatureMatches) {
            emit("COMPLETED" to data)
            return@flow
        }

        try {
            emit("Gathering Portfolio Data..." to data)

            if (symbols.isEmpty()) {
                emit("EMPTY_PORTFOLIO" to null)
                return@flow
            }

            val jobId = predictionApiService.analyzePortfolio(PortfolioAnalysisRequest(symbols)).jobId
            while(coroutineContext.isActive) {
                val status = predictionApiService.checkJobStatus(jobId)
                if (status.status == "COMPLETED") {
                    val res = gson.fromJson(gson.toJson(status.data), PortfolioSummary::class.java)
                    analysisCacheDao.insertAnalysisCache(
                        AnalysisCacheEntity(cacheKey, gson.toJson(res), currentSignature, System.currentTimeMillis())
                    )

                    // Also promote and cache individual stock predictions into deepCache and Room DB
                    res.stockBreakdowns.forEach { breakdown ->
                        val k = breakdown.symbol.uppercase().trim()
                        if (k.isNotEmpty()) {
                            deepCache[k] = breakdown
                            analysisCacheDao.insertAnalysisCache(
                                AnalysisCacheEntity("DEEP_$k", gson.toJson(breakdown), "", System.currentTimeMillis())
                            )
                        }
                    }

                    onUpdate()

                    emit("COMPLETED" to res)
                    break
                } else if (status.status == "FAILED") {
                    emit("Error: Backend failure" to data)
                    break
                } else {
                    emit(status.status to data)
                }
                delay(3000.milliseconds)
            }
        } catch (e: Exception) {
            emit("Error: ${e.localizedMessage}" to data)
        }
    }

    suspend fun getAiPortfolioInsights(summary: String): String = withContext(Dispatchers.IO) {
        try {
            val res = ideasApi.getPortfolioAnalysis(com.apexinvest.app.api.models.PortfolioRequest(summary)).body()?.responseText
            if (!res.isNullOrBlank()) return@withContext res

            val cleanTickersOnly = summary.split(";").map { it.substringBefore("(").trim() }.filter { it.isNotEmpty() }.joinToString(", ")
            ideasApi.getPortfolioAnalysis(com.apexinvest.app.api.models.PortfolioRequest(cleanTickersOnly)).body()?.responseText ?: getOfflineFallback()
        } catch (_: Exception) {
            try {
                val cleanTickersOnly = summary.split(";").map { it.substringBefore("(").trim() }.filter { it.isNotEmpty() }.joinToString(", ")
                ideasApi.getPortfolioAnalysis(com.apexinvest.app.api.models.PortfolioRequest(cleanTickersOnly)).body()?.responseText ?: getOfflineFallback()
            } catch (_: Exception) {
                getOfflineFallback()
            }
        }
    }

    suspend fun getAiThematicInsights(theme: String): String = withContext(Dispatchers.IO) {
        try {
            ideasApi.getThematicAnalysis(com.apexinvest.app.api.models.ThemeRequest(theme)).body()?.responseText ?: getOfflineFallback()
        } catch (_: Exception) {
            getOfflineFallback()
        }
    }

    suspend fun getCachedAiInsights(key: String): String? = withContext(Dispatchers.IO) {
        val cached = analysisCacheDao.getAnalysisCache(key)?.dataJson
        if (cached == getOfflineFallback()) null else cached
    }

    suspend fun saveAiInsights(key: String, data: String) = withContext(Dispatchers.IO) {
        if (data != getOfflineFallback()) {
            analysisCacheDao.insertAnalysisCache(AnalysisCacheEntity(key, data))
        }
    }

    private fun getOfflineFallback(): String = "[RISK] Offline Mode: Unable to reach server.\n[SUGGESTION] SPY | QQQ | GLD"
}

