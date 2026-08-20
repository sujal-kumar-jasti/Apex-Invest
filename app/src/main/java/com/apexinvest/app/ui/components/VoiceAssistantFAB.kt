package com.apexinvest.app.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.apexinvest.app.ui.theme.BrandPurple
import com.apexinvest.app.util.SpeechState
import com.apexinvest.app.viewmodel.ChatViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun VoiceAssistantFAB(
    viewModel: ChatViewModel,
    onNavigateToChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val voiceManager = viewModel.voiceManager ?: return
    val isListening by voiceManager.isListening.collectAsState()
    val isSpeaking by voiceManager.isSpeaking.collectAsState()
    val speechState by voiceManager.speechState.collectAsState()
    val spokenText by voiceManager.spokenText.collectAsState()
    val scope = rememberCoroutineScope()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            voiceManager.startListening()
        }
    }

    // Auto-send when results are ready
    LaunchedEffect(speechState) {
        if (speechState == SpeechState.RESULTS_READY) {
            if (spokenText.isNotBlank()) {
                viewModel.sendMessage(spokenText, isVoice = true)
            }
            voiceManager.resetState()
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isListening || speechState == SpeechState.PROCESSING) 1.25f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val bgColor by animateColorAsState(
        targetValue = when(speechState) {
            SpeechState.LISTENING -> Color.Red
            SpeechState.PROCESSING -> Color.Yellow
            else -> BrandPurple
        },
        animationSpec = tween(300),
        label = "color"
    )

    Box(
        modifier = modifier
            .padding(end = 24.dp)
            .wrapContentSize()
    ) {
        Surface(
            modifier = Modifier
                .size(64.dp)
                .scale(pulseScale)
                .shadow(12.dp, CircleShape, spotColor = BrandPurple)
                .clip(CircleShape)
                .background(bgColor)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitFirstDown()
                            Log.d("VoiceFAB", "Touch Down")
                            
                            var isLongPress = false
                            val longPressJob = scope.launch {
                                delay(400) // Precise long press threshold
                                isLongPress = true
                                Log.d("VoiceFAB", "Hold Detected - Activating Mic")
                                
                                val permissionCheck = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                                if (permissionCheck == PackageManager.PERMISSION_GRANTED) {
                                    voiceManager.stopSpeaking()
                                    voiceManager.startListening()
                                } else {
                                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                            
                            val up = waitForUpOrCancellation()
                            longPressJob.cancel()
                            
                            if (isLongPress) {
                                Log.d("VoiceFAB", "Release - Hold Complete")
                                voiceManager.stopListening()
                            } else if (up != null) {
                                Log.d("VoiceFAB", "Release - Tap Detected")
                                if (isSpeaking) {
                                    voiceManager.stopSpeaking()
                                } else {
                                    onNavigateToChat()
                                }
                            }
                        }
                    }
                },
            color = bgColor,
            shape = CircleShape
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (speechState == SpeechState.PROCESSING) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(30.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = if (isListening) Icons.Default.Mic else Icons.Default.AutoAwesome,
                        contentDescription = "AI Assistant",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }

        if (isSpeaking) {
            IconButton(
                onClick = { voiceManager.stopSpeaking() },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (-48).dp)
                    .size(40.dp)
                    .shadow(4.dp, CircleShape)
                    .background(Color.Red, CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Default.StopCircle,
                    contentDescription = "Stop Speaking",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        if ((isListening || speechState == SpeechState.PROCESSING) && spokenText.isNotBlank()) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(y = (-64).dp)
                    .widthIn(max = 240.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.95f),
                tonalElevation = 8.dp,
                border = BorderStroke(1.dp, BrandPurple.copy(alpha = 0.3f))
            ) {
                Text(
                    text = spokenText,
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
