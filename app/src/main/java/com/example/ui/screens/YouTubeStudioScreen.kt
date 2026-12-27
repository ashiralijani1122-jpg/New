package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.ChannelAudit
import com.example.data.UiStatus
import com.example.data.YouTubeVideoItem
import com.example.ui.MainViewModel
import com.example.ui.components.MetricPill
import com.example.ui.components.ScoreRing
import com.example.ui.components.findActivity
import com.example.ui.theme.AgentEditorViolet
import com.example.ui.theme.AgentGrowthEmerald
import com.example.ui.theme.AgentResearchCyan
import com.example.ui.theme.AgentUploadAmber
import com.example.ui.theme.CallLiveRed
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

@Composable
fun YouTubeStudioScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val channel by viewModel.ytChannel.collectAsStateWithLifecycle()
    val videos by viewModel.ytVideos.collectAsStateWithLifecycle()
    val analytics by viewModel.ytAnalytics.collectAsStateWithLifecycle()
    val audits by viewModel.channelAudits.collectAsStateWithLifecycle()
    val status by viewModel.ytStatus.collectAsStateWithLifecycle()
    val auditingVideoId by viewModel.auditingVideoId.collectAsStateWithLifecycle()
    val consentIntentSender by viewModel.ytConsentIntentSender.collectAsStateWithLifecycle()

    val consentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        activity?.let { viewModel.handleYouTubeConsentResult(it, result.data) }
    }

    LaunchedEffect(consentIntentSender) {
        val sender = consentIntentSender ?: return@LaunchedEffect
        viewModel.clearYtConsentPrompt()
        consentLauncher.launch(IntentSenderRequest.Builder(sender).build())
    }

    val auditsByVideo = audits.associateBy { it.videoId }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioObsidian),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "YouTube Studio Coach",
                        style = MaterialTheme.typography.headlineMedium,
                        color = StudioTextPrimary
                    )
                    Text(
                        text = "Live stats, video ratings & viral title rewrites",
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudioTextSecondary
                    )
                }
                if (channel != null) {
                    IconButton(onClick = { viewModel.refreshYouTubeData() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh YouTube stats", tint = AgentGrowthEmerald)
                    }
                }
            }
        }

        // Real Status Feedback
        item {
            when (val s = status) {
                is UiStatus.Loading -> Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StudioSurfaceElevated,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = AgentGrowthEmerald, strokeWidth = 2.dp)
                        Text(s.label, style = MaterialTheme.typography.bodyMedium, color = StudioTextPrimary)
                    }
                }
                is UiStatus.Error -> Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CallLiveRed.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, CallLiveRed.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(s.message, style = MaterialTheme.typography.bodyMedium, color = StudioTextPrimary, modifier = Modifier.padding(12.dp))
                }
                else -> {}
            }
        }

        if (channel == null) {
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = StudioSurface,
                    border = BorderStroke(1.dp, AgentGrowthEmerald.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(CircleShape)
                                .background(AgentGrowthEmerald.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.TrendingUp, contentDescription = null, tint = AgentGrowthEmerald, modifier = Modifier.size(30.dp))
                        }
                        Text(
                            text = "Connect Your Real YouTube Channel",
                            style = MaterialTheme.typography.titleLarge,
                            color = StudioTextPrimary
                        )
                        Text(
                            text = "Connect via Google OAuth 2.0 so Growth Coach pulls your real subscribers, views, and past videos — rates weak titles, suggests viral upgrades, and lets Upload Agent publish straight to your channel.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = StudioTextSecondary
                        )
                        Button(
                            onClick = { activity?.let { viewModel.connectYouTube(it) } },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AgentGrowthEmerald, contentColor = StudioObsidian),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("connect_youtube_button")
                        ) {
                            Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Connect YouTube via Google", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            val ch = channel!!
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = StudioSurface,
                    border = BorderStroke(1.dp, AgentGrowthEmerald.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            AsyncImage(
                                model = ch.thumbnailUrl,
                                contentDescription = ch.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(52.dp).clip(CircleShape).background(StudioSurfaceElevated)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ch.title, style = MaterialTheme.typography.titleLarge, color = StudioTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(ch.customUrl.ifBlank { ch.channelId }, style = MaterialTheme.typography.labelSmall, color = AgentGrowthEmerald)
                            }
                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Connected", tint = AgentGrowthEmerald)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricPill("SUBS", formatCompact(ch.subscriberCount), AgentGrowthEmerald, Modifier.weight(1f))
                            MetricPill("VIEWS", formatCompact(ch.viewCount), AgentResearchCyan, Modifier.weight(1f))
                            MetricPill("VIDEOS", ch.videoCount.toString(), AgentUploadAmber, Modifier.weight(1f))
                        }

                        // Real Watch Time Hours & Retention Metrics (YouTube Analytics API v2)
                        if (analytics.analyticsAvailable) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MetricPill(
                                    "WATCH HRS",
                                    "${String.format("%.1f", analytics.totalWatchTimeHours)}h",
                                    AgentEditorViolet,
                                    Modifier.weight(1f)
                                )
                                MetricPill(
                                    "28D HOURS",
                                    "${String.format("%.1f", analytics.last28DaysWatchHours)}h",
                                    AgentResearchCyan,
                                    Modifier.weight(1f)
                                )
                                MetricPill(
                                    "RETENTION",
                                    "${String.format("%.0f", analytics.averageViewPercentage)}%",
                                    AgentGrowthEmerald,
                                    Modifier.weight(1f)
                                )
                            }
                        } else if (analytics.analyticsNote.isNotBlank()) {
                            Text(
                                text = analytics.analyticsNote,
                                style = MaterialTheme.typography.labelSmall,
                                color = AgentUploadAmber
                            )
                        }

                        // Monetization Target Progress (1,000 Subs & 4,000 Watch Hours)
                        val subsProgress = (ch.subscriberCount / 1000f).coerceIn(0f, 1f)
                        val watchProgress = (analytics.totalWatchTimeHours / 4000.0).toFloat().coerceIn(0f, 1f)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Partner Goal Progress",
                                style = MaterialTheme.typography.labelLarge,
                                color = StudioTextPrimary
                            )
                            Text(
                                text = "Subscribers: ${ch.subscriberCount} / 1,000 (${(subsProgress * 100).toInt()}%)",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioTextSecondary
                            )
                            LinearProgressIndicator(
                                progress = { subsProgress },
                                modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(99.dp)),
                                color = AgentGrowthEmerald,
                                trackColor = StudioSurfaceElevated
                            )
                            if (analytics.analyticsAvailable) {
                                Text(
                                    text = "Watch Time: ${String.format("%.1f", analytics.totalWatchTimeHours)} / 4,000 hrs (${(watchProgress * 100).toInt()}%)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StudioTextSecondary
                                )
                                LinearProgressIndicator(
                                    progress = { watchProgress },
                                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(99.dp)),
                                    color = AgentEditorViolet,
                                    trackColor = StudioSurfaceElevated
                                )
                            }
                        }

                        // Real Channel Tier Rank based on live subscribers + engagement
                        val totalEngagement = videos.sumOf { it.likeCount + it.commentCount }
                        val totalSampleViews = videos.sumOf { it.viewCount }.coerceAtLeast(1L)
                        val engRate = (totalEngagement * 100.0) / totalSampleViews
                        val tierLabel = when {
                            ch.subscriberCount >= 100_000L -> "Silver Creator Tier"
                            ch.subscriberCount >= 10_000L -> "Rising Pro Channel"
                            ch.subscriberCount >= 1_000L -> "Partner Ready Tier"
                            engRate >= 5.0 -> "High Engagement Starter"
                            else -> "Building Momentum"
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = AgentUploadAmber.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, AgentUploadAmber.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Channel Rank Tier", style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
                                    Text(tierLabel, style = MaterialTheme.typography.titleMedium, color = AgentUploadAmber)
                                }
                                Text(
                                    text = "${String.format("%.1f", engRate)}% Eng.",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = AgentGrowthEmerald
                                )
                            }
                        }
                    }
                }
            }

            val rankedVideos = videos.sortedByDescending { it.viewCount }
            item {
                Text(
                    text = "Video Ranking Leaderboard (${rankedVideos.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = StudioTextPrimary
                )
            }

            items(
                items = rankedVideos.mapIndexed { idx, video -> (idx + 1) to video },
                key = { (_, video) -> video.videoId }
            ) { (rank, video) ->
                YouTubeVideoAuditCard(
                    rank = rank,
                    video = video,
                    audit = auditsByVideo[video.videoId],
                    isAuditing = auditingVideoId == video.videoId,
                    onAudit = { viewModel.auditVideoWithGrowthCoach(video) },
                    onApplyTitle = { audit -> viewModel.applyAuditTitleToYouTube(video, audit) }
                )
            }
        }

        // Also show previously saved audits from Firestore even before re-authorizing this session
        if (channel == null && audits.isNotEmpty()) {
            item {
                Text("Saved Past Video Audits", style = MaterialTheme.typography.titleMedium, color = StudioTextPrimary)
            }
            items(audits, key = { it.id.ifBlank { it.videoId } }) { audit ->
                SavedAuditCard(audit)
            }
        }
    }
}

@Composable
private fun YouTubeVideoAuditCard(
    rank: Int,
    video: YouTubeVideoItem,
    audit: ChannelAudit?,
    isAuditing: Boolean,
    onAudit: () -> Unit,
    onApplyTitle: (ChannelAudit) -> Unit
) {
    val rankColor = when (rank) {
        1 -> AgentUploadAmber
        2 -> AgentResearchCyan
        3 -> AgentEditorViolet
        else -> StudioTextSecondary
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = StudioSurface,
        border = BorderStroke(1.dp, if (audit != null) AgentGrowthEmerald.copy(alpha = 0.4f) else StudioOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(rankColor.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "#$rank",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = rankColor
                    )
                }
                AsyncImage(
                    model = video.thumbnailUrl,
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(96.dp)
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(StudioSurfaceElevated)
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(video.title, style = MaterialTheme.typography.titleMedium, color = StudioTextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${formatCompact(video.viewCount)} views • ${formatCompact(video.likeCount)} likes • ${video.publishedAt}",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioTextSecondary
                    )
                }
            }

            if (audit != null) {
                SavedAuditDetails(audit = audit, onApplyTitle = { onApplyTitle(audit) })
            }

            OutlinedButton(
                onClick = onAudit,
                enabled = !isAuditing,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isAuditing) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = AgentGrowthEmerald, strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Growth Coach auditing...", color = StudioTextPrimary)
                } else {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = AgentGrowthEmerald, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (audit == null) "Rate & Improve Title" else "Re-Audit with Growth Coach", color = StudioTextPrimary)
                }
            }
        }
    }
}

@Composable
private fun SavedAuditCard(audit: ChannelAudit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(audit.currentTitle, style = MaterialTheme.typography.titleMedium, color = StudioTextPrimary)
            SavedAuditDetails(audit = audit, onApplyTitle = null)
        }
    }
}

@Composable
private fun SavedAuditDetails(audit: ChannelAudit, onApplyTitle: (() -> Unit)?) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = StudioSurfaceElevated,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ScoreRing(score = audit.rating.toInt())
                Column(modifier = Modifier.weight(1f)) {
                    Text(audit.verdict, style = MaterialTheme.typography.labelLarge, color = AgentGrowthEmerald)
                    Text("Old: ${audit.currentTitle}", style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Text("Better Title: ${audit.suggestedTitle}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = StudioTextPrimary)
            Text("Thumbnail Tip: ${audit.thumbnailTip}", style = MaterialTheme.typography.bodyMedium, color = AgentUploadAmber)
            Text(audit.growthTips, style = MaterialTheme.typography.bodyMedium, color = StudioTextSecondary)
            if (onApplyTitle != null) {
                Button(
                    onClick = onApplyTitle,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AgentGrowthEmerald, contentColor = StudioObsidian),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Apply Better Title on YouTube", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun formatCompact(n: Long): String = when {
    n >= 1_000_000L -> String.format("%.1fM", n / 1_000_000.0)
    n >= 1_000L -> String.format("%.1fK", n / 1_000.0)
    else -> n.toString()
}
