package com.videoshrink.pro.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.videoshrink.pro.MainActivity
import com.videoshrink.pro.R
import com.videoshrink.pro.data.CompressionHistoryRepository
import com.videoshrink.pro.engine.CompressionCancelledException
import com.videoshrink.pro.engine.VideoCompressorEngine
import com.videoshrink.pro.model.CompressionConfig
import com.videoshrink.pro.model.CompressionEstimator
import com.videoshrink.pro.model.CompressionJobState
import com.videoshrink.pro.model.CompressionPreset
import com.videoshrink.pro.model.CompressionProgress
import com.videoshrink.pro.model.CompressionRecord
import com.videoshrink.pro.model.VideoMetadata
import com.videoshrink.pro.util.GalleryStorageHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

class VideoCompressionService : Service() {

    inner class LocalBinder : Binder() {
        fun getService(): VideoCompressionService = this@VideoCompressionService
    }

    private val binder = LocalBinder()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var engine: VideoCompressorEngine
    private lateinit var historyRepository: CompressionHistoryRepository
    private var activeJob: Job? = null

    companion object {
        private const val CHANNEL_ID = "video_compression_channel"
        private const val NOTIFICATION_ID = 4102
        const val ACTION_CANCEL = "com.videoshrink.pro.ACTION_CANCEL_COMPRESSION"

        private val _progressFlow = MutableStateFlow(CompressionProgress())
        val progressFlow: StateFlow<CompressionProgress> = _progressFlow.asStateFlow()

        fun resetStateIfTerminal() {
            val state = _progressFlow.value.state
            if (state == CompressionJobState.COMPLETED ||
                state == CompressionJobState.FAILED ||
                state == CompressionJobState.CANCELLED
            ) {
                _progressFlow.value = CompressionProgress()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        engine = VideoCompressorEngine(applicationContext)
        historyRepository = CompressionHistoryRepository(applicationContext)
        createNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            cancelCompression()
        }
        return START_NOT_STICKY
    }

    fun startBatchCompression(videos: List<VideoMetadata>, baseConfig: CompressionConfig) {
        if (videos.isEmpty() || activeJob?.isActive == true) return

        val initialProgress = CompressionProgress(
            state = CompressionJobState.RUNNING,
            currentIndex = 0,
            totalCount = videos.size,
            currentFileName = videos.first().displayName,
            percent = 0
        )
        _progressFlow.value = initialProgress

        startForegroundCompat(
            buildProgressNotification("Preparing ${videos.first().displayName}", 0, 1, videos.size)
        )

        activeJob = serviceScope.launch {
            val startTime = System.currentTimeMillis()
            val completedRecords = mutableListOf<CompressionRecord>()
            var skippedCount = 0

            try {
                for ((index, video) in videos.withIndex()) {
                    val resolvedConfig = CompressionEstimator.resolveConfigForVideo(video, baseConfig)
                    val estimate = CompressionEstimator.estimate(video, resolvedConfig)

                    if (resolvedConfig.skipAlreadyOptimized && estimate.isAlreadyOptimized) {
                        skippedCount++
                        _progressFlow.value = _progressFlow.value.copy(skippedCount = skippedCount)
                        continue
                    }

                    val isAudioOnly = resolvedConfig.audioOnly || resolvedConfig.preset == CompressionPreset.AUDIO_ONLY
                    val ext = if (isAudioOnly) "m4a" else "mp4"
                    val fileName = GalleryStorageHelper.buildOutputFileName(
                        originalName = video.displayName,
                        presetLabel = resolvedConfig.preset.name,
                        extension = ext
                    )
                    val tempFile = GalleryStorageHelper.createTempWorkFile(applicationContext, fileName)
                    val itemStartMs = System.currentTimeMillis()

                    _progressFlow.value = _progressFlow.value.copy(
                        state = CompressionJobState.RUNNING,
                        currentIndex = index,
                        totalCount = videos.size,
                        currentFileName = video.displayName,
                        percent = 0
                    )
                    updateNotification(
                        title = "Compressing (${index + 1}/${videos.size}): ${video.displayName}",
                        percent = 0
                    )

                    engine.compress(
                        video = video,
                        config = resolvedConfig,
                        outputTempFile = tempFile,
                        onProgress = { pct ->
                            val now = System.currentTimeMillis()
                            val elapsed = now - startTime
                            val itemElapsed = now - itemStartMs
                            val estRemaining = if (pct >= 4 && itemElapsed > 500L) {
                                val currentItemRemaining = ((itemElapsed * (100 - pct)) / pct.toDouble()).toLong()
                                val remainingItems = videos.size - index - 1
                                currentItemRemaining + (remainingItems * (itemElapsed * 100 / pct.toDouble()).toLong())
                            } else 0L

                            _progressFlow.value = _progressFlow.value.copy(
                                percent = pct,
                                elapsedMs = elapsed,
                                estimatedRemainingMs = estRemaining
                            )
                            updateNotification(
                                title = "Compressing (${index + 1}/${videos.size}): ${video.displayName}",
                                percent = pct
                            )
                        }
                    )

                    val saved = GalleryStorageHelper.finalizeOutputFile(
                        context = applicationContext,
                        tempFile = tempFile,
                        desiredName = fileName,
                        originalVideo = video,
                        outputMode = resolvedConfig.outputMode,
                        isAudioOnly = isAudioOnly,
                        preserveMetadata = resolvedConfig.preserveOriginalDate
                    )

                    val resolutionLabel = if (isAudioOnly) {
                        "Audio AAC"
                    } else if (estimate.targetWidth > 0 && estimate.targetHeight > 0) {
                        "${estimate.targetWidth}×${estimate.targetHeight}"
                    } else {
                        video.resolutionLabel
                    }

                    val record = CompressionRecord(
                        id = UUID.randomUUID().toString(),
                        originalName = video.displayName,
                        originalUri = if (saved.replacedOriginal) "" else video.mediaStoreUriString.ifBlank { video.uriString },
                        originalSizeBytes = video.sizeBytes,
                        outputUri = saved.uri.toString(),
                        outputDisplayName = saved.displayName,
                        compressedSizeBytes = saved.sizeBytes,
                        presetTitle = resolvedConfig.preset.title,
                        outputResolution = resolutionLabel,
                        codecLabel = if (isAudioOnly) "AAC" else resolvedConfig.codec.label.substringBefore(" "),
                        durationMs = video.durationMs,
                        createdAtMs = System.currentTimeMillis(),
                        savedToGallery = saved.savedToGallery,
                        isAudioOnly = isAudioOnly,
                        outputFolderLabel = saved.folderLabel,
                        replacedOriginal = saved.replacedOriginal,
                        replaceNote = saved.replaceNote
                    )
                    historyRepository.addRecord(record)
                    completedRecords.add(record)
                }

                val totalSaved = completedRecords.sumOf { it.savedBytes }
                _progressFlow.value = _progressFlow.value.copy(
                    state = CompressionJobState.COMPLETED,
                    percent = 100,
                    elapsedMs = System.currentTimeMillis() - startTime,
                    estimatedRemainingMs = 0L,
                    skippedCount = skippedCount,
                    lastCompletedRecord = completedRecords.lastOrNull(),
                    batchRecords = completedRecords
                )
                val summaryMsg = if (completedRecords.isEmpty() && skippedCount > 0) {
                    "Skipped $skippedCount already-optimized video(s)"
                } else {
                    "Saved ${CompressionEstimator.formatBytes(totalSaved)} across ${completedRecords.size} item(s)"
                }
                showCompletionNotification(summaryMsg)
            } catch (_: CompressionCancelledException) {
                _progressFlow.value = _progressFlow.value.copy(
                    state = CompressionJobState.CANCELLED,
                    errorMessage = "Compression cancelled",
                    skippedCount = skippedCount,
                    batchRecords = completedRecords
                )
                stopForegroundAndSelf()
            } catch (t: Throwable) {
                _progressFlow.value = _progressFlow.value.copy(
                    state = CompressionJobState.FAILED,
                    errorMessage = t.localizedMessage ?: "Failed to compress video",
                    skippedCount = skippedCount,
                    batchRecords = completedRecords
                )
                showCompletionNotification("Compression failed: ${t.localizedMessage ?: "Unknown error"}")
            } finally {
                if (_progressFlow.value.state != CompressionJobState.RUNNING) {
                    ServiceCompat.stopForeground(this@VideoCompressionService, ServiceCompat.STOP_FOREGROUND_DETACH)
                    stopSelf()
                }
            }
        }
    }

    fun cancelCompression() {
        engine.cancel()
        activeJob?.cancel()
        _progressFlow.value = _progressFlow.value.copy(
            state = CompressionJobState.CANCELLED,
            errorMessage = "Compression cancelled"
        )
        stopForegroundAndSelf()
    }

    private fun stopForegroundAndSelf() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildProgressNotification(
        title: String,
        percent: Int,
        itemNum: Int,
        total: Int
    ): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val cancelIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, VideoCompressionService::class.java).apply { action = ACTION_CANCEL },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText("Item $itemNum of $total • $percent%")
            .setProgress(100, percent, percent == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", cancelIntent)
            .build()
    }

    private fun updateNotification(title: String, percent: Int) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val state = _progressFlow.value
        nm.notify(
            NOTIFICATION_ID,
            buildProgressNotification(title, percent, state.currentIndex + 1, state.totalCount.coerceAtLeast(1))
        )
    }

    private fun showCompletionNotification(message: String) {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("VideoShrink Pro")
            .setContentText(message)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent)
            .build()
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID + 1, notification)
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}
