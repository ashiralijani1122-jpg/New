package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.data.FilterPreset
import com.example.data.UiStatus
import com.example.data.VoiceEffect
import com.example.ui.MainViewModel
import com.example.ui.theme.AgentEditorViolet
import com.example.ui.theme.AgentGrowthEmerald
import com.example.ui.theme.CallLiveRed
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

@Composable
fun EditStudioScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val videoUri by viewModel.selectedVideoUri.collectAsStateWithLifecycle()
    val meta by viewModel.selectedVideoMeta.collectAsStateWithLifecycle()
    val filter by viewModel.editorFilter.collectAsStateWithLifecycle()
    val speed by viewModel.editorSpeed.collectAsStateWithLifecycle()
    val voiceFx by viewModel.editorVoiceFx.collectAsStateWithLifecycle()
    val pauseCut by viewModel.pauseCutEnabled.collectAsStateWithLifecycle()
    val trimStart by viewModel.trimStartMs.collectAsStateWithLifecycle()
    val trimEnd by viewModel.trimEndMs.collectAsStateWithLifecycle()
    val progress by viewModel.exportProgress.collectAsStateWithLifecycle()
    val status by viewModel.editorStatus.collectAsStateWithLifecycle()

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) viewModel.onVideoPicked(uri)
    }

    val filterTintOverlay: Color = when (filter) {
        FilterPreset.ORIGINAL -> Color.Transparent
        FilterPreset.CINEMA -> Color(0x281B2A4A)
        FilterPreset.VIBRANT -> Color(0x1CFF9800)
        FilterPreset.WARM -> Color(0x2EFFA726)
        FilterPreset.NOIR -> Color(0x48000000)
        FilterPreset.CYBER -> Color(0x289333EA)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioObsidian)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Video Editor Agent",
                    style = MaterialTheme.typography.headlineMedium,
                    color = StudioTextPrimary
                )
                Text(
                    text = "Filters, slow/fast speed, voice FX & pause cut",
                    style = MaterialTheme.typography.bodyMedium,
                    color = StudioTextSecondary
                )
            }
            Button(
                onClick = {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AgentEditorViolet,
                    contentColor = StudioTextPrimary
                ),
                modifier = Modifier.testTag("pick_video_button")
            ) {
                Icon(Icons.Rounded.VideoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Pick")
            }
        }

        // Video Player Stage with Live Filter Overlay & Speed/Pitch Preview
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9.5f)
                .clip(RoundedCornerShape(18.dp))
                .background(StudioSurface),
            contentAlignment = Alignment.Center
        ) {
            if (videoUri != null) {
                val player = remember(videoUri) {
                    ExoPlayer.Builder(context).build().apply {
                        setMediaItem(MediaItem.fromUri(videoUri!!))
                        repeatMode = Player.REPEAT_MODE_ALL
                        prepare()
                    }
                }
                LaunchedEffect(speed, voiceFx) {
                    player.playbackParameters = PlaybackParameters(
                        speed.coerceIn(0.5f, 2.0f),
                        voiceFx.pitchMultiplier.coerceIn(0.5f, 2.0f)
                    )
                }
                DisposableEffect(player) {
                    onDispose { player.release() }
                }
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            this.player = player
                            useController = true
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
                // Instant visual filter tint preview
                if (filterTintOverlay != Color.Transparent) {
                    Box(modifier = Modifier.fillMaxSize().background(filterTintOverlay))
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Rounded.MovieCreation,
                        contentDescription = null,
                        tint = AgentEditorViolet,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = "Pick a video from gallery to edit",
                        style = MaterialTheme.typography.titleMedium,
                        color = StudioTextPrimary
                    )
                    Text(
                        text = "Zero storage permissions • Android Photo Picker",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioTextSecondary
                    )
                }
            }
        }

        // Filter Effects Section
        EditorSectionCard(title = "Color Effects & Filters", icon = Icons.Rounded.AutoFixHigh) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = filter == preset,
                        onClick = { viewModel.setEditorFilter(preset) },
                        label = { Text(preset.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AgentEditorViolet.copy(alpha = 0.25f),
                            selectedLabelColor = StudioTextPrimary
                        ),
                        modifier = Modifier.testTag("filter_chip_${preset.name.lowercase()}")
                    )
                }
            }
        }

        // Slow Motion & Speed Section
        EditorSectionCard(
            title = "Speed Control (${String.format("%.2f", speed)}x)",
            icon = Icons.Rounded.Speed
        ) {
            Slider(
                value = speed,
                onValueChange = { viewModel.setEditorSpeed(it) },
                valueRange = 0.5f..2.0f,
                colors = SliderDefaults.colors(
                    thumbColor = AgentEditorViolet,
                    activeTrackColor = AgentEditorViolet
                )
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                    FilterChip(
                        selected = kotlin.math.abs(speed - spd) < 0.05f,
                        onClick = { viewModel.setEditorSpeed(spd) },
                        label = { Text("${spd}x", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Voice Changer Section
        EditorSectionCard(title = "Voice Changer FX", icon = Icons.Rounded.GraphicEq) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VoiceEffect.entries.forEach { fx ->
                    FilterChip(
                        selected = voiceFx == fx,
                        onClick = { viewModel.setEditorVoiceFx(fx) },
                        label = { Text(fx.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AgentEditorViolet.copy(alpha = 0.25f),
                            selectedLabelColor = StudioTextPrimary
                        ),
                        modifier = Modifier.testTag("voice_fx_${fx.name.lowercase()}")
                    )
                }
            }
        }

        // Trim & Auto Pause Cut Section
        EditorSectionCard(title = "Trim & Pause Removal", icon = Icons.Rounded.ContentCut) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Trim Dead Pauses", style = MaterialTheme.typography.titleMedium, color = StudioTextPrimary)
                    Text("Tightens ending gap for crisp Shorts/YouTube pacing", style = MaterialTheme.typography.bodyMedium, color = StudioTextSecondary)
                }
                Switch(
                    checked = pauseCut,
                    onCheckedChange = { viewModel.setPauseCutEnabled(it) },
                    colors = SwitchDefaults.colors(checkedThumbColor = StudioObsidian, checkedTrackColor = AgentEditorViolet)
                )
            }
            if (meta.durationMs > 1000L) {
                val maxDur = meta.durationMs.toFloat()
                val startSec = (trimStart / 1000f)
                val endSec = (trimEnd.takeIf { it > trimStart } ?: meta.durationMs) / 1000f
                Text(
                    text = "Trim: ${"%.1f".format(startSec)}s — ${"%.1f".format(endSec)}s",
                    style = MaterialTheme.typography.labelMedium,
                    color = AgentEditorViolet
                )
                val rangeEnd = (trimEnd.takeIf { it > 0L }?.toFloat() ?: maxDur).coerceIn(0f, maxDur)
                val rangeStart = trimStart.toFloat().coerceIn(0f, rangeEnd)
                RangeSlider(
                    value = rangeStart..rangeEnd,
                    onValueChange = { range ->
                        viewModel.setTrimRange(range.start.toLong(), range.endInclusive.toLong())
                    },
                    valueRange = 0f..maxDur,
                    colors = SliderDefaults.colors(
                        thumbColor = AgentEditorViolet,
                        activeTrackColor = AgentEditorViolet
                    )
                )
            }
        }

        // Progress / Status Feedback
        when (val s = status) {
            is UiStatus.Loading -> {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(s.label, style = MaterialTheme.typography.bodyMedium, color = AgentEditorViolet)
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(99.dp)),
                        color = AgentEditorViolet,
                        trackColor = StudioSurfaceElevated
                    )
                }
            }
            is UiStatus.Error -> {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CallLiveRed.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, CallLiveRed.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(s.message, style = MaterialTheme.typography.bodyMedium, color = StudioTextPrimary, modifier = Modifier.padding(12.dp))
                }
            }
            is UiStatus.Success -> {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = AgentGrowthEmerald.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, AgentGrowthEmerald.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(s.message, style = MaterialTheme.typography.bodyMedium, color = AgentGrowthEmerald, modifier = Modifier.padding(12.dp))
                }
            }
            UiStatus.Idle -> {}
        }

        Button(
            onClick = { viewModel.exportAndHandOffToUpload() },
            enabled = status !is UiStatus.Loading && videoUri != null,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = AgentEditorViolet,
                contentColor = StudioTextPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("export_and_handoff_button")
        ) {
            Text(
                text = "Export Edit & Send to Upload Agent",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun EditorSectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = AgentEditorViolet, modifier = Modifier.size(18.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, color = StudioTextPrimary)
            }
            content()
        }
    }
}
