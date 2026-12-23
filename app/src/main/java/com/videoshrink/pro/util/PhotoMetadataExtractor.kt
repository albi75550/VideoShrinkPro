package com.videoshrink.pro.util

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import com.videoshrink.pro.model.CompressionEstimator
import com.videoshrink.pro.model.PhotoMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object PhotoMetadataExtractor {

    suspend fun extract(context: Context, uri: Uri): PhotoMetadata? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val initialBasic = queryNameAndSizeOnly(resolver, uri)
        val mediaUri = MediaStoreUriResolver.resolveMediaStoreUri(
            context = context,
            uri = uri,
            isImage = true,
            displayNameHint = initialBasic.first,
            sizeHint = initialBasic.second
        )
        val cols = queryImageColumns(resolver, mediaUri ?: uri, initialBasic.first, initialBasic.second)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val decodedOk = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            bounds.outWidth > 0 && bounds.outHeight > 0
        }.getOrDefault(false)

        if (!decodedOk) return@withContext null

        val orientation = readExifOrientation(resolver, uri)
        val swapped = orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
            orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
            orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
            orientation == ExifInterface.ORIENTATION_TRANSVERSE

        val width = if (swapped) bounds.outHeight else bounds.outWidth
        val height = if (swapped) bounds.outWidth else bounds.outHeight
        val resolvedSize = if (cols.size > 0L) cols.size else estimateSizeFromFd(resolver, uri)
        val mime = bounds.outMimeType ?: resolver.getType(uri) ?: "image/jpeg"

        PhotoMetadata(
            uriString = uri.toString(),
            displayName = cols.name,
            sizeBytes = resolvedSize,
            width = width,
            height = height,
            mimeType = mime,
            dateAddedSec = cols.dateAddedSec,
            dateTakenMs = cols.dateTakenMs,
            dateModifiedSec = cols.dateModifiedSec,
            bucketName = cols.bucketName,
            relativePath = cols.relativePath,
            filePath = cols.filePath,
            mediaStoreUriString = mediaUri?.toString() ?: ""
        )
    }

    suspend fun loadThumbnail(context: Context, uri: Uri, targetPx: Int = 320): Bitmap? =
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

                var sample = 1
                while ((bounds.outWidth / sample) > targetPx * 2 || (bounds.outHeight / sample) > targetPx * 2) {
                    sample *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                val bmp = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
                    ?: return@runCatching null

                val orientation = readExifOrientation(resolver, uri)
                applyExifOrientation(bmp, orientation)
            }.getOrNull()
        }

    fun readExifOrientation(resolver: ContentResolver, uri: Uri): Int {
        return runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    }

    fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return runCatching {
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated != bitmap) bitmap.recycle()
            rotated
        }.getOrDefault(bitmap)
    }

    private data class QueriedImageColumns(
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
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "photo.jpg"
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
    private fun queryImageColumns(
        resolver: ContentResolver,
        uri: Uri,
        fallbackName: String,
        fallbackSize: Long
    ): QueriedImageColumns {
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
                cols.add(MediaStore.Images.Media.DATE_ADDED)
                cols.add(MediaStore.Images.Media.DATE_TAKEN)
                cols.add(MediaStore.Images.Media.DATE_MODIFIED)
                cols.add(MediaStore.Images.Media.DATA)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cols.add(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                    cols.add(MediaStore.Images.Media.RELATIVE_PATH)
                }
            }
            resolver.query(uri, cols.toTypedArray(), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    val addedIdx = cursor.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
                    val takenIdx = cursor.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
                    val modIdx = cursor.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)
                    val dataIdx = cursor.getColumnIndex(MediaStore.Images.Media.DATA)
                    val bucketIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                    } else -1
                    val relIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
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

        return QueriedImageColumns(
            name = name,
            size = size,
            dateAddedSec = dateAdded,
            dateTakenMs = dateTaken,
            dateModifiedSec = dateModified,
            bucketName = bucket,
            relativePath = CompressionEstimator.deriveRelativePath(relPath, dataPath),
            filePath = dataPath
        )
    }

    private fun estimateSizeFromFd(resolver: ContentResolver, uri: Uri): Long {
        return runCatching {
            resolver.openAssetFileDescriptor(uri, "r")?.use { it.length.coerceAtLeast(0L) } ?: 0L
        }.getOrDefault(0L)
    }
}
