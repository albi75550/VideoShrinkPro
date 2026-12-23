package com.videoshrink.pro.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.videoshrink.pro.data.DeviceStorageStats
import com.videoshrink.pro.model.CompressionEstimator
import com.videoshrink.pro.model.PhotoMetadata
import com.videoshrink.pro.model.VideoMetadata
import com.videoshrink.pro.ui.theme.AmberWarn
import com.videoshrink.pro.ui.theme.SavingsGreen
import com.videoshrink.pro.ui.theme.SavingsGreenBg
import com.videoshrink.pro.ui.theme.SlateBorder
import com.videoshrink.pro.ui.theme.SlateCard
import com.videoshrink.pro.ui.theme.SlateSurface
import com.videoshrink.pro.ui.theme.TealContainer
import com.videoshrink.pro.ui.theme.TealLight
import com.videoshrink.pro.ui.theme.TextMuted
import com.videoshrink.pro.viewmodel.ScannerMediaType
import com.videoshrink.pro.viewmodel.VideoAgeFilter

@Composable
fun LargeVideosScreen(
    scannerMediaType: ScannerMediaType,
    hasVideoPermission: Boolean,
    hasPhotoPermission: Boolean,
    isScanning: Boolean,
    deviceVideos: List<VideoMetadata>,
    totalDeviceVideoBytes: Long,
    devicePhotos: List<PhotoMetadata>,
    totalDevicePhotoBytes: Long,
    storageStats: DeviceStorageStats,
    folderFilter: String,
    ageFilter: VideoAgeFilter,
    searchQuery: String,
    alreadyCompressedUris: Set<String>,
    largeAlertEnabled: Boolean,
    largeAlertThresholdMb: Int,
    thumbnails: Map<String, Bitmap>,
    onSelectScannerMediaType: (ScannerMediaType) -> Unit,
    onRequestPermission: () -> Unit,
    onRefreshScan: () -> Unit,
    onSelectFolderFilter: (String) -> Unit,
    onSelectAgeFilter: (VideoAgeFilter) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onConfigureAlert: (Boolean, Int) -> Unit,
    onCompressSingleVideo: (VideoMetadata) -> Unit,
    onBatchCompressVideos: (List<VideoMetadata>) -> Unit,
    onCompressSinglePhoto: (PhotoMetadata) -> Unit,
    onBatchCompressPhotos: (List<PhotoMetadata>) -> Unit
) {
    var selectedVideoUris by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedPhotoUris by remember { mutableStateOf<Set<String>>(emptySet()) }

    val hasActivePermission = if (scannerMediaType == ScannerMediaType.VIDEOS) hasVideoPermission else hasPhotoPermission

    val availableFolders = remember(scannerMediaType, deviceVideos, devicePhotos) {
        val rawBuckets = if (scannerMediaType == ScannerMediaType.VIDEOS) {
            deviceVideos.mapNotNull { it.bucketName.takeIf(String::isNotBlank) }
        } else {
            devicePhotos.mapNotNull { it.bucketName.takeIf(String::isNotBlank) }
        }
        val top = rawBuckets.groupingBy { it }.eachCount().entries
            .sortedByDescending { it.value }.take(6).map { it.key }
        listOf("All") + top
    }

    val nowSec = System.currentTimeMillis() / 1000L
    val minAgeSec = ageFilter.minAgeDays * 86_400L

    val filteredVideos = remember(deviceVideos, folderFilter, ageFilter, searchQuery) {
        deviceVideos.filter { video ->
            val folderMatch = folderFilter == "All" || video.bucketName.equals(folderFilter, ignoreCase = true)
            val ageMatch = minAgeSec == 0L || (video.dateAddedSec > 0L && (nowSec - video.dateAddedSec) >= minAgeSec)
            val queryMatch = searchQuery.isBlank() ||
                video.displayName.contains(searchQuery, ignoreCase = true) ||
                video.bucketName.contains(searchQuery, ignoreCase = true)
            folderMatch && ageMatch && queryMatch
        }
    }

    val filteredPhotos = remember(devicePhotos, folderFilter, ageFilter, searchQuery) {
        devicePhotos.filter { photo ->
            val folderMatch = folderFilter == "All" || photo.bucketName.equals(folderFilter, ignoreCase = true)
            val ageMatch = minAgeSec == 0L || (photo.dateAddedSec > 0L && (nowSec - photo.dateAddedSec) >= minAgeSec)
            val queryMatch = searchQuery.isBlank() ||
                photo.displayName.contains(searchQuery, ignoreCase = true) ||
                photo.bucketName.contains(searchQuery, ignoreCase = true)
            folderMatch && ageMatch && queryMatch
        }
    }

    val reclaimableEstimateBytes = remember(scannerMediaType, deviceVideos, devicePhotos) {
        if (scannerMediaType == ScannerMediaType.VIDEOS) {
            (deviceVideos.take(10).sumOf { it.sizeBytes } * 0.68).toLong()
        } else {
            (devicePhotos.take(20).sumOf { it.sizeBytes } * 0.75).toLong()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ScannerMediaType.entries.forEach { type ->
                FilterChip(
                    selected = scannerMediaType == type,
                    onClick = { onSelectScannerMediaType(type) },
                    label = { Text("Large ${type.label}", fontWeight = FontWeight.SemiBold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TealContainer,
                        selectedLabelColor = TealLight
                    )
                )
            }
        }

        if (!hasActivePermission) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = SlateSurface),
                    border = BorderStroke(1.dp, SlateBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.PermMedia, contentDescription = null, tint = TealLight, modifier = Modifier.size(48.dp))
                        Text(
                            text = if (scannerMediaType == ScannerMediaType.VIDEOS) "Scan Device Videos" else "Scan Device Photos",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Grant media access to scan Camera, WhatsApp, Screen Recordings & Downloads for oversized files.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                        Button(onClick = onRequestPermission, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                            Text("Allow Access")
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    StorageGaugeCard(
                        storageStats = storageStats,
                        mediaLabel = scannerMediaType.label,
                        totalMediaBytes = if (scannerMediaType == ScannerMediaType.VIDEOS) totalDeviceVideoBytes else totalDevicePhotoBytes,
                        reclaimableBytes = reclaimableEstimateBytes,
                        onRefresh = onRefreshScan
                    )
                }

                if (scannerMediaType == ScannerMediaType.VIDEOS) {
                    item {
                        LargeVideoWatchCard(
                            enabled = largeAlertEnabled,
                            thresholdMb = largeAlertThresholdMb,
                            onConfigure = onConfigureAlert
                        )
                    }
                }

                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text("Search filename or folder...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        availableFolders.forEach { folder ->
                            FilterChip(
                                selected = folderFilter == folder,
                                onClick = { onSelectFolderFilter(folder) },
                                label = { Text(folder) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = TealContainer,
                                    selectedLabelColor = TealLight
                                )
                            )
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VideoAgeFilter.entries.forEach { age ->
                            FilterChip(
                                selected = ageFilter == age,
                                onClick = { onSelectAgeFilter(age) },
                                label = { Text(age.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = TealContainer,
                                    selectedLabelColor = TealLight
                                )
                            )
                        }
                    }
                }

                if (isScanning) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                } else if (scannerMediaType == ScannerMediaType.VIDEOS) {
                    if (filteredVideos.isEmpty()) {
                        item {
                            Text("No videos match the current filters.", style = MaterialTheme.typography.bodyMedium, color = TextMuted, modifier = Modifier.padding(16.dp))
                        }
                    } else {
                        items(filteredVideos, key = { it.uriString }) { video ->
                            val checked = video.uriString in selectedVideoUris
                            val bmp = thumbnails[video.uriString]
                            val isHuge = video.sizeBytes >= 100L * 1024L * 1024L
                            val alreadyCompressed = video.uriString in alreadyCompressedUris

                            ScannerItemRow(
                                name = video.displayName,
                                sizeBytes = video.sizeBytes,
                                isHuge = isHuge,
                                subtitle = "${video.resolutionLabel} • ${CompressionEstimator.formatDuration(video.durationMs)}",
                                folder = video.bucketName,
                                alreadyCompressed = alreadyCompressed,
                                checked = checked,
                                thumbnail = bmp,
                                isPhoto = false,
                                onToggleCheck = { isChecked ->
                                    selectedVideoUris = if (isChecked) selectedVideoUris + video.uriString else selectedVideoUris - video.uriString
                                },
                                onCompressClick = { onCompressSingleVideo(video) }
                            )
                        }
                    }
                } else {
                    if (filteredPhotos.isEmpty()) {
                        item {
                            Text("No photos match the current filters.", style = MaterialTheme.typography.bodyMedium, color = TextMuted, modifier = Modifier.padding(16.dp))
                        }
                    } else {
                        items(filteredPhotos, key = { it.uriString }) { photo ->
                            val checked = photo.uriString in selectedPhotoUris
                            val bmp = thumbnails[photo.uriString]
                            val isHuge = photo.sizeBytes >= 5L * 1024L * 1024L
                            val alreadyCompressed = photo.uriString in alreadyCompressedUris

                            ScannerItemRow(
                                name = photo.displayName,
                                sizeBytes = photo.sizeBytes,
                                isHuge = isHuge,
                                subtitle = photo.resolutionLabel,
                                folder = photo.bucketName,
                                alreadyCompressed = alreadyCompressed,
                                checked = checked,
                                thumbnail = bmp,
                                isPhoto = true,
                                onToggleCheck = { isChecked ->
                                    selectedPhotoUris = if (isChecked) selectedPhotoUris + photo.uriString else selectedPhotoUris - photo.uriString
                                },
                                onCompressClick = { onCompressSinglePhoto(photo) }
                            )
                        }
                    }
                }
            }

            if (scannerMediaType == ScannerMediaType.VIDEOS && selectedVideoUris.isNotEmpty()) {
                val chosen = deviceVideos.filter { it.uriString in selectedVideoUris }
                SelectionActionBar(
                    count = chosen.size,
                    totalBytes = chosen.sumOf { it.sizeBytes },
                    label = "Load in Video Studio",
                    onClick = {
                        onBatchCompressVideos(chosen)
                        selectedVideoUris = emptySet()
                    }
                )
            } else if (scannerMediaType == ScannerMediaType.PHOTOS && selectedPhotoUris.isNotEmpty()) {
                val chosen = devicePhotos.filter { it.uriString in selectedPhotoUris }
                SelectionActionBar(
                    count = chosen.size,
                    totalBytes = chosen.sumOf { it.sizeBytes },
                    label = "Load in Photo Studio",
                    onClick = {
                        onBatchCompressPhotos(chosen)
                        selectedPhotoUris = emptySet()
                    }
                )
            }
        }
    }
}

@Composable
private fun ScannerItemRow(
    name: String,
    sizeBytes: Long,
    isHuge: Boolean,
    subtitle: String,
    folder: String,
    alreadyCompressed: Boolean,
    checked: Boolean,
    thumbnail: Bitmap?,
    isPhoto: Boolean,
    onToggleCheck: (Boolean) -> Unit,
    onCompressClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (checked) TealContainer.copy(alpha = 0.35f) else SlateSurface,
        border = BorderStroke(1.dp, if (checked) TealLight else SlateBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onToggleCheck(!checked) }
    ) {
        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = checked, onCheckedChange = onToggleCheck)
            Box(
                modifier = Modifier
                    .size(width = 64.dp, height = 50.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(SlateCard),
                contentAlignment = Alignment.Center
            ) {
                if (thumbnail != null) {
                    Image(
                        bitmap = thumbnail.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(if (isPhoto) Icons.Rounded.Image else Icons.Rounded.VideoFile, contentDescription = null, tint = TealLight)
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = CompressionEstimator.formatBytes(sizeBytes),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isHuge) AmberWarn else TealLight
                    )
                    Text(
                        text = " • $subtitle",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (folder.isNotBlank()) Text(folder, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    if (alreadyCompressed) {
                        Surface(shape = RoundedCornerShape(6.dp), color = SavingsGreenBg) {
                            Row(modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = SavingsGreen, modifier = Modifier.size(11.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("Compressed", style = MaterialTheme.typography.labelSmall, color = SavingsGreen)
                            }
                        }
                    }
                }
            }
            IconButton(onClick = onCompressClick) {
                Icon(Icons.Rounded.Compress, contentDescription = "Compress", tint = TealLight)
            }
        }
    }
}

@Composable
private fun SelectionActionBar(count: Int, totalBytes: Long, label: String, onClick: () -> Unit) {
    Surface(color = SlateSurface, border = BorderStroke(1.dp, SlateBorder)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("$count selected", style = MaterialTheme.typography.titleMedium)
                Text("Total ${CompressionEstimator.formatBytes(totalBytes)}", style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
            Button(onClick = onClick, shape = RoundedCornerShape(14.dp)) {
                Text(label, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun StorageGaugeCard(
    storageStats: DeviceStorageStats,
    mediaLabel: String,
    totalMediaBytes: Long,
    reclaimableBytes: Long,
    onRefresh: () -> Unit
) {
    val usedFraction = if (storageStats.totalBytes > 0L) {
        (storageStats.usedBytes.toDouble() / storageStats.totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
    } else 0f

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = TealContainer.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, TealLight.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.SdStorage, contentDescription = null, tint = TealLight, modifier = Modifier.size(28.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "${CompressionEstimator.formatBytes(totalMediaBytes)} in $mediaLabel",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (storageStats.totalBytes > 0L) {
                            Text(
                                text = "${CompressionEstimator.formatBytes(storageStats.freeBytes)} free of ${CompressionEstimator.formatBytes(storageStats.totalBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        }
                    }
                }
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Rescan", tint = TealLight)
                }
            }

            if (storageStats.totalBytes > 0L) {
                LinearProgressIndicator(
                    progress = { usedFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(6.dp)),
                    color = TealLight,
                    trackColor = SlateCard
                )
            }

            if (reclaimableBytes > 0L) {
                Text(
                    text = "Tip: Compressing largest $mediaLabel can reclaim ~${CompressionEstimator.formatBytes(reclaimableBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = SavingsGreen
                )
            }
        }
    }
}

@Composable
private fun LargeVideoWatchCard(
    enabled: Boolean,
    thresholdMb: Int,
    onConfigure: (Boolean, Int) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SlateSurface,
        border = BorderStroke(1.dp, SlateBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = TealLight, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text("Large Video Storage Alerts", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text("Daily check for videos ≥ $thresholdMb MB", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    }
                }
                Switch(checked = enabled, onCheckedChange = { onConfigure(it, thresholdMb) })
            }

            if (enabled) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(100, 200, 300, 500).forEach { mb ->
                        FilterChip(
                            selected = thresholdMb == mb,
                            onClick = { onConfigure(true, mb) },
                            label = { Text("≥ $mb MB") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TealContainer,
                                selectedLabelColor = TealLight
                            )
                        )
                    }
                }
            }
        }
    }
}
