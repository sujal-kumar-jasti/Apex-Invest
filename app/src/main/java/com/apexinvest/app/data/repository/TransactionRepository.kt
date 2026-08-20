package com.apexinvest.app.data.repository

import android.util.Log
import com.apexinvest.app.api.ApexAuthApiService
import com.apexinvest.app.api.models.MarketData
import com.apexinvest.app.api.models.TransactionItem
import com.apexinvest.app.data.PortfolioRepository
import com.apexinvest.app.data.StockPortfolioItem
import com.apexinvest.app.data.TransactionDao
import com.apexinvest.app.data.TransactionEntity
import com.apexinvest.app.data.TransactionType
import com.apexinvest.app.db.AnalysisCacheDao
import com.apexinvest.app.db.PortfolioDao
import com.apexinvest.app.utils.SessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TransactionRepository(
    private val transactionDao: TransactionDao,
    private val portfolioDao: PortfolioDao,
    private val portfolioRepository: PortfolioRepository,
    private val portfolioSyncRepository: PortfolioSyncRepository,
    private val portfolioStatsRepository: PortfolioStatsRepository,
    private val analysisCacheDao: AnalysisCacheDao,
    private val authApiService: ApexAuthApiService,
    private val sessionManager: SessionManager
) {
    fun getAllTransactionHistory(): Flow<List<TransactionEntity>> = transactionDao.getAllTransactions()
    fun getRecentTransactions(limit: Int): Flow<List<TransactionEntity>> = transactionDao.getRecentTransactions(limit)

    suspend fun recordTrade(symbol: String, type: TransactionType, quantity: Double, price: Double, dateString: String) = withContext(Dispatchers.IO) {
        val cleanSymbol = symbol.uppercase().trim()
        val timestamp = System.currentTimeMillis()
        val authHeader = sessionManager.getAuthHeader()

        transactionDao.insertTransaction(TransactionEntity(symbol = cleanSymbol, type = type, quantity = quantity, price = price, timestamp = timestamp, fees = 0.0, notes = "Manual Trade on $dateString"))

        val current = portfolioDao.getStockBySymbol(cleanSymbol)
        if (type == TransactionType.BUY) {
            if (current == null) {
                portfolioRepository.addStockToPortfolio(
                    StockPortfolioItem(cleanSymbol, quantity, price, dateString),
                    MarketData(price = price, previousClose = price)
                )
            } else {
                val newQty = current.quantity + quantity
                val newAvg = ((current.quantity * current.buyPrice) + (quantity * price)) / newQty
                portfolioDao.insertStock(current.copy(quantity = newQty, buyPrice = newAvg, lastUpdated = dateString))
            }
        } else {
            current?.let {
                val newQty = it.quantity - quantity
                if (newQty <= 0.0001) portfolioDao.deleteStock(it)
                else portfolioDao.insertStock(it.copy(quantity = newQty, lastUpdated = dateString))
            }
        }
        
        // Instant update to widgets after trade
        portfolioStatsRepository.pushWidgetUpdate()

        CoroutineScope(Dispatchers.IO).launch {
            if (authHeader != null) {
                try { authApiService.recordCloudTrade(authHeader, TransactionItem(id = null, cleanSymbol, type.name, quantity, price, 0.0, "Manual Trade on $dateString", timestamp)) } catch (_: Exception) {}
            }
        }

        analysisCacheDao.clearAll()
        portfolioSyncRepository.fetchAndUpdatePrice(cleanSymbol)
    }

    suspend fun deleteTransaction(transaction: TransactionEntity) = withContext(Dispatchers.IO) {
        val authHeader = sessionManager.getAuthHeader()

        transactionDao.deleteTransaction(transaction)

        if (authHeader != null && transaction.cloudId != null) {
            try {
                val response = authApiService.deleteCloudTransaction(authHeader, transaction.cloudId)
                if (!response.isSuccessful) {
                    Log.e("TransactionRepo", "Failed to delete from cloud. Code: ${response.code()}")
                }
            } catch (e: Exception) {
                Log.e("TransactionRepo", "Network error while deleting transaction: ${e.message}")
            }
        }
    }
}
