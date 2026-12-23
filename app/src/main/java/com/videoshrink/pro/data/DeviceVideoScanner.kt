package com.videoshrink.pro.data

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import com.videoshrink.pro.model.CompressionEstimator
import com.videoshrink.pro.model.VideoMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DeviceStorageStats(
    val totalBytes: Long = 0L,
    val freeBytes: Long = 0L
) {
    val usedBytes: Long get() = (totalBytes - freeBytes).coerceAtLeast(0L)
}

data class DeviceVideoScanResult(
    val videos: List<VideoMetadata>,
    val totalVideoBytes: Long,
    val storageStats: DeviceStorageStats
)

object DeviceVideoScanner {

    fun queryDeviceStorageStats(): DeviceStorageStats {
        return runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            DeviceStorageStats(
                totalBytes = stat.totalBytes,
                freeBytes = stat.availableBytes
            )
        }.getOrDefault(DeviceStorageStats())
    }

    @Suppress("DEPRECATION")
    suspend fun scanLargeVideos(
        context: Context,
        limit: Int = 200
    ): DeviceVideoScanResult = withContext(Dispatchers.IO) {
        val list = mutableListOf<VideoMetadata>()
        var totalBytes = 0L
        val storageStats = queryDeviceStorageStats()

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val projectionList = mutableListOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.DATE_TAKEN,
            MediaStore.Video.Media.DATE_MODIFIED,
            MediaStore.Video.Media.DATA
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projectionList.add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            projectionList.add(MediaStore.Video.Media.RELATIVE_PATH)
        }

        val sortOrder = "${MediaStore.Video.Media.SIZE} DESC"

        runCatching {
            context.contentResolver.query(
                collection,
                projectionList.toTypedArray(),
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val wCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val hCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val dateTakenCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_TAKEN)
                val dateModCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_MODIFIED)
                val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
                val bucketCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                } else -1
                val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
                } else -1

                while (cursor.moveToNext()) {
                    val size = cursor.getLong(sizeCol).coerceAtLeast(0L)
                    if (size <= 0L) continue
                    totalBytes += size
                    if (list.size >= limit) continue

                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                    val name = cursor.getString(nameCol) ?: "video_$id.mp4"
                    val duration = cursor.getLong(durCol).coerceAtLeast(0L)
                    val width = cursor.getInt(wCol).coerceAtLeast(0)
                    val height = cursor.getInt(hCol).coerceAtLeast(0)
                    val mime = cursor.getString(mimeCol) ?: "video/mp4"
                    val dateAdded = cursor.getLong(dateCol).coerceAtLeast(0L)
                    val dateTaken = if (dateTakenCol >= 0 && !cursor.isNull(dateTakenCol)) {
                        cursor.getLong(dateTakenCol)
                    } else dateAdded * 1000L
                    val dateMod = if (dateModCol >= 0 && !cursor.isNull(dateModCol)) {
                        cursor.getLong(dateModCol)
                    } else dateAdded
                    val dataPath = if (dataCol >= 0 && !cursor.isNull(dataCol)) {
                        cursor.getString(dataCol) ?: ""
                    } else ""
                    val bucket = if (bucketCol >= 0 && !cursor.isNull(bucketCol)) {
                        cursor.getString(bucketCol) ?: ""
                    } else ""
                    val rawRel = if (relCol >= 0 && !cursor.isNull(relCol)) {
                        cursor.getString(relCol) ?: ""
                    } else ""

                    val estBitrate = if (duration > 0L) {
                        ((size * 8.0 * 1000.0) / duration).toInt()
                    } else 0

                    list.add(
                        VideoMetadata(
                            uriString = uri.toString(),
                            displayName = name,
                            sizeBytes = size,
                            durationMs = duration,
                            width = width,
                            height = height,
                            bitrateBps = estBitrate,
                            fps = 30f,
                            mimeType = mime,
                            dateAddedSec = dateAdded,
                            dateTakenMs = dateTaken,
                            dateModifiedSec = dateMod,
                            bucketName = bucket,
                            relativePath = CompressionEstimator.deriveRelativePath(rawRel, dataPath),
                            filePath = dataPath,
                            mediaStoreUriString = uri.toString()
                        )
                    )
                }
            }
        }

        DeviceVideoScanResult(
            videos = list,
            totalVideoBytes = totalBytes,
            storageStats = storageStats
        )
    }
}
