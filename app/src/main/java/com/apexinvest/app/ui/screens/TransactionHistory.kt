package com.apexinvest.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Wallet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apexinvest.app.ui.components.CommonScreenHeader
import com.apexinvest.app.ui.components.glassCard
import com.apexinvest.app.ui.theme.AppColors
import com.apexinvest.app.ui.theme.BrandPurple
import com.apexinvest.app.ui.theme.LocalAppColors
import com.apexinvest.app.util.getCurrencySymbol
import com.apexinvest.app.util.toCleanString
import com.apexinvest.app.viewmodel.PortfolioViewModel
import com.apexinvest.app.viewmodel.TransactionUiModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun TransactionHistory(
    portfolioViewModel: PortfolioViewModel,
    onBack: () -> Unit,
    isConnected: Boolean
) {
    val scope = rememberCoroutineScope()
    val appColors = LocalAppColors.current

    var isSyncing by remember { mutableStateOf(false) }
    var showConfirmDialog by remember { mutableStateOf(false) }
    
    val selectedIds = remember { mutableStateListOf<Int>() }
    val isSelectionMode = selectedIds.isNotEmpty()

    BackHandler {
        if (isSelectionMode) selectedIds.clear() else onBack()
    }

    val uiState by portfolioViewModel.uiState.collectAsStateWithLifecycle()
    val analyticsState by portfolioViewModel.transactionAnalyticsState.collectAsStateWithLifecycle()
    
    // Smooth loading state: Only show if data is truly initial and we haven't loaded anything yet
    val isScreenLoading = analyticsState.isInitial && analyticsState.mappedHistory.isEmpty()
    val currencySymbol = remember(uiState.isUsd) { getCurrencySymbol(if (uiState.isUsd) "USD" else "INR") }

    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val meshBrush = remember(isDark) {
        Brush.verticalGradient(listOf(BrandPurple.copy(alpha = if (isDark) 0.12f else 0.05f), Color.Transparent))
    }

    // Check if banner is visible for padding technique
    val globalUiMessage by portfolioViewModel.uiMessage.collectAsStateWithLifecycle()
    val isTopBannerVisible = !isConnected || globalUiMessage != null

    if (showConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            title = { Text("Delete Transactions?", fontWeight = FontWeight.Bold) },
            text = { Text("Permanently remove ${selectedIds.size} records from your history?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            portfolioViewModel.deleteSelectedTransactions(selectedIds.toSet())
                            selectedIds.clear()
                            showConfirmDialog = false
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = appColors.trendRed)
                ) { Text("DELETE", fontWeight = FontWeight.Black) }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) { Text("CANCEL") }
            },
            shape = RoundedCornerShape(24.dp)
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .background(meshBrush)
            .then(
                if (isTopBannerVisible) Modifier.consumeWindowInsets(WindowInsets.statusBars)
                else Modifier
            )
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Contextual Header
            CommonScreenHeader(
                title = if (isSelectionMode) null else "Global Ledger",
                onBackClick = if (isSelectionMode) null else onBack,
                applyStatusBarsPadding = isConnected,
                leadingContent = if (isSelectionMode) {
                    {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 0.dp)
                        ) {
                            IconButton(
                                onClick = { selectedIds.clear() },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Default.Close, "Cancel Selection", modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${selectedIds.size} selected",
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                                fontWeight = FontWeight.ExtraBold,
                                color = BrandPurple,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }
                } else null,
                trailingContent = {
                    if (isSelectionMode) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = {
                                    if (selectedIds.size == analyticsState.mappedHistory.size) selectedIds.clear()
                                    else {
                                        selectedIds.clear()
                                        selectedIds.addAll(analyticsState.mappedHistory.map { it.id })
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 4.dp),
                                modifier = Modifier.height(32.dp).padding(end = 2.dp)
                            ) {
                                Text(
                                    text = if (selectedIds.size == analyticsState.mappedHistory.size) "NONE" else "ALL",
                                    fontWeight = FontWeight.Black,
                                    fontSize = 10.sp,
                                    color = BrandPurple
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            IconButton(
                                onClick = { showConfirmDialog = true },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Default.Delete, "Delete", tint = appColors.trendRed, modifier = Modifier.size(20.dp))
                            }
                        }
                    } else {
                        if (isSyncing) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = BrandPurple)
                        } else {
                            IconButton(onClick = {
                                scope.launch {
                                    isSyncing = true
                                    portfolioViewModel.loadPortfolioAndPrices()
                                    delay(400.milliseconds)
                                    isSyncing = false
                                }
                            }) {
                                Icon(Icons.Default.Refresh, "Sync", tint = BrandPurple)
                            }
                        }
                    }
                }
            )

            if (isScreenLoading) {
                Box(Modifier.fillMaxSize(), Alignment.Center) {
                    CircularProgressIndicator(color = BrandPurple)
                }
            } else if (analyticsState.mappedHistory.isEmpty()) {
                Box(Modifier.fillMaxSize(), Alignment.Center) {
                    Text("No market activity.", color = Color.Gray, fontWeight = FontWeight.Bold)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Summary Card (Only in default mode)
                    if (!isSelectionMode) {
                        item {
                            TransactionSummaryCard(
                                totalBuy = analyticsState.totalBuy,
                                totalSell = analyticsState.totalSell,
                                currencySymbol = currencySymbol,
                                isDark = isDark,
                                appColors = appColors
                            )
                        }
                    }

                    items(analyticsState.mappedHistory, key = { it.id }) { item ->
                        TransactionRow(
                            item = item,
                            isSelected = selectedIds.contains(item.id),
                            isSelectionMode = isSelectionMode,
                            currencySymbol = currencySymbol,
                            isDark = isDark,
                            appColors = appColors,
                            onClick = {
                                if (isSelectionMode) {
                                    if (selectedIds.contains(item.id)) selectedIds.remove(item.id)
                                    else selectedIds.add(item.id)
                                }
                            },
                            onLongClick = {
                                if (!isSelectionMode) selectedIds.add(item.id)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TransactionSummaryCard(
    totalBuy: Double,
    totalSell: Double,
    currencySymbol: String,
    isDark: Boolean,
    appColors: AppColors
) {
    val netFlow = totalBuy - totalSell
    val isNetPositive = netFlow >= 0
    val totalVolume = totalBuy + totalSell
    val buyRatio = if (totalVolume > 0) (totalBuy / totalVolume).toFloat() else 0.5f

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 4.dp),
        shape = RoundedCornerShape(32.dp),
        tonalElevation = 8.dp,
        shadowElevation = if (isDark) 0.dp else 4.dp
    ) {
        Column(modifier = Modifier.glassCard(isDark, RoundedCornerShape(32.dp)).padding(22.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .background(BrandPurple.copy(alpha = 0.15f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Wallet, null, tint = BrandPurple, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("NET CASH FLOW", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black, fontSize = 9.sp)
                        Text(if (isNetPositive) "Capital Flow In" else "Capital Flow Out", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    }
                }
                Text(
                    text = "${if (isNetPositive) "+" else "-"}$currencySymbol${abs(netFlow).toCleanString()}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                    color = if (isNetPositive) appColors.trendGreen else MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(Modifier.height(18.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FlowPill(label = "Invested", value = "$currencySymbol${totalBuy.toCleanString()}", color = appColors.trendGreen, isDark = isDark, modifier = Modifier.weight(1f))
                FlowPill(label = "Liquidated", value = "$currencySymbol${totalSell.toCleanString()}", color = appColors.trendRed, isDark = isDark, modifier = Modifier.weight(1f))
            }

            Spacer(Modifier.height(18.dp))

            LinearProgressIndicator(
                progress = { buyRatio },
                modifier = Modifier.fillMaxWidth().height(10.dp).clip(CircleShape),
                color = appColors.trendGreen,
                trackColor = appColors.trendRed,
            )

            Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Buy ${(buyRatio * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = appColors.trendGreen)
                Text("Sell ${100 - (buyRatio * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = appColors.trendRed)
            }
        }
    }
}

@Composable
private fun FlowPill(label: String, value: String, color: Color, isDark: Boolean, modifier: Modifier) {
    Box(
        modifier = modifier
            .glassCard(isDark, RoundedCornerShape(18.dp))
            .border(1.dp, Color.Black.copy(alpha = 0.05f), RoundedCornerShape(18.dp))
            .padding(12.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).background(color, CircleShape))
                Spacer(Modifier.width(6.dp))
                Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color.Gray)
            }
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun TransactionRow(
    item: TransactionUiModel,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    currencySymbol: String,
    isDark: Boolean,
    appColors: AppColors,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val trendColor: Color = if (item.isBuy) appColors.trendGreen else appColors.trendRed
    val cardBg by animateColorAsState(
        targetValue = if (isSelected) BrandPurple.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.4f else 0.6f),
        label = "SelectionColor"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        shape = RoundedCornerShape(20.dp),
        color = cardBg,
        border = if (isSelected) {
            androidx.compose.foundation.BorderStroke(2.dp, BrandPurple)
        } else {
            androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.6f else 0.8f))
        }
    ) {
        Row(
            modifier = Modifier
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(trendColor.copy(alpha = 0.1f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (item.isBuy) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown,
                    contentDescription = null,
                    tint = trendColor,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(Modifier.width(14.dp))

            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(item.symbol, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier
                            .background(trendColor.copy(alpha = 0.15f), RoundedCornerShape(30.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(if (item.isBuy) "BUY" else "SELL", color = trendColor, fontWeight = FontWeight.Bold, fontSize = 9.sp)
                    }
                }
                Text("${item.quantityStr} Units  •  ${item.formattedDate}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${if (item.isBuy) "+" else "-"}$currencySymbol${item.totalValue.toCleanString()}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = trendColor
                )
                Text("@ $currencySymbol${item.convertedPrice.toCleanString()}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            }
        }
    }
}
