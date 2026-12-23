package com.videoshrink.pro.data

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import com.videoshrink.pro.model.CompressionEstimator
import com.videoshrink.pro.model.PhotoMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DevicePhotoScanResult(
    val photos: List<PhotoMetadata>,
    val totalPhotoBytes: Long
)

object DevicePhotoScanner {

    @Suppress("DEPRECATION")
    suspend fun scanLargePhotos(
        context: Context,
        limit: Int = 200
    ): DevicePhotoScanResult = withContext(Dispatchers.IO) {
        val list = mutableListOf<PhotoMetadata>()
        var totalBytes = 0L

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }

        val projection = mutableListOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.MIME_TYPE,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.DATA
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projection.add(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            projection.add(MediaStore.Images.Media.RELATIVE_PATH)
        }

        val sortOrder = "${MediaStore.Images.Media.SIZE} DESC"

        runCatching {
            context.contentResolver.query(
                collection,
                projection.toTypedArray(),
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                val wCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
                val hCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val takenCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
                val modCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)
                val dataCol = cursor.getColumnIndex(MediaStore.Images.Media.DATA)
                val bucketCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                } else -1
                val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
                } else -1

                while (cursor.moveToNext()) {
                    val size = cursor.getLong(sizeCol).coerceAtLeast(0L)
                    if (size <= 0L) continue
                    totalBytes += size
                    if (list.size >= limit) continue

                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                    val name = cursor.getString(nameCol) ?: "photo_$id.jpg"
                    val width = cursor.getInt(wCol).coerceAtLeast(0)
                    val height = cursor.getInt(hCol).coerceAtLeast(0)
                    val mime = cursor.getString(mimeCol) ?: "image/jpeg"
                    val dateAdded = cursor.getLong(dateCol).coerceAtLeast(0L)
                    val dateTaken = if (takenCol >= 0 && !cursor.isNull(takenCol)) {
                        cursor.getLong(takenCol)
                    } else dateAdded * 1000L
                    val dateMod = if (modCol >= 0 && !cursor.isNull(modCol)) {
                        cursor.getLong(modCol)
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

                    list.add(
                        PhotoMetadata(
                            uriString = uri.toString(),
                            displayName = name,
                            sizeBytes = size,
                            width = width,
                            height = height,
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

        DevicePhotoScanResult(
            photos = list,
            totalPhotoBytes = totalBytes
        )
    }
}
