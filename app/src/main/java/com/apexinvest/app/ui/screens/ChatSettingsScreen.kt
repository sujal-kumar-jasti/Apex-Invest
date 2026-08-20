package com.apexinvest.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.SettingsVoice
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexinvest.app.ui.components.CommonScreenHeader
import com.apexinvest.app.ui.theme.BrandPurple
import com.apexinvest.app.utils.SessionManager
import com.apexinvest.app.viewmodel.ChatViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatSettingsScreen(
    viewModel: ChatViewModel,
    sessionManager: SessionManager,
    onBack: () -> Unit
) {
    var selectedMode by remember { mutableIntStateOf(sessionManager.getAiVoiceMode()) }
    var selectedVoice by remember { mutableStateOf(sessionManager.getAiVoiceType() ?: "") }
    
    val availableVoices = remember { viewModel.voiceManager?.getAvailableVoices() ?: emptyList() }
    
    val modes = listOf("Always Speak", "Mic Commands Only", "Never Speak")

    Scaffold(
        topBar = {
            CommonScreenHeader(
                title = "AI Assistant Settings",
                onBackClick = onBack
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text(
                    "Voice Response Mode",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = BrandPurple
                )
                Spacer(Modifier.height(8.dp))
            }
            
            items(modes.size) { index ->
                SettingsOptionRow(
                    label = modes[index],
                    isSelected = selectedMode == index,
                    onClick = { 
                        selectedMode = index
                        sessionManager.saveAiSettings(index, selectedVoice)
                    }
                )
            }
            
            item {
                Spacer(Modifier.height(16.dp))
                Text(
                    "AI Voice Style",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = BrandPurple
                )
                Spacer(Modifier.height(8.dp))
            }
            
            if (availableVoices.isEmpty()) {
                item {
                    Text("No additional system voices available.", color = Color.Gray, fontSize = 14.sp)
                }
            } else {
                items(availableVoices) { voice ->
                    SettingsOptionRow(
                        label = voice.substringAfterLast(".").replace("_", " "),
                        isSelected = selectedVoice == voice,
                        onClick = {
                            selectedVoice = voice
                            sessionManager.saveAiSettings(selectedMode, voice)
                            viewModel.voiceManager?.setVoice(voice)
                            viewModel.voiceManager?.speak("This is my new voice.")
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun SettingsOptionRow(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) BrandPurple.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = if (isSelected) BrandPurple else Color.Transparent
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                color = if (isSelected) BrandPurple else MaterialTheme.colorScheme.onSurface
            )
            if (isSelected) {
                Icon(Icons.Default.Check, null, tint = BrandPurple, modifier = Modifier.size(20.dp))
            }
        }
    }
}
