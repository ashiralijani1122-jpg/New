package com.example.data

import android.app.Activity
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.util.Log
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

private const val TAG = "YouTubeRepository"
private const val SCOPE_YT_READ = "https://www.googleapis.com/auth/youtube.readonly"
private const val SCOPE_YT_UPLOAD = "https://www.googleapis.com/auth/youtube.upload"
private const val SCOPE_YT_MANAGE = "https://www.googleapis.com/auth/youtube.force-ssl"
private const val SCOPE_YT_ANALYTICS = "https://www.googleapis.com/auth/yt-analytics.readonly"

sealed interface YouTubeAuthState {
    data class TokenReady(val accessToken: String) : YouTubeAuthState
    data class NeedsConsent(val intentSender: IntentSender) : YouTubeAuthState
}

class YouTubeRepository(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    private val requiredScopes = listOf(
        Scope(SCOPE_YT_READ),
        Scope(SCOPE_YT_UPLOAD),
        Scope(SCOPE_YT_MANAGE),
        Scope(SCOPE_YT_ANALYTICS)
    )

    suspend fun requestYouTubeAccess(activity: Activity): YouTubeAuthState {
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(requiredScopes)
            .build()
        val result = Identity.getAuthorizationClient(activity).authorize(request).await()
        return if (result.hasResolution() && result.pendingIntent != null) {
            YouTubeAuthState.NeedsConsent(result.pendingIntent!!.intentSender)
        } else {
            val token = result.accessToken
                ?: throw IllegalStateException("No YouTube OAuth access token returned.")
            YouTubeAuthState.TokenReady(token)
        }
    }

    fun extractTokenFromActivityResult(activity: Activity, data: android.content.Intent?): String? {
        if (data == null) return null
        return try {
            Identity.getAuthorizationClient(activity).getAuthorizationResultFromIntent(data).accessToken
        } catch (e: Exception) {
            Log.e(TAG, "Failed extracting YouTube OAuth token", e)
            null
        }
    }

    suspend fun fetchMyChannel(accessToken: String): YouTubeChannelInfo = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("https://www.googleapis.com/youtube/v3/channels?part=snippet,statistics,contentDetails&mine=true")
            .header("Authorization", "Bearer $accessToken")
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("YouTube channel fetch failed (${resp.code}): ${extractApiError(body)}")
            }
            val items = JSONObject(body).optJSONArray("items")
            if (items == null || items.length() == 0) {
                throw IllegalStateException("No YouTube channel found on this Google account.")
            }
            val item = items.getJSONObject(0)
            val snippet = item.optJSONObject("snippet") ?: JSONObject()
            val stats = item.optJSONObject("statistics") ?: JSONObject()
            val contentDetails = item.optJSONObject("contentDetails") ?: JSONObject()
            val uploadsId = contentDetails.optJSONObject("relatedPlaylists")?.optString("uploads").orEmpty()
            val thumb = snippet.optJSONObject("thumbnails")
                ?.optJSONObject("medium")?.optString("url")
                ?: snippet.optJSONObject("thumbnails")?.optJSONObject("default")?.optString("url").orEmpty()

            YouTubeChannelInfo(
                channelId = item.optString("id"),
                title = snippet.optString("title", "My YouTube Channel"),
                customUrl = snippet.optString("customUrl", ""),
                thumbnailUrl = thumb,
                subscriberCount = stats.optString("subscriberCount", "0").toLongOrNull() ?: 0L,
                viewCount = stats.optString("viewCount", "0").toLongOrNull() ?: 0L,
                videoCount = stats.optString("videoCount", "0").toLongOrNull() ?: 0L,
                uploadsPlaylistId = uploadsId
            )
        }
    }

    suspend fun fetchChannelVideos(accessToken: String, uploadsPlaylistId: String): List<YouTubeVideoItem> =
        withContext(Dispatchers.IO) {
            if (uploadsPlaylistId.isBlank()) return@withContext emptyList()
            val playlistReq = Request.Builder()
                .url("https://www.googleapis.com/youtube/v3/playlistItems?part=contentDetails&maxResults=15&playlistId=$uploadsPlaylistId")
                .header("Authorization", "Bearer $accessToken")
                .build()
            val videoIds = client.newCall(playlistReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Videos list failed (${resp.code}): ${extractApiError(body)}")
                }
                val items = JSONObject(body).optJSONArray("items") ?: JSONArray()
                (0 until items.length()).mapNotNull { idx ->
                    items.optJSONObject(idx)?.optJSONObject("contentDetails")?.optString("videoId")
                        ?.takeIf { it.isNotBlank() }
                }
            }
            if (videoIds.isEmpty()) return@withContext emptyList()

            val idsParam = videoIds.joinToString(",")
            val detailReq = Request.Builder()
                .url("https://www.googleapis.com/youtube/v3/videos?part=snippet,statistics&id=$idsParam")
                .header("Authorization", "Bearer $accessToken")
                .build()
            client.newCall(detailReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Video stats failed (${resp.code}): ${extractApiError(body)}")
                }
                val items = JSONObject(body).optJSONArray("items") ?: JSONArray()
                (0 until items.length()).map { idx ->
                    val item = items.getJSONObject(idx)
                    val snippet = item.optJSONObject("snippet") ?: JSONObject()
                    val stats = item.optJSONObject("statistics") ?: JSONObject()
                    val thumb = snippet.optJSONObject("thumbnails")
                        ?.optJSONObject("medium")?.optString("url")
                        ?: snippet.optJSONObject("thumbnails")?.optJSONObject("default")?.optString("url").orEmpty()
                    val tagsArr = snippet.optJSONArray("tags") ?: JSONArray()
                    val tags = (0 until tagsArr.length()).mapNotNull { tagsArr.optString(it).takeIf { t -> t.isNotBlank() } }

                    YouTubeVideoItem(
                        videoId = item.optString("id"),
                        title = snippet.optString("title", "Untitled"),
                        description = snippet.optString("description", ""),
                        publishedAt = snippet.optString("publishedAt", "").take(10),
                        thumbnailUrl = thumb,
                        viewCount = stats.optString("viewCount", "0").toLongOrNull() ?: 0L,
                        likeCount = stats.optString("likeCount", "0").toLongOrNull() ?: 0L,
                        commentCount = stats.optString("commentCount", "0").toLongOrNull() ?: 0L,
                        tags = tags
                    )
                }
            }
        }

    suspend fun fetchChannelAnalytics(accessToken: String): YouTubeAnalyticsStats = withContext(Dispatchers.IO) {
        try {
            val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
            val cal28 = java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_YEAR, -28) }
            val start28 = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(cal28.time)

            val lifeReq = Request.Builder()
                .url("https://youtubeanalytics.googleapis.com/v2/reports?ids=channel==MINE&startDate=2006-01-01&endDate=$today&metrics=estimatedMinutesWatched,averageViewDuration,averageViewPercentage")
                .header("Authorization", "Bearer $accessToken")
                .build()
            val (lifeMins, avgDur, avgPct) = client.newCall(lifeReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext YouTubeAnalyticsStats(
                        analyticsAvailable = false,
                        analyticsNote = "Enable YouTube Analytics API in Google Cloud to load watch time hours (${resp.code})."
                    )
                }
                val rows = JSONObject(body).optJSONArray("rows")
                val row = if (rows != null && rows.length() > 0) rows.optJSONArray(0) else null
                Triple(
                    row?.optDouble(0, 0.0) ?: 0.0,
                    row?.optDouble(1, 0.0) ?: 0.0,
                    row?.optDouble(2, 0.0) ?: 0.0
                )
            }

            val req28 = Request.Builder()
                .url("https://youtubeanalytics.googleapis.com/v2/reports?ids=channel==MINE&startDate=$start28&endDate=$today&metrics=estimatedMinutesWatched,subscribersGained")
                .header("Authorization", "Bearer $accessToken")
                .build()
            val (mins28, subs28) = client.newCall(req28).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    Pair(0.0, 0L)
                } else {
                    val rows = JSONObject(body).optJSONArray("rows")
                    val row = if (rows != null && rows.length() > 0) rows.optJSONArray(0) else null
                    Pair(
                        row?.optDouble(0, 0.0) ?: 0.0,
                        row?.optLong(1, 0L) ?: 0L
                    )
                }
            }

            YouTubeAnalyticsStats(
                totalWatchTimeHours = lifeMins / 60.0,
                last28DaysWatchHours = mins28 / 60.0,
                averageViewDurationSec = avgDur,
                averageViewPercentage = avgPct,
                subscribersGained28d = subs28,
                analyticsAvailable = true,
                analyticsNote = ""
            )
        } catch (e: Exception) {
            Log.w(TAG, "YouTube Analytics fetch failed", e)
            YouTubeAnalyticsStats(
                analyticsAvailable = false,
                analyticsNote = e.localizedMessage ?: "Watch time analytics unavailable."
            )
        }
    }

    suspend fun updateVideoMetadata(
        accessToken: String,
        videoId: String,
        newTitle: String,
        newDescription: String,
        newTags: List<String>
    ): Unit = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("id", videoId)
            put("snippet", JSONObject().apply {
                put("categoryId", "22")
                put("title", newTitle.take(100))
                put("description", newDescription.take(5000))
                if (newTags.isNotEmpty()) {
                    put("tags", JSONArray(newTags.take(20)))
                }
            })
        }
        val req = Request.Builder()
            .url("https://www.googleapis.com/youtube/v3/videos?part=snippet")
            .header("Authorization", "Bearer $accessToken")
            .put(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Title update failed (${resp.code}): ${extractApiError(body)}")
            }
        }
    }

    suspend fun uploadVideoResumable(
        accessToken: String,
        videoUri: Uri,
        title: String,
        description: String,
        tags: String,
        privacyStatus: String = "unlisted"
    ): String = withContext(Dispatchers.IO) {
        val bytes = readVideoBytes(videoUri)
        val metadata = JSONObject().apply {
            put("snippet", JSONObject().apply {
                put("title", title.take(100).ifBlank { "CreatorCrew Video" })
                put("description", description.take(5000))
                val tagList = tags.split(",").map { it.trim() }.filter { it.isNotBlank() }.take(20)
                if (tagList.isNotEmpty()) put("tags", JSONArray(tagList))
                put("categoryId", "22")
            })
            put("status", JSONObject().apply {
                put("privacyStatus", privacyStatus)
                put("selfDeclaredMadeForKids", false)
            })
        }

        val initReq = Request.Builder()
            .url("https://www.googleapis.com/upload/youtube/v3/videos?uploadType=resumable&part=snippet,status")
            .header("Authorization", "Bearer $accessToken")
            .header("X-Upload-Content-Length", bytes.size.toString())
            .header("X-Upload-Content-Type", "video/mp4")
            .post(metadata.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        val uploadLocation = client.newCall(initReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                val errBody = resp.body?.string().orEmpty()
                throw IllegalStateException("Upload start failed (${resp.code}): ${extractApiError(errBody)}")
            }
            resp.header("Location") ?: throw IllegalStateException("Missing YouTube upload Location header.")
        }

        val uploadReq = Request.Builder()
            .url(uploadLocation)
            .header("Content-Type", "video/mp4")
            .put(bytes.toRequestBody("video/mp4".toMediaType()))
            .build()

        client.newCall(uploadReq).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Video upload failed (${resp.code}): ${extractApiError(body)}")
            }
            JSONObject(body).optString("id").ifBlank { throw IllegalStateException("Upload finished without video ID.") }
        }
    }

    private fun readVideoBytes(uri: Uri): ByteArray {
        val raw = if (uri.scheme == "file" && uri.path != null) {
            File(uri.path!!).readBytes()
        } else {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Could not open selected video file.")
        }
        if (raw.isEmpty()) throw IllegalStateException("Selected video file is empty.")
        return raw
    }

    private fun extractApiError(body: String): String {
        return try {
            JSONObject(body).optJSONObject("error")?.optString("message").orEmpty().ifBlank { body.take(180) }
        } catch (_: Exception) {
            body.take(180)
        }
    }
}
