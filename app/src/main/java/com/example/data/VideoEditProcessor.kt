package com.example.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.RgbFilter
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "VideoEditProcessor"

data class VideoMeta(
    val durationMs: Long,
    val width: Int,
    val height: Int
)

class VideoEditProcessor(private val context: Context) {

    suspend fun extractMetadata(uri: Uri): VideoMeta = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            VideoMeta(duration, width, height)
        } catch (e: Exception) {
            Log.w(TAG, "Failed extracting metadata", e)
            VideoMeta(0L, 0, 0)
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
    }

    @OptIn(UnstableApi::class)
    suspend fun exportEditedVideo(
        sourceUri: Uri,
        filterPreset: FilterPreset,
        speedFactor: Float,
        voiceEffect: VoiceEffect,
        trimStartMs: Long,
        trimEndMs: Long,
        onProgress: (Float) -> Unit
    ): File = withContext(Dispatchers.Main) {
        val outputDir = File(context.cacheDir, "edited_exports").apply { mkdirs() }
        val outputFile = File(outputDir, "crew_edit_${System.currentTimeMillis()}.mp4")

        val mediaItemBuilder = MediaItem.Builder().setUri(sourceUri)
        if (trimStartMs > 0L || trimEndMs > trimStartMs) {
            val clipping = MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(trimStartMs.coerceAtLeast(0L))
                .apply {
                    if (trimEndMs > trimStartMs + 300L) {
                        setEndPositionMs(trimEndMs)
                    }
                }
                .build()
            mediaItemBuilder.setClippingConfiguration(clipping)
        }

        val videoEffects = buildList<Effect> {
            when (filterPreset) {
                FilterPreset.ORIGINAL -> {}
                FilterPreset.CINEMA -> {
                    add(Contrast(0.22f))
                    add(RgbAdjustment.Builder().setRedScale(1.06f).setBlueScale(0.92f).build())
                }
                FilterPreset.VIBRANT -> {
                    add(HslAdjustment.Builder().adjustSaturation(38f).adjustLightness(4f).build())
                }
                FilterPreset.WARM -> {
                    add(RgbAdjustment.Builder().setRedScale(1.14f).setGreenScale(1.03f).setBlueScale(0.84f).build())
                }
                FilterPreset.NOIR -> {
                    add(RgbFilter.createGrayscaleFilter())
                    add(Contrast(0.32f))
                }
                FilterPreset.CYBER -> {
                    add(HslAdjustment.Builder().adjustHue(12f).adjustSaturation(45f).build())
                    add(RgbAdjustment.Builder().setRedScale(0.96f).setBlueScale(1.22f).build())
                }
            }
        }

        val audioProcessors = buildList<AudioProcessor> {
            val clampedSpeed = speedFactor.coerceIn(0.5f, 2.0f)
            val pitchMult = voiceEffect.pitchMultiplier.coerceIn(0.5f, 2.0f)
            if (clampedSpeed != 1.0f || pitchMult != 1.0f) {
                val sonic = SonicAudioProcessor()
                sonic.setSpeed(clampedSpeed)
                sonic.setPitch(pitchMult)
                add(sonic)
            }
        }

        val editedItem = EditedMediaItem.Builder(mediaItemBuilder.build())
            .setEffects(Effects(audioProcessors, videoEffects))
            .build()

        val transformer = Transformer.Builder(context)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .build()

        suspendCancellableCoroutine { cont ->
            val listener = object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    onProgress(1f)
                    if (cont.isActive) cont.resume(outputFile)
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    Log.e(TAG, "Media3 export failed", exportException)
                    if (cont.isActive) cont.resumeWithException(exportException)
                }
            }
            transformer.addListener(listener)
            transformer.start(editedItem, outputFile.absolutePath)

            // Lightweight progress polling
            val holder = ProgressHolder()
            val pollRunnable = object : Runnable {
                override fun run() {
                    if (!cont.isActive) return
                    val state = transformer.getProgress(holder)
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgress((holder.progress / 100f).coerceIn(0f, 0.99f))
                    }
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(this, 250L)
                }
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post(pollRunnable)

            cont.invokeOnCancellation {
                transformer.removeListener(listener)
                transformer.cancel()
            }
        }
    }
}
