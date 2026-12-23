package com.videoshrink.pro.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.videoshrink.pro.model.CompressionEstimator
import com.videoshrink.pro.model.CompressionJobState
import com.videoshrink.pro.model.CompressionProgress
import com.videoshrink.pro.model.CompressionRecord
import com.videoshrink.pro.ui.theme.AmberWarn
import com.videoshrink.pro.ui.theme.ErrorRed
import com.videoshrink.pro.ui.theme.SavingsGreen
import com.videoshrink.pro.ui.theme.SavingsGreenBg
import com.videoshrink.pro.ui.theme.SlateCard
import com.videoshrink.pro.ui.theme.SlateSurface
import com.videoshrink.pro.ui.theme.TealLight
import com.videoshrink.pro.ui.theme.TextMuted

@Composable
fun CompressionProgressDialog(
    progress: CompressionProgress,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onPlayRecord: (CompressionRecord) -> Unit,
    onShareRecord: (CompressionRecord) -> Unit,
    onDeleteOriginals: (List<String>) -> Unit
) {
    if (progress.state == CompressionJobState.IDLE) return

    Dialog(
        onDismissRequest = {
            if (progress.state != CompressionJobState.RUNNING) onDismiss()
        },
        properties = DialogProperties(
            dismissOnBackPress = progress.state != CompressionJobState.RUNNING,
            dismissOnClickOutside = progress.state != CompressionJobState.RUNNING
        )
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = SlateSurface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                when (progress.state) {
                    CompressionJobState.RUNNING -> {
                        Text(
                            text = "Processing Media",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (progress.totalCount > 1) {
                                "Item ${progress.currentIndex + 1} of ${progress.totalCount}"
                            } else {
                                "Hardware-accelerated encoding"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TealLight
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = progress.currentFileName,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        LinearProgressIndicator(
                            progress = { (progress.percent.coerceIn(0, 100)) / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(8.dp)),
                            color = TealLight,
                            trackColor = SlateCard
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${progress.percent}%",
                                style = MaterialTheme.typography.titleMedium,
                                color = TealLight
                            )
                            val etaText = if (progress.estimatedRemainingMs > 1000L) {
                                "ETA ${CompressionEstimator.formatDuration(progress.estimatedRemainingMs)}"
                            } else {
                                "Elapsed ${CompressionEstimator.formatDuration(progress.elapsedMs)}"
                            }
                            Text(
                                text = etaText,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        }
                        Spacer(modifier = Modifier.height(18.dp))
                        OutlinedButton(
                            onClick = onCancel,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Cancel")
                        }
                    }

                    CompressionJobState.COMPLETED -> {
                        val records = progress.batchRecords
                        val totalOrig = records.sumOf { it.originalSizeBytes }
                        val totalComp = records.sumOf { it.compressedSizeBytes }
                        val totalSaved = (totalOrig - totalComp).coerceAtLeast(0L)
                        val savedPct = if (totalOrig > 0L) {
                            ((totalSaved.toDouble() / totalOrig.toDouble()) * 100).toInt().coerceIn(0, 99)
                        } else 0

                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = SavingsGreen,
                            modifier = Modifier.size(52.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = when {
                                records.isEmpty() && progress.skippedCount > 0 -> "Already Optimized"
                                records.all { it.replacedOriginal } && records.isNotEmpty() -> "Original Replaced!"
                                records.size > 1 -> "${records.size} Files Processed!"
                                else -> "Compression Complete!"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )

                        if (progress.skippedCount > 0) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Skipped ${progress.skippedCount} already-compact video(s)",
                                style = MaterialTheme.typography.bodySmall,
                                color = AmberWarn
                            )
                        }

                        if (records.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(14.dp))
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = SavingsGreenBg,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "${CompressionEstimator.formatBytes(totalSaved)} Saved (-$savedPct%)",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = SavingsGreen,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "${CompressionEstimator.formatBytes(totalOrig)} → ${CompressionEstimator.formatBytes(totalComp)}",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    val first = records.first()
                                    val savedWhere = when {
                                        first.replacedOriginal -> "Replaced in-place at ${first.outputFolderLabel}"
                                        first.savedToGallery -> "Saved to ${first.outputFolderLabel}"
                                        else -> "Saved in app storage"
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = savedWhere,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextMuted
                                    )
                                    val replaceWarning = records.firstNotNullOfOrNull { it.replaceNote }
                                    if (replaceWarning != null) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = replaceWarning,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = AmberWarn
                                        )
                                    }
                                }
                            }
                        }

                        val primaryRecord = progress.lastCompletedRecord
                        if (primaryRecord != null) {
                            Spacer(modifier = Modifier.height(16.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { onPlayRecord(primaryRecord) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (primaryRecord.isAudioOnly || primaryRecord.replacedOriginal) "Play" else "Compare")
                                }
                                OutlinedButton(
                                    onClick = { onShareRecord(primaryRecord) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Share")
                                }
                            }
                            val deletableUris = records
                                .filterNot { it.replacedOriginal }
                                .mapNotNull { it.originalUri.takeIf(String::isNotBlank) }
                                .distinct()
                            if (deletableUris.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                TextButton(
                                    onClick = { onDeleteOriginals(deletableUris) },
                                    colors = ButtonDefaults.textButtonColors(contentColor = ErrorRed),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    val label = if (deletableUris.size > 1) {
                                        "Delete All ${deletableUris.size} Originals (${CompressionEstimator.formatBytes(totalOrig)})"
                                    } else {
                                        "Delete Original to Free ${CompressionEstimator.formatBytes(primaryRecord.originalSizeBytes)}"
                                    }
                                    Text(label)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = SlateCard)
                        ) {
                            Text("Done", color = MaterialTheme.colorScheme.onSurface)
                        }
                    }

                    CompressionJobState.FAILED, CompressionJobState.CANCELLED -> {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = ErrorRed,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (progress.state == CompressionJobState.CANCELLED) {
                                "Compression Cancelled"
                            } else {
                                "Compression Failed"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = progress.errorMessage ?: "An unexpected error occurred.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                            Text("Close")
                        }
                    }

                    CompressionJobState.IDLE -> Unit
                }
            }
        }
    }
}
