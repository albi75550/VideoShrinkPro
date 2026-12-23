package com.videoshrink.pro.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.videoshrink.pro.model.AspectRatioOption
import com.videoshrink.pro.model.CompressionConfig
import com.videoshrink.pro.model.CompressionEstimator
import com.videoshrink.pro.model.CompressionPreset
import com.videoshrink.pro.model.EstimateResult
import com.videoshrink.pro.model.FpsCap
import com.videoshrink.pro.model.OutputLocationMode
import com.videoshrink.pro.model.ResolutionCap
import com.videoshrink.pro.model.SpeedOption
import com.videoshrink.pro.model.StudioMode
import com.videoshrink.pro.model.VideoCodecOption
import com.videoshrink.pro.model.VideoMetadata
import com.videoshrink.pro.ui.theme.AmberWarn
import com.videoshrink.pro.ui.theme.SavingsGreen
import com.videoshrink.pro.ui.theme.SavingsGreenBg
import com.videoshrink.pro.ui.theme.SkyAccent
import com.videoshrink.pro.ui.theme.SlateBorder
import com.videoshrink.pro.ui.theme.SlateCard
import com.videoshrink.pro.ui.theme.SlateSurface
import com.videoshrink.pro.ui.theme.TealContainer
import com.videoshrink.pro.ui.theme.TealLight
import com.videoshrink.pro.ui.theme.TextMuted
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@Composable
fun CompressStudioScreen(
    selectedVideos: List<VideoMetadata>,
    thumbnails: Map<String, Bitmap>,
    isLoadingMetadata: Boolean,
    isRunningSample: Boolean,
    config: CompressionConfig,
    totalOriginalBytes: Long,
    estimate: EstimateResult?,
    onPickVideos: () -> Unit,
    onGoToScanner: () -> Unit,
    onRemoveVideo: (String) -> Unit,
    onMoveVideo: (Int, Int) -> Unit,
    onSetPerItemPreset: (String, CompressionPreset?) -> Unit,
    onClearVideos: () -> Unit,
    onSelectStudioMode: (StudioMode) -> Unit,
    onSelectPreset: (CompressionPreset) -> Unit,
    onUpdateTargetMb: (Float) -> Unit,
    onSelectResolution: (ResolutionCap) -> Unit,
    onChangeBitrate: (Int) -> Unit,
    onSelectCodec: (VideoCodecOption) -> Unit,
    onSelectFps: (FpsCap) -> Unit,
    onSelectAspectRatio: (AspectRatioOption) -> Unit,
    onSelectSpeed: (SpeedOption) -> Unit,
    onSelectOutputMode: (OutputLocationMode) -> Unit,
    onToggleMute: (Boolean) -> Unit,
    onToggleSkipOptimized: (Boolean) -> Unit,
    onTogglePreserveDate: (Boolean) -> Unit,
    onToggleStripGps: (Boolean) -> Unit,
    onChangeTrim: (Long, Long?) -> Unit,
    onRunSampleTest: () -> Unit,
    onStartCompression: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (selectedVideos.isEmpty()) {
                item {
                    EmptyStudioHero(
                        isLoading = isLoadingMetadata,
                        onPickVideos = onPickVideos,
                        onGoToScanner = onGoToScanner
                    )
                }
            } else {
                item {
                    SelectedVideosSection(
                        videos = selectedVideos,
                        thumbnails = thumbnails,
                        isLoading = isLoadingMetadata,
                        onPickMore = onPickVideos,
                        onMoveVideo = onMoveVideo,
                        onSetPerItemPreset = onSetPerItemPreset,
                        onRemove = onRemoveVideo,
                        onClearAll = onClearVideos
                    )
                }

                item {
                    StudioModeSelector(
                        activeMode = config.studioMode,
                        onSelectMode = onSelectStudioMode
                    )
                }

                item {
                    when (config.studioMode) {
                        StudioMode.QUALITY -> QualityPresetsSection(
                            selectedPreset = config.preset,
                            onSelectPreset = onSelectPreset
                        )
                        StudioMode.TARGET_MB -> TargetSizeSection(
                            targetMb = config.targetSizeMb,
                            estimate = estimate,
                            onUpdateTargetMb = onUpdateTargetMb
                        )
                        StudioMode.SOCIAL -> SocialPresetsSection(
                            selectedPreset = config.preset,
                            onSelectPreset = onSelectPreset
                        )
                        StudioMode.AUDIO_ONLY -> AudioOnlySection()
                    }
                }

                item {
                    OutputAndMetadataCard(
                        config = config,
                        originalFolderPreview = selectedVideos.firstOrNull()?.folderSummary ?: "Same as original",
                        onSelectOutputMode = onSelectOutputMode,
                        onTogglePreserveMetadata = onTogglePreserveDate,
                        onToggleStripGps = onToggleStripGps
                    )
                }

                if (estimate?.isAlreadyOptimized == true && estimate.optimizationNote != null) {
                    item {
                        AlreadyOptimizedBanner(
                            note = estimate.optimizationNote,
                            skipEnabled = config.skipAlreadyOptimized,
                            isBatch = selectedVideos.size > 1,
                            onToggleSkip = onToggleSkipOptimized
                        )
                    }
                }

                if (selectedVideos.size == 1 && selectedVideos.first().durationMs >= 4_000L) {
                    item {
                        TrimCard(
                            durationMs = selectedVideos.first().durationMs,
                            trimStartMs = config.trimStartMs,
                            trimEndMs = config.trimEndMs,
                            onChangeTrim = onChangeTrim
                        )
                    }
                }

                if (!config.audioOnly) {
                    item {
                        CropAndSpeedCard(
                            aspectRatio = config.aspectRatio,
                            speed = config.speed,
                            onSelectAspect = onSelectAspectRatio,
                            onSelectSpeed = onSelectSpeed
                        )
                    }
                }

                item {
                    AdvancedOptionsCard(
                        config = config,
                        onSelectResolution = onSelectResolution,
                        onChangeBitrate = onChangeBitrate,
                        onSelectCodec = onSelectCodec,
                        onSelectFps = onSelectFps,
                        onToggleMute = onToggleMute,
                        onToggleSkipOptimized = onToggleSkipOptimized
                    )
                }

                if (estimate != null) {
                    item {
                        EstimateSummaryCard(
                            totalOriginalBytes = totalOriginalBytes,
                            estimate = estimate,
                            singleVideo = selectedVideos.size == 1,
                            isRunningSample = isRunningSample,
                            canTestSample = selectedVideos.size == 1 && !config.audioOnly,
                            onRunSampleTest = onRunSampleTest
                        )
                    }
                }
            }
        }

        if (selectedVideos.isNotEmpty()) {
            Surface(
                color = SlateSurface,
                tonalElevation = 6.dp,
                border = BorderStroke(1.dp, SlateBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (estimate != null) {
                                "Est. ${CompressionEstimator.formatBytes(estimate.estimatedBytes)}"
                            } else "Ready",
                            style = MaterialTheme.typography.titleMedium,
                            color = TealLight
                        )
                        Text(
                            text = if (estimate != null) {
                                "Saves ~${estimate.estimatedSavingsPercent}% (${CompressionEstimator.formatBytes(estimate.estimatedSavingsBytes)})"
                            } else "${selectedVideos.size} item(s)",
                            style = MaterialTheme.typography.bodySmall,
                            color = SavingsGreen
                        )
                    }
                    Button(
                        onClick = onStartCompression,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp)
                    ) {
                        Icon(
                            when {
                                config.audioOnly -> Icons.Rounded.AudioFile
                                config.outputMode == OutputLocationMode.REPLACE_ORIGINAL -> Icons.Rounded.DriveFileRenameOutline
                                else -> Icons.Rounded.Compress
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        val actionLabel = when {
                            config.audioOnly -> "Extract Audio"
                            config.outputMode == OutputLocationMode.REPLACE_ORIGINAL ->
                                if (selectedVideos.size > 1) "Replace (${selectedVideos.size})" else "Compress & Replace"
                            selectedVideos.size > 1 -> "Compress (${selectedVideos.size})"
                            else -> "Compress"
                        }
                        Text(text = actionLabel, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun OutputAndMetadataCard(
    config: CompressionConfig,
    originalFolderPreview: String,
    onSelectOutputMode: (OutputLocationMode) -> Unit,
    onTogglePreserveMetadata: (Boolean) -> Unit,
    onToggleStripGps: (Boolean) -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = SlateSurface),
        border = BorderStroke(
            1.dp,
            if (config.outputMode == OutputLocationMode.REPLACE_ORIGINAL) AmberWarn.copy(alpha = 0.6f) else SlateBorder
        )
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Folder, contentDescription = null, tint = TealLight, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Output Path & Metadata", style = MaterialTheme.typography.titleMedium)
            }

            OutputLocationMode.entries.forEach { mode ->
                if (config.audioOnly && mode == OutputLocationMode.REPLACE_ORIGINAL) return@forEach
                val selected = config.outputMode == mode
                val dynamicSubtitle = if (mode == OutputLocationMode.SAME_AS_ORIGINAL) {
                    "Folder: $originalFolderPreview • Keeps original date & metadata"
                } else {
                    mode.subtitle
                }
                val accent = if (mode == OutputLocationMode.REPLACE_ORIGINAL) AmberWarn else TealLight

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) accent.copy(alpha = 0.14f) else SlateCard,
                    border = BorderStroke(1.dp, if (selected) accent else SlateBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectOutputMode(mode) }
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (selected) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (selected) accent else TextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mode.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected && mode == OutputLocationMode.REPLACE_ORIGINAL) AmberWarn else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = dynamicSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        }
                    }
                }
            }

            ToggleRow(
                title = "Keep Original Metadata & Date",
                subtitle = "Preserve creation/modified timestamps & location tags",
                checked = config.preserveOriginalDate,
                onCheckedChange = onTogglePreserveMetadata
            )

            ToggleRow(
                title = "Strip GPS Location (Privacy)",
                subtitle = "Remove GPS coordinates from output video",
                checked = config.stripGpsMetadata,
                onCheckedChange = onToggleStripGps
            )
        }
    }
}

@Composable
private fun EmptyStudioHero(
    isLoading: Boolean,
    onPickVideos: () -> Unit,
    onGoToScanner: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color(0xFF0F3D3A), Color(0xFF132437))
                    )
                )
                .padding(24.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = TealLight.copy(alpha = 0.16f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.SdStorage, contentDescription = null, tint = TealLight, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Mobile Storage Saver", style = MaterialTheme.typography.labelMedium, color = TealLight)
                    }
                }

                Text(
                    text = "Shrink Videos Into High, Medium, Small or Exact MB",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Hardware-accelerated H.264/HEVC compression, save in original folder or Compress & Replace in-place with original metadata preserved.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted
                )

                Spacer(modifier = Modifier.height(4.dp))

                if (isLoading) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Inspecting video metadata...")
                    }
                } else {
                    Button(
                        onClick = onPickVideos,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(vertical = 14.dp)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Select Video(s) from Phone", fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = onGoToScanner,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, TealLight.copy(alpha = 0.5f)),
                        contentPadding = PaddingValues(vertical = 12.dp)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = TealLight)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Scan Largest Videos on Device", color = TealLight)
                    }
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = SlateSurface),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, SlateBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Everything Included", style = MaterialTheme.typography.titleMedium)
                PresetOverviewRow("High / Medium / Small", "Smart resolution + bitrate tiers (~35% to ~90% smaller)", TealLight)
                PresetOverviewRow("Same Path & Compress+Replace", "Keep original folder/metadata or replace original in-place", AmberWarn)
                PresetOverviewRow("Exact MB & Social Apps", "Fit 10 MB Discord, 16 MB WhatsApp, or 9:16 Reels", SkyAccent)
                PresetOverviewRow("Pro Studio Tools", "Trim, Crop, 0.5×–4× Speed, M4A Audio Extract & 3s Preview", SavingsGreen)
            }
        }
    }
}

@Composable
private fun PresetOverviewRow(title: String, desc: String, accent: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(10.dp).clip(RoundedCornerShape(50)).background(accent))
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
    }
}

@Composable
private fun SelectedVideosSection(
    videos: List<VideoMetadata>,
    thumbnails: Map<String, Bitmap>,
    isLoading: Boolean,
    onPickMore: () -> Unit,
    onMoveVideo: (Int, Int) -> Unit,
    onSetPerItemPreset: (String, CompressionPreset?) -> Unit,
    onRemove: (String) -> Unit,
    onClearAll: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SlateSurface),
        border = BorderStroke(1.dp, SlateBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (videos.size == 1) "Selected Video" else "Batch Queue (${videos.size} videos)",
                    style = MaterialTheme.typography.titleMedium
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onPickMore) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add")
                    }
                    TextButton(onClick = onClearAll) {
                        Text("Clear", color = TextMuted)
                    }
                }
            }

            if (isLoading) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Reading video info...", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
            }

            videos.forEachIndexed { index, video ->
                val bmp = thumbnails[video.uriString]
                var presetMenuExpanded by remember { mutableStateOf(false) }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SlateCard,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(width = 74.dp, height = 52.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF0E1722)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(Icons.Rounded.VideoFile, contentDescription = null, tint = TealLight)
                                }
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = video.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${CompressionEstimator.formatBytes(video.sizeBytes)} • ${video.resolutionLabel} • ${CompressionEstimator.formatDuration(video.durationMs)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted
                                )
                                Text(
                                    text = "Path: ${video.folderSummary} • ${video.fps.roundToInt()} fps",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TealLight,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            IconButton(onClick = { onRemove(video.uriString) }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = TextMuted)
                            }
                        }

                        if (videos.size > 1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Box {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = SlateSurface,
                                        border = BorderStroke(1.dp, SlateBorder),
                                        modifier = Modifier.clickable { presetMenuExpanded = true }
                                    ) {
                                        Text(
                                            text = "Mode: ${video.perItemPresetOverride?.title ?: "Global Setting"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (video.perItemPresetOverride != null) TealLight else TextMuted,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = presetMenuExpanded,
                                        onDismissRequest = { presetMenuExpanded = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Use Global Setting") },
                                            onClick = {
                                                onSetPerItemPreset(video.uriString, null)
                                                presetMenuExpanded = false
                                            }
                                        )
                                        listOf(
                                            CompressionPreset.HIGH,
                                            CompressionPreset.MEDIUM,
                                            CompressionPreset.SMALL,
                                            CompressionPreset.AUDIO_ONLY
                                        ).forEach { p ->
                                            DropdownMenuItem(
                                                text = { Text(p.title) },
                                                onClick = {
                                                    onSetPerItemPreset(video.uriString, p)
                                                    presetMenuExpanded = false
                                                }
                                            )
                                        }
                                    }
                                }

                                Row {
                                    IconButton(
                                        onClick = { onMoveVideo(index, -1) },
                                        enabled = index > 0,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(
                                        onClick = { onMoveVideo(index, 1) },
                                        enabled = index < videos.lastIndex,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioModeSelector(
    activeMode: StudioMode,
    onSelectMode: (StudioMode) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StudioMode.entries.forEach { mode ->
            FilterChip(
                selected = activeMode == mode,
                onClick = { onSelectMode(mode) },
                label = { Text(mode.label, fontWeight = FontWeight.SemiBold) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = TealContainer,
                    selectedLabelColor = TealLight
                )
            )
        }
    }
}

@Composable
private fun QualityPresetsSection(
    selectedPreset: CompressionPreset,
    onSelectPreset: (CompressionPreset) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Compression Quality", style = MaterialTheme.typography.titleMedium)
        listOf(
            CompressionPreset.HIGH,
            CompressionPreset.MEDIUM,
            CompressionPreset.SMALL,
            CompressionPreset.CUSTOM
        ).forEach { preset ->
            PresetOptionCard(
                preset = preset,
                selected = selectedPreset == preset,
                icon = when (preset) {
                    CompressionPreset.HIGH -> Icons.Rounded.HighQuality
                    CompressionPreset.MEDIUM -> Icons.Rounded.Compress
                    CompressionPreset.SMALL -> Icons.Rounded.SdStorage
                    else -> Icons.Rounded.Tune
                },
                onClick = { onSelectPreset(preset) }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TargetSizeSection(
    targetMb: Float,
    estimate: EstimateResult?,
    onUpdateTargetMb: (Float) -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = SlateSurface),
        border = BorderStroke(1.dp, TealLight.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Exact Target Size", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "${targetMb.roundToInt()} MB",
                    style = MaterialTheme.typography.titleMedium,
                    color = TealLight,
                    fontWeight = FontWeight.Bold
                )
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(10f, 16f, 25f, 50f, 100f).forEach { mb ->
                    FilterChip(
                        selected = targetMb.roundToInt() == mb.roundToInt(),
                        onClick = { onUpdateTargetMb(mb) },
                        label = { Text("${mb.toInt()} MB") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = TealContainer,
                            selectedLabelColor = TealLight
                        )
                    )
                }
            }

            Slider(
                value = targetMb.coerceIn(2f, 250f),
                onValueChange = { onUpdateTargetMb(it.roundToInt().toFloat()) },
                valueRange = 2f..250f
            )

            if (estimate != null) {
                Text(
                    text = "Auto-tuned: ${estimate.effectiveResolutionCap.label} @ ${CompressionEstimator.formatBitrate(estimate.effectiveVideoBitrateBps)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = SkyAccent
                )
            }
        }
    }
}

@Composable
private fun SocialPresetsSection(
    selectedPreset: CompressionPreset,
    onSelectPreset: (CompressionPreset) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Social & Messaging Presets", style = MaterialTheme.typography.titleMedium)
        listOf(
            CompressionPreset.WHATSAPP,
            CompressionPreset.DISCORD,
            CompressionPreset.TELEGRAM,
            CompressionPreset.INSTAGRAM_REELS
        ).forEach { preset ->
            PresetOptionCard(
                preset = preset,
                selected = selectedPreset == preset,
                icon = Icons.Rounded.AutoAwesome,
                onClick = { onSelectPreset(preset) }
            )
        }
    }
}

@Composable
private fun AudioOnlySection() {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = TealContainer.copy(alpha = 0.4f),
        border = BorderStroke(1.dp, TealLight),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.AudioFile, contentDescription = null, tint = TealLight, modifier = Modifier.size(32.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text("Extract Audio Only (.m4a)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = "Strips the video stream completely and saves 128 kbps AAC audio to Music/VideoShrink.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }
        }
    }
}

@Composable
private fun PresetOptionCard(
    preset: CompressionPreset,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    val borderColor = if (selected) TealLight else SlateBorder
    val bgColor = if (selected) TealContainer.copy(alpha = 0.45f) else SlateSurface

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = if (selected) TealLight else TextMuted, modifier = Modifier.size(26.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(preset.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (preset == CompressionPreset.SMALL) SavingsGreenBg else SlateCard
                    ) {
                        Text(
                            text = preset.badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (preset == CompressionPreset.SMALL) SavingsGreen else TealLight,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(preset.subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
            if (selected) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = TealLight)
            }
        }
    }
}

@Composable
private fun AlreadyOptimizedBanner(
    note: String,
    skipEnabled: Boolean,
    isBatch: Boolean,
    onToggleSkip: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = AmberWarn.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, AmberWarn.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = AmberWarn, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Already Compact Video", style = MaterialTheme.typography.labelMedium, color = AmberWarn)
            }
            Text(note, style = MaterialTheme.typography.bodySmall, color = TextMuted)
            if (isBatch) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Auto-skip already-optimized files", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = skipEnabled, onCheckedChange = onToggleSkip)
                }
            }
        }
    }
}

@Composable
private fun TrimCard(
    durationMs: Long,
    trimStartMs: Long,
    trimEndMs: Long?,
    onChangeTrim: (Long, Long?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val endMs = trimEndMs ?: durationMs

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = SlateSurface),
        border = BorderStroke(1.dp, SlateBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.ContentCut, contentDescription = null, tint = SkyAccent)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text("Trim Video (Optional)", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "${CompressionEstimator.formatDuration(trimStartMs)} – ${CompressionEstimator.formatDuration(endMs)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                }
                Text(if (expanded) "Hide" else "Edit", color = SkyAccent, style = MaterialTheme.typography.labelMedium)
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    RangeSlider(
                        value = trimStartMs.toFloat()..endMs.toFloat(),
                        onValueChange = { range ->
                            val newStart = range.start.roundToLong().coerceIn(0L, durationMs - 1000L)
                            val newEnd = range.endInclusive.roundToLong().coerceIn(newStart + 1000L, durationMs)
                            onChangeTrim(newStart, if (newEnd >= durationMs - 200L) null else newEnd)
                        },
                        valueRange = 0f..durationMs.toFloat()
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Start: ${CompressionEstimator.formatDuration(trimStartMs)}", style = MaterialTheme.typography.bodySmall)
                        Text("End: ${CompressionEstimator.formatDuration(endMs)}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CropAndSpeedCard(
    aspectRatio: AspectRatioOption,
    speed: SpeedOption,
    onSelectAspect: (AspectRatioOption) -> Unit,
    onSelectSpeed: (SpeedOption) -> Unit
) {
    var expanded by remember { mutableStateOf(aspectRatio != AspectRatioOption.ORIGINAL || speed != SpeedOption.X1_0) }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = SlateSurface),
        border = BorderStroke(1.dp, SlateBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AspectRatio, contentDescription = null, tint = TealLight)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text("Crop Ratio & Playback Speed", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Ratio: ${aspectRatio.label} • Speed: ${speed.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                }
                Text(if (expanded) "Hide" else "Edit", color = TealLight, style = MaterialTheme.typography.labelMedium)
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Aspect Ratio Crop", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AspectRatioOption.entries.forEach { option ->
                            FilterChip(
                                selected = aspectRatio == option,
                                onClick = { onSelectAspect(option) },
                                label = { Text(option.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = TealContainer,
                                    selectedLabelColor = TealLight
                                )
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Speed, contentDescription = null, tint = TextMuted, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Speed / Time-Lapse", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SpeedOption.entries.forEach { sp ->
                            FilterChip(
                                selected = speed == sp,
                                onClick = { onSelectSpeed(sp) },
                                label = { Text(sp.label) },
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdvancedOptionsCard(
    config: CompressionConfig,
    onSelectResolution: (ResolutionCap) -> Unit,
    onChangeBitrate: (Int) -> Unit,
    onSelectCodec: (VideoCodecOption) -> Unit,
    onSelectFps: (FpsCap) -> Unit,
    onToggleMute: (Boolean) -> Unit,
    onToggleSkipOptimized: (Boolean) -> Unit
) {
    var showProControls by remember(config.preset) {
        mutableStateOf(config.preset == CompressionPreset.CUSTOM)
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = SlateSurface),
        border = BorderStroke(1.dp, SlateBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showProControls = !showProControls },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Codec, Bitrate & Audio Controls", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = if (showProControls) "Collapse" else "Customize",
                    style = MaterialTheme.typography.labelMedium,
                    color = TealLight
                )
            }

            if (!config.audioOnly) {
                Text("Video Codec", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VideoCodecOption.entries.forEach { codec ->
                        FilterChip(
                            selected = config.codec == codec,
                            onClick = { onSelectCodec(codec) },
                            label = { Text(codec.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TealContainer,
                                selectedLabelColor = TealLight
                            )
                        )
                    }
                }
            }

            AnimatedVisibility(visible = showProControls) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (!config.audioOnly) {
                        Text("Max Resolution", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ResolutionCap.entries.forEach { cap ->
                                FilterChip(
                                    selected = config.resolutionCap == cap,
                                    onClick = { onSelectResolution(cap) },
                                    label = { Text(cap.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = TealContainer,
                                        selectedLabelColor = TealLight
                                    )
                                )
                            }
                        }

                        Text(
                            text = "Target Video Bitrate: ${CompressionEstimator.formatBitrate(config.videoBitrateBps)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextMuted
                        )
                        Slider(
                            value = config.videoBitrateBps.toFloat(),
                            onValueChange = { onChangeBitrate(it.roundToInt()) },
                            valueRange = 300_000f..10_000_000f
                        )

                        Text("Frame Rate Cap", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FpsCap.entries.forEach { fps ->
                                FilterChip(
                                    selected = config.fpsCap == fps,
                                    onClick = { onSelectFps(fps) },
                                    label = { Text(fps.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = TealContainer,
                                        selectedLabelColor = TealLight
                                    )
                                )
                            }
                        }
                    }

                    ToggleRow(
                        title = "Skip Already-Optimized Videos",
                        subtitle = "Skip files in batch with < 8% projected savings",
                        checked = config.skipAlreadyOptimized,
                        onCheckedChange = onToggleSkipOptimized
                    )
                }
            }

            if (!config.audioOnly) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            Icons.AutoMirrored.Rounded.VolumeOff,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("Remove Audio (Mute)", style = MaterialTheme.typography.bodyMedium)
                            Text("Saves extra space on silent clips", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        }
                    }
                    Switch(checked = config.removeAudio, onCheckedChange = onToggleMute)
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun EstimateSummaryCard(
    totalOriginalBytes: Long,
    estimate: EstimateResult,
    singleVideo: Boolean,
    isRunningSample: Boolean,
    canTestSample: Boolean,
    onRunSampleTest: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SavingsGreenBg,
        border = BorderStroke(1.dp, SavingsGreen.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Estimated Output", style = MaterialTheme.typography.labelMedium, color = SavingsGreen)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${CompressionEstimator.formatBytes(totalOriginalBytes)} → ${CompressionEstimator.formatBytes(estimate.estimatedBytes)}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (singleVideo) {
                        val detail = if (estimate.isAudioOnly) {
                            "Output: Audio M4A • ${CompressionEstimator.formatBitrate(estimate.effectiveAudioBitrateBps)}"
                        } else if (estimate.targetWidth > 0 && estimate.targetHeight > 0) {
                            "Output: ${estimate.targetWidth}×${estimate.targetHeight} • ${CompressionEstimator.formatBitrate(estimate.effectiveVideoBitrateBps)}"
                        } else {
                            CompressionEstimator.formatBitrate(estimate.effectiveVideoBitrateBps)
                        }
                        Text(detail, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    }
                }
                Surface(shape = RoundedCornerShape(12.dp), color = SavingsGreen.copy(alpha = 0.2f)) {
                    Text(
                        text = "-${estimate.estimatedSavingsPercent}%",
                        style = MaterialTheme.typography.titleMedium,
                        color = SavingsGreen,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            if (canTestSample) {
                OutlinedButton(
                    onClick = onRunSampleTest,
                    enabled = !isRunningSample,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, TealLight.copy(alpha = 0.45f))
                ) {
                    if (isRunningSample) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Encoding 3s sample...")
                    } else {
                        Icon(Icons.Rounded.PlayCircleOutline, contentDescription = null, tint = TealLight, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Test 3-Second Quality Sample First", color = TealLight)
                    }
                }
            }
        }
    }
}
