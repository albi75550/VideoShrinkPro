package com.videoshrink.pro.engine

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.Metadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.util.UnstableApi
import androidx.media3.container.Mp4LocationData
import androidx.media3.container.Mp4TimestampData
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.Presentation
import androidx.media3.muxer.BufferInfo
import androidx.media3.muxer.Muxer
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.DefaultMuxer
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.google.common.collect.ImmutableList
import com.videoshrink.pro.model.CompressionConfig
import com.videoshrink.pro.model.CompressionEstimator
import com.videoshrink.pro.model.CompressionPreset
import com.videoshrink.pro.model.SpeedOption
import com.videoshrink.pro.model.VideoMetadata
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.nio.ByteBuffer
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@OptIn(UnstableApi::class)
private class ConstantSpeedProvider(speed: Float) : SpeedProvider {
    private val safeSpeed = speed.coerceIn(0.25f, 8.0f)
    override fun getSpeed(timeUs: Long): Float = safeSpeed
    override fun getNextSpeedChangeTimeUs(timeUs: Long): Long = C.TIME_UNSET
}

@OptIn(UnstableApi::class)
private class MetadataAwareMuxerFactory(
    private val delegate: DefaultMuxer.Factory,
    private val preserveMetadata: Boolean,
    private val stripLocation: Boolean,
    private val fallbackLocation: Pair<Float, Float>?,
    private val fallbackCreationMs: Long,
    private val fallbackModifiedMs: Long
) : Muxer.Factory {

    override fun create(path: String): Muxer {
        val inner = delegate.create(path)
        return object : Muxer {
            private var sawLocation = false
            private var sawTimestamp = false

            override fun addTrack(format: Format): Int = inner.addTrack(format)

            override fun writeSampleData(
                trackIndex: Int,
                byteBuf: ByteBuffer,
                bufferInfo: BufferInfo
            ) = inner.writeSampleData(trackIndex, byteBuf, bufferInfo)

            override fun addMetadataEntry(metadataEntry: Metadata.Entry) {
                if (stripLocation && metadataEntry is Mp4LocationData) {
                    return
                }
                if (metadataEntry is Mp4LocationData) sawLocation = true
                if (metadataEntry is Mp4TimestampData) sawTimestamp = true
                inner.addMetadataEntry(metadataEntry)
            }

            override fun close() {
                if (preserveMetadata) {
                    if (!stripLocation && !sawLocation && fallbackLocation != null) {
                        inner.addMetadataEntry(
                            Mp4LocationData(fallbackLocation.first, fallbackLocation.second)
                        )
                    }
                    if (!sawTimestamp && (fallbackCreationMs > 0L || fallbackModifiedMs > 0L)) {
                        val createSec = Mp4TimestampData.unixTimeToMp4TimeSeconds(
                            if (fallbackCreationMs > 0L) fallbackCreationMs else fallbackModifiedMs
                        )
                        val modSec = Mp4TimestampData.unixTimeToMp4TimeSeconds(
                            if (fallbackModifiedMs > 0L) fallbackModifiedMs else fallbackCreationMs
                        )
                        inner.addMetadataEntry(Mp4TimestampData(createSec, modSec))
                    }
                }
                inner.close()
            }
        }
    }

    override fun getSupportedSampleMimeTypes(trackType: Int): ImmutableList<String> =
        delegate.getSupportedSampleMimeTypes(trackType)

    override fun supportsWritingNegativeTimestampsInEditList(): Boolean =
        delegate.supportsWritingNegativeTimestampsInEditList()
}

@OptIn(UnstableApi::class)
class VideoCompressorEngine(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile
    private var activeTransformer: Transformer? = null
    @Volatile
    private var activeTempFile: File? = null
    @Volatile
    private var cancelled = false

    suspend fun compress(
        video: VideoMetadata,
        config: CompressionConfig,
        outputTempFile: File,
        onProgress: (percent: Int) -> Unit
    ): ExportResult {
        cancelled = false
        activeTempFile = outputTempFile
        if (outputTempFile.exists()) {
            outputTempFile.delete()
        }
        outputTempFile.parentFile?.mkdirs()

        val estimate = CompressionEstimator.estimate(video, config)
        val isAudioOnly = config.audioOnly || config.preset == CompressionPreset.AUDIO_ONLY

        return suspendCancellableCoroutine { continuation ->
            mainHandler.post {
                if (cancelled || continuation.isCancelled) {
                    if (continuation.isActive) {
                        continuation.resumeWithException(CompressionCancelledException())
                    }
                    return@post
                }

                val mediaItemBuilder = MediaItem.Builder()
                    .setUri(Uri.parse(video.uriString))

                val trimStart = config.trimStartMs.coerceAtLeast(0L)
                val trimEnd = config.trimEndMs
                if (trimStart > 0L || (trimEnd != null && trimEnd < video.durationMs)) {
                    val clipping = MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(trimStart)
                        .apply {
                            if (trimEnd != null && trimEnd > trimStart) {
                                setEndPositionMs(trimEnd)
                            }
                        }
                        .build()
                    mediaItemBuilder.setClippingConfiguration(clipping)
                }

                val videoEffects = mutableListOf<Effect>()
                if (!isAudioOnly) {
                    val aspect = config.aspectRatio.ratio
                    if (aspect != null) {
                        videoEffects.add(
                            Presentation.createForAspectRatio(
                                aspect,
                                Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
                            )
                        )
                    }
                    val targetShortSide = estimate.effectiveResolutionCap.shortSidePx
                    if (targetShortSide != null && video.shortSide > targetShortSide) {
                        videoEffects.add(Presentation.createForShortSide(targetShortSide))
                    }
                    val targetFps = config.fpsCap.fps
                    if (targetFps != null && video.fps > targetFps + 1f) {
                        videoEffects.add(FrameDropEffect.createDefaultFrameDropEffect(targetFps.toFloat()))
                    }
                }

                val editedBuilder = EditedMediaItem.Builder(mediaItemBuilder.build())
                    .setRemoveVideo(isAudioOnly)
                    .setRemoveAudio(!isAudioOnly && config.removeAudio)

                if (config.speed != SpeedOption.X1_0) {
                    editedBuilder.setSpeed(ConstantSpeedProvider(config.speed.multiplier))
                }

                if (!isAudioOnly) {
                    editedBuilder.setEffects(Effects(emptyList(), videoEffects))
                }

                val editedMediaItem = editedBuilder.build()

                val encoderFactoryBuilder = DefaultEncoderFactory.Builder(context)
                    .setEnableFallback(true)

                if (!isAudioOnly) {
                    val videoEncoderSettings = VideoEncoderSettings.Builder()
                        .setBitrate(estimate.effectiveVideoBitrateBps)
                        .build()
                    encoderFactoryBuilder.setRequestedVideoEncoderSettings(videoEncoderSettings)
                }

                val muxerFactory = MetadataAwareMuxerFactory(
                    delegate = DefaultMuxer.Factory(),
                    preserveMetadata = config.preserveOriginalDate,
                    stripLocation = config.stripGpsMetadata,
                    fallbackLocation = CompressionEstimator.parseIso6709Location(video.locationIso6709),
                    fallbackCreationMs = if (video.dateTakenMs > 0L) video.dateTakenMs else video.dateAddedSec * 1000L,
                    fallbackModifiedMs = video.dateModifiedSec * 1000L
                )

                val progressHolder = ProgressHolder()
                var progressPollRunnable: Runnable? = null

                val stopPolling = {
                    progressPollRunnable?.let { mainHandler.removeCallbacks(it) }
                    progressPollRunnable = null
                }

                val transformerBuilder = Transformer.Builder(context)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .setEncoderFactory(encoderFactoryBuilder.build())
                    .setMuxerFactory(muxerFactory)

                if (!isAudioOnly) {
                    transformerBuilder.setVideoMimeType(config.codec.mimeType)
                }

                val transformer = transformerBuilder
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(
                            composition: Composition,
                            exportResult: ExportResult
                        ) {
                            stopPolling()
                            activeTransformer = null
                            onProgress(100)
                            if (continuation.isActive) {
                                continuation.resume(exportResult)
                            }
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            stopPolling()
                            activeTransformer = null
                            if (outputTempFile.exists()) {
                                outputTempFile.delete()
                            }
                            if (continuation.isActive) {
                                if (cancelled) {
                                    continuation.resumeWithException(CompressionCancelledException())
                                } else {
                                    continuation.resumeWithException(exportException)
                                }
                            }
                        }
                    })
                    .build()

                activeTransformer = transformer

                progressPollRunnable = object : Runnable {
                    override fun run() {
                        val current = activeTransformer ?: return
                        if (cancelled) return
                        val state = current.getProgress(progressHolder)
                        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                            onProgress(progressHolder.progress.coerceIn(0, 99))
                        }
                        if (state != Transformer.PROGRESS_STATE_NOT_STARTED) {
                            mainHandler.postDelayed(this, 300L)
                        }
                    }
                }

                try {
                    transformer.start(editedMediaItem, outputTempFile.absolutePath)
                    mainHandler.postDelayed(progressPollRunnable!!, 300L)
                } catch (t: Throwable) {
                    stopPolling()
                    activeTransformer = null
                    if (outputTempFile.exists()) {
                        outputTempFile.delete()
                    }
                    if (continuation.isActive) {
                        continuation.resumeWithException(t)
                    }
                }

                continuation.invokeOnCancellation {
                    cancel()
                }
            }
        }
    }

    fun cancel() {
        cancelled = true
        mainHandler.post {
            runCatching { activeTransformer?.cancel() }
            activeTransformer = null
            activeTempFile?.let {
                if (it.exists()) it.delete()
            }
            activeTempFile = null
        }
    }
}

class CompressionCancelledException : Exception("Compression cancelled by user")
