package com.videoshrink.pro

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.videoshrink.pro.model.CompressionJobState
import com.videoshrink.pro.model.CompressionRecord
import com.videoshrink.pro.ui.components.CompressionProgressDialog
import com.videoshrink.pro.ui.components.PhotoCompareModal
import com.videoshrink.pro.ui.components.VideoPlayerModal
import com.videoshrink.pro.ui.screens.CompressStudioScreen
import com.videoshrink.pro.ui.screens.HistoryScreen
import com.videoshrink.pro.ui.screens.LargeVideosScreen
import com.videoshrink.pro.ui.screens.PhotoStudioScreen
import com.videoshrink.pro.ui.theme.SlateBg
import com.videoshrink.pro.ui.theme.SlateSurface
import com.videoshrink.pro.ui.theme.TealContainer
import com.videoshrink.pro.ui.theme.TealLight
import com.videoshrink.pro.ui.theme.TextMuted
import com.videoshrink.pro.ui.theme.VideoShrinkTheme
import com.videoshrink.pro.viewmodel.AppTab
import com.videoshrink.pro.viewmodel.MainViewModel
import com.videoshrink.pro.viewmodel.ScannerMediaType
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            VideoShrinkTheme {
                val uiState by viewModel.uiState.collectAsState()
                val videoProgress by viewModel.compressionProgress.collectAsState()
                val photoProgress by viewModel.photoProgress.collectAsState()
                val history by viewModel.historyRecords.collectAsState()
                val snackbarHostState = remember { SnackbarHostState() }
                val uiScope = rememberCoroutineScope()

                val alreadyCompressedUris = remember(history) {
                    history.mapNotNull { it.originalUri.takeIf(String::isNotBlank) }.toSet()
                }

                val videoPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenMultipleDocuments()
                ) { uris ->
                    if (uris.isNotEmpty()) {
                        uris.forEach { uri ->
                            runCatching {
                                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                        }
                        viewModel.addVideoUris(uris, switchToStudio = true)
                    }
                }

                val photoPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenMultipleDocuments()
                ) { uris ->
                    if (uris.isNotEmpty()) {
                        uris.forEach { uri ->
                            runCatching {
                                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                        }
                        viewModel.addPhotoUris(uris, switchToPhotosTab = true)
                    }
                }

                val mediaPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) { results ->
                    val videoPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Manifest.permission.READ_MEDIA_VIDEO
                    } else {
                        Manifest.permission.READ_EXTERNAL_STORAGE
                    }
                    val photoPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Manifest.permission.READ_MEDIA_IMAGES
                    } else {
                        Manifest.permission.READ_EXTERNAL_STORAGE
                    }
                    viewModel.updateMediaPermission(
                        videoGranted = results[videoPerm] == true || ContextCompat.checkSelfPermission(this@MainActivity, videoPerm) == PackageManager.PERMISSION_GRANTED,
                        photoGranted = results[photoPerm] == true || ContextCompat.checkSelfPermission(this@MainActivity, photoPerm) == PackageManager.PERMISSION_GRANTED
                    )
                }

                val replaceVideoWriteLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartIntentSenderForResult()
                ) { result ->
                    if (result.resultCode == Activity.RESULT_OK) {
                        viewModel.startCompression()
                    } else {
                        uiScope.launch {
                            snackbarHostState.showSnackbar("Write permission needed to replace original. Switch to 'Same Folder' to save a copy.")
                        }
                    }
                }

                val replacePhotoWriteLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartIntentSenderForResult()
                ) { result ->
                    if (result.resultCode == Activity.RESULT_OK) {
                        viewModel.startPhotoCompression()
                    } else {
                        uiScope.launch {
                            snackbarHostState.showSnackbar("Write permission needed to replace original photo.")
                        }
                    }
                }

                val launchVideoCompressionFlow: () -> Unit = {
                    val replaceSender = viewModel.getReplaceWriteRequestSenderIfNeeded()
                    if (replaceSender != null) {
                        replaceVideoWriteLauncher.launch(IntentSenderRequest.Builder(replaceSender).build())
                    } else {
                        viewModel.startCompression()
                    }
                }

                val launchPhotoCompressionFlow: () -> Unit = {
                    val replaceSender = viewModel.getReplacePhotoWriteRequestSenderIfNeeded()
                    if (replaceSender != null) {
                        replacePhotoWriteLauncher.launch(IntentSenderRequest.Builder(replaceSender).build())
                    } else {
                        viewModel.startPhotoCompression()
                    }
                }

                val notificationPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { _ ->
                    launchVideoCompressionFlow()
                }

                val deleteConfirmLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartIntentSenderForResult()
                ) { result ->
                    if (result.resultCode == Activity.RESULT_OK) {
                        viewModel.onOriginalDeletedConfirmed()
                    }
                }

                LaunchedEffect(Unit) {
                    val videoPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Manifest.permission.READ_MEDIA_VIDEO
                    } else {
                        Manifest.permission.READ_EXTERNAL_STORAGE
                    }
                    val photoPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Manifest.permission.READ_MEDIA_IMAGES
                    } else {
                        Manifest.permission.READ_EXTERNAL_STORAGE
                    }
                    viewModel.updateMediaPermission(
                        videoGranted = ContextCompat.checkSelfPermission(this@MainActivity, videoPerm) == PackageManager.PERMISSION_GRANTED,
                        photoGranted = ContextCompat.checkSelfPermission(this@MainActivity, photoPerm) == PackageManager.PERMISSION_GRANTED
                    )
                }

                LaunchedEffect(uiState.statusMessage) {
                    val msg = uiState.statusMessage
                    if (msg != null) {
                        snackbarHostState.showSnackbar(msg)
                        viewModel.clearStatusMessage()
                    }
                }

                val startVideoWithNotificationCheck = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        launchVideoCompressionFlow()
                    }
                }

                val requestMediaAccess = {
                    val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        arrayOf(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_IMAGES)
                    } else {
                        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
                    }
                    mediaPermissionLauncher.launch(perms)
                }

                val triggerDeleteOriginals: (List<String>) -> Unit = { uris ->
                    viewModel.requestDeleteOriginalMedia(uris) { sender ->
                        deleteConfirmLauncher.launch(IntentSenderRequest.Builder(sender).build())
                    }
                }

                val shareRecord: (CompressionRecord) -> Unit = { record ->
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = when {
                            record.isPhoto -> "image/*"
                            record.isAudioOnly -> "audio/mp4"
                            else -> "video/mp4"
                        }
                        putExtra(Intent.EXTRA_STREAM, Uri.parse(record.outputUri))
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(Intent.createChooser(shareIntent, "Share Compressed File"))
                }

                val (_, videoEstimate) = remember(uiState.selectedVideos, uiState.config) {
                    viewModel.computeTotalEstimate()
                }
                val totalOriginalVideoBytes = remember(uiState.selectedVideos) {
                    uiState.selectedVideos.sumOf { it.sizeBytes }
                }

                val (_, photoEstimate) = remember(uiState.selectedPhotos, uiState.photoConfig) {
                    viewModel.computeTotalPhotoEstimate()
                }
                val totalOriginalPhotoBytes = remember(uiState.selectedPhotos) {
                    uiState.selectedPhotos.sumOf { it.sizeBytes }
                }

                Scaffold(
                    containerColor = SlateBg,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(containerColor = SlateSurface),
                            title = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Compress, contentDescription = null, tint = TealLight)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = "VideoShrink Pro",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Video & Photo Compressor • Storage Saver",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextMuted
                                        )
                                    }
                                }
                            }
                        )
                    },
                    bottomBar = {
                        NavigationBar(containerColor = SlateSurface) {
                            AppTab.entries.forEach { tab ->
                                val icon = when (tab) {
                                    AppTab.COMPRESS -> Icons.Rounded.Compress
                                    AppTab.PHOTOS -> Icons.Rounded.Image
                                    AppTab.SCANNER -> Icons.Rounded.SdStorage
                                    AppTab.HISTORY -> Icons.Rounded.History
                                }
                                NavigationBarItem(
                                    selected = uiState.activeTab == tab,
                                    onClick = { viewModel.setActiveTab(tab) },
                                    icon = { Icon(icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = TealLight,
                                        selectedTextColor = TealLight,
                                        indicatorColor = TealContainer
                                    )
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        when (uiState.activeTab) {
                            AppTab.COMPRESS -> {
                                CompressStudioScreen(
                                    selectedVideos = uiState.selectedVideos,
                                    thumbnails = uiState.thumbnails,
                                    isLoadingMetadata = uiState.isLoadingMetadata,
                                    isRunningSample = uiState.isRunningSample,
                                    config = uiState.config,
                                    totalOriginalBytes = totalOriginalVideoBytes,
                                    estimate = videoEstimate,
                                    onPickVideos = { videoPickerLauncher.launch(arrayOf("video/*")) },
                                    onGoToScanner = {
                                        viewModel.setScannerMediaType(ScannerMediaType.VIDEOS)
                                        viewModel.setActiveTab(AppTab.SCANNER)
                                    },
                                    onRemoveVideo = viewModel::removeSelectedVideo,
                                    onMoveVideo = viewModel::moveSelectedVideo,
                                    onSetPerItemPreset = viewModel::setPerItemPresetOverride,
                                    onClearVideos = viewModel::clearSelectedVideos,
                                    onSelectStudioMode = viewModel::selectStudioMode,
                                    onSelectPreset = viewModel::selectPreset,
                                    onUpdateTargetMb = viewModel::updateTargetSizeMb,
                                    onSelectResolution = viewModel::updateResolution,
                                    onChangeBitrate = viewModel::updateVideoBitrate,
                                    onSelectCodec = viewModel::updateCodec,
                                    onSelectFps = viewModel::updateFpsCap,
                                    onSelectAspectRatio = viewModel::updateAspectRatio,
                                    onSelectSpeed = viewModel::updateSpeed,
                                    onSelectOutputMode = viewModel::updateOutputMode,
                                    onToggleMute = viewModel::toggleRemoveAudio,
                                    onToggleSkipOptimized = viewModel::toggleSkipAlreadyOptimized,
                                    onTogglePreserveDate = viewModel::togglePreserveOriginalDate,
                                    onToggleStripGps = viewModel::toggleStripGpsMetadata,
                                    onChangeTrim = viewModel::updateTrimRange,
                                    onRunSampleTest = viewModel::runThreeSecondSampleTest,
                                    onStartCompression = startVideoWithNotificationCheck
                                )
                            }

                            AppTab.PHOTOS -> {
                                PhotoStudioScreen(
                                    selectedPhotos = uiState.selectedPhotos,
                                    thumbnails = uiState.thumbnails,
                                    isLoadingMetadata = uiState.isLoadingPhotoMetadata,
                                    config = uiState.photoConfig,
                                    totalOriginalBytes = totalOriginalPhotoBytes,
                                    estimate = photoEstimate,
                                    onPickPhotos = { photoPickerLauncher.launch(arrayOf("image/*")) },
                                    onGoToPhotoScanner = {
                                        viewModel.setScannerMediaType(ScannerMediaType.PHOTOS)
                                        viewModel.setActiveTab(AppTab.SCANNER)
                                    },
                                    onRemovePhoto = viewModel::removeSelectedPhoto,
                                    onClearPhotos = viewModel::clearSelectedPhotos,
                                    onSelectPreset = viewModel::selectPhotoPreset,
                                    onChangeQuality = viewModel::updatePhotoQuality,
                                    onSelectMaxDimension = viewModel::updatePhotoMaxDimension,
                                    onSelectFormat = viewModel::updatePhotoFormat,
                                    onUpdateTargetKb = viewModel::updatePhotoTargetKb,
                                    onSelectOutputMode = viewModel::updatePhotoOutputMode,
                                    onTogglePreserveExif = viewModel::togglePhotoPreserveExif,
                                    onToggleStripGps = viewModel::togglePhotoStripGps,
                                    onStartCompression = launchPhotoCompressionFlow
                                )
                            }

                            AppTab.SCANNER -> {
                                LargeVideosScreen(
                                    scannerMediaType = uiState.scannerMediaType,
                                    hasVideoPermission = uiState.hasMediaPermission,
                                    hasPhotoPermission = uiState.hasPhotoPermission,
                                    isScanning = uiState.isScanningDevice,
                                    deviceVideos = uiState.deviceVideos,
                                    totalDeviceVideoBytes = uiState.totalDeviceVideoBytes,
                                    devicePhotos = uiState.devicePhotos,
                                    totalDevicePhotoBytes = uiState.totalDevicePhotoBytes,
                                    storageStats = uiState.storageStats,
                                    folderFilter = uiState.scannerFolderFilter,
                                    ageFilter = uiState.scannerAgeFilter,
                                    searchQuery = uiState.scannerSearchQuery,
                                    alreadyCompressedUris = alreadyCompressedUris,
                                    largeAlertEnabled = uiState.largeAlertEnabled,
                                    largeAlertThresholdMb = uiState.largeAlertThresholdMb,
                                    thumbnails = uiState.thumbnails,
                                    onSelectScannerMediaType = viewModel::setScannerMediaType,
                                    onRequestPermission = requestMediaAccess,
                                    onRefreshScan = {
                                        if (uiState.scannerMediaType == ScannerMediaType.VIDEOS) {
                                            viewModel.scanDeviceVideos()
                                        } else {
                                            viewModel.scanDevicePhotos()
                                        }
                                    },
                                    onSelectFolderFilter = viewModel::setScannerFolderFilter,
                                    onSelectAgeFilter = viewModel::setScannerAgeFilter,
                                    onSearchQueryChange = viewModel::setScannerSearchQuery,
                                    onConfigureAlert = viewModel::configureLargeVideoAlert,
                                    onCompressSingleVideo = viewModel::selectSingleVideo,
                                    onBatchCompressVideos = { list ->
                                        viewModel.clearSelectedVideos()
                                        viewModel.addVideoUris(list.map { Uri.parse(it.uriString) }, switchToStudio = true)
                                    },
                                    onCompressSinglePhoto = viewModel::selectSinglePhoto,
                                    onBatchCompressPhotos = { list ->
                                        viewModel.clearSelectedPhotos()
                                        viewModel.addPhotoUris(list.map { Uri.parse(it.uriString) }, switchToPhotosTab = true)
                                    }
                                )
                            }

                            AppTab.HISTORY -> {
                                HistoryScreen(
                                    records = history,
                                    onPlayRecord = { viewModel.openPreview(it) },
                                    onShareRecord = shareRecord,
                                    onDeleteOriginals = triggerDeleteOriginals,
                                    onRemoveRecord = viewModel::deleteHistoryRecord,
                                    onClearAll = viewModel::clearHistory
                                )
                            }
                        }
                    }

                    CompressionProgressDialog(
                        progress = videoProgress,
                        onCancel = viewModel::cancelCompression,
                        onDismiss = viewModel::dismissCompressionResult,
                        onPlayRecord = { rec ->
                            viewModel.dismissCompressionResult()
                            viewModel.openPreview(rec)
                        },
                        onShareRecord = shareRecord,
                        onDeleteOriginals = triggerDeleteOriginals
                    )

                    if (photoProgress.state != CompressionJobState.IDLE) {
                        CompressionProgressDialog(
                            progress = photoProgress,
                            onCancel = viewModel::cancelPhotoCompression,
                            onDismiss = viewModel::dismissPhotoResult,
                            onPlayRecord = { rec ->
                                viewModel.dismissPhotoResult()
                                viewModel.openPreview(rec)
                            },
                            onShareRecord = shareRecord,
                            onDeleteOriginals = triggerDeleteOriginals
                        )
                    }

                    uiState.previewRecord?.let { rec ->
                        if (rec.isPhoto) {
                            PhotoCompareModal(
                                record = rec,
                                onDismiss = { viewModel.openPreview(null) }
                            )
                        } else {
                            VideoPlayerModal(
                                record = rec,
                                onDismiss = { viewModel.openPreview(null) }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val mime = intent.type ?: ""
        val isImage = mime.startsWith("image/")

        when (intent.action) {
            Intent.ACTION_SEND -> {
                val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (uri != null) {
                    if (isImage) viewModel.addPhotoUris(listOf(uri), switchToPhotosTab = true)
                    else viewModel.addVideoUris(listOf(uri), switchToStudio = true)
                }
            }

            Intent.ACTION_SEND_MULTIPLE -> {
                val uris = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                if (!uris.isNullOrEmpty()) {
                    if (isImage) viewModel.addPhotoUris(uris, switchToPhotosTab = true)
                    else viewModel.addVideoUris(uris, switchToStudio = true)
                }
            }
        }
    }
}
