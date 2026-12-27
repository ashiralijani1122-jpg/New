package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class StudioRepository(private val db: FirebaseFirestore) {
    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to save studio data.")

    fun observeSettings(userId: String): Flow<StudioSettings> = flow {
        val path = "users/$userId/settings/studio"
        emitAll(
            db.collection("users").document(userId).collection("settings").document("studio")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        StudioSettings::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: StudioSettings()
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveSettings(settings: StudioSettings): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/settings/studio"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("settings").document("studio")
            path = docRef.path
            val existing = docRef.get().await()
            val safeStyle = LanguageStyle.fromRaw(settings.languageStyle).name
            val baseMap = mapOf(
                "languageStyle" to safeStyle,
                "continuousCall" to settings.continuousCall,
                "autoHandoff" to settings.autoHandoff,
                "silentMicRestart" to settings.silentMicRestart,
                "researchVoice" to settings.researchVoice.ifBlank { "auto" }.take(160),
                "editorVoice" to settings.editorVoice.ifBlank { "auto" }.take(160),
                "uploadVoice" to settings.uploadVoice.ifBlank { "auto" }.take(160),
                "growthVoice" to settings.growthVoice.ifBlank { "auto" }.take(160),
                "researchPitch" to settings.researchPitch.coerceIn(0.5, 2.0),
                "editorPitch" to settings.editorPitch.coerceIn(0.5, 2.0),
                "uploadPitch" to settings.uploadPitch.coerceIn(0.5, 2.0),
                "growthPitch" to settings.growthPitch.coerceIn(0.5, 2.0),
                "researchRate" to settings.researchRate.coerceIn(0.6, 1.8),
                "editorRate" to settings.editorRate.coerceIn(0.6, 1.8),
                "uploadRate" to settings.uploadRate.coerceIn(0.6, 1.8),
                "growthRate" to settings.growthRate.coerceIn(0.6, 1.8),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (existing.exists()) {
                docRef.update(baseMap).await()
            } else {
                docRef.set(baseMap + ("createdAt" to FieldValue.serverTimestamp())).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeMessages(userId: String): Flow<List<AgentMessage>> = flow {
        val path = "users/$userId/messages"
        emitAll(
            db.collection("users").document(userId).collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AgentMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addMessage(
        agentRole: AgentRole,
        text: String,
        handoffTo: AgentRole? = null,
        sessionId: String = "live_session"
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/messages"
        return try {
            val uid = requireUserId()
            val cleanText = text.trim().take(4000)
            require(cleanText.isNotEmpty()) { "Message text must not be empty." }
            val docRef = db.collection("users").document(uid).collection("messages").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "agentRole" to agentRole.name,
                    "text" to cleanText,
                    "handoffTo" to (handoffTo?.name ?: ""),
                    "sessionId" to sessionId.ifBlank { "live_session" }.take(128),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun clearMessages(userId: String): Result<Unit> {
        val path = "users/$userId/messages"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val docs = db.collection("users").document(uid).collection("messages").get().await()
            for (doc in docs.documents) {
                doc.reference.delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeProjects(userId: String): Flow<List<VideoProject>> = flow {
        val path = "users/$userId/projects"
        emitAll(
            db.collection("users").document(userId).collection("projects")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        VideoProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertProject(project: VideoProject): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects"
        return try {
            val uid = requireUserId()
            val col = db.collection("users").document(uid).collection("projects")
            val docRef = if (project.id.isNotBlank()) col.document(project.id) else col.document()
            path = docRef.path
            val baseMap = mapOf(
                "title" to project.title.take(150),
                "description" to project.description.take(5000),
                "tags" to project.tags.take(600),
                "thumbnailIdea" to project.thumbnailIdea.take(1000),
                "filterPreset" to FilterPreset.fromRaw(project.filterPreset).name,
                "speedFactor" to project.speedFactor.coerceIn(0.25, 2.5),
                "voiceEffect" to VoiceEffect.fromRaw(project.voiceEffect).name,
                "pauseCutEnabled" to project.pauseCutEnabled,
                "trimStartMs" to project.trimStartMs.coerceIn(0L, 86_400_000L),
                "trimEndMs" to project.trimEndMs.coerceIn(0L, 86_400_000L),
                "status" to ProjectStatus.fromRaw(project.status).name,
                "sourceVideoUri" to project.sourceVideoUri.take(1000),
                "exportedVideoPath" to project.exportedVideoPath.take(1000),
                "youtubeVideoId" to project.youtubeVideoId.take(100),
                "aiScore" to project.aiScore.coerceIn(0L, 100L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (project.id.isNotBlank() && docRef.get().await().exists()) {
                docRef.update(baseMap).await()
            } else {
                docRef.set(baseMap + ("createdAt" to FieldValue.serverTimestamp())).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank())
            val docRef = db.collection("users").document(uid).collection("projects").document(projectId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeAudits(userId: String): Flow<List<ChannelAudit>> = flow {
        val path = "users/$userId/channelAudits"
        emitAll(
            db.collection("users").document(userId).collection("channelAudits")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChannelAudit::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveAudit(audit: ChannelAudit): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/channelAudits"
        return try {
            val uid = requireUserId()
            val safeId = audit.videoId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(100).ifBlank { "audit" }
            val docRef = db.collection("users").document(uid).collection("channelAudits").document(safeId)
            path = docRef.path
            val exists = docRef.get().await().exists()
            val fields = mapOf(
                "currentTitle" to audit.currentTitle.take(300),
                "suggestedTitle" to audit.suggestedTitle.take(300),
                "suggestedDescription" to audit.suggestedDescription.take(3000),
                "suggestedTags" to audit.suggestedTags.take(600),
                "thumbnailTip" to audit.thumbnailTip.take(600),
                "rating" to audit.rating.coerceIn(0L, 100L),
                "verdict" to audit.verdict.take(200),
                "growthTips" to audit.growthTips.take(2000)
            )
            if (exists) {
                docRef.update(fields).await()
            } else {
                docRef.set(
                    fields + mapOf(
                        "videoId" to safeId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
