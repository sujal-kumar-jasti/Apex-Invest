package com.apexinvest.app.ui.screens

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import com.apexinvest.app.ui.theme.BrandPurple
import com.apexinvest.app.viewmodel.ChartData
import com.apexinvest.app.viewmodel.ChartEntry
import com.apexinvest.app.viewmodel.ChatMessage
import com.apexinvest.app.viewmodel.ChatUiState
import com.apexinvest.app.viewmodel.ChatViewModel
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.columnModel
import com.patrykandpatrick.vico.compose.cartesian.data.lineModel
import com.patrykandpatrick.vico.compose.cartesian.layer.CartesianLayerPadding
import com.patrykandpatrick.vico.compose.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.component.rememberTextComponent
import com.patrykandpatrick.vico.compose.cartesian.data.ColumnCartesianLayerModel
import com.patrykandpatrick.vico.compose.common.data.ExtraStore
import com.patrykandpatrick.vico.compose.common.component.LineComponent
import dev.jeziellago.compose.markdowntext.MarkdownText

// A vibrant, expanded palette for premium charts
val ChartColors = listOf(
    BrandPurple,        // Purple
    Color(0xFF2ECC71),  // Green
    Color(0xFFF1C40F),  // Yellow
    Color(0xFF3498DB),  // Blue
    Color(0xFFE74C3C),  // Red
    Color(0xFFE67E22),  // Orange
    Color(0xFF1ABC9C),  // Teal
    Color(0xFF9B59B6),  // Amethyst
    Color(0xFF34495E),  // Wet Asphalt
    Color(0xFFD35400),  // Pumpkin
    Color(0xFFC0392B),  // Pomegranate
    Color(0xFF8E44AD),  // Wisteria
    Color(0xFF27AE60),  // Nephritis
    Color(0xFF16A085)   // Green Sea
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatAssistantScreen(
    viewModel: ChatViewModel,
    onBack: () -> Unit,
    onNavigateToSettings: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spokenText = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.get(0)
            if (spokenText != null) {
                inputText = spokenText
                viewModel.sendMessage(spokenText)
                inputText = ""
            }
        }
    }

    fun startVoiceInput() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "How can I help?")
        }
        speechLauncher.launch(intent)
    }

    val surfaceColor = MaterialTheme.colorScheme.surface
    val isDark = surfaceColor.luminance() < 0.5f

    val meshBrush = remember(isDark) {
        Brush.verticalGradient(
            listOf(BrandPurple.copy(alpha = if (isDark) 0.15f else 0.08f), Color.Transparent)
        )
    }

    LaunchedEffect(uiState) {
        if (uiState is ChatUiState.Success) {
            val messages = (uiState as ChatUiState.Success).messages
            if (messages.isNotEmpty()) {
                listState.animateScrollToItem(messages.size - 1)
            }
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AutoAwesome, null, tint = BrandPurple, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Apex AI", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
                    }
                },
                navigationIcon = {
                    Box(
                        modifier = Modifier
                            .padding(start = 12.dp)
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f), CircleShape)
                            .clickable(onClick = onBack),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Navigate Back",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onNavigateToSettings) {
                        Icon(Icons.Default.Settings, null, tint = BrandPurple)
                    }
                    IconButton(onClick = { viewModel.clearChat() }) {
                        Icon(Icons.Default.DeleteSweep, null, tint = MaterialTheme.colorScheme.error)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Unspecified,
                    navigationIconContentColor = Color.Unspecified,
                    titleContentColor = Color.Unspecified,
                    actionIconContentColor = Color.Unspecified
                )
            )
        },
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier
            .background(MaterialTheme.colorScheme.background)
            .background(meshBrush)
            .fillMaxSize()
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
        ) {
            Box(modifier = Modifier.weight(1f)) {
                when (val state = uiState) {
                    is ChatUiState.Success -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            items(state.messages) { message ->
                                ChatBubble(message, isDark)
                            }
                        }
                    }
                    else -> {}
                }
            }

            ChatInput(
                text = inputText,
                onTextChange = { inputText = it },
                onSend = {
                    viewModel.sendMessage(inputText)
                    inputText = ""
                },
                onVoiceClick = { 
                    val voiceManager = viewModel.voiceManager
                    if (voiceManager?.isSpeaking?.value == true) {
                        voiceManager.stopSpeaking()
                    } else {
                        startVoiceInput()
                    }
                },
                isSpeaking = viewModel.voiceManager?.isSpeaking?.collectAsState()?.value ?: false,
                isDark = isDark
            )
        }
    }
}

@Composable
fun ChatBubble(message: ChatMessage, isDark: Boolean) {
    val textColor = if (message.isUser) Color.White else MaterialTheme.colorScheme.onSurface
    val bubbleBg = if (message.isUser) BrandPurple else if (isDark) Color.White.copy(0.08f) else Color.Black.copy(0.04f)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (message.isUser) Alignment.End else Alignment.Start
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(
                    topStart = 20.dp, topEnd = 20.dp,
                    bottomStart = if (message.isUser) 20.dp else 4.dp,
                    bottomEnd = if (message.isUser) 4.dp else 20.dp
                ))
                .background(bubbleBg)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .widthIn(max = 320.dp)
        ) {
            if (message.isPending) {
                TypingIndicator(color = textColor)
            } else {
                Column {
                    if (message.isUser) {
                        Text(text = message.text, color = textColor, fontSize = 15.sp)
                    } else {
                        MarkdownText(
                            markdown = message.text,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = textColor,
                                fontSize = 15.sp,
                                lineHeight = 22.sp
                            )
                        )
                    }
                }
            }
        }

        if (message.charts.isNotEmpty()) {
            if (message.charts.size == 1) {
                Spacer(Modifier.height(8.dp))
                AIChartContent(message.charts[0], isDark)
            } else {
                Spacer(Modifier.height(12.dp))
                // Premium Horizontal Carousel for multiple charts
                val pagerState = rememberPagerState { message.charts.size }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        pageSpacing = 16.dp
                    ) { page ->
                        AIChartContent(message.charts[page], isDark)
                    }
                    
                    Spacer(Modifier.height(8.dp))
                    
                    // Simple Page Indicator
                    Row(
                        modifier = Modifier.padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        repeat(message.charts.size) { index ->
                            val color = if (pagerState.currentPage == index) BrandPurple else BrandPurple.copy(alpha = 0.2f)
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(color)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AIChartContent(chartData: ChartData, isDark: Boolean) {
    val cardBg = if (isDark) Color(0xFF1E1E2A) else Color(0xFFFFFFFF)
    val borderColor = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)

    Surface(
        color = cardBg,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = if (isDark) 0.dp else 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 12.dp)
            .height(480.dp) // Consistent height for equal sizing
            .then(if (isDark) Modifier.border(1.dp, borderColor, RoundedCornerShape(24.dp)) else Modifier)
    ) {
        Column(modifier = Modifier.padding(24.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(BrandPurple.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.AutoAwesome, null, tint = BrandPurple, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = chartData.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        letterSpacing = 0.5.sp
                    )
                }
                
                chartData.unit?.let { unit ->
                    Surface(
                        color = BrandPurple.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = unit,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = BrandPurple,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(Modifier.height(28.dp))

            // Dynamic Chart Rendering
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                contentAlignment = Alignment.Center
            ) {
                when {
                    chartData.type.equals("pie", ignoreCase = true) -> PremiumDonutChart(chartData.data)
                    chartData.type.equals("line", ignoreCase = true) -> PremiumLineChart(chartData.data)
                    else -> PremiumBarChart(chartData.data)
                }
            }

            Spacer(Modifier.height(28.dp))

            // Premium Grid/Parameter Legend
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                chartData.data.forEachIndexed { index, entry ->
                    val color = try {
                        entry.color?.let { Color(it.toColorInt()) } ?: ChartColors[index % ChartColors.size]
                    } catch (_: Exception) {
                        ChartColors[index % ChartColors.size]
                    }

                    Surface(
                        color = color.copy(alpha = if (isDark) 0.12f else 0.06f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .width(130.dp) // Consistent width for grid items
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(color))
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = entry.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                    maxLines = 1
                                )
                                val isPercent = chartData.unit == "%"
                                val unitPrefix = if (chartData.unit?.length == 1 && !isPercent) chartData.unit else ""
                                val unitSuffix = if (isPercent) chartData.unit else if ((chartData.unit?.length ?: 0) > 1) " ${chartData.unit ?: ""}" else ""
                                Text(
                                    text = "$unitPrefix${entry.value}$unitSuffix".trim(),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PremiumDonutChart(data: List<ChartEntry>) {
    val total = data.sumOf { it.value }.coerceAtLeast(1.0) // Prevent divide by zero
    val animationProgress = remember { Animatable(0f) }

    LaunchedEffect(data) {
        animationProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1200, easing = FastOutSlowInEasing)
        )
    }

    Canvas(modifier = Modifier.size(180.dp)) {
        var currentStartAngle = -90f

        data.forEachIndexed { index, entry ->
            val sweepAngle = ((entry.value / total) * 360f).toFloat() * animationProgress.value
            val color = try {
                entry.color?.let { Color(it.toColorInt()) } ?: ChartColors[index % ChartColors.size]
            } catch (e: Exception) {
                ChartColors[index % ChartColors.size]
            }

            drawArc(
                color = color,
                startAngle = currentStartAngle,
                sweepAngle = sweepAngle,
                useCenter = false,
                style = Stroke(width = 48.dp.toPx(), cap = StrokeCap.Butt)
            )
            // Add a tiny gap between slices
            currentStartAngle += (sweepAngle + 2f)
        }
    }
}

@Composable
fun PremiumLineChart(data: List<ChartEntry>) {
    val modelProducer = remember { CartesianChartModelProducer() }

    LaunchedEffect(data) {
        modelProducer.runTransaction {
            lineModel {
                series(data.map { it.value })
            }
        }
    }

    CartesianChartHost(
        chart = rememberCartesianChart(
            rememberLineCartesianLayer(
                lineProvider = LineCartesianLayer.LineProvider.series(
                    LineCartesianLayer.Line(
                        fill = LineCartesianLayer.LineFill.single(Fill(BrandPurple)),
                        areaFill = LineCartesianLayer.AreaFill.single(Fill(BrandPurple.copy(alpha = 0.2f)))
                    )
                )
            ),
            startAxis = VerticalAxis.rememberStart(
                label = rememberTextComponent(
                    style = TextStyle(
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                        fontSize = 10.sp
                    )
                ),
                line = null,
                tick = null
            )
        ),
        modelProducer = modelProducer,
        modifier = Modifier.fillMaxSize()
    )
}

@Composable
fun PremiumBarChart(data: List<ChartEntry>) {
    val modelProducer = remember { CartesianChartModelProducer() }

    LaunchedEffect(data) {
        modelProducer.runTransaction {
            columnModel {
                series(data.map { it.value })
            }
        }
    }

    val barComponents = data.mapIndexed { index, entry ->
        val color = try {
            entry.color?.let { Color(it.toColorInt()) } ?: ChartColors[index % ChartColors.size]
        } catch (_: Exception) {
            ChartColors[index % ChartColors.size]
        }
        rememberLineComponent(
            fill = Fill(color),
            thickness = 20.dp,
            shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
        )
    }

    CartesianChartHost(
        chart = rememberCartesianChart(
            rememberColumnCartesianLayer(
                columnProvider = object : ColumnCartesianLayer.ColumnProvider {
                    override fun getColumn(
                        entry: ColumnCartesianLayerModel.Entry,
                        extraStore: ExtraStore
                    ): LineComponent {
                        return barComponents.getOrElse(entry.x.toInt() % barComponents.size) { barComponents[0] }
                    }

                    override fun getWidestSeriesColumn(
                        seriesKey: Any,
                        seriesIndex: Int,
                        extraStore: ExtraStore
                    ): LineComponent {
                        return barComponents[0]
                    }
                },
                columnCollectionSpacing = 16.dp
            ),
            startAxis = VerticalAxis.rememberStart(
                label = rememberTextComponent(
                    style = TextStyle(
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                        fontSize = 10.sp
                    )
                ),
                line = null,
                tick = null
            ),
            layerPadding = { CartesianLayerPadding(scalableStart = 24.dp, scalableEnd = 24.dp) }
        ),
        modelProducer = modelProducer,
        modifier = Modifier.fillMaxSize()
    )
}

@Composable
fun TypingIndicator(color: Color) {
    val transition = rememberInfiniteTransition(label = "typing")
    val dotAlpha by transition.animateFloat(
        initialValue = 0.2f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
        label = "alpha"
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        repeat(3) {
            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(color.copy(alpha = dotAlpha)))
            if (it < 2) Spacer(Modifier.width(4.dp))
        }
    }
}

@Composable
fun ChatInput(
    text: String,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    onVoiceClick: () -> Unit,
    isSpeaking: Boolean,
    isDark: Boolean
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .navigationBarsPadding(),
        shape = CircleShape,
        color = if (isDark) Color.White.copy(0.08f) else Color.Black.copy(0.04f),
        border = BorderStroke(1.dp, if (isDark) Color.White.copy(0.1f) else Color.Black.copy(0.05f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onVoiceClick) {
                Icon(
                    imageVector = if (isSpeaking) Icons.Default.StopCircle else Icons.Default.Mic,
                    null, 
                    tint = if (isSpeaking) Color.Red else BrandPurple
                )
            }

            TextField(
                value = text,
                onValueChange = onTextChange,
                placeholder = { Text("Ask Apex AI...", fontSize = 14.sp) },
                modifier = Modifier.weight(1f),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    disabledContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                )
            )

            FloatingActionButton(
                onClick = onSend,
                modifier = Modifier.size(40.dp),
                shape = CircleShape,
                containerColor = BrandPurple,
                contentColor = Color.White,
                elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, null, modifier = Modifier.size(18.dp))
            }
        }
    }
}