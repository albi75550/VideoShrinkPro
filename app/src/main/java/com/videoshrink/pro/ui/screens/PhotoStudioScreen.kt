package com.videoshrink.pro.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PhotoSizeSelectLarge
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.videoshrink.pro.model.CompressionEstimator
import com.videoshrink.pro.model.OutputLocationMode
import com.videoshrink.pro.model.PhotoCompressionConfig
import com.videoshrink.pro.model.PhotoEstimateResult
import com.videoshrink.pro.model.PhotoFormatOption
import com.videoshrink.pro.model.PhotoMaxDimension
import com.videoshrink.pro.model.PhotoMetadata
import com.videoshrink.pro.model.PhotoPreset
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhotoStudioScreen(
    selectedPhotos: List<PhotoMetadata>,
    thumbnails: Map<String, Bitmap>,
    isLoadingMetadata: Boolean,
    config: PhotoCompressionConfig,
    totalOriginalBytes: Long,
    estimate: PhotoEstimateResult?,
    onPickPhotos: () -> Unit,
    onGoToPhotoScanner: () -> Unit,
    onRemovePhoto: (String) -> Unit,
    onClearPhotos: () -> Unit,
    onSelectPreset: (PhotoPreset) -> Unit,
    onChangeQuality: (Int) -> Unit,
    onSelectMaxDimension: (PhotoMaxDimension) -> Unit,
    onSelectFormat: (PhotoFormatOption) -> Unit,
    onUpdateTargetKb: (Int) -> Unit,
    onSelectOutputMode: (OutputLocationMode) -> Unit,
    onTogglePreserveExif: (Boolean) -> Unit,
    onToggleStripGps: (Boolean) -> Unit,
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
            if (selectedPhotos.isEmpty()) {
                item {
                    EmptyPhotoHero(
                        isLoading = isLoadingMetadata,
                        onPickPhotos = onPickPhotos,
                        onGoToScanner = onGoToPhotoScanner
                    )
                }
            } else {
                item {
                    SelectedPhotosCard(
                        photos = selectedPhotos,
                        thumbnails = thumbnails,
                        isLoading = isLoadingMetadata,
                        onPickMore = onPickPhotos,
                        onRemove = onRemovePhoto,
                        onClearAll = onClearPhotos
                    )
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Photo Compression Preset", style = MaterialTheme.typography.titleMedium)
                        PhotoPreset.entries.forEach { preset ->
                            val selected = config.preset == preset
                            val borderColor = if (selected) TealLight else SlateBorder
                            val bgColor = if (selected) TealContainer.copy(alpha = 0.45f) else SlateSurface
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = bgColor,
                                border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onSelectPreset(preset) }
                            ) {
                                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = when (preset) {
                                            PhotoPreset.HIGH -> Icons.Rounded.HighQuality
                                            PhotoPreset.MEDIUM -> Icons.Rounded.Compress
                                            PhotoPreset.SMALL -> Icons.Rounded.SdStorage
                                            PhotoPreset.TARGET_KB -> Icons.Rounded.PhotoSizeSelectLarge
                                            PhotoPreset.CUSTOM -> Icons.Rounded.Tune
                                        },
                                        contentDescription = null,
                                        tint = if (selected) TealLight else TextMuted,
                                        modifier = Modifier.size(26.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(preset.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (preset == PhotoPreset.SMALL) SavingsGreenBg else SlateCard
                                            ) {
                                                Text(
                                                    text = preset.badge,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (preset == PhotoPreset.SMALL) SavingsGreen else TealLight,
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
                    }
                }

                if (config.preset == PhotoPreset.TARGET_KB) {
                    item {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = SlateSurface),
                            border = BorderStroke(1.dp, TealLight.copy(alpha = 0.5f))
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Exact Photo Target", style = MaterialTheme.typography.titleMedium)
                                    val label = if (config.targetKb >= 1024) {
                                        String.format(java.util.Locale.US, "%.1f MB", config.targetKb / 1024.0)
                                    } else "${config.targetKb} KB"
                                    Text(label, style = MaterialTheme.typography.titleMedium, color = TealLight, fontWeight = FontWeight.Bold)
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(100 to "100 KB", 250 to "250 KB", 500 to "500 KB", 1024 to "1 MB", 2048 to "2 MB").forEach { (kb, txt) ->
                                        FilterChip(
                                            selected = config.targetKb == kb,
                                            onClick = { onUpdateTargetKb(kb) },
                                            label = { Text(txt) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = TealContainer,
                                                selectedLabelColor = TealLight
                                            )
                                        )
                                    }
                                }
                                Slider(
                                    value = config.targetKb.toFloat().coerceIn(50f, 3072f),
                                    onValueChange = { onUpdateTargetKb(it.roundToInt()) },
                                    valueRange = 50f..3072f
                                )
                            }
                        }
                    }
                }

                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = SlateSurface),
                        border = BorderStroke(1.dp, SlateBorder)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Format & Resolution", style = MaterialTheme.typography.titleMedium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PhotoFormatOption.entries.forEach { fmt ->
                                    FilterChip(
                                        selected = config.format == fmt,
                                        onClick = { onSelectFormat(fmt) },
                                        label = { Text(fmt.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = TealContainer,
                                            selectedLabelColor = TealLight
                                        )
                                    )
                                }
                            }

                            AnimatedVisibility(visible = config.preset == PhotoPreset.CUSTOM || config.format != PhotoFormatOption.PNG) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (config.preset != PhotoPreset.TARGET_KB && config.format != PhotoFormatOption.PNG) {
                                        Text("Quality: ${config.quality}%", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                                        Slider(
                                            value = config.quality.toFloat(),
                                            onValueChange = { onChangeQuality(it.roundToInt()) },
                                            valueRange = 15f..100f
                                        )
                                    }
                                    Text("Max Dimension (Long Side)", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        PhotoMaxDimension.entries.forEach { dim ->
                                            FilterChip(
                                                selected = config.maxDimension == dim,
                                                onClick = { onSelectMaxDimension(dim) },
                                                label = { Text(dim.label) },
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

                item {
                    PhotoOutputAndExifCard(
                        config = config,
                        originalFolderPreview = selectedPhotos.firstOrNull()?.folderSummary ?: "Same as original",
                        onSelectOutputMode = onSelectOutputMode,
                        onTogglePreserveExif = onTogglePreserveExif,
                        onToggleStripGps = onToggleStripGps
                    )
                }

                if (estimate != null) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = SavingsGreenBg,
                            border = BorderStroke(1.dp, SavingsGreen.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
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
                                    if (selectedPhotos.size == 1 && estimate.targetWidth > 0) {
                                        Text(
                                            text = "Output: ${estimate.targetWidth}×${estimate.targetHeight} • ${config.format.label}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextMuted
                                        )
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
                        }
                    }
                }
            }
        }

        if (selectedPhotos.isNotEmpty()) {
            Surface(color = SlateSurface, border = BorderStroke(1.dp, SlateBorder)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (estimate != null) "Est. ${CompressionEstimator.formatBytes(estimate.estimatedBytes)}" else "Ready",
                            style = MaterialTheme.typography.titleMedium,
                            color = TealLight
                        )
                        Text(
                            text = if (estimate != null) {
                                "Saves ~${estimate.estimatedSavingsPercent}% (${CompressionEstimator.formatBytes(estimate.estimatedSavingsBytes)})"
                            } else "${selectedPhotos.size} photo(s)",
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
                            if (config.outputMode == OutputLocationMode.REPLACE_ORIGINAL) Icons.Rounded.DriveFileRenameOutline else Icons.Rounded.Compress,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        val label = if (config.outputMode == OutputLocationMode.REPLACE_ORIGINAL) {
                            if (selectedPhotos.size > 1) "Replace (${selectedPhotos.size})" else "Compress & Replace"
                        } else {
                            if (selectedPhotos.size > 1) "Compress (${selectedPhotos.size})" else "Compress Photo"
                        }
                        Text(label, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyPhotoHero(
    isLoading: Boolean,
    onPickPhotos: () -> Unit,
    onGoToScanner: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Brush.linearGradient(colors = listOf(Color(0xFF132D46), Color(0xFF0F3D3A))))
                .padding(24.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(shape = RoundedCornerShape(12.dp), color = SkyAccent.copy(alpha = 0.16f)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null, tint = SkyAccent, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Photo Compressor", style = MaterialTheme.typography.labelMedium, color = SkyAccent)
                    }
                }
                Text(
                    text = "Shrink Heavy Photos & Keep Full EXIF Metadata",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Compress 12–108MP photos into High, Medium, Small, or exact KB/MB targets in JPEG or WebP. Save in original folder or Compress & Replace in-place.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted
                )

                if (isLoading) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Inspecting photo metadata...")
                    }
                } else {
                    Button(
                        onClick = onPickPhotos,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(vertical = 14.dp)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Select Photo(s) from Phone", fontWeight = FontWeight.Bold)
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
                        Text("Scan Largest Photos on Device", color = TealLight)
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectedPhotosCard(
    photos: List<PhotoMetadata>,
    thumbnails: Map<String, Bitmap>,
    isLoading: Boolean,
    onPickMore: () -> Unit,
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
                    text = if (photos.size == 1) "Selected Photo" else "Photo Queue (${photos.size})",
                    style = MaterialTheme.typography.titleMedium
                )
                Row {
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
                    Text("Loading photo metadata...", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
            }

            photos.forEach { photo ->
                val bmp = thumbnails[photo.uriString]
                Surface(shape = RoundedCornerShape(14.dp), color = SlateCard, modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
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
                                Icon(Icons.Rounded.Image, contentDescription = null, tint = SkyAccent)
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = photo.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${CompressionEstimator.formatBytes(photo.sizeBytes)} • ${photo.resolutionLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                            Text(
                                text = "Path: ${photo.folderSummary}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TealLight,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { onRemove(photo.uriString) }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = TextMuted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhotoOutputAndExifCard(
    config: PhotoCompressionConfig,
    originalFolderPreview: String,
    onSelectOutputMode: (OutputLocationMode) -> Unit,
    onTogglePreserveExif: (Boolean) -> Unit,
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
                Text("Output Path & EXIF Metadata", style = MaterialTheme.typography.titleMedium)
            }

            OutputLocationMode.entries.forEach { mode ->
                val selected = config.outputMode == mode
                val title = if (mode == OutputLocationMode.VIDEOSHRINK_FOLDER) "Pictures/VideoShrink Folder" else mode.title
                val subtitle = when (mode) {
                    OutputLocationMode.SAME_AS_ORIGINAL -> "Folder: $originalFolderPreview • Keeps EXIF & capture date"
                    OutputLocationMode.VIDEOSHRINK_FOLDER -> "Saves compressed photos in Pictures/VideoShrink"
                    else -> mode.subtitle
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
                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (selected) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (selected) accent else TextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected && mode == OutputLocationMode.REPLACE_ORIGINAL) AmberWarn else MaterialTheme.colorScheme.onSurface
                            )
                            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Keep Original EXIF & Date", style = MaterialTheme.typography.bodyMedium)
                    Text("Preserve camera info, date taken & GPS", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
                Switch(checked = config.preserveExifMetadata, onCheckedChange = onTogglePreserveExif)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Strip GPS Location (Privacy)", style = MaterialTheme.typography.bodyMedium)
                    Text("Remove location tags from compressed photo", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
                Switch(checked = config.stripGpsMetadata, onCheckedChange = onToggleStripGps)
            }
        }
    }
}
