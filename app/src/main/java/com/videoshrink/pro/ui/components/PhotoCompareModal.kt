package com.videoshrink.pro.ui.components

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.videoshrink.pro.model.CompressionEstimator
import com.videoshrink.pro.model.CompressionRecord
import com.videoshrink.pro.ui.theme.SavingsGreen
import com.videoshrink.pro.ui.theme.SlateBg
import com.videoshrink.pro.ui.theme.SlateCard
import com.videoshrink.pro.ui.theme.TealLight
import com.videoshrink.pro.util.PhotoMetadataExtractor

@Composable
fun PhotoCompareModal(
    record: CompressionRecord,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var showOriginal by remember { mutableStateOf(false) }
    val hasOriginal = record.originalUri.isNotBlank() && !record.replacedOriginal
    var compressedBmp by remember(record.outputUri) { mutableStateOf<Bitmap?>(null) }
    var originalBmp by remember(record.originalUri) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(record.outputUri) {
        compressedBmp = PhotoMetadataExtractor.loadThumbnail(context, Uri.parse(record.outputUri), targetPx = 1440)
    }

    LaunchedEffect(showOriginal, record.originalUri) {
        if (showOriginal && hasOriginal && originalBmp == null) {
            originalBmp = PhotoMetadataExtractor.loadThumbnail(context, Uri.parse(record.originalUri), targetPx = 1440)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = SlateBg) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = record.outputDisplayName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${CompressionEstimator.formatBytes(record.originalSizeBytes)} → ${CompressionEstimator.formatBytes(record.compressedSizeBytes)} (-${record.savedPercent}%)",
                            style = MaterialTheme.typography.bodySmall,
                            color = SavingsGreen,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (hasOriginal) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(
                            selected = !showOriginal,
                            onClick = { showOriginal = false },
                            label = { Text("Compressed (${CompressionEstimator.formatBytes(record.compressedSizeBytes)})") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TealLight.copy(alpha = 0.2f),
                                selectedLabelColor = TealLight
                            )
                        )
                        FilterChip(
                            selected = showOriginal,
                            onClick = { showOriginal = true },
                            label = { Text("Original (${CompressionEstimator.formatBytes(record.originalSizeBytes)})") }
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                val activeBitmap = if (showOriginal && hasOriginal) originalBmp else compressedBmp
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    if (activeBitmap != null) {
                        Image(
                            bitmap = activeBitmap.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        CircularProgressIndicator()
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Surface(shape = RoundedCornerShape(12.dp), color = SlateCard, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Preset: ${record.presetTitle}", style = MaterialTheme.typography.bodySmall)
                        Text("${record.outputResolution} • ${record.codecLabel}", style = MaterialTheme.typography.bodySmall, color = TealLight)
                    }
                }
            }
        }
    }
}
