package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "MultiAgentAi"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

class MultiAgentAiService {

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to lite model", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model transient error; failing over to lite model", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private val teamCallSchema = Schema.obj(
        properties = mapOf(
            "speaker" to Schema.enumeration(
                listOf("RESEARCH", "EDITOR", "UPLOAD", "GROWTH"),
                description = "Which agent speaks this turn"
            ),
            "reply" to Schema.string(
                description = "Natural, punchy spoken line (1-3 short sentences max, no markdown, no emojis) ready for TTS voice call"
            ),
            "handoffTo" to Schema.enumeration(
                listOf("NONE", "RESEARCH", "EDITOR", "UPLOAD", "GROWTH"),
                description = "Next agent who should immediately chime in if teamwork/handoff makes sense, else NONE"
            ),
            "actionHint" to Schema.string(
                description = "Short 2-5 word action badge like 'Prep viral title' or 'Cut pauses +1.2x' or empty"
            ),
            "suggestedFilter" to Schema.enumeration(
                listOf("NONE", "ORIGINAL", "CINEMA", "VIBRANT", "WARM", "NOIR", "CYBER"),
                description = "Optional filter preset if user asked to edit video"
            ),
            "suggestedSpeed" to Schema.double(
                description = "Optional video playback speed between 0.5 and 2.0, or 0 if unchanged"
            ),
            "suggestedVoiceFx" to Schema.enumeration(
                listOf("NONE", "NATURAL", "STUDIO", "DEEP", "CHIPMUNK", "ROBOT"),
                description = "Optional voice effect if user asked to change voice"
            ),
            "suggestedPauseCut" to Schema.boolean(
                description = "True if user asked to cut pauses/silence"
            )
        ),
        optionalProperties = listOf("actionHint", "suggestedFilter", "suggestedSpeed", "suggestedVoiceFx", "suggestedPauseCut")
    )

    private val uploadPackSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "High-CTR YouTube viral title under 95 characters"),
            "description" to Schema.string(description = "Complete SEO YouTube description with hook, summary, and hashtags"),
            "tags" to Schema.string(description = "Comma-separated YouTube SEO tags under 450 characters"),
            "thumbnailIdea" to Schema.string(description = "Specific high-contrast thumbnail visual + 3-word bold overlay text"),
            "viralScore" to Schema.integer(description = "Predicted packaging score from 0 to 100"),
            "bestPostTime" to Schema.string(description = "Recommended upload window, e.g. Today 7:30 PM IST")
        )
    )

    private val videoAuditSchema = Schema.obj(
        properties = mapOf(
            "rating" to Schema.integer(description = "Title + packaging rating from 0 to 100"),
            "verdict" to Schema.string(description = "Short direct verdict under 100 chars"),
            "suggestedTitle" to Schema.string(description = "Significantly stronger high-CTR replacement title"),
            "suggestedDescription" to Schema.string(description = "Improved SEO description with hook and hashtags"),
            "suggestedTags" to Schema.string(description = "Comma-separated high-reach tags"),
            "thumbnailTip" to Schema.string(description = "Actionable thumbnail upgrade suggestion"),
            "growthTips" to Schema.string(description = "3 concise actionable bullets to grow views and retention")
        )
    )

    // For fast live voice calls, use ultra-fast gemini-3.5-flash-lite with MINIMAL thinking directly
    private val fastCallModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = teamCallSchema
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            }
        )
    }

    private val primaryPackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = uploadPackSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            }
        )
    }

    private val fallbackPackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = uploadPackSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            }
        )
    }

    private val primaryAuditModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = videoAuditSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            }
        )
    }

    private val fallbackAuditModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = videoAuditSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            }
        )
    }

    private val thumbnailModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(AspectRatio.LANDSCAPE_16x9)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
        )
    }

    suspend fun generateTeamCallTurn(
        userPrompt: String,
        recentMessages: List<AgentMessage>,
        languageStyle: LanguageStyle,
        preferredSpeaker: AgentRole? = null,
        isHandoffFollowUp: Boolean = false,
        handoffFrom: AgentRole? = null,
        channelContext: String = "",
        activeProjectContext: String = ""
    ): AgentTurnResponse {
        val transcript = recentMessages.takeLast(8).joinToString("\n") {
            "${it.agentRole}: ${it.text}"
        }
        val prompt = buildString {
            appendLine("You are the live 4-agent AI YouTube creator crew inside the CreatorCrew phone call app.")
            appendLine("The 4 agents talk fast to BOTH the creator (USER) and to EACH OTHER:")
            appendLine("- RESEARCH: YouTube trends, viral topics, search demand, keywords.")
            appendLine("- EDITOR: Cuts pauses, applies filters (ORIGINAL/CINEMA/VIBRANT/WARM/NOIR/CYBER), slow/fast speed (0.5x-2.0x), voice effects (NATURAL/STUDIO/DEEP/CHIPMUNK/ROBOT).")
            appendLine("- UPLOAD: Takes edited video from EDITOR, asks user 'Yeh video taiyar hai, upload kar doon?', builds title/description/tags/thumbnail.")
            appendLine("- GROWTH: Channel rating, analyzes past YouTube videos, flags weak titles, gives growth coaching.")
            appendLine("Speaking style rule: ${languageStyle.promptDirective}")
            appendLine("Keep replies VERY concise (1-2 natural spoken sentences, under 32 words) so voice call stays snappy and fast. No markdown, no hashtags, no emojis.")
            if (channelContext.isNotBlank()) appendLine("Connected real YouTube channel snapshot: $channelContext")
            if (activeProjectContext.isNotBlank()) appendLine("Current Studio Video Project: $activeProjectContext")
            if (isHandoffFollowUp && preferredSpeaker != null) {
                appendLine("This is a live handoff! ${handoffFrom?.name ?: "A teammate"} just handed off to ${preferredSpeaker.name}. Speak AS ${preferredSpeaker.name}, react directly to your teammate, and set handoffTo to NONE unless one more teammate is essential.")
            } else if (preferredSpeaker != null) {
                appendLine("Preferred speaker: ${preferredSpeaker.name}. If another agent should chime in right after (for example RESEARCH -> EDITOR or EDITOR -> UPLOAD), set handoffTo to that agent.")
            }
            if (transcript.isNotBlank()) {
                appendLine("Recent call transcript:")
                appendLine(transcript)
            }
            appendLine("Latest input: $userPrompt")
        }

        val jsonText = withTimeout(PRIMARY_TIMEOUT_MS) {
            val buffer = StringBuilder()
            fastCallModel.generateContentStream(content("user") { text(prompt) }).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        val json = JSONObject(jsonText)
        val speaker = AgentRole.fromRaw(json.optString("speaker", preferredSpeaker?.name ?: "RESEARCH"))
        val reply = json.optString("reply").trim().ifBlank { "Main ready hoon bhai, next step bolo." }
        val handoffRaw = json.optString("handoffTo", "NONE")
        val handoff = if (handoffRaw == "NONE" || handoffRaw == speaker.name) null else AgentRole.entries.firstOrNull { it.name == handoffRaw }
        val filterRaw = json.optString("suggestedFilter", "NONE")
        val filter = if (filterRaw == "NONE") null else FilterPreset.entries.firstOrNull { it.name == filterRaw }
        val speedVal = json.optDouble("suggestedSpeed", 0.0).toFloat()
        val speed = if (speedVal in 0.5f..2.0f) speedVal else null
        val voiceRaw = json.optString("suggestedVoiceFx", "NONE")
        val voiceFx = if (voiceRaw == "NONE") null else VoiceEffect.entries.firstOrNull { it.name == voiceRaw }
        val pauseCut = if (json.has("suggestedPauseCut")) json.optBoolean("suggestedPauseCut") else null

        return AgentTurnResponse(
            agent = if (isHandoffFollowUp && preferredSpeaker != null) preferredSpeaker else speaker,
            text = reply,
            handoffTo = handoff,
            actionHint = json.optString("actionHint", ""),
            suggestedFilter = filter,
            suggestedSpeed = speed,
            suggestedVoiceFx = voiceFx,
            suggestedPauseCut = pauseCut
        )
    }

    suspend fun generateUploadMetadataPack(
        topicHint: String,
        languageStyle: LanguageStyle,
        channelContext: String = ""
    ): UploadMetadataPack {
        val prompt = """
            You are the Upload Agent of CreatorCrew AI YouTube Studio.
            Create a complete viral upload package for this video topic/notes: "$topicHint".
            Style directive: ${languageStyle.promptDirective}
            Channel context: ${channelContext.ifBlank { "No channel connected yet" }}
            Return a strong high-CTR title (<95 chars), full SEO description with hook + bullet summary + 5 hashtags,
            comma-separated high-search tags, concrete thumbnail concept (with bold 2-4 word overlay text), viralScore (0-100), and bestPostTime.
        """.trimIndent()

        val jsonText = runWithFallback(primaryPackModel, fallbackPackModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk -> buf.append(chunk.text.orEmpty()) }
            buf.toString()
        }
        val json = JSONObject(jsonText)
        return UploadMetadataPack(
            title = json.optString("title").take(150),
            description = json.optString("description").take(5000),
            tags = json.optString("tags").take(600),
            thumbnailIdea = json.optString("thumbnailIdea").take(1000),
            viralScore = json.optInt("viralScore", 80).coerceIn(0, 100),
            bestPostTime = json.optString("bestPostTime", "7:30 PM")
        )
    }

    suspend fun auditYouTubeVideo(
        video: YouTubeVideoItem,
        languageStyle: LanguageStyle,
        channelContext: String = ""
    ): VideoAuditResult {
        val prompt = """
            You are the Growth Coach Agent analyzing a real uploaded YouTube video.
            Video ID: ${video.videoId}
            Current Title: ${video.title}
            Views: ${video.viewCount}, Likes: ${video.likeCount}, Comments: ${video.commentCount}
            Published: ${video.publishedAt}
            Current Description (snippet): ${video.description.take(400)}
            Current Tags: ${video.tags.joinToString(", ").take(250)}
            Channel context: ${channelContext.ifBlank { "Creator channel" }}
            Style directive: ${languageStyle.promptDirective}
            Rate this video's title & packaging honestly (0-100). If the title is weak, call it out clearly in verdict and provide a much stronger viral replacement title, improved description, tags, thumbnail upgrade tip, and 3 sharp growth tips.
        """.trimIndent()

        val jsonText = runWithFallback(primaryAuditModel, fallbackAuditModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk -> buf.append(chunk.text.orEmpty()) }
            buf.toString()
        }
        val json = JSONObject(jsonText)
        return VideoAuditResult(
            rating = json.optInt("rating", 65).coerceIn(0, 100),
            verdict = json.optString("verdict").take(200),
            suggestedTitle = json.optString("suggestedTitle").take(300),
            suggestedDescription = json.optString("suggestedDescription").take(3000),
            suggestedTags = json.optString("suggestedTags").take(600),
            thumbnailTip = json.optString("thumbnailTip").take(600),
            growthTips = json.optString("growthTips").take(2000)
        )
    }

    suspend fun generateThumbnailImage(prompt: String): Bitmap {
        val enhancedPrompt = "YouTube viral video thumbnail, ultra sharp high contrast dramatic studio lighting, bold cinematic composition, NO blurry text, vivid colors: $prompt"
        val bitmap = withTimeout(IMAGE_TIMEOUT_MS) {
            val response = thumbnailModel.generateContent(enhancedPrompt)
            response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()?.image
        }
        return bitmap ?: throw IllegalStateException("No thumbnail image returned by the AI model.")
    }
}
