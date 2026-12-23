package com.videoshrink.pro.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.videoshrink.pro.model.CompressionEstimator
import com.videoshrink.pro.model.CompressionRecord
import com.videoshrink.pro.ui.theme.ErrorRed
import com.videoshrink.pro.ui.theme.SavingsGreen
import com.videoshrink.pro.ui.theme.SavingsGreenBg
import com.videoshrink.pro.ui.theme.SlateBorder
import com.videoshrink.pro.ui.theme.SlateSurface
import com.videoshrink.pro.ui.theme.TealContainer
import com.videoshrink.pro.ui.theme.TealLight
import com.videoshrink.pro.ui.theme.TextMuted

private enum class HistoryTypeFilter(val label: String) {
    ALL("All"),
    VIDEO("Videos"),
    PHOTO("Photos"),
    AUDIO("Audio M4A")
}

@Composable
fun HistoryScreen(
    records: List<CompressionRecord>,
    onPlayRecord: (CompressionRecord) -> Unit,
    onShareRecord: (CompressionRecord) -> Unit,
    onDeleteOriginals: (List<String>) -> Unit,
    onRemoveRecord: (String) -> Unit,
    onClearAll: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf(HistoryTypeFilter.ALL) }

    val totalSaved = records.sumOf { it.savedBytes }
    val allOriginalUris = remember(records) {
        records
            .filterNot { it.replacedOriginal }
            .mapNotNull { it.originalUri.takeIf(String::isNotBlank) }
            .distinct()
    }

    val filtered = remember(records, query, typeFilter) {
        records.filter { rec ->
            val typeMatch = when (typeFilter) {
                HistoryTypeFilter.ALL -> true
                HistoryTypeFilter.VIDEO -> !rec.isAudioOnly && !rec.isPhoto
                HistoryTypeFilter.PHOTO -> rec.isPhoto
                HistoryTypeFilter.AUDIO -> rec.isAudioOnly
            }
            val queryMatch = query.isBlank() ||
                rec.outputDisplayName.contains(query, ignoreCase = true) ||
                rec.originalName.contains(query, ignoreCase = true) ||
                rec.presetTitle.contains(query, ignoreCase = true) ||
                rec.outputFolderLabel.contains(query, ignoreCase = true)
            typeMatch && queryMatch
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SavingsGreenBg,
                border = BorderStroke(1.dp, SavingsGreen.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Savings, contentDescription = null, tint = SavingsGreen, modifier = Modifier.size(34.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = CompressionEstimator.formatBytes(totalSaved),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = SavingsGreen,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Total Mobile Space Saved (${records.size} items)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted
                                )
                            }
                        }
                        if (records.isNotEmpty()) {
                            TextButton(onClick = onClearAll) {
                                Text("Clear", color = TextMuted)
                            }
                        }
                    }

                    if (allOriginalUris.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { onDeleteOriginals(allOriginalUris) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.CleaningServices, contentDescription = null, tint = ErrorRed, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Clean Up ${allOriginalUris.size} Original Video(s)", color = ErrorRed)
                        }
                    }
                }
            }
        }

        if (records.isNotEmpty()) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search saved history...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HistoryTypeFilter.entries.forEach { f ->
                        FilterChip(
                            selected = typeFilter == f,
                            onClick = { typeFilter = f },
                            label = { Text(f.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TealContainer,
                                selectedLabelColor = TealLight
                            )
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.History, contentDescription = null, tint = TextMuted, modifier = Modifier.size(48.dp))
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (records.isEmpty()) "No compressed items yet" else "No matching items",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Compressed videos, audio files, and space saved appear here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { record ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SlateSurface,
                    border = BorderStroke(1.dp, SlateBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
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
                                    text = "${CompressionEstimator.formatBytes(record.originalSizeBytes)} → ${CompressionEstimator.formatBytes(record.compressedSizeBytes)} • ${record.presetTitle}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted
                                )
                                Text(
                                    text = if (record.replacedOriginal) {
                                        "Replaced in-place • ${record.outputFolderLabel}"
                                    } else {
                                        "Folder: ${record.outputFolderLabel}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TealLight,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(shape = RoundedCornerShape(10.dp), color = SavingsGreenBg) {
                                Text(
                                    text = "-${record.savedPercent}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SavingsGreen,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { onPlayRecord(record) },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = TealLight, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (record.isAudioOnly || record.replacedOriginal) "Play" else "Compare", color = TealLight)
                            }
                            OutlinedButton(
                                onClick = { onShareRecord(record) },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Share")
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            if (!record.replacedOriginal && record.originalUri.isNotBlank()) {
                                IconButton(onClick = { onDeleteOriginals(listOf(record.originalUri)) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Original", tint = ErrorRed)
                                }
                            }
                            TextButton(onClick = { onRemoveRecord(record.id) }) {
                                Text("Hide", color = TextMuted)
                            }
                        }
                    }
                }
            }
        }
    }
}
