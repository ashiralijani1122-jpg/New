package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AgentRole
import com.example.data.LanguageStyle
import com.example.data.VoiceOption
import com.example.ui.MainViewModel
import com.example.ui.components.agentIcon
import com.example.ui.theme.AgentGrowthEmerald
import com.example.ui.theme.AgentResearchCyan
import com.example.ui.theme.CallLiveRed
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceSettingsScreen(
    viewModel: MainViewModel,
    onSignOut: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val voices by viewModel.availableVoices.collectAsStateWithLifecycle()
    val currentStyle = LanguageStyle.fromRaw(settings.languageStyle)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioObsidian)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column {
            Text(
                text = "Hindi Voice Models & Style",
                style = MaterialTheme.typography.headlineMedium,
                color = StudioTextPrimary
            )
            Text(
                text = "Customize har agent ki voice, pitch, speed aur bolne ka andaaz",
                style = MaterialTheme.typography.bodyMedium,
                color = StudioTextSecondary
            )
        }

        // Speaking Style Selector
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Bolne Ka Andaaz (Persona Style)", style = MaterialTheme.typography.titleMedium, color = StudioTextPrimary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LanguageStyle.entries.forEach { style ->
                        FilterChip(
                            selected = currentStyle == style,
                            onClick = {
                                viewModel.updateSettings { it.copy(languageStyle = style.name) }
                            },
                            label = { Text(style.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AgentResearchCyan.copy(alpha = 0.25f),
                                selectedLabelColor = StudioTextPrimary
                            ),
                            modifier = Modifier.testTag("style_chip_${style.name.lowercase()}")
                        )
                    }
                }
                Text(currentStyle.subtitle, style = MaterialTheme.typography.labelSmall, color = AgentResearchCyan)
            }
        }

        // Hands-free Continuous Call Controls
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Live Call Behavior", style = MaterialTheme.typography.titleMedium, color = StudioTextPrimary)
                SettingToggleRow(
                    title = "Always-On Continuous Mic",
                    subtitle = "Sunta rahe jab tak aap call end na karo",
                    checked = settings.continuousCall,
                    onCheckedChange = { on -> viewModel.updateSettings { it.copy(continuousCall = on) } }
                )
                SettingToggleRow(
                    title = "Silent Mic Restart",
                    subtitle = "Suppresses beep/chime sound while listening loops",
                    checked = settings.silentMicRestart,
                    onCheckedChange = { on -> viewModel.updateSettings { it.copy(silentMicRestart = on) } }
                )
                SettingToggleRow(
                    title = "Auto Agent-to-Agent Handoff",
                    subtitle = "Agents automatically react and talk to each other",
                    checked = settings.autoHandoff,
                    onCheckedChange = { on -> viewModel.updateSettings { it.copy(autoHandoff = on) } }
                )
            }
        }

        // Per-Agent Voice, Pitch & Speed Customization
        Text("Customize Each Agent's Voice", style = MaterialTheme.typography.titleMedium, color = StudioTextPrimary)
        AgentRole.squad.forEach { role ->
            AgentVoiceConfigCard(
                role = role,
                selectedVoiceId = settings.voiceFor(role),
                pitch = settings.pitchFor(role),
                rate = settings.rateFor(role),
                voices = voices,
                onVoiceSelected = { voiceId ->
                    viewModel.updateSettings { s ->
                        when (role) {
                            AgentRole.RESEARCH -> s.copy(researchVoice = voiceId)
                            AgentRole.EDITOR -> s.copy(editorVoice = voiceId)
                            AgentRole.UPLOAD -> s.copy(uploadVoice = voiceId)
                            AgentRole.GROWTH -> s.copy(growthVoice = voiceId)
                            AgentRole.USER -> s
                        }
                    }
                },
                onPitchChange = { p ->
                    viewModel.updateSettings { s ->
                        when (role) {
                            AgentRole.RESEARCH -> s.copy(researchPitch = p.toDouble())
                            AgentRole.EDITOR -> s.copy(editorPitch = p.toDouble())
                            AgentRole.UPLOAD -> s.copy(uploadPitch = p.toDouble())
                            AgentRole.GROWTH -> s.copy(growthPitch = p.toDouble())
                            AgentRole.USER -> s
                        }
                    }
                },
                onRateChange = { r ->
                    viewModel.updateSettings { s ->
                        when (role) {
                            AgentRole.RESEARCH -> s.copy(researchRate = r.toDouble())
                            AgentRole.EDITOR -> s.copy(editorRate = r.toDouble())
                            AgentRole.UPLOAD -> s.copy(uploadRate = r.toDouble())
                            AgentRole.GROWTH -> s.copy(growthRate = r.toDouble())
                            AgentRole.USER -> s
                        }
                    }
                },
                onTest = { viewModel.testAgentVoice(role) }
            )
        }

        OutlinedButton(
            onClick = onSignOut,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, CallLiveRed.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("sign_out_button")
        ) {
            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = CallLiveRed, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Sign Out", color = CallLiveRed)
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = StudioTextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = StudioTextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = StudioObsidian, checkedTrackColor = AgentGrowthEmerald)
        )
    }
}

@Composable
private fun AgentVoiceConfigCard(
    role: AgentRole,
    selectedVoiceId: String,
    pitch: Float,
    rate: Float,
    voices: List<VoiceOption>,
    onVoiceSelected: (String) -> Unit,
    onPitchChange: (Float) -> Unit,
    onRateChange: (Float) -> Unit,
    onTest: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = voices.firstOrNull { it.id == selectedVoiceId }?.label ?: "Auto Hindi / Creator Match"

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = StudioSurface,
        border = BorderStroke(1.dp, role.accentColor.copy(alpha = 0.42f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(agentIcon(role), contentDescription = null, tint = role.accentColor, modifier = Modifier.size(20.dp))
                    Text(role.displayName, style = MaterialTheme.typography.titleMedium, color = StudioTextPrimary)
                }
                IconButton(onClick = onTest) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Test ${role.displayName} voice", tint = role.accentColor)
                }
            }

            // Voice Dropdown
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = StudioSurfaceElevated,
                onClick = { expanded = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(selectedLabel, style = MaterialTheme.typography.bodyMedium, color = StudioTextPrimary)
                    Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Choose voice", tint = StudioTextSecondary)
                }
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                    modifier = Modifier.background(StudioSurfaceElevated)
                ) {
                    voices.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.label, color = StudioTextPrimary) },
                            onClick = {
                                onVoiceSelected(option.id)
                                expanded = false
                            }
                        )
                    }
                }
            }

            Text("Pitch: ${"%.2f".format(pitch)}", style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
            Slider(
                value = pitch,
                onValueChange = onPitchChange,
                valueRange = 0.6f..1.6f,
                colors = SliderDefaults.colors(thumbColor = role.accentColor, activeTrackColor = role.accentColor)
            )
            Text("Speed: ${"%.2f".format(rate)}x", style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
            Slider(
                value = rate,
                onValueChange = onRateChange,
                valueRange = 0.7f..1.6f,
                colors = SliderDefaults.colors(thumbColor = role.accentColor, activeTrackColor = role.accentColor)
            )
        }
    }
}
