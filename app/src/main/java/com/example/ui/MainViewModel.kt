package com.example.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.AgentMessage
import com.example.data.AgentRole
import com.example.data.ChannelAudit
import com.example.data.FilterPreset
import com.example.data.LanguageStyle
import com.example.data.MultiAgentAiService
import com.example.data.ProjectStatus
import com.example.data.StudioRepository
import com.example.data.StudioSettings
import com.example.data.UiStatus
import com.example.data.UploadMetadataPack
import com.example.data.VideoEditProcessor
import com.example.data.VideoMeta
import com.example.data.VideoProject
import com.example.data.VoiceCallEngine
import com.example.data.VoiceEffect
import com.example.data.VoiceOption
import com.example.data.YouTubeAuthState
import com.example.data.YouTubeChannelInfo
import com.example.data.YouTubeRepository
import com.example.data.YouTubeVideoItem
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "MainViewModel"

class MainViewModel(
    private val appContext: Context,
    private val repository: StudioRepository,
    private val aiService: MultiAgentAiService,
    private val videoProcessor: VideoEditProcessor,
    private val youTubeRepository: YouTubeRepository,
    val currentUserId: String
) : ViewModel() {

    private val _selectedTab = MutableStateFlow(0)
    val selectedTab: StateFlow<Int> = _selectedTab.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    // Live Team Call State
    private val _isCallActive = MutableStateFlow(false)
    val isCallActive: StateFlow<Boolean> = _isCallActive.asStateFlow()

    private val _isMicMuted = MutableStateFlow(false)
    val isMicMuted: StateFlow<Boolean> = _isMicMuted.asStateFlow()

    private val _isCameraOn = MutableStateFlow(false)
    val isCameraOn: StateFlow<Boolean> = _isCameraOn.asStateFlow()

    private val _callSeconds = MutableStateFlow(0L)
    val callSeconds: StateFlow<Long> = _callSeconds.asStateFlow()

    private val _activeSpeaker = MutableStateFlow<AgentRole?>(null)
    val activeSpeaker: StateFlow<AgentRole?> = _activeSpeaker.asStateFlow()

    private val _activeCaptionText = MutableStateFlow("")
    val activeCaptionText: StateFlow<String> = _activeCaptionText.asStateFlow()

    private val _activeActionHint = MutableStateFlow("")
    val activeActionHint: StateFlow<String> = _activeActionHint.asStateFlow()

    private val _isAiThinking = MutableStateFlow(false)
    val isAiThinking: StateFlow<Boolean> = _isAiThinking.asStateFlow()

    private val _callError = MutableStateFlow<String?>(null)
    val callError: StateFlow<String?> = _callError.asStateFlow()

    private var pendingHandoffRole: AgentRole? = null
    private var handoffCount = 0
    private var timerJob: Job? = null

    // Firestore-synced streams with safe two-tier CancellationException unwrapping
    val settings: StateFlow<StudioSettings> = repository.observeSettings(currentUserId)
        .catch { err ->
            val fs = generateSequence(err) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fs == null && err is CancellationException) throw err
            Log.w(TAG, "Settings stream error", fs ?: err)
            emit(StudioSettings())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), StudioSettings())

    val messages: StateFlow<List<AgentMessage>> = repository.observeMessages(currentUserId)
        .catch { err ->
            val fs = generateSequence(err) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fs == null && err is CancellationException) throw err
            Log.w(TAG, "Messages stream error", fs ?: err)
            _callError.value = (fs ?: err).message ?: "Unable to sync call history."
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val projects: StateFlow<List<VideoProject>> = repository.observeProjects(currentUserId)
        .catch { err ->
            val fs = generateSequence(err) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fs == null && err is CancellationException) throw err
            Log.w(TAG, "Projects stream error", fs ?: err)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val channelAudits: StateFlow<List<ChannelAudit>> = repository.observeAudits(currentUserId)
        .catch { err ->
            val fs = generateSequence(err) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fs == null && err is CancellationException) throw err
            Log.w(TAG, "Audits stream error", fs ?: err)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // Voice Call Engine (Continuous silent-restart STT + Multi-Agent TTS)
    val voiceEngine = VoiceCallEngine(
        context = appContext,
        onUserSpeechFinal = { spoken ->
            sendMessageToCrew(spoken)
        },
        onAgentSpeechComplete = { doneRole ->
            val next = pendingHandoffRole
            pendingHandoffRole = null
            if (_isCallActive.value && next != null && settings.value.autoHandoff && handoffCount < 2) {
                handoffCount++
                triggerAgentHandoff(next, doneRole)
            } else if (_activeSpeaker.value == doneRole) {
                _activeSpeaker.value = null
            }
        }
    )

    val isListening: StateFlow<Boolean> = voiceEngine.isListening
    val partialTranscript: StateFlow<String> = voiceEngine.partialTranscript
    val audioLevel: StateFlow<Float> = voiceEngine.audioLevel
    val speakingWordIndex: StateFlow<Int> = voiceEngine.speakingWordIndex
    val availableVoices: StateFlow<List<VoiceOption>> = voiceEngine.availableVoices

    // Video Editor State
    private val _selectedVideoUri = MutableStateFlow<Uri?>(null)
    val selectedVideoUri: StateFlow<Uri?> = _selectedVideoUri.asStateFlow()

    private val _selectedVideoMeta = MutableStateFlow(VideoMeta(0L, 0, 0))
    val selectedVideoMeta: StateFlow<VideoMeta> = _selectedVideoMeta.asStateFlow()

    private val _editorFilter = MutableStateFlow(FilterPreset.ORIGINAL)
    val editorFilter: StateFlow<FilterPreset> = _editorFilter.asStateFlow()

    private val _editorSpeed = MutableStateFlow(1.0f)
    val editorSpeed: StateFlow<Float> = _editorSpeed.asStateFlow()

    private val _editorVoiceFx = MutableStateFlow(VoiceEffect.NATURAL)
    val editorVoiceFx: StateFlow<VoiceEffect> = _editorVoiceFx.asStateFlow()

    private val _pauseCutEnabled = MutableStateFlow(false)
    val pauseCutEnabled: StateFlow<Boolean> = _pauseCutEnabled.asStateFlow()

    private val _trimStartMs = MutableStateFlow(0L)
    val trimStartMs: StateFlow<Long> = _trimStartMs.asStateFlow()

    private val _trimEndMs = MutableStateFlow(0L)
    val trimEndMs: StateFlow<Long> = _trimEndMs.asStateFlow()

    private val _exportProgress = MutableStateFlow(0f)
    val exportProgress: StateFlow<Float> = _exportProgress.asStateFlow()

    private val _editorStatus = MutableStateFlow<UiStatus>(UiStatus.Idle)
    val editorStatus: StateFlow<UiStatus> = _editorStatus.asStateFlow()

    private val _exportedVideoPath = MutableStateFlow("")
    val exportedVideoPath: StateFlow<String> = _exportedVideoPath.asStateFlow()

    // Upload Center State
    private val _activeProjectId = MutableStateFlow("")
    private val _uploadTitle = MutableStateFlow("")
    val uploadTitle: StateFlow<String> = _uploadTitle.asStateFlow()

    private val _uploadDescription = MutableStateFlow("")
    val uploadDescription: StateFlow<String> = _uploadDescription.asStateFlow()

    private val _uploadTags = MutableStateFlow("")
    val uploadTags: StateFlow<String> = _uploadTags.asStateFlow()

    private val _thumbnailIdea = MutableStateFlow("")
    val thumbnailIdea: StateFlow<String> = _thumbnailIdea.asStateFlow()

    private val _uploadScore = MutableStateFlow(0)
    val uploadScore: StateFlow<Int> = _uploadScore.asStateFlow()

    private val _bestPostTime = MutableStateFlow("")
    val bestPostTime: StateFlow<String> = _bestPostTime.asStateFlow()

    private val _uploadPrivacy = MutableStateFlow("unlisted")
    val uploadPrivacy: StateFlow<String> = _uploadPrivacy.asStateFlow()

    private val _uploadStatus = MutableStateFlow<UiStatus>(UiStatus.Idle)
    val uploadStatus: StateFlow<UiStatus> = _uploadStatus.asStateFlow()

    private val _generatedThumbnail = MutableStateFlow<Bitmap?>(null)
    val generatedThumbnail: StateFlow<Bitmap?> = _generatedThumbnail.asStateFlow()

    private val _thumbnailStatus = MutableStateFlow<UiStatus>(UiStatus.Idle)
    val thumbnailStatus: StateFlow<UiStatus> = _thumbnailStatus.asStateFlow()

    // Real YouTube OAuth & Data State
    private val _ytAccessToken = MutableStateFlow<String?>(null)
    val isYouTubeConnected: Boolean get() = !_ytAccessToken.value.isNullOrBlank()

    private val _ytChannel = MutableStateFlow<YouTubeChannelInfo?>(null)
    val ytChannel: StateFlow<YouTubeChannelInfo?> = _ytChannel.asStateFlow()

    private val _ytVideos = MutableStateFlow<List<YouTubeVideoItem>>(emptyList())
    val ytVideos: StateFlow<List<YouTubeVideoItem>> = _ytVideos.asStateFlow()

    private val _ytAnalytics = MutableStateFlow(com.example.data.YouTubeAnalyticsStats())
    val ytAnalytics: StateFlow<com.example.data.YouTubeAnalyticsStats> = _ytAnalytics.asStateFlow()

    private val _ytStatus = MutableStateFlow<UiStatus>(UiStatus.Idle)
    val ytStatus: StateFlow<UiStatus> = _ytStatus.asStateFlow()

    private val _auditingVideoId = MutableStateFlow<String?>(null)
    val auditingVideoId: StateFlow<String?> = _auditingVideoId.asStateFlow()

    private val _ytConsentIntentSender = MutableStateFlow<IntentSender?>(null)
    val ytConsentIntentSender: StateFlow<IntentSender?> = _ytConsentIntentSender.asStateFlow()

    init {
        viewModelScope.launch {
            settings.collect { voiceEngine.updateSettings(it) }
        }
    }

    fun selectTab(index: Int) {
        _selectedTab.value = index.coerceIn(0, 4)
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun clearCallError() {
        _callError.value = null
    }

    fun clearYtConsentPrompt() {
        _ytConsentIntentSender.value = null
    }

    // --- Live Team Call Actions ---
    fun toggleCall() {
        if (_isCallActive.value) {
            endCall()
        } else {
            startCall()
        }
    }

    fun startCall() {
        _isCallActive.value = true
        _isMicMuted.value = false
        _callError.value = null
        _callSeconds.value = 0L
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (_isCallActive.value) {
                delay(1000L)
                _callSeconds.value += 1L
            }
        }
        voiceEngine.setMicMuted(false)
        voiceEngine.startCallLoop()
        if (messages.value.isEmpty()) {
            sendMessageToCrew(
                userText = "Team call started! Greet the creator quickly and mention who is online.",
                preferredSpeaker = AgentRole.GROWTH,
                saveUserBubble = false
            )
        }
    }

    fun endCall() {
        _isCallActive.value = false
        timerJob?.cancel()
        timerJob = null
        pendingHandoffRole = null
        _activeSpeaker.value = null
        voiceEngine.stopCallLoop()
    }

    fun toggleMicMute() {
        val next = !_isMicMuted.value
        _isMicMuted.value = next
        voiceEngine.setMicMuted(next)
    }

    fun toggleCamera() {
        _isCameraOn.value = !_isCameraOn.value
    }

    fun focusAgent(role: AgentRole) {
        if (role == AgentRole.USER) return
        sendMessageToCrew(
            userText = "Quick update from ${role.displayName}: tell me the #1 thing I should do right now.",
            preferredSpeaker = role,
            saveUserBubble = false
        )
    }

    fun sendMessageToCrew(
        userText: String,
        preferredSpeaker: AgentRole? = null,
        saveUserBubble: Boolean = true
    ) {
        val clean = userText.trim()
        if (clean.isEmpty()) return
        handoffCount = 0
        pendingHandoffRole = null
        _callError.value = null
        if (saveUserBubble) {
            _activeSpeaker.value = AgentRole.USER
            _activeCaptionText.value = clean
            _activeActionHint.value = ""
            viewModelScope.launch {
                repository.addMessage(AgentRole.USER, clean)
            }
        }
        viewModelScope.launch {
            _isAiThinking.value = true
            try {
                val turn = aiService.generateTeamCallTurn(
                    userPrompt = clean,
                    recentMessages = messages.value,
                    languageStyle = LanguageStyle.fromRaw(settings.value.languageStyle),
                    preferredSpeaker = preferredSpeaker,
                    channelContext = buildChannelContext(),
                    activeProjectContext = buildProjectContext()
                )
                applyAiEditorSuggestions(turn)
                _activeSpeaker.value = turn.agent
                _activeCaptionText.value = turn.text
                _activeActionHint.value = turn.actionHint
                pendingHandoffRole = turn.handoffTo
                repository.addMessage(turn.agent, turn.text, turn.handoffTo)
                voiceEngine.speakAsAgent(turn.agent, turn.text)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Team call AI failed", e)
                _callError.value = e.localizedMessage ?: "AI team call hit an error."
            } finally {
                _isAiThinking.value = false
            }
        }
    }

    private fun triggerAgentHandoff(targetRole: AgentRole, fromRole: AgentRole) {
        viewModelScope.launch {
            _isAiThinking.value = true
            try {
                val turn = aiService.generateTeamCallTurn(
                    userPrompt = "React quickly to ${fromRole.displayName} and add your specialist update.",
                    recentMessages = messages.value,
                    languageStyle = LanguageStyle.fromRaw(settings.value.languageStyle),
                    preferredSpeaker = targetRole,
                    isHandoffFollowUp = true,
                    handoffFrom = fromRole,
                    channelContext = buildChannelContext(),
                    activeProjectContext = buildProjectContext()
                )
                applyAiEditorSuggestions(turn)
                _activeSpeaker.value = turn.agent
                _activeCaptionText.value = turn.text
                _activeActionHint.value = turn.actionHint
                pendingHandoffRole = turn.handoffTo
                repository.addMessage(turn.agent, turn.text, turn.handoffTo)
                voiceEngine.speakAsAgent(turn.agent, turn.text)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Handoff turn failed", e)
                _callError.value = e.localizedMessage ?: "Handoff failed."
            } finally {
                _isAiThinking.value = false
            }
        }
    }

    private fun applyAiEditorSuggestions(turn: com.example.data.AgentTurnResponse) {
        turn.suggestedFilter?.let { _editorFilter.value = it }
        turn.suggestedSpeed?.let { _editorSpeed.value = it }
        turn.suggestedVoiceFx?.let { _editorVoiceFx.value = it }
        turn.suggestedPauseCut?.let { if (it) _pauseCutEnabled.value = true }
    }

    fun clearChatHistory() {
        viewModelScope.launch {
            repository.clearMessages(currentUserId).onSuccess {
                _activeCaptionText.value = ""
                _snackbarMessage.value = "Call transcript cleared"
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Could not clear history"
            }
        }
    }

    // --- Video Editor Actions ---
    fun onVideoPicked(uri: Uri) {
        _selectedVideoUri.value = uri
        _exportedVideoPath.value = ""
        _editorStatus.value = UiStatus.Idle
        viewModelScope.launch {
            val meta = videoProcessor.extractMetadata(uri)
            _selectedVideoMeta.value = meta
            _trimStartMs.value = 0L
            _trimEndMs.value = meta.durationMs
            _snackbarMessage.value = "Video loaded for editing"
        }
    }

    fun setEditorFilter(preset: FilterPreset) { _editorFilter.value = preset }
    fun setEditorSpeed(speed: Float) { _editorSpeed.value = speed.coerceIn(0.5f, 2.0f) }
    fun setEditorVoiceFx(fx: VoiceEffect) { _editorVoiceFx.value = fx }
    fun setPauseCutEnabled(enabled: Boolean) { _pauseCutEnabled.value = enabled }
    fun setTrimRange(startMs: Long, endMs: Long) {
        _trimStartMs.value = startMs.coerceAtLeast(0L)
        _trimEndMs.value = endMs.coerceAtLeast(startMs)
    }

    fun exportAndHandOffToUpload() {
        val uri = _selectedVideoUri.value ?: run {
            _editorStatus.value = UiStatus.Error("Select a video first from your gallery.")
            return
        }
        viewModelScope.launch {
            _editorStatus.value = UiStatus.Loading("Rendering effects, speed & voice...")
            _exportProgress.value = 0.05f
            try {
                val effectiveTrimEnd = if (_pauseCutEnabled.value && _trimEndMs.value > 2000L) {
                    (_trimEndMs.value - 350L).coerceAtLeast(_trimStartMs.value + 500L)
                } else _trimEndMs.value

                val outFile = videoProcessor.exportEditedVideo(
                    sourceUri = uri,
                    filterPreset = _editorFilter.value,
                    speedFactor = _editorSpeed.value,
                    voiceEffect = _editorVoiceFx.value,
                    trimStartMs = _trimStartMs.value,
                    trimEndMs = effectiveTrimEnd,
                    onProgress = { _exportProgress.value = it }
                )
                _exportedVideoPath.value = outFile.absolutePath
                _editorStatus.value = UiStatus.Success("Edited! Handed off to Upload Agent.")

                val saved = repository.upsertProject(
                    VideoProject(
                        id = _activeProjectId.value,
                        title = _uploadTitle.value.ifBlank { "Edited Studio Clip" },
                        description = _uploadDescription.value,
                        tags = _uploadTags.value,
                        thumbnailIdea = _thumbnailIdea.value,
                        filterPreset = _editorFilter.value.name,
                        speedFactor = _editorSpeed.value.toDouble(),
                        voiceEffect = _editorVoiceFx.value.name,
                        pauseCutEnabled = _pauseCutEnabled.value,
                        trimStartMs = _trimStartMs.value,
                        trimEndMs = effectiveTrimEnd,
                        status = ProjectStatus.READY_FOR_UPLOAD.name,
                        sourceVideoUri = uri.toString(),
                        exportedVideoPath = outFile.absolutePath,
                        aiScore = _uploadScore.value.toLong()
                    )
                )
                saved.onSuccess { _activeProjectId.value = it }

                // Speak real handoff line from Editor -> Upload Agent
                val handoffLine = "Bhai edit ready hai! Maine ${_editorFilter.value.label} filter, ${_editorSpeed.value}x speed aur ${_editorVoiceFx.value.label} voice laga di. Upload Agent ko bhej diya hai — check karke Done bol do!"
                repository.addMessage(AgentRole.EDITOR, handoffLine, AgentRole.UPLOAD)
                _activeSpeaker.value = AgentRole.EDITOR
                _activeCaptionText.value = handoffLine
                voiceEngine.speakAsAgent(AgentRole.EDITOR, handoffLine)
                _selectedTab.value = 2 // Navigate straight to Upload Center!
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Export failed", e)
                _editorStatus.value = UiStatus.Error(e.localizedMessage ?: "Video export failed.")
            }
        }
    }

    // --- Upload Center Actions ---
    fun setUploadTitle(v: String) { _uploadTitle.value = v }
    fun setUploadDescription(v: String) { _uploadDescription.value = v }
    fun setUploadTags(v: String) { _uploadTags.value = v }
    fun setThumbnailIdea(v: String) { _thumbnailIdea.value = v }
    fun setUploadPrivacy(v: String) { _uploadPrivacy.value = v }

    fun generateViralMetadata(topicInput: String) {
        val topic = topicInput.trim().ifBlank { _uploadTitle.value.ifBlank { "My new YouTube video" } }
        viewModelScope.launch {
            _uploadStatus.value = UiStatus.Loading("Upload Agent crafting viral Title, Description & Tags...")
            try {
                val pack: UploadMetadataPack = aiService.generateUploadMetadataPack(
                    topicHint = topic,
                    languageStyle = LanguageStyle.fromRaw(settings.value.languageStyle),
                    channelContext = buildChannelContext()
                )
                _uploadTitle.value = pack.title
                _uploadDescription.value = pack.description
                _uploadTags.value = pack.tags
                _thumbnailIdea.value = pack.thumbnailIdea
                _uploadScore.value = pack.viralScore
                _bestPostTime.value = pack.bestPostTime
                _uploadStatus.value = UiStatus.Success("Viral SEO Pack ready! Score: ${pack.viralScore}/100")

                repository.upsertProject(
                    VideoProject(
                        id = _activeProjectId.value,
                        title = pack.title,
                        description = pack.description,
                        tags = pack.tags,
                        thumbnailIdea = pack.thumbnailIdea,
                        filterPreset = _editorFilter.value.name,
                        speedFactor = _editorSpeed.value.toDouble(),
                        voiceEffect = _editorVoiceFx.value.name,
                        pauseCutEnabled = _pauseCutEnabled.value,
                        trimStartMs = _trimStartMs.value,
                        trimEndMs = _trimEndMs.value,
                        status = ProjectStatus.READY_FOR_UPLOAD.name,
                        sourceVideoUri = _selectedVideoUri.value?.toString().orEmpty(),
                        exportedVideoPath = _exportedVideoPath.value,
                        aiScore = pack.viralScore.toLong()
                    )
                ).onSuccess { _activeProjectId.value = it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "SEO generation failed", e)
                _uploadStatus.value = UiStatus.Error(e.localizedMessage ?: "Failed generating metadata.")
            }
        }
    }

    fun generateAiThumbnail() {
        val prompt = _thumbnailIdea.value.ifBlank { _uploadTitle.value.ifBlank { "Viral AI creator studio tech video" } }
        viewModelScope.launch {
            _thumbnailStatus.value = UiStatus.Loading("Generating 16:9 thumbnail (30-60s)...")
            try {
                val bmp = aiService.generateThumbnailImage(prompt)
                _generatedThumbnail.value = bmp
                _thumbnailStatus.value = UiStatus.Success("Thumbnail ready!")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Thumbnail gen failed", e)
                _thumbnailStatus.value = UiStatus.Error(
                    e.localizedMessage ?: "Thumbnail generation requires Firebase Blaze plan."
                )
            }
        }
    }

    fun uploadToYouTubeOrFallback() {
        val token = _ytAccessToken.value
        val videoPath = _exportedVideoPath.value
        val targetUri = when {
            videoPath.isNotBlank() -> Uri.fromFile(java.io.File(videoPath))
            _selectedVideoUri.value != null -> _selectedVideoUri.value!!
            else -> {
                _uploadStatus.value = UiStatus.Error("Select or edit a video first.")
                return
            }
        }
        if (token.isNullOrBlank()) {
            _uploadStatus.value = UiStatus.Error("Connect your YouTube channel in the YouTube tab first to upload directly, or tap Share to YouTube.")
            return
        }
        viewModelScope.launch {
            _uploadStatus.value = UiStatus.Loading("Uploading video to YouTube (${_uploadPrivacy.value})...")
            try {
                val ytId = youTubeRepository.uploadVideoResumable(
                    accessToken = token,
                    videoUri = targetUri,
                    title = _uploadTitle.value.ifBlank { "CreatorCrew Upload" },
                    description = _uploadDescription.value,
                    tags = _uploadTags.value,
                    privacyStatus = _uploadPrivacy.value
                )
                _uploadStatus.value = UiStatus.Success("Uploaded! Video ID: $ytId")
                repository.upsertProject(
                    VideoProject(
                        id = _activeProjectId.value,
                        title = _uploadTitle.value,
                        description = _uploadDescription.value,
                        tags = _uploadTags.value,
                        thumbnailIdea = _thumbnailIdea.value,
                        filterPreset = _editorFilter.value.name,
                        speedFactor = _editorSpeed.value.toDouble(),
                        voiceEffect = _editorVoiceFx.value.name,
                        pauseCutEnabled = _pauseCutEnabled.value,
                        trimStartMs = _trimStartMs.value,
                        trimEndMs = _trimEndMs.value,
                        status = ProjectStatus.UPLOADED.name,
                        sourceVideoUri = _selectedVideoUri.value?.toString().orEmpty(),
                        exportedVideoPath = _exportedVideoPath.value,
                        youtubeVideoId = ytId,
                        aiScore = _uploadScore.value.toLong()
                    )
                )
                val line = "Done! Aapki video real YouTube par ${_uploadPrivacy.value} mode mein upload ho gayi hai!"
                repository.addMessage(AgentRole.UPLOAD, line)
                voiceEngine.speakAsAgent(AgentRole.UPLOAD, line)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "YouTube upload failed", e)
                _uploadStatus.value = UiStatus.Error(e.localizedMessage ?: "YouTube upload failed.")
            }
        }
    }

    fun loadProject(project: VideoProject) {
        _activeProjectId.value = project.id
        _uploadTitle.value = project.title
        _uploadDescription.value = project.description
        _uploadTags.value = project.tags
        _thumbnailIdea.value = project.thumbnailIdea
        _uploadScore.value = project.aiScore.toInt()
        _editorFilter.value = FilterPreset.fromRaw(project.filterPreset)
        _editorSpeed.value = project.speedFactor.toFloat().coerceIn(0.5f, 2.0f)
        _editorVoiceFx.value = VoiceEffect.fromRaw(project.voiceEffect)
        _pauseCutEnabled.value = project.pauseCutEnabled
        _exportedVideoPath.value = project.exportedVideoPath
        if (project.sourceVideoUri.isNotBlank()) {
            _selectedVideoUri.value = Uri.parse(project.sourceVideoUri)
        }
        _selectedTab.value = 2
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId).onSuccess {
                _snackbarMessage.value = "Draft removed"
            }
        }
    }

    // --- Real YouTube Channel Connection & Audits ---
    fun connectYouTube(activity: Activity) {
        viewModelScope.launch {
            _ytStatus.value = UiStatus.Loading("Connecting your YouTube channel...")
            try {
                when (val state = youTubeRepository.requestYouTubeAccess(activity)) {
                    is YouTubeAuthState.TokenReady -> {
                        _ytAccessToken.value = state.accessToken
                        syncYouTubeData(state.accessToken)
                    }
                    is YouTubeAuthState.NeedsConsent -> {
                        _ytConsentIntentSender.value = state.intentSender
                        _ytStatus.value = UiStatus.Idle
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "YouTube connect failed", e)
                _ytStatus.value = UiStatus.Error(
                    e.localizedMessage ?: "YouTube Data API OAuth failed. Make sure YouTube Data API v3 is enabled in Cloud Console."
                )
            }
        }
    }

    fun handleYouTubeConsentResult(activity: Activity, data: Intent?) {
        val token = youTubeRepository.extractTokenFromActivityResult(activity, data)
        if (!token.isNullOrBlank()) {
            _ytAccessToken.value = token
            viewModelScope.launch { syncYouTubeData(token) }
        } else {
            _ytStatus.value = UiStatus.Error("YouTube authorization was cancelled or denied.")
        }
    }

    fun refreshYouTubeData() {
        val token = _ytAccessToken.value ?: return
        viewModelScope.launch { syncYouTubeData(token) }
    }

    private suspend fun syncYouTubeData(token: String) {
        _ytStatus.value = UiStatus.Loading("Fetching subscribers, watch hours, videos & rankings...")
        try {
            val channel = youTubeRepository.fetchMyChannel(token)
            val videos = youTubeRepository.fetchChannelVideos(token, channel.uploadsPlaylistId)
            val analytics = youTubeRepository.fetchChannelAnalytics(token)
            _ytChannel.value = channel
            _ytVideos.value = videos
            _ytAnalytics.value = analytics
            _ytStatus.value = UiStatus.Success("Synced ${channel.title} (${videos.size} videos)")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "YouTube sync failed", e)
            _ytStatus.value = UiStatus.Error(e.localizedMessage ?: "Failed fetching YouTube data.")
        }
    }

    fun auditVideoWithGrowthCoach(video: YouTubeVideoItem) {
        viewModelScope.launch {
            _auditingVideoId.value = video.videoId
            try {
                val result = aiService.auditYouTubeVideo(
                    video = video,
                    languageStyle = LanguageStyle.fromRaw(settings.value.languageStyle),
                    channelContext = buildChannelContext()
                )
                repository.saveAudit(
                    ChannelAudit(
                        videoId = video.videoId,
                        currentTitle = video.title,
                        suggestedTitle = result.suggestedTitle,
                        suggestedDescription = result.suggestedDescription,
                        suggestedTags = result.suggestedTags,
                        thumbnailTip = result.thumbnailTip,
                        rating = result.rating.toLong(),
                        verdict = result.verdict,
                        growthTips = result.growthTips
                    )
                )
                _snackbarMessage.value = "Audit done: ${result.rating}/100"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Video audit failed", e)
                _snackbarMessage.value = e.localizedMessage ?: "Video audit failed"
            } finally {
                _auditingVideoId.value = null
            }
        }
    }

    fun applyAuditTitleToYouTube(video: YouTubeVideoItem, audit: ChannelAudit) {
        val token = _ytAccessToken.value ?: run {
            _snackbarMessage.value = "Reconnect YouTube first"
            return
        }
        viewModelScope.launch {
            _ytStatus.value = UiStatus.Loading("Updating live YouTube video title & SEO...")
            try {
                val tagsList = audit.suggestedTags.split(",").map { it.trim() }.filter { it.isNotBlank() }
                youTubeRepository.updateVideoMetadata(
                    accessToken = token,
                    videoId = video.videoId,
                    newTitle = audit.suggestedTitle,
                    newDescription = audit.suggestedDescription,
                    newTags = tagsList
                )
                _snackbarMessage.value = "Live YouTube title updated!"
                syncYouTubeData(token)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Apply title failed", e)
                _ytStatus.value = UiStatus.Error(e.localizedMessage ?: "Could not update video metadata.")
            }
        }
    }

    // --- Voice & Studio Settings ---
    fun updateSettings(transform: (StudioSettings) -> StudioSettings) {
        val updated = transform(settings.value)
        voiceEngine.updateSettings(updated)
        viewModelScope.launch {
            repository.saveSettings(updated).onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed saving voice settings"
            }
        }
    }

    fun testAgentVoice(role: AgentRole) {
        val style = LanguageStyle.fromRaw(settings.value.languageStyle)
        val sample = when (style) {
            LanguageStyle.HINDI -> "नमस्ते भाई! मैं ${role.displayName} हूँ, आपका चैनल ग्रो करने के लिए तैयार।"
            LanguageStyle.ENGLISH_PRO -> "Hey creator! ${role.displayName} online and ready to boost your channel."
            LanguageStyle.URDU_MIX -> "Assalam-o-Alaikum bhai! Main ${role.displayName} hoon, team call ke liye ready."
            else -> "Bhai! Main ${role.displayName} hoon, bolo aaj kaunsi video viral karni hai?"
        }
        voiceEngine.speakAsAgent(role, sample, testOnly = true)
    }

    private fun buildChannelContext(): String {
        val ch = _ytChannel.value ?: return ""
        val an = _ytAnalytics.value
        val watchStr = if (an.analyticsAvailable) {
            "watchHoursLifetime=${"%.1f".format(an.totalWatchTimeHours)}h, watchHours28d=${"%.1f".format(an.last28DaysWatchHours)}h, avgRetention=${"%.1f".format(an.averageViewPercentage)}%, subsGained28d=${an.subscribersGained28d}"
        } else {
            "watchHours=analytics scope pending"
        }
        val ranked = _ytVideos.value.sortedByDescending { it.viewCount }.take(3)
            .mapIndexed { idx, v -> "#${idx + 1} ${v.title} (${v.viewCount} views, ${v.likeCount} likes)" }
            .joinToString(" | ")
        return "${ch.title}: ${ch.subscriberCount} subs, ${ch.viewCount} total views, ${ch.videoCount} videos, $watchStr. Top ranked: $ranked"
    }

    private fun buildProjectContext(): String {
        val hasVideo = _selectedVideoUri.value != null
        return "hasVideo=$hasVideo, filter=${_editorFilter.value.name}, speed=${_editorSpeed.value}x, voiceFx=${_editorVoiceFx.value.name}, pauseCut=${_pauseCutEnabled.value}, title=${_uploadTitle.value}"
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        voiceEngine.release()
    }

    companion object {
        fun factory(context: Context, userId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = context.applicationContext
                val dbId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                MainViewModel(
                    appContext = app,
                    repository = StudioRepository(db),
                    aiService = MultiAgentAiService(),
                    videoProcessor = VideoEditProcessor(app),
                    youTubeRepository = YouTubeRepository(app),
                    currentUserId = userId
                )
            }
        }
    }
}
