package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val CreatorCrewColorScheme = darkColorScheme(
    primary = AgentGrowthEmerald,
    onPrimary = StudioObsidian,
    primaryContainer = AgentGrowthBg,
    onPrimaryContainer = StudioTextPrimary,
    secondary = AgentResearchCyan,
    onSecondary = StudioObsidian,
    secondaryContainer = AgentResearchBg,
    onSecondaryContainer = StudioTextPrimary,
    tertiary = AgentEditorViolet,
    onTertiary = StudioObsidian,
    tertiaryContainer = AgentEditorBg,
    onTertiaryContainer = StudioTextPrimary,
    background = StudioObsidian,
    onBackground = StudioTextPrimary,
    surface = StudioSurface,
    onSurface = StudioTextPrimary,
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = StudioTextSecondary,
    surfaceContainerLowest = StudioObsidian,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurfaceElevated,
    surfaceContainerHigh = StudioSurfaceHigh,
    surfaceContainerHighest = StudioOutline,
    outline = StudioOutline,
    outlineVariant = StudioOutlineSubtle,
    error = CallLiveRed,
    onError = StudioTextPrimary,
    errorContainer = CallLiveRedDark,
    onErrorContainer = StudioTextPrimary
)

val CreatorCrewShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CreatorCrewTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = CreatorCrewColorScheme,
        typography = Typography,
        shapes = CreatorCrewShapes,
        content = content
    )
}
