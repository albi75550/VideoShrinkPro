package com.videoshrink.pro.viewmodel

import android.app.Application
import android.app.RecoverableSecurityException
import android.content.ComponentName
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.ServiceConnection
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.videoshrink.pro.data.CompressionHistoryRepository
import com.videoshrink.pro.data.DevicePhotoScanner
import com.videoshrink.pro.data.DeviceStorageStats
import com.videoshrink.pro.data.DeviceVideoScanner
import com.videoshrink.pro.engine.PhotoCompressorEngine
import com.videoshrink.pro.engine.VideoCompressorEngine
import com.videoshrink.pro.model.AspectRatioOption
import com.videoshrink.pro.model.CompressionConfig
import com.videoshrink.pro.model.CompressionEstimator
import com.videoshrink.pro.model.CompressionJobState
import com.videoshrink.pro.model.CompressionPreset
import com.videoshrink.pro.model.CompressionProgress
import com.videoshrink.pro.model.CompressionRecord
import com.videoshrink.pro.model.EstimateResult
import com.videoshrink.pro.model.FpsCap
import com.videoshrink.pro.model.OutputLocationMode
import com.videoshrink.pro.model.PhotoCompressionConfig
import com.videoshrink.pro.model.PhotoEstimateResult
import com.videoshrink.pro.model.PhotoEstimator
import com.videoshrink.pro.model.PhotoFormatOption
import com.videoshrink.pro.model.PhotoMaxDimension
import com.videoshrink.pro.model.PhotoMetadata
import com.videoshrink.pro.model.PhotoPreset
import com.videoshrink.pro.model.ResolutionCap
import com.videoshrink.pro.model.SpeedOption
import com.videoshrink.pro.model.StudioMode
import com.videoshrink.pro.model.VideoCodecOption
import com.videoshrink.pro.model.VideoMetadata
import com.videoshrink.pro.service.VideoCompressionService
import com.videoshrink.pro.util.GalleryStorageHelper
import com.videoshrink.pro.util.PhotoMetadataExtractor
import com.videoshrink.pro.util.PhotoStorageHelper
import com.videoshrink.pro.util.VideoMetadataExtractor
import com.videoshrink.pro.worker.LargeVideoAlertWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class AppTab(val label: String) {
    COMPRESS("Videos"),
    PHOTOS("Photos"),
    SCANNER("Scanner"),
    HISTORY("Saved")
}

enum class ScannerMediaType(val label: String) {
    VIDEOS("Videos"),
    PHOTOS("Photos")
}

enum class VideoAgeFilter(val label: String, val minAgeDays: Int) {
    ANY("All Ages", 0),
    DAYS_30("> 30 Days", 30),
    DAYS_90("> 90 Days", 90)
}

data class MainUiState(
    val activeTab: AppTab = AppTab.COMPRESS,
    val selectedVideos: List<VideoMetadata> = emptyList(),
    val selectedPhotos: List<PhotoMetadata> = emptyList(),
    val thumbnails: Map<String, Bitmap> = emptyMap(),
    val isLoadingMetadata: Boolean = false,
    val isLoadingPhotoMetadata: Boolean = false,
    val isRunningSample: Boolean = false,
    val config: CompressionConfig = CompressionConfig.fromPreset(CompressionPreset.MEDIUM),
    val photoConfig: PhotoCompressionConfig = PhotoCompressionConfig.fromPreset(PhotoPreset.MEDIUM),
    val scannerMediaType: ScannerMediaType = ScannerMediaType.VIDEOS,
    val deviceVideos: List<VideoMetadata> = emptyList(),
    val totalDeviceVideoBytes: Long = 0L,
    val devicePhotos: List<PhotoMetadata> = emptyList(),
    val totalDevicePhotoBytes: Long = 0L,
    val storageStats: DeviceStorageStats = DeviceVideoScanner.queryDeviceStorageStats(),
    val scannerFolderFilter: String = "All",
    val scannerAgeFilter: VideoAgeFilter = VideoAgeFilter.ANY,
    val scannerSearchQuery: String = "",
    val isScanningDevice: Boolean = false,
    val hasMediaPermission: Boolean = false,
    val hasPhotoPermission: Boolean = false,
    val previewRecord: CompressionRecord? = null,
    val largeAlertEnabled: Boolean = false,
    val largeAlertThresholdMb: Int = 200,
    val statusMessage: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val historyRepo = CompressionHistoryRepository(application)
    private val sampleEngine = VideoCompressorEngine(application)
    private val photoEngine = PhotoCompressorEngine(application)

    private val _uiState = MutableStateFlow(
        MainUiState(
            largeAlertEnabled = LargeVideoAlertWorker.isAlertEnabled(application),
            largeAlertThresholdMb = LargeVideoAlertWorker.getThresholdMb(application)
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    val compressionProgress: StateFlow<CompressionProgress> = VideoCompressionService.progressFlow
    private val _photoProgress = MutableStateFlow(CompressionProgress())
    val photoProgress: StateFlow<CompressionProgress> = _photoProgress.asStateFlow()
    private var photoJob: Job? = null

    val historyRecords: StateFlow<List<CompressionRecord>> = CompressionHistoryRepository.recordsFlow

    private var boundService: VideoCompressionService? = null
    private var isBound = false
    private var pendingStartVideos: List<VideoMetadata>? = null
    private var pendingStartConfig: CompressionConfig? = null

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as? VideoCompressionService.LocalBinder ?: return
            boundService = binder.getService()
            isBound = true
            val pendingVids = pendingStartVideos
            val pendingCfg = pendingStartConfig
            if (pendingVids != null && pendingCfg != null) {
                pendingStartVideos = null
                pendingStartConfig = null
                boundService?.startBatchCompression(pendingVids, pendingCfg)
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            boundService = null
            isBound = false
        }
    }

    fun setActiveTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun updateMediaPermission(videoGranted: Boolean, photoGranted: Boolean) {
        _uiState.update {
            it.copy(
                hasMediaPermission = videoGranted,
                hasPhotoPermission = photoGranted
            )
        }
        if (videoGranted && _uiState.value.deviceVideos.isEmpty()) {
            scanDeviceVideos()
        }
        if (photoGranted && _uiState.value.devicePhotos.isEmpty()) {
            scanDevicePhotos()
        }
    }

    fun setScannerMediaType(type: ScannerMediaType) {
        _uiState.update { it.copy(scannerMediaType = type, scannerFolderFilter = "All") }
        if (type == ScannerMediaType.PHOTOS && _uiState.value.hasPhotoPermission && _uiState.value.devicePhotos.isEmpty()) {
            scanDevicePhotos()
        }
    }

    fun scanDeviceVideos() {
        viewModelScope.launch {
            _uiState.update { it.copy(isScanningDevice = true) }
            val result = DeviceVideoScanner.scanLargeVideos(getApplication())
            _uiState.update {
                it.copy(
                    deviceVideos = result.videos,
                    totalDeviceVideoBytes = result.totalVideoBytes,
                    storageStats = result.storageStats,
                    isScanningDevice = false
                )
            }
            result.videos.take(15).forEach { loadThumbnailIfNeeded(it.uriString) }
        }
    }

    fun scanDevicePhotos() {
        viewModelScope.launch {
            _uiState.update { it.copy(isScanningDevice = true) }
            val result = DevicePhotoScanner.scanLargePhotos(getApplication())
            _uiState.update {
                it.copy(
                    devicePhotos = result.photos,
                    totalDevicePhotoBytes = result.totalPhotoBytes,
                    storageStats = DeviceVideoScanner.queryDeviceStorageStats(),
                    isScanningDevice = false
                )
            }
            result.photos.take(15).forEach { loadPhotoThumbnailIfNeeded(it.uriString) }
        }
    }

    fun setScannerFolderFilter(folder: String) {
        _uiState.update { it.copy(scannerFolderFilter = folder) }
    }

    fun setScannerAgeFilter(age: VideoAgeFilter) {
        _uiState.update { it.copy(scannerAgeFilter = age) }
    }

    fun setScannerSearchQuery(query: String) {
        _uiState.update { it.copy(scannerSearchQuery = query) }
    }

    fun configureLargeVideoAlert(enabled: Boolean, thresholdMb: Int) {
        LargeVideoAlertWorker.configureSchedule(getApplication(), enabled, thresholdMb)
        _uiState.update {
            it.copy(
                largeAlertEnabled = enabled,
                largeAlertThresholdMb = thresholdMb,
                statusMessage = if (enabled) {
                    "Daily check enabled for videos ≥ $thresholdMb MB"
                } else {
                    "Large video alerts turned off"
                }
            )
        }
    }

    // --- Video Selection & Config ---

    fun addVideoUris(uris: List<Uri>, switchToStudio: Boolean = true) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingMetadata = true,
                    activeTab = if (switchToStudio) AppTab.COMPRESS else it.activeTab
                )
            }
            val extracted = mutableListOf<VideoMetadata>()
            for (uri in uris) {
                val meta = VideoMetadataExtractor.extract(getApplication(), uri)
                if (meta != null) extracted.add(meta)
            }
            if (extracted.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isLoadingMetadata = false,
                        statusMessage = "Could not read video metadata for selected file."
                    )
                }
                return@launch
            }
            _uiState.update { state ->
                val existingUris = state.selectedVideos.map { it.uriString }.toSet()
                val merged = state.selectedVideos + extracted.filter { it.uriString !in existingUris }
                state.copy(
                    selectedVideos = merged,
                    isLoadingMetadata = false,
                    config = state.config.copy(trimStartMs = 0L, trimEndMs = null)
                )
            }
            extracted.forEach { loadThumbnailIfNeeded(it.uriString) }
        }
    }

    fun selectSingleVideo(metadata: VideoMetadata) {
        _uiState.update {
            it.copy(
                activeTab = AppTab.COMPRESS,
                selectedVideos = listOf(metadata),
                config = it.config.copy(trimStartMs = 0L, trimEndMs = null)
            )
        }
        loadThumbnailIfNeeded(metadata.uriString)
    }

    fun removeSelectedVideo(uriString: String) {
        _uiState.update { state ->
            state.copy(
                selectedVideos = state.selectedVideos.filterNot { it.uriString == uriString },
                config = state.config.copy(trimStartMs = 0L, trimEndMs = null)
            )
        }
    }

    fun moveSelectedVideo(index: Int, delta: Int) {
        _uiState.update { state ->
            val list = state.selectedVideos.toMutableList()
            val target = index + delta
            if (index !in list.indices || target !in list.indices) return@update state
            val item = list.removeAt(index)
            list.add(target, item)
            state.copy(selectedVideos = list)
        }
    }

    fun setPerItemPresetOverride(uriString: String, preset: CompressionPreset?) {
        _uiState.update { state ->
            state.copy(
                selectedVideos = state.selectedVideos.map { video ->
                    if (video.uriString == uriString) video.copy(perItemPresetOverride = preset)
                    else video
                }
            )
        }
    }

    fun clearSelectedVideos() {
        _uiState.update {
            it.copy(
                selectedVideos = emptyList(),
                config = it.config.copy(trimStartMs = 0L, trimEndMs = null)
            )
        }
    }

    private fun loadThumbnailIfNeeded(uriString: String) {
        if (_uiState.value.thumbnails.containsKey(uriString)) return
        viewModelScope.launch {
            val bmp = VideoMetadataExtractor.extractThumbnail(getApplication(), Uri.parse(uriString))
            if (bmp != null) {
                _uiState.update { state -> state.copy(thumbnails = state.thumbnails + (uriString to bmp)) }
            }
        }
    }

    private fun loadPhotoThumbnailIfNeeded(uriString: String) {
        if (_uiState.value.thumbnails.containsKey(uriString)) return
        viewModelScope.launch {
            val bmp = PhotoMetadataExtractor.loadThumbnail(getApplication(), Uri.parse(uriString))
            if (bmp != null) {
                _uiState.update { state -> state.copy(thumbnails = state.thumbnails + (uriString to bmp)) }
            }
        }
    }

    fun selectStudioMode(mode: StudioMode) {
        val defaultPreset = when (mode) {
            StudioMode.QUALITY -> CompressionPreset.MEDIUM
            StudioMode.TARGET_MB -> CompressionPreset.TARGET_SIZE
            StudioMode.SOCIAL -> CompressionPreset.WHATSAPP
            StudioMode.AUDIO_ONLY -> CompressionPreset.AUDIO_ONLY
        }
        selectPreset(defaultPreset)
    }

    fun selectPreset(preset: CompressionPreset) {
        _uiState.update { state ->
            val current = state.config
            val updated = if (preset == CompressionPreset.CUSTOM) {
                current.copy(
                    studioMode = StudioMode.QUALITY,
                    preset = CompressionPreset.CUSTOM,
                    audioOnly = false
                )
            } else {
                CompressionConfig.fromPreset(
                    preset = preset,
                    codec = current.codec,
                    outputMode = current.outputMode,
                    targetSizeMb = if (preset == CompressionPreset.TARGET_SIZE) current.targetSizeMb else (preset.maxTargetMb ?: current.targetSizeMb)
                ).copy(
                    removeAudio = if (preset.isAudioOnly) false else current.removeAudio,
                    skipAlreadyOptimized = current.skipAlreadyOptimized,
                    preserveOriginalDate = current.preserveOriginalDate,
                    stripGpsMetadata = current.stripGpsMetadata,
                    trimStartMs = current.trimStartMs,
                    trimEndMs = current.trimEndMs
                )
            }
            state.copy(config = updated)
        }
    }

    fun updateTargetSizeMb(mb: Float) {
        _uiState.update {
            it.copy(
                config = it.config.copy(
                    studioMode = StudioMode.TARGET_MB,
                    preset = CompressionPreset.TARGET_SIZE,
                    targetSizeMb = mb.coerceIn(1f, 500f),
                    audioOnly = false
                )
            )
        }
    }

    fun updateResolution(cap: ResolutionCap) {
        _uiState.update {
            it.copy(config = it.config.copy(preset = CompressionPreset.CUSTOM, resolutionCap = cap, audioOnly = false))
        }
    }

    fun updateVideoBitrate(bps: Int) {
        _uiState.update {
            it.copy(config = it.config.copy(preset = CompressionPreset.CUSTOM, videoBitrateBps = bps, audioOnly = false))
        }
    }

    fun updateCodec(codec: VideoCodecOption) {
        _uiState.update { it.copy(config = it.config.copy(codec = codec)) }
    }

    fun updateFpsCap(fpsCap: FpsCap) {
        _uiState.update {
            it.copy(config = it.config.copy(preset = CompressionPreset.CUSTOM, fpsCap = fpsCap, audioOnly = false))
        }
    }

    fun updateAspectRatio(aspect: AspectRatioOption) {
        _uiState.update { it.copy(config = it.config.copy(aspectRatio = aspect, audioOnly = false)) }
    }

    fun updateSpeed(speed: SpeedOption) {
        _uiState.update { it.copy(config = it.config.copy(speed = speed)) }
    }

    fun updateOutputMode(mode: OutputLocationMode) {
        _uiState.update { it.copy(config = it.config.copy(outputMode = mode)) }
    }

    fun toggleRemoveAudio(remove: Boolean) {
        _uiState.update { it.copy(config = it.config.copy(removeAudio = remove)) }
    }

    fun toggleSkipAlreadyOptimized(skip: Boolean) {
        _uiState.update { it.copy(config = it.config.copy(skipAlreadyOptimized = skip)) }
    }

    fun togglePreserveOriginalDate(preserve: Boolean) {
        _uiState.update { it.copy(config = it.config.copy(preserveOriginalDate = preserve)) }
    }

    fun toggleStripGpsMetadata(strip: Boolean) {
        _uiState.update { it.copy(config = it.config.copy(stripGpsMetadata = strip)) }
    }

    fun updateTrimRange(startMs: Long, endMs: Long?) {
        _uiState.update { it.copy(config = it.config.copy(trimStartMs = startMs, trimEndMs = endMs)) }
    }

    fun computeTotalEstimate(): Pair<Long, EstimateResult?> {
        val state = _uiState.value
        val videos = state.selectedVideos
        if (videos.isEmpty()) return 0L to null
        if (videos.size == 1) {
            val video = videos.first()
            val resolved = CompressionEstimator.resolveConfigForVideo(video, state.config)
            val est = CompressionEstimator.estimate(video, resolved)
            return video.sizeBytes to est
        }
        var totalOrig = 0L
        var totalEst = 0L
        var anyOptimized = false
        for (v in videos) {
            totalOrig += v.sizeBytes
            val resolved = CompressionEstimator.resolveConfigForVideo(v, state.config)
                .copy(trimStartMs = 0L, trimEndMs = null)
            val itemEst = CompressionEstimator.estimate(v, resolved)
            totalEst += itemEst.estimatedBytes
            if (itemEst.isAlreadyOptimized) anyOptimized = true
        }
        val savings = (totalOrig - totalEst).coerceAtLeast(0L)
        val pct = if (totalOrig > 0L) ((savings.toDouble() / totalOrig) * 100.0).toInt().coerceIn(0, 99) else 0
        return totalOrig to EstimateResult(
            effectiveVideoBitrateBps = state.config.videoBitrateBps,
            effectiveAudioBitrateBps = if (state.config.removeAudio) 0 else state.config.audioBitrateBps,
            effectiveResolutionCap = state.config.resolutionCap,
            estimatedBytes = totalEst,
            estimatedSavingsBytes = savings,
            estimatedSavingsPercent = pct,
            targetWidth = 0,
            targetHeight = 0,
            willDownscale = false,
            isAlreadyOptimized = anyOptimized,
            optimizationNote = if (anyOptimized) "Some videos in queue are already compact." else null,
            isAudioOnly = state.config.audioOnly
        )
    }

    fun runThreeSecondSampleTest() {
        val video = _uiState.value.selectedVideos.firstOrNull() ?: return
        if (_uiState.value.isRunningSample) return
        val baseConfig = CompressionEstimator.resolveConfigForVideo(video, _uiState.value.config)
        if (baseConfig.audioOnly) {
            _uiState.update { it.copy(statusMessage = "3s visual sample is for video modes.") }
            return
        }

        val startMs = if (video.durationMs > 8_000L) (video.durationMs * 0.25).toLong() else 0L
        val endMs = minOf(startMs + 3_000L, video.durationMs)
        val sampleConfig = baseConfig.copy(
            trimStartMs = startMs,
            trimEndMs = endMs,
            outputMode = OutputLocationMode.APP_PRIVATE
        )

        viewModelScope.launch {
            _uiState.update { it.copy(isRunningSample = true) }
            val ctx = getApplication<Application>()
            val sampleFile = GalleryStorageHelper.createTempWorkFile(ctx, "sample_preview_${System.currentTimeMillis()}.mp4")
            try {
                sampleEngine.compress(
                    video = video,
                    config = sampleConfig,
                    outputTempFile = sampleFile,
                    onProgress = {}
                )
                val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", sampleFile)
                val est = CompressionEstimator.estimate(video, baseConfig)
                val record = CompressionRecord(
                    id = "sample-${UUID.randomUUID()}",
                    originalName = video.displayName,
                    originalUri = video.uriString,
                    originalSizeBytes = video.sizeBytes,
                    outputUri = uri.toString(),
                    outputDisplayName = "3s Sample: ${video.displayName}",
                    compressedSizeBytes = sampleFile.length(),
                    presetTitle = "${baseConfig.preset.title} (3s Test)",
                    outputResolution = if (est.targetWidth > 0) "${est.targetWidth}×${est.targetHeight}" else video.resolutionLabel,
                    codecLabel = baseConfig.codec.label.substringBefore(" "),
                    durationMs = endMs - startMs,
                    createdAtMs = System.currentTimeMillis(),
                    savedToGallery = false
                )
                _uiState.update { it.copy(isRunningSample = false, previewRecord = record) }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isRunningSample = false,
                        statusMessage = "Sample preview failed: ${t.localizedMessage ?: "Unsupported setting"}"
                    )
                }
            }
        }
    }

    fun getReplaceWriteRequestSenderIfNeeded(): IntentSender? {
        val state = _uiState.value
        if (state.config.outputMode != OutputLocationMode.REPLACE_ORIGINAL || state.config.audioOnly) {
            return null
        }
        return buildWriteRequestSender(
            state.selectedVideos.map { it.mediaStoreUriString.ifBlank { it.uriString } },
            isImage = false
        )
    }

    fun startCompression() {
        val videos = _uiState.value.selectedVideos
        if (videos.isEmpty()) return
        val config = _uiState.value.config
        val ctx = getApplication<Application>()
        val intent = Intent(ctx, VideoCompressionService::class.java)
        ContextCompat.startForegroundService(ctx, intent)

        if (isBound && boundService != null) {
            boundService?.startBatchCompression(videos, config)
        } else {
            pendingStartVideos = videos
            pendingStartConfig = config
            ctx.bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
        }
    }

    fun cancelCompression() {
        boundService?.cancelCompression()
        val ctx = getApplication<Application>()
        val cancelIntent = Intent(ctx, VideoCompressionService::class.java).apply {
            action = VideoCompressionService.ACTION_CANCEL
        }
        ctx.startService(cancelIntent)
    }

    fun dismissCompressionResult() {
        VideoCompressionService.resetStateIfTerminal()
        if (_uiState.value.hasMediaPermission) scanDeviceVideos()
    }

    // --- Photo Selection, Config & Compression ---

    fun addPhotoUris(uris: List<Uri>, switchToPhotosTab: Boolean = true) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingPhotoMetadata = true,
                    activeTab = if (switchToPhotosTab) AppTab.PHOTOS else it.activeTab
                )
            }
            val extracted = mutableListOf<PhotoMetadata>()
            for (uri in uris) {
                val meta = PhotoMetadataExtractor.extract(getApplication(), uri)
                if (meta != null) extracted.add(meta)
            }
            if (extracted.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isLoadingPhotoMetadata = false,
                        statusMessage = "Could not read photo metadata for selected image."
                    )
                }
                return@launch
            }
            _uiState.update { state ->
                val existing = state.selectedPhotos.map { it.uriString }.toSet()
                state.copy(
                    selectedPhotos = state.selectedPhotos + extracted.filter { it.uriString !in existing },
                    isLoadingPhotoMetadata = false
                )
            }
            extracted.forEach { loadPhotoThumbnailIfNeeded(it.uriString) }
        }
    }

    fun selectSinglePhoto(metadata: PhotoMetadata) {
        _uiState.update {
            it.copy(
                activeTab = AppTab.PHOTOS,
                selectedPhotos = listOf(metadata)
            )
        }
        loadPhotoThumbnailIfNeeded(metadata.uriString)
    }

    fun removeSelectedPhoto(uriString: String) {
        _uiState.update { state ->
            state.copy(selectedPhotos = state.selectedPhotos.filterNot { it.uriString == uriString })
        }
    }

    fun clearSelectedPhotos() {
        _uiState.update { it.copy(selectedPhotos = emptyList()) }
    }

    fun selectPhotoPreset(preset: PhotoPreset) {
        _uiState.update { state ->
            val current = state.photoConfig
            val updated = if (preset == PhotoPreset.CUSTOM) {
                current.copy(preset = PhotoPreset.CUSTOM)
            } else {
                PhotoCompressionConfig.fromPreset(
                    preset = preset,
                    format = current.format,
                    outputMode = current.outputMode,
                    targetKb = current.targetKb
                ).copy(
                    preserveExifMetadata = current.preserveExifMetadata,
                    stripGpsMetadata = current.stripGpsMetadata
                )
            }
            state.copy(photoConfig = updated)
        }
    }

    fun updatePhotoQuality(quality: Int) {
        _uiState.update {
            it.copy(photoConfig = it.photoConfig.copy(preset = PhotoPreset.CUSTOM, quality = quality.coerceIn(10, 100)))
        }
    }

    fun updatePhotoMaxDimension(dim: PhotoMaxDimension) {
        _uiState.update {
            it.copy(photoConfig = it.photoConfig.copy(preset = PhotoPreset.CUSTOM, maxDimension = dim))
        }
    }

    fun updatePhotoFormat(format: PhotoFormatOption) {
        _uiState.update { it.copy(photoConfig = it.photoConfig.copy(format = format)) }
    }

    fun updatePhotoTargetKb(kb: Int) {
        _uiState.update {
            it.copy(photoConfig = it.photoConfig.copy(preset = PhotoPreset.TARGET_KB, targetKb = kb.coerceIn(20, 10_000)))
        }
    }

    fun updatePhotoOutputMode(mode: OutputLocationMode) {
        _uiState.update { it.copy(photoConfig = it.photoConfig.copy(outputMode = mode)) }
    }

    fun togglePhotoPreserveExif(preserve: Boolean) {
        _uiState.update { it.copy(photoConfig = it.photoConfig.copy(preserveExifMetadata = preserve)) }
    }

    fun togglePhotoStripGps(strip: Boolean) {
        _uiState.update { it.copy(photoConfig = it.photoConfig.copy(stripGpsMetadata = strip)) }
    }

    fun computeTotalPhotoEstimate(): Pair<Long, PhotoEstimateResult?> {
        val state = _uiState.value
        val photos = state.selectedPhotos
        if (photos.isEmpty()) return 0L to null
        if (photos.size == 1) {
            val photo = photos.first()
            return photo.sizeBytes to PhotoEstimator.estimate(photo, state.photoConfig)
        }
        var totalOrig = 0L
        var totalEst = 0L
        for (p in photos) {
            totalOrig += p.sizeBytes
            totalEst += PhotoEstimator.estimate(p, state.photoConfig).estimatedBytes
        }
        val savings = (totalOrig - totalEst).coerceAtLeast(0L)
        val pct = if (totalOrig > 0L) ((savings.toDouble() / totalOrig) * 100.0).toInt().coerceIn(0, 99) else 0
        return totalOrig to PhotoEstimateResult(
            targetWidth = 0,
            targetHeight = 0,
            estimatedBytes = totalEst,
            estimatedSavingsBytes = savings,
            estimatedSavingsPercent = pct,
            willDownscale = false
        )
    }

    fun getReplacePhotoWriteRequestSenderIfNeeded(): IntentSender? {
        val state = _uiState.value
        if (state.photoConfig.outputMode != OutputLocationMode.REPLACE_ORIGINAL) return null
        return buildWriteRequestSender(
            state.selectedPhotos.map { it.mediaStoreUriString.ifBlank { it.uriString } },
            isImage = true
        )
    }

    fun startPhotoCompression() {
        val photos = _uiState.value.selectedPhotos
        if (photos.isEmpty() || photoJob?.isActive == true) return
        val cfg = _uiState.value.photoConfig
        val ctx = getApplication<Application>()

        _photoProgress.value = CompressionProgress(
            state = CompressionJobState.RUNNING,
            currentIndex = 0,
            totalCount = photos.size,
            currentFileName = photos.first().displayName,
            percent = 0
        )

        photoJob = viewModelScope.launch {
            val startTime = System.currentTimeMillis()
            val records = mutableListOf<CompressionRecord>()
            try {
                for ((index, photo) in photos.withIndex()) {
                    _photoProgress.value = _photoProgress.value.copy(
                        state = CompressionJobState.RUNNING,
                        currentIndex = index,
                        totalCount = photos.size,
                        currentFileName = photo.displayName,
                        percent = ((index.toDouble() / photos.size) * 100).toInt().coerceIn(5, 95),
                        elapsedMs = System.currentTimeMillis() - startTime
                    )

                    val outName = PhotoStorageHelper.buildOutputFileName(
                        originalName = photo.displayName,
                        presetLabel = cfg.preset.name,
                        extension = cfg.format.extension
                    )
                    val tempFile = GalleryStorageHelper.createTempWorkFile(ctx, outName)
                    val outResult = photoEngine.compress(photo, cfg, tempFile)

                    val saved = PhotoStorageHelper.finalizePhotoOutput(
                        context = ctx,
                        tempFile = outResult.outputFile,
                        desiredName = outName,
                        originalPhoto = photo,
                        format = cfg.format,
                        outputMode = cfg.outputMode,
                        preserveMetadata = cfg.preserveExifMetadata
                    )

                    val record = CompressionRecord(
                        id = UUID.randomUUID().toString(),
                        originalName = photo.displayName,
                        originalUri = if (saved.replacedOriginal) "" else photo.mediaStoreUriString.ifBlank { photo.uriString },
                        originalSizeBytes = photo.sizeBytes,
                        outputUri = saved.uri.toString(),
                        outputDisplayName = saved.displayName,
                        compressedSizeBytes = saved.sizeBytes,
                        presetTitle = cfg.preset.title,
                        outputResolution = "${outResult.finalWidth}×${outResult.finalHeight}",
                        codecLabel = cfg.format.label.substringBefore(" "),
                        durationMs = 0L,
                        createdAtMs = System.currentTimeMillis(),
                        savedToGallery = saved.savedToGallery,
                        isAudioOnly = false,
                        outputFolderLabel = saved.folderLabel,
                        replacedOriginal = saved.replacedOriginal,
                        isPhoto = true,
                        replaceNote = saved.replaceNote
                    )
                    historyRepo.addRecord(record)
                    records.add(record)

                    _photoProgress.value = _photoProgress.value.copy(
                        percent = (((index + 1).toDouble() / photos.size) * 100).toInt(),
                        elapsedMs = System.currentTimeMillis() - startTime
                    )
                }

                _photoProgress.value = _photoProgress.value.copy(
                    state = CompressionJobState.COMPLETED,
                    percent = 100,
                    elapsedMs = System.currentTimeMillis() - startTime,
                    lastCompletedRecord = records.lastOrNull(),
                    batchRecords = records
                )
            } catch (_: CancellationException) {
                _photoProgress.value = _photoProgress.value.copy(
                    state = CompressionJobState.CANCELLED,
                    errorMessage = "Photo compression cancelled",
                    batchRecords = records
                )
            } catch (t: Throwable) {
                _photoProgress.value = _photoProgress.value.copy(
                    state = CompressionJobState.FAILED,
                    errorMessage = t.localizedMessage ?: "Failed to compress photo",
                    batchRecords = records
                )
            }
        }
    }

    fun cancelPhotoCompression() {
        photoJob?.cancel()
    }

    fun dismissPhotoResult() {
        _photoProgress.value = CompressionProgress()
        if (_uiState.value.hasPhotoPermission) scanDevicePhotos()
    }

    // --- Shared Helpers ---

    private fun buildWriteRequestSender(uriStrings: List<String>, isImage: Boolean): IntentSender? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val ctx = getApplication<Application>()
        val mediaUris = uriStrings
            .mapNotNull { raw ->
                val uri = Uri.parse(raw)
                com.videoshrink.pro.util.MediaStoreUriResolver.resolveMediaStoreUri(
                    context = ctx,
                    uri = uri,
                    isImage = isImage
                ) ?: uri
            }
            .filter { uri ->
                uri.scheme == ContentResolver.SCHEME_CONTENT &&
                    uri.authority == MediaStore.AUTHORITY
            }
            .distinct()
        if (mediaUris.isEmpty()) return null
        return runCatching {
            MediaStore.createWriteRequest(ctx.contentResolver, mediaUris).intentSender
        }.getOrNull()
    }

    fun openPreview(record: CompressionRecord?) {
        _uiState.update { it.copy(previewRecord = record) }
    }

    fun deleteHistoryRecord(id: String) {
        viewModelScope.launch { historyRepo.removeRecord(id) }
    }

    fun clearHistory() {
        viewModelScope.launch { historyRepo.clearAll() }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun requestDeleteOriginalMedia(
        uriStrings: List<String>,
        onNeedConfirmation: (IntentSender) -> Unit
    ) {
        val ctx = getApplication<Application>()
        val validUris = uriStrings
            .filter { it.isNotBlank() }
            .distinct()
            .map { raw ->
                val uri = Uri.parse(raw)
                com.videoshrink.pro.util.MediaStoreUriResolver.resolveMediaStoreUri(ctx, uri, isImage = false)
                    ?: com.videoshrink.pro.util.MediaStoreUriResolver.resolveMediaStoreUri(ctx, uri, isImage = true)
                    ?: uri
            }
        if (validUris.isEmpty()) return
        viewModelScope.launch {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                runCatching {
                    val pendingIntent = MediaStore.createDeleteRequest(ctx.contentResolver, validUris)
                    onNeedConfirmation(pendingIntent.intentSender)
                }.onFailure {
                    _uiState.update {
                        it.copy(statusMessage = "Delete original only works for device MediaStore items.")
                    }
                }
            } else {
                var recoverableSender: IntentSender? = null
                var deletedCount = 0
                withContext(Dispatchers.IO) {
                    for (uri in validUris) {
                        try {
                            if (ctx.contentResolver.delete(uri, null, null) > 0) deletedCount++
                        } catch (sec: SecurityException) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && sec is RecoverableSecurityException) {
                                recoverableSender = sec.userAction.actionIntent.intentSender
                                break
                            }
                        } catch (_: Exception) {
                        }
                    }
                }
                val sender = recoverableSender
                if (sender != null) {
                    onNeedConfirmation(sender)
                } else if (deletedCount > 0) {
                    _uiState.update { it.copy(statusMessage = "Deleted $deletedCount original file(s) to free storage.") }
                    if (_uiState.value.hasMediaPermission) scanDeviceVideos()
                    if (_uiState.value.hasPhotoPermission) scanDevicePhotos()
                } else {
                    _uiState.update {
                        it.copy(statusMessage = "Unable to delete directly; remove from Gallery.")
                    }
                }
            }
        }
    }

    fun onOriginalDeletedConfirmed() {
        _uiState.update { it.copy(statusMessage = "Original file(s) deleted — storage freed!") }
        if (_uiState.value.hasMediaPermission) scanDeviceVideos()
        if (_uiState.value.hasPhotoPermission) scanDevicePhotos()
    }

    override fun onCleared() {
        super.onCleared()
        if (isBound) {
            runCatching { getApplication<Application>().unbindService(serviceConnection) }
            isBound = false
        }
    }
}
