package com.videoshrink.pro.util

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.videoshrink.pro.model.CompressionEstimator
import com.videoshrink.pro.model.VideoMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object VideoMetadataExtractor {

    suspend fun extract(context: Context, uri: Uri): VideoMetadata? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val initialBasic = queryNameAndSizeOnly(resolver, uri)
        val mediaUri = MediaStoreUriResolver.resolveMediaStoreUri(
            context = context,
            uri = uri,
            isImage = false,
            displayNameHint = initialBasic.first,
            sizeHint = initialBasic.second
        )
        val cols = queryMediaColumns(resolver, mediaUri ?: uri, fallbackName = initialBasic.first, fallbackSize = initialBasic.second)

        val retriever = MediaMetadataRetriever()
        var width = 0
        var height = 0
        var rotation = 0
        var durationMs = 0L
        var bitrateBps = 0
        var fps = 30f
        var mimeType = resolver.getType(uri) ?: "video/mp4"
        var locationIso: String? = null

        try {
            retriever.setDataSource(context, uri)
            val rawWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val rawHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            bitrateBps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull() ?: 0
            mimeType = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE) ?: mimeType
            locationIso = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val frameRateStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)
                if (!frameRateStr.isNullOrBlank()) {
                    fps = frameRateStr.toFloatOrNull() ?: fps
                }
            }

            if (rotation == 90 || rotation == 270) {
                width = rawHeight
                height = rawWidth
            } else {
                width = rawWidth
                height = rawHeight
            }
        } catch (_: Exception) {
            return@withContext null
        } finally {
            runCatching { retriever.release() }
        }

        if (fps <= 0f || fps == 30f) {
            val probedFps = probeFpsWithExtractor(context, uri)
            if (probedFps > 1f) {
                fps = probedFps
            }
        }

        val resolvedSize = if (cols.size > 0L) cols.size else estimateSizeFromFd(resolver, uri)
        if (bitrateBps <= 0 && durationMs > 0L && resolvedSize > 0L) {
            bitrateBps = ((resolvedSize * 8.0 * 1000.0) / durationMs).toInt()
        }

        VideoMetadata(
            uriString = uri.toString(),
            displayName = cols.name,
            sizeBytes = resolvedSize,
            durationMs = durationMs,
            width = width,
            height = height,
            bitrateBps = bitrateBps,
            fps = fps,
            mimeType = mimeType,
            dateAddedSec = cols.dateAddedSec,
            dateTakenMs = cols.dateTakenMs,
            dateModifiedSec = cols.dateModifiedSec,
            bucketName = cols.bucketName,
            relativePath = cols.relativePath,
            filePath = cols.filePath,
            locationIso6709 = locationIso,
            mediaStoreUriString = mediaUri?.toString() ?: ""
        )
    }

    suspend fun extractThumbnail(context: Context, uri: Uri, timeUs: Long = 1_000_000L): Bitmap? =
        withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                val safeTimeUs = if (durationMs > 0L) {
                    minOf(timeUs, (durationMs * 1000L) / 2L)
                } else 0L
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        safeTimeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        480,
                        320
                    )
                } else {
                    retriever.getFrameAtTime(safeTimeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
            } catch (_: Exception) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }

    private fun probeFpsWithExtractor(context: Context, uri: Uri): Float {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, uri, null)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/") && format.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                    return format.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat()
                }
            }
            0f
        } catch (_: Exception) {
            0f
        } finally {
            runCatching { extractor.release() }
        }
    }

    private data class QueriedColumns(
        val name: String,
        val size: Long,
        val dateAddedSec: Long,
        val dateTakenMs: Long,
        val dateModifiedSec: Long,
        val bucketName: String,
        val relativePath: String,
        val filePath: String
    )

    private fun queryNameAndSizeOnly(resolver: ContentResolver, uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "video.mp4"
        var size = 0L
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) name = cursor.getString(nameIdx)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                }
            }
        }
        return name to size
    }

    @Suppress("DEPRECATION")
    private fun queryMediaColumns(
        resolver: ContentResolver,
        uri: Uri,
        fallbackName: String,
        fallbackSize: Long
    ): QueriedColumns {
        var name = fallbackName
        var size = fallbackSize
        var dateAdded = 0L
        var dateTaken = 0L
        var dateModified = 0L
        var bucket = ""
        var relPath = ""
        var dataPath = ""

        runCatching {
            val cols = mutableListOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
            if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
                cols.add(MediaStore.Video.Media.DATE_ADDED)
                cols.add(MediaStore.Video.Media.DATE_TAKEN)
                cols.add(MediaStore.Video.Media.DATE_MODIFIED)
                cols.add(MediaStore.Video.Media.DATA)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cols.add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                    cols.add(MediaStore.Video.Media.RELATIVE_PATH)
                }
            }
            resolver.query(uri, cols.toTypedArray(), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    val addedIdx = cursor.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
                    val takenIdx = cursor.getColumnIndex(MediaStore.Video.Media.DATE_TAKEN)
                    val modIdx = cursor.getColumnIndex(MediaStore.Video.Media.DATE_MODIFIED)
                    val dataIdx = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
                    val bucketIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                    } else -1
                    val relIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
                    } else -1

                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) name = cursor.getString(nameIdx)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                    if (addedIdx >= 0 && !cursor.isNull(addedIdx)) dateAdded = cursor.getLong(addedIdx)
                    if (takenIdx >= 0 && !cursor.isNull(takenIdx)) dateTaken = cursor.getLong(takenIdx)
                    if (modIdx >= 0 && !cursor.isNull(modIdx)) dateModified = cursor.getLong(modIdx)
                    if (dataIdx >= 0 && !cursor.isNull(dataIdx)) dataPath = cursor.getString(dataIdx) ?: ""
                    if (bucketIdx >= 0 && !cursor.isNull(bucketIdx)) bucket = cursor.getString(bucketIdx) ?: ""
                    if (relIdx >= 0 && !cursor.isNull(relIdx)) relPath = cursor.getString(relIdx) ?: ""
                }
            }
        }

        val resolvedRel = CompressionEstimator.deriveRelativePath(relPath, dataPath)
        return QueriedColumns(
            name = name,
            size = size,
            dateAddedSec = dateAdded,
            dateTakenMs = dateTaken,
            dateModifiedSec = dateModified,
            bucketName = bucket,
            relativePath = resolvedRel,
            filePath = dataPath
        )
    }

    private fun estimateSizeFromFd(resolver: ContentResolver, uri: Uri): Long {
        return runCatching {
            resolver.openAssetFileDescriptor(uri, "r")?.use { it.length.coerceAtLeast(0L) } ?: 0L
        }.getOrDefault(0L)
    }
}
