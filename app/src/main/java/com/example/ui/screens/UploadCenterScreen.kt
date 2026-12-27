package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ProjectStatus
import com.example.data.UiStatus
import com.example.ui.MainViewModel
import com.example.ui.components.ScoreRing
import com.example.ui.theme.AgentGrowthEmerald
import com.example.ui.theme.AgentUploadAmber
import com.example.ui.theme.CallLiveRed
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioTextMuted
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

@Composable
fun UploadCenterScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val title by viewModel.uploadTitle.collectAsStateWithLifecycle()
    val description by viewModel.uploadDescription.collectAsStateWithLifecycle()
    val tags by viewModel.uploadTags.collectAsStateWithLifecycle()
    val thumbIdea by viewModel.thumbnailIdea.collectAsStateWithLifecycle()
    val score by viewModel.uploadScore.collectAsStateWithLifecycle()
    val bestTime by viewModel.bestPostTime.collectAsStateWithLifecycle()
    val privacy by viewModel.uploadPrivacy.collectAsStateWithLifecycle()
    val uploadStatus by viewModel.uploadStatus.collectAsStateWithLifecycle()
    val thumbStatus by viewModel.thumbnailStatus.collectAsStateWithLifecycle()
    val generatedThumb by viewModel.generatedThumbnail.collectAsStateWithLifecycle()
    val exportedPath by viewModel.exportedVideoPath.collectAsStateWithLifecycle()
    val selectedUri by viewModel.selectedVideoUri.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()

    var topicPrompt by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioObsidian)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Upload Agent Greeting Header Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, AgentUploadAmber.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ScoreRing(score = score)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (exportedPath.isNotBlank()) "Video taiyar hai! Upload kar doon?" else "Upload Agent Ready",
                        style = MaterialTheme.typography.titleMedium,
                        color = AgentUploadAmber
                    )
                    Text(
                        text = when {
                            exportedPath.isNotBlank() -> "Edited MP4 attached • Confirm metadata below"
                            selectedUri != null -> "Raw video attached • Ready for SEO pack"
                            else -> "Pick a video in Edit Studio or craft a viral SEO pack below"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudioTextSecondary
                    )
                    if (bestTime.isNotBlank()) {
                        Text("Best time: $bestTime", style = MaterialTheme.typography.labelSmall, color = AgentGrowthEmerald)
                    }
                }
            }
        }

        // AI Viral Packaging Prompt
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = topicPrompt,
                onValueChange = { topicPrompt = it },
                placeholder = { Text("Video topic (e.g. '4 AI Agents Hindi Guide')", color = StudioTextMuted) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = StudioSurfaceElevated,
                    unfocusedContainerColor = StudioSurface,
                    focusedBorderColor = AgentUploadAmber,
                    unfocusedBorderColor = StudioOutline,
                    focusedTextColor = StudioTextPrimary,
                    unfocusedTextColor = StudioTextPrimary
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("upload_topic_input")
            )
            Button(
                onClick = { viewModel.generateViralMetadata(topicPrompt) },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AgentUploadAmber, contentColor = StudioObsidian),
                modifier = Modifier
                    .height(54.dp)
                    .testTag("generate_seo_button")
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("AI Pack")
            }
        }

        // AI Thumbnail Preview & Concept
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(StudioSurfaceElevated),
                    contentAlignment = Alignment.Center
                ) {
                    if (generatedThumb != null) {
                        Image(
                            bitmap = generatedThumb!!.asImageBitmap(),
                            contentDescription = "Generated YouTube thumbnail",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        val previewCanvas = if (LocalInspectionMode.current) painterResource(R.drawable.img_thumbnail_canvas) else null
                        AsyncImage(
                            model = R.drawable.img_thumbnail_canvas,
                            contentDescription = "Thumbnail concept backdrop",
                            placeholder = previewCanvas,
                            error = previewCanvas,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.Image, contentDescription = null, tint = AgentUploadAmber, modifier = Modifier.size(28.dp))
                            Text(
                                text = thumbIdea.ifBlank { "AI Thumbnail Idea will appear here" },
                                style = MaterialTheme.typography.labelLarge,
                                color = StudioTextPrimary,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (thumbStatus is UiStatus.Loading) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(StudioObsidian.copy(alpha = 0.7f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                CircularProgressIndicator(color = AgentUploadAmber, modifier = Modifier.size(28.dp))
                                Text((thumbStatus as UiStatus.Loading).label, style = MaterialTheme.typography.labelSmall, color = StudioTextPrimary)
                            }
                        }
                    }
                }
                if (thumbStatus is UiStatus.Error) {
                    Text(
                        text = (thumbStatus as UiStatus.Error).message,
                        style = MaterialTheme.typography.labelSmall,
                        color = CallLiveRed
                    )
                }
                OutlinedButton(
                    onClick = { viewModel.generateAiThumbnail() },
                    enabled = thumbStatus !is UiStatus.Loading,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("generate_thumbnail_button")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = AgentUploadAmber, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Generate AI Thumbnail (16:9)", color = StudioTextPrimary)
                }
            }
        }

        // Metadata Fields
        OutlinedTextField(
            value = title,
            onValueChange = { viewModel.setUploadTitle(it) },
            label = { Text("Viral Title") },
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AgentUploadAmber,
                unfocusedBorderColor = StudioOutline,
                focusedTextColor = StudioTextPrimary,
                unfocusedTextColor = StudioTextPrimary
            ),
            modifier = Modifier.fillMaxWidth().testTag("upload_title_field")
        )
        OutlinedTextField(
            value = description,
            onValueChange = { viewModel.setUploadDescription(it) },
            label = { Text("SEO Description") },
            minLines = 3,
            maxLines = 5,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AgentUploadAmber,
                unfocusedBorderColor = StudioOutline,
                focusedTextColor = StudioTextPrimary,
                unfocusedTextColor = StudioTextPrimary
            ),
            modifier = Modifier.fillMaxWidth().testTag("upload_desc_field")
        )
        OutlinedTextField(
            value = tags,
            onValueChange = { viewModel.setUploadTags(it) },
            label = { Text("Tags (comma separated)") },
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AgentUploadAmber,
                unfocusedBorderColor = StudioOutline,
                focusedTextColor = StudioTextPrimary,
                unfocusedTextColor = StudioTextPrimary
            ),
            modifier = Modifier.fillMaxWidth()
        )

        // Privacy Selector
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("unlisted", "private", "public").forEach { mode ->
                FilterChip(
                    selected = privacy == mode,
                    onClick = { viewModel.setUploadPrivacy(mode) },
                    label = { Text(mode.replaceFirstChar { it.uppercase() }) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Upload Status Banner
        when (val s = uploadStatus) {
            is UiStatus.Loading -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = AgentUploadAmber, strokeWidth = 2.dp)
                Text(s.label, style = MaterialTheme.typography.bodyMedium, color = AgentUploadAmber)
            }
            is UiStatus.Error -> Surface(
                shape = RoundedCornerShape(12.dp),
                color = CallLiveRed.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, CallLiveRed.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(s.message, style = MaterialTheme.typography.bodyMedium, color = StudioTextPrimary, modifier = Modifier.padding(12.dp))
            }
            is UiStatus.Success -> Surface(
                shape = RoundedCornerShape(12.dp),
                color = AgentGrowthEmerald.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, AgentGrowthEmerald.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(s.message, style = MaterialTheme.typography.bodyMedium, color = AgentGrowthEmerald, modifier = Modifier.padding(12.dp))
            }
            UiStatus.Idle -> {}
        }

        // Primary Confirm & Upload + Share Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = { viewModel.uploadToYouTubeOrFallback() },
                enabled = uploadStatus !is UiStatus.Loading,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AgentUploadAmber, contentColor = StudioObsidian),
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .testTag("confirm_upload_button")
            ) {
                Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("Upload Now", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = if (selectedUri != null) "video/*" else "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, title)
                        putExtra(Intent.EXTRA_TEXT, "$title\n\n$description\n\nTags: $tags")
                        if (selectedUri != null) {
                            putExtra(Intent.EXTRA_STREAM, selectedUri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Share to YouTube Studio"))
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.height(52.dp)
            ) {
                Icon(Icons.Rounded.Share, contentDescription = "Share to YouTube", modifier = Modifier.size(18.dp))
            }
        }

        // Saved Cloud Drafts List
        if (projects.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text("Saved Studio Projects", style = MaterialTheme.typography.titleMedium, color = StudioTextPrimary)
            projects.forEach { proj ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StudioSurface,
                    border = BorderStroke(1.dp, StudioOutline),
                    onClick = { viewModel.loadProject(proj) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = proj.title.ifBlank { "Untitled Draft" },
                                style = MaterialTheme.typography.titleMedium,
                                color = StudioTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${ProjectStatus.fromRaw(proj.status).label} • ${proj.filterPreset} • ${proj.speedFactor}x • Score ${proj.aiScore}",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioTextSecondary
                            )
                        }
                        IconButton(onClick = { viewModel.deleteProject(proj.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete draft", tint = StudioTextMuted, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}
