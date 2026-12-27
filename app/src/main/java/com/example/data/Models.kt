package com.example.data

import androidx.annotation.Keep
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.AgentEditorBg
import com.example.ui.theme.AgentEditorViolet
import com.example.ui.theme.AgentGrowthBg
import com.example.ui.theme.AgentGrowthEmerald
import com.example.ui.theme.AgentResearchBg
import com.example.ui.theme.AgentResearchCyan
import com.example.ui.theme.AgentUploadAmber
import com.example.ui.theme.AgentUploadBg
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioTextPrimary
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AgentRole(
    val displayName: String,
    val shortTitle: String,
    val roleSummary: String,
    val accentColor: Color,
    val cardBgColor: Color,
    val defaultPitch: Float,
    val defaultRate: Float
) {
    USER(
        displayName = "You",
        shortTitle = "Creator",
        roleSummary = "Channel owner & host",
        accentColor = StudioTextPrimary,
        cardBgColor = StudioSurfaceElevated,
        defaultPitch = 1.0f,
        defaultRate = 1.0f
    ),
    RESEARCH(
        displayName = "Research Agent",
        shortTitle = "Trends & SEO",
        roleSummary = "Live YouTube trends, viral topics & keywords",
        accentColor = AgentResearchCyan,
        cardBgColor = AgentResearchBg,
        defaultPitch = 1.02f,
        defaultRate = 1.06f
    ),
    EDITOR(
        displayName = "Video Editor",
        shortTitle = "Cut & Effects",
        roleSummary = "Filters, slow/fast speed, voice FX & pause cut",
        accentColor = AgentEditorViolet,
        cardBgColor = AgentEditorBg,
        defaultPitch = 1.12f,
        defaultRate = 1.08f
    ),
    UPLOAD(
        displayName = "Upload Agent",
        shortTitle = "Publish Pack",
        roleSummary = "Title, description, tags, thumbnail & upload",
        accentColor = AgentUploadAmber,
        cardBgColor = AgentUploadBg,
        defaultPitch = 0.96f,
        defaultRate = 1.0f
    ),
    GROWTH(
        displayName = "Growth Coach",
        shortTitle = "Ratings & Tips",
        roleSummary = "Channel rating, title audits & viral coaching",
        accentColor = AgentGrowthEmerald,
        cardBgColor = AgentGrowthBg,
        defaultPitch = 0.9f,
        defaultRate = 0.98f
    );

    companion object {
        val squad: List<AgentRole> = listOf(GROWTH, RESEARCH, UPLOAD, EDITOR)
        fun fromRaw(raw: String?): AgentRole =
            entries.firstOrNull { it.name == raw } ?: RESEARCH
    }
}

enum class LanguageStyle(val label: String, val subtitle: String, val promptDirective: String) {
    HINGLISH(
        "Hinglish Bro",
        "Natural Hindi + English creator chat",
        "Speak in crisp, energetic Hinglish (Roman script, like Indian/Pakistani YouTube creators talking on a live call). Use short punchy lines."
    ),
    HINDI(
        "Shuddh Hindi",
        "Clear Devanagari Hindi style",
        "Speak in natural, engaging Hindi (Devanagari script) with simple everyday creator terms."
    ),
    URDU_MIX(
        "Urdu Mix",
        "Warm Roman Urdu studio vibe",
        "Speak in friendly Roman Urdu (bhai/yaar tone, crisp and fast-paced like a real studio team)."
    ),
    ENGLISH_PRO(
        "English Pro",
        "Sharp global YouTube studio",
        "Speak in crisp, high-energy English like an elite YouTube production team."
    ),
    DESI_FUNNY(
        "Desi Dost",
        "High-energy funny banter",
        "Speak in super fun, witty Hinglish with light friendly banter while still giving sharp actionable answers."
    ),
    CALM_MENTOR(
        "Calm Mentor",
        "Focused coach & strategy tone",
        "Speak in calm, confident Hinglish like an experienced YouTube mentor guiding a creator step by step."
    );

    companion object {
        fun fromRaw(raw: String?): LanguageStyle =
            entries.firstOrNull { it.name == raw } ?: HINGLISH
    }
}

enum class FilterPreset(val label: String) {
    ORIGINAL("Original"),
    CINEMA("Cinema"),
    VIBRANT("Vibrant"),
    WARM("Warm Glow"),
    NOIR("B&W Noir"),
    CYBER("Cyber");

    companion object {
        fun fromRaw(raw: String?): FilterPreset =
            entries.firstOrNull { it.name == raw } ?: ORIGINAL
    }
}

enum class VoiceEffect(val label: String, val pitchMultiplier: Float) {
    NATURAL("Natural", 1.0f),
    STUDIO("Studio Deep", 0.88f),
    DEEP("Bass Pro", 0.72f),
    CHIPMUNK("High Fun", 1.45f),
    ROBOT("Cyber Bot", 0.62f);

    companion object {
        fun fromRaw(raw: String?): VoiceEffect =
            entries.firstOrNull { it.name == raw } ?: NATURAL
    }
}

enum class ProjectStatus(val label: String) {
    DRAFT("Draft"),
    EDITED("Edited"),
    READY_FOR_UPLOAD("Ready"),
    UPLOADED("Uploaded");

    companion object {
        fun fromRaw(raw: String?): ProjectStatus =
            entries.firstOrNull { it.name == raw } ?: DRAFT
    }
}

@Keep
@IgnoreExtraProperties
data class StudioSettings(
    @DocumentId val id: String = "studio",
    val languageStyle: String = LanguageStyle.HINGLISH.name,
    val continuousCall: Boolean = true,
    val autoHandoff: Boolean = true,
    val silentMicRestart: Boolean = true,
    val researchVoice: String = "auto",
    val editorVoice: String = "auto",
    val uploadVoice: String = "auto",
    val growthVoice: String = "auto",
    val researchPitch: Double = 1.02,
    val editorPitch: Double = 1.12,
    val uploadPitch: Double = 0.96,
    val growthPitch: Double = 0.9,
    val researchRate: Double = 1.06,
    val editorRate: Double = 1.08,
    val uploadRate: Double = 1.0,
    val growthRate: Double = 0.98,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun voiceFor(role: AgentRole): String = when (role) {
        AgentRole.RESEARCH -> researchVoice
        AgentRole.EDITOR -> editorVoice
        AgentRole.UPLOAD -> uploadVoice
        AgentRole.GROWTH -> growthVoice
        AgentRole.USER -> "auto"
    }

    fun pitchFor(role: AgentRole): Float = when (role) {
        AgentRole.RESEARCH -> researchPitch.toFloat()
        AgentRole.EDITOR -> editorPitch.toFloat()
        AgentRole.UPLOAD -> uploadPitch.toFloat()
        AgentRole.GROWTH -> growthPitch.toFloat()
        AgentRole.USER -> 1.0f
    }.coerceIn(0.5f, 2.0f)

    fun rateFor(role: AgentRole): Float = when (role) {
        AgentRole.RESEARCH -> researchRate.toFloat()
        AgentRole.EDITOR -> editorRate.toFloat()
        AgentRole.UPLOAD -> uploadRate.toFloat()
        AgentRole.GROWTH -> growthRate.toFloat()
        AgentRole.USER -> 1.0f
    }.coerceIn(0.6f, 1.8f)
}

@Keep
@IgnoreExtraProperties
data class AgentMessage(
    @DocumentId val id: String = "",
    val agentRole: String = AgentRole.RESEARCH.name,
    val text: String = "",
    val handoffTo: String = "",
    val sessionId: String = "live_session",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VideoProject(
    @DocumentId val id: String = "",
    val title: String = "",
    val description: String = "",
    val tags: String = "",
    val thumbnailIdea: String = "",
    val filterPreset: String = FilterPreset.ORIGINAL.name,
    val speedFactor: Double = 1.0,
    val voiceEffect: String = VoiceEffect.NATURAL.name,
    val pauseCutEnabled: Boolean = false,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val status: String = ProjectStatus.DRAFT.name,
    val sourceVideoUri: String = "",
    val exportedVideoPath: String = "",
    val youtubeVideoId: String = "",
    val aiScore: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChannelAudit(
    @DocumentId val id: String = "",
    val videoId: String = "",
    val currentTitle: String = "",
    val suggestedTitle: String = "",
    val suggestedDescription: String = "",
    val suggestedTags: String = "",
    val thumbnailTip: String = "",
    val rating: Long = 0L,
    val verdict: String = "",
    val growthTips: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class YouTubeChannelInfo(
    val channelId: String,
    val title: String,
    val customUrl: String,
    val thumbnailUrl: String,
    val subscriberCount: Long,
    val viewCount: Long,
    val videoCount: Long,
    val uploadsPlaylistId: String
)

data class YouTubeVideoItem(
    val videoId: String,
    val title: String,
    val description: String,
    val publishedAt: String,
    val thumbnailUrl: String,
    val viewCount: Long,
    val likeCount: Long,
    val commentCount: Long,
    val tags: List<String> = emptyList()
)

data class YouTubeAnalyticsStats(
    val totalWatchTimeHours: Double = 0.0,
    val last28DaysWatchHours: Double = 0.0,
    val averageViewDurationSec: Double = 0.0,
    val averageViewPercentage: Double = 0.0,
    val subscribersGained28d: Long = 0L,
    val analyticsAvailable: Boolean = false,
    val analyticsNote: String = ""
)

data class AgentTurnResponse(
    val agent: AgentRole,
    val text: String,
    val handoffTo: AgentRole? = null,
    val actionHint: String = "",
    val suggestedFilter: FilterPreset? = null,
    val suggestedSpeed: Float? = null,
    val suggestedVoiceFx: VoiceEffect? = null,
    val suggestedPauseCut: Boolean? = null
)

data class UploadMetadataPack(
    val title: String,
    val description: String,
    val tags: String,
    val thumbnailIdea: String,
    val viralScore: Int,
    val bestPostTime: String
)

data class VideoAuditResult(
    val rating: Int,
    val verdict: String,
    val suggestedTitle: String,
    val suggestedDescription: String,
    val suggestedTags: String,
    val thumbnailTip: String,
    val growthTips: String
)

sealed interface UiStatus {
    data object Idle : UiStatus
    data class Loading(val label: String = "Working...") : UiStatus
    data class Success(val message: String) : UiStatus
    data class Error(val message: String) : UiStatus
}

data class NavTabItem(
    val route: String,
    val label: String
)
