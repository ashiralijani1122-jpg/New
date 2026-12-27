package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AgentRole
import com.example.ui.MainViewModel
import com.example.ui.components.AgentSquadCard
import com.example.ui.components.LiveCaptionCard
import com.example.ui.components.VoiceEqualizerBars
import com.example.ui.theme.AgentGrowthEmerald
import com.example.ui.theme.AgentResearchCyan
import com.example.ui.theme.CallLiveRed
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioTextMuted
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeamCallScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val isCallActive by viewModel.isCallActive.collectAsStateWithLifecycle()
    val isMicMuted by viewModel.isMicMuted.collectAsStateWithLifecycle()
    val isCameraOn by viewModel.isCameraOn.collectAsStateWithLifecycle()
    val callSeconds by viewModel.callSeconds.collectAsStateWithLifecycle()
    val activeSpeaker by viewModel.activeSpeaker.collectAsStateWithLifecycle()
    val activeCaption by viewModel.activeCaptionText.collectAsStateWithLifecycle()
    val actionHint by viewModel.activeActionHint.collectAsStateWithLifecycle()
    val isAiThinking by viewModel.isAiThinking.collectAsStateWithLifecycle()
    val callError by viewModel.callError.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val audioLevel by viewModel.audioLevel.collectAsStateWithLifecycle()
    val speakingWordIndex by viewModel.speakingWordIndex.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()

    var typedCommand by remember { mutableStateOf("") }
    var showTranscriptSheet by remember { mutableStateOf(false) }
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasCamPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasMicPermission = granted
        if (granted && !isCallActive) viewModel.startCall()
    }
    val camLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCamPermission = granted
        if (granted && !isCameraOn) viewModel.toggleCamera()
    }

    val recPulse by rememberInfiniteTransition(label = "rec").animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "recAlpha"
    )

    val mins = callSeconds / 60
    val secs = callSeconds % 60
    val formattedTime = remember(mins, secs) { "%02d:%02d".format(mins, secs) }

    val shownCaption = when {
        partialTranscript.isNotBlank() -> partialTranscript
        else -> activeCaption
    }
    val shownSpeaker = if (partialTranscript.isNotBlank()) AgentRole.USER else activeSpeaker

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioObsidian)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Top Broadcast Call Header (REC badge + Title + Monospace Timer)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .alpha(if (isCallActive) recPulse else 0.45f)
                        .clip(CircleShape)
                        .background(CallLiveRed)
                )
                Text(
                    text = if (isCallActive) "LIVE" else "REC",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isCallActive) CallLiveRed else StudioTextSecondary
                )
            }
            Text(
                text = "CreatorCrew team call",
                style = MaterialTheme.typography.titleMedium,
                color = StudioTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formattedTime,
                style = MaterialTheme.typography.labelMedium,
                color = StudioTextPrimary
            )
        }

        // Top Host Stage: Live CameraX Front Feed or Studio Avatar Stage
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 8.8f)
                .clip(RoundedCornerShape(20.dp))
                .background(StudioSurface)
        ) {
            if (isCameraOn && hasCamPermission && !LocalInspectionMode.current) {
                CameraPreviewBox(modifier = Modifier.fillMaxSize())
            } else {
                val previewBg = if (LocalInspectionMode.current) painterResource(R.drawable.img_studio_hero) else null
                val previewAvatar = if (LocalInspectionMode.current) painterResource(R.drawable.img_creator_avatar) else null
                AsyncImage(
                    model = R.drawable.img_studio_hero,
                    contentDescription = "Studio background",
                    placeholder = previewBg,
                    error = previewBg,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(StudioObsidian.copy(alpha = 0.25f), StudioObsidian.copy(alpha = 0.72f))
                            )
                        )
                )
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AsyncImage(
                        model = R.drawable.img_creator_avatar,
                        contentDescription = "Creator avatar",
                        placeholder = previewAvatar,
                        error = previewAvatar,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                    )
                    Text(
                        text = when {
                            isCallActive && isListening -> "Listening hands-free..."
                            isCallActive && isMicMuted -> "Mic muted"
                            isCallActive -> "In live crew call"
                            else -> "Tap Call to start hands-free talk"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = StudioTextPrimary
                    )
                }
            }

            // Live Mic Audio Level Pill (top-right inside video stage)
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp),
                shape = RoundedCornerShape(99.dp),
                color = StudioObsidian.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, if (isListening) AgentResearchCyan.copy(alpha = 0.7f) else StudioOutline)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VoiceEqualizerBars(
                        color = AgentResearchCyan,
                        active = isListening || activeSpeaker == AgentRole.USER,
                        audioLevel = audioLevel
                    )
                    Text(
                        text = if (isListening) "MIC ON" else if (isCallActive) "STANDBY" else "IDLE",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isListening) AgentResearchCyan else StudioTextSecondary
                    )
                }
            }
        }

        // 2x2 AI Agent Squad Grid (exact video-inspired multi-agent live call grid)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(108.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AgentSquadCard(
                    role = AgentRole.GROWTH,
                    isSpeaking = activeSpeaker == AgentRole.GROWTH,
                    audioLevel = audioLevel,
                    modifier = Modifier.weight(1f),
                    onClick = { viewModel.focusAgent(AgentRole.GROWTH) }
                )
                AgentSquadCard(
                    role = AgentRole.RESEARCH,
                    isSpeaking = activeSpeaker == AgentRole.RESEARCH,
                    audioLevel = audioLevel,
                    modifier = Modifier.weight(1f),
                    onClick = { viewModel.focusAgent(AgentRole.RESEARCH) }
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(108.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AgentSquadCard(
                    role = AgentRole.UPLOAD,
                    isSpeaking = activeSpeaker == AgentRole.UPLOAD,
                    audioLevel = audioLevel,
                    modifier = Modifier.weight(1f),
                    onClick = { viewModel.focusAgent(AgentRole.UPLOAD) }
                )
                AgentSquadCard(
                    role = AgentRole.EDITOR,
                    isSpeaking = activeSpeaker == AgentRole.EDITOR,
                    audioLevel = audioLevel,
                    modifier = Modifier.weight(1f),
                    onClick = { viewModel.focusAgent(AgentRole.EDITOR) }
                )
            }
        }

        // Error Banner (transparent real error surfacing)
        AnimatedVisibility(visible = !callError.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = CallLiveRed.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, CallLiveRed.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = callError.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudioTextPrimary,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    IconButton(onClick = { viewModel.clearCallError() }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss error", tint = StudioTextPrimary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Live Highlighted Subtitle Card
        LiveCaptionCard(
            speaker = shownSpeaker,
            captionText = shownCaption,
            highlightedWordIndex = if (partialTranscript.isNotBlank()) 999 else speakingWordIndex,
            actionHint = actionHint,
            isThinking = isAiThinking,
            modifier = Modifier.weight(1f, fill = false)
        )

        Spacer(modifier = Modifier.weight(1f))

        // Quick Text Command Bar (works anytime alongside hands-free mic)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = typedCommand,
                onValueChange = { typedCommand = it },
                placeholder = {
                    Text(
                        "Bolo ya likho: 'Trending topic do' / 'Cinema filter lagao'",
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudioTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = StudioSurfaceElevated,
                    unfocusedContainerColor = StudioSurface,
                    focusedBorderColor = AgentResearchCyan,
                    unfocusedBorderColor = StudioOutline,
                    focusedTextColor = StudioTextPrimary,
                    unfocusedTextColor = StudioTextPrimary
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("crew_command_input")
            )
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = AgentResearchCyan,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("crew_send_button")
            ) {
                IconButton(
                    onClick = {
                        if (typedCommand.isNotBlank()) {
                            viewModel.sendMessageToCrew(typedCommand)
                            typedCommand = ""
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Send message to agents",
                        tint = StudioObsidian,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Video-style Bottom Call Controls Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Camera Toggle
            Surface(
                shape = CircleShape,
                color = if (isCameraOn) AgentResearchCyan.copy(alpha = 0.2f) else StudioSurfaceElevated,
                border = BorderStroke(1.dp, if (isCameraOn) AgentResearchCyan else StudioOutline),
                modifier = Modifier
                    .size(50.dp)
                    .testTag("toggle_camera_button")
            ) {
                IconButton(onClick = {
                    if (!hasCamPermission) camLauncher.launch(Manifest.permission.CAMERA)
                    else viewModel.toggleCamera()
                }) {
                    Icon(
                        imageVector = if (isCameraOn) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                        contentDescription = "Toggle camera preview",
                        tint = if (isCameraOn) AgentResearchCyan else StudioTextPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Mic Mute / Unmute Toggle
            Surface(
                shape = CircleShape,
                color = if (isMicMuted) CallLiveRed.copy(alpha = 0.22f) else StudioSurfaceElevated,
                border = BorderStroke(1.dp, if (isMicMuted) CallLiveRed else StudioOutline),
                modifier = Modifier
                    .size(50.dp)
                    .testTag("toggle_mic_button")
            ) {
                IconButton(onClick = {
                    if (!hasMicPermission) micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    else viewModel.toggleMicMute()
                }) {
                    Icon(
                        imageVector = if (isMicMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        contentDescription = "Toggle microphone mute",
                        tint = if (isMicMuted) CallLiveRed else StudioTextPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Transcript Sheet Button
            Surface(
                shape = CircleShape,
                color = StudioSurfaceElevated,
                border = BorderStroke(1.dp, StudioOutline),
                modifier = Modifier
                    .size(50.dp)
                    .testTag("transcript_button")
            ) {
                IconButton(onClick = { showTranscriptSheet = true }) {
                    Icon(
                        imageVector = Icons.Rounded.Forum,
                        contentDescription = "Open full call transcript",
                        tint = StudioTextPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Iconic Start / End Call Pill Button
            Surface(
                shape = CircleShape,
                color = if (isCallActive) CallLiveRed else AgentGrowthEmerald,
                modifier = Modifier
                    .width(78.dp)
                    .height(50.dp)
                    .testTag("call_action_button")
            ) {
                IconButton(onClick = {
                    if (!isCallActive && !hasMicPermission) {
                        micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    } else {
                        viewModel.toggleCall()
                    }
                }) {
                    Icon(
                        imageVector = if (isCallActive) Icons.Rounded.CallEnd else Icons.Rounded.Call,
                        contentDescription = if (isCallActive) "End team call" else "Start live team call",
                        tint = if (isCallActive) StudioTextPrimary else StudioObsidian,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    }

    if (showTranscriptSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTranscriptSheet = false },
            containerColor = StudioSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Call Transcript (${messages.size})",
                        style = MaterialTheme.typography.titleLarge,
                        color = StudioTextPrimary
                    )
                    IconButton(onClick = { viewModel.clearChatHistory() }) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear transcript", tint = CallLiveRed)
                    }
                }
                if (messages.isEmpty()) {
                    Text(
                        text = "No messages yet. Start the call or send a command to your crew!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudioTextSecondary,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(messages, key = { it.id.ifBlank { "${it.agentRole}_${it.hashCode()}" } }) { msg ->
                            val role = AgentRole.fromRaw(msg.agentRole)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = role.cardBgColor,
                                border = BorderStroke(1.dp, role.accentColor.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = role.displayName + if (msg.handoffTo.isNotBlank()) " → ${msg.handoffTo}" else "",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = role.accentColor
                                    )
                                    Text(
                                        text = msg.text,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Normal),
                                        color = StudioTextPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraPreviewBox(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    LaunchedEffect(lifecycleOwner) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            try {
                val provider = future.get()
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                provider.unbindAll()
                provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_FRONT_CAMERA,
                    preview
                )
            } catch (_: Exception) {}
        }, ContextCompat.getMainExecutor(context))
    }
    AndroidView(factory = { previewView }, modifier = modifier)
}
