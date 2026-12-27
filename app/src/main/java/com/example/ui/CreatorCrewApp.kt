package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.screens.EditStudioScreen
import com.example.ui.screens.TeamCallScreen
import com.example.ui.screens.UploadCenterScreen
import com.example.ui.screens.VoiceSettingsScreen
import com.example.ui.screens.YouTubeStudioScreen
import com.example.ui.theme.AgentEditorViolet
import com.example.ui.theme.AgentGrowthEmerald
import com.example.ui.theme.AgentResearchCyan
import com.example.ui.theme.AgentUploadAmber
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

private data class StudioDestination(
    val index: Int,
    val label: String,
    val icon: ImageVector,
    val accent: androidx.compose.ui.graphics.Color,
    val tag: String
)

private val destinations = listOf(
    StudioDestination(0, "Call", Icons.Rounded.Call, AgentGrowthEmerald, "nav_call"),
    StudioDestination(1, "Edit", Icons.Rounded.MovieCreation, AgentEditorViolet, "nav_edit"),
    StudioDestination(2, "Upload", Icons.Rounded.CloudUpload, AgentUploadAmber, "nav_upload"),
    StudioDestination(3, "YouTube", Icons.Rounded.TrendingUp, AgentGrowthEmerald, "nav_youtube"),
    StudioDestination(4, "Voices", Icons.Rounded.RecordVoiceOver, AgentResearchCyan, "nav_voices")
)

@Composable
fun CreatorCrewApp(
    viewModel: MainViewModel,
    onSignOut: () -> Unit
) {
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeSnackbar()
    }

    // Return to primary Team Call tab on back from any secondary tab
    BackHandler(enabled = selectedTab != 0) {
        viewModel.selectTab(0)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(StudioObsidian)) {
        val useRail = maxWidth >= 700.dp
        if (useRail) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                NavigationRail(containerColor = StudioSurface) {
                    destinations.forEach { dest ->
                        NavigationRailItem(
                            selected = selectedTab == dest.index,
                            onClick = { viewModel.selectTab(dest.index) },
                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                            label = { Text(dest.label) },
                            modifier = Modifier.testTag(dest.tag)
                        )
                    }
                }
                Box(modifier = Modifier.weight(1f)) {
                    StudioTabContent(selectedTab, viewModel, onSignOut)
                }
            }
        } else {
            Scaffold(
                containerColor = StudioObsidian,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    NavigationBar(containerColor = StudioSurface) {
                        destinations.forEach { dest ->
                            NavigationBarItem(
                                selected = selectedTab == dest.index,
                                onClick = { viewModel.selectTab(dest.index) },
                                icon = { Icon(dest.icon, contentDescription = dest.label) },
                                label = { Text(dest.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = dest.accent,
                                    selectedTextColor = dest.accent,
                                    indicatorColor = StudioSurfaceElevated,
                                    unselectedIconColor = StudioTextSecondary,
                                    unselectedTextColor = StudioTextSecondary
                                ),
                                modifier = Modifier.testTag(dest.tag)
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    StudioTabContent(selectedTab, viewModel, onSignOut)
                }
            }
        }
    }
}

@Composable
private fun StudioTabContent(
    selectedTab: Int,
    viewModel: MainViewModel,
    onSignOut: () -> Unit
) {
    when (selectedTab) {
        0 -> TeamCallScreen(viewModel)
        1 -> EditStudioScreen(viewModel)
        2 -> UploadCenterScreen(viewModel)
        3 -> YouTubeStudioScreen(viewModel)
        4 -> VoiceSettingsScreen(viewModel, onSignOut)
    }
}
