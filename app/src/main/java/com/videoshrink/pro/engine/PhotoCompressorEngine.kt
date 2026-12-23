package com.videoshrink.pro.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import com.videoshrink.pro.model.PhotoCompressionConfig
import com.videoshrink.pro.model.PhotoEstimator
import com.videoshrink.pro.model.PhotoFormatOption
import com.videoshrink.pro.model.PhotoMetadata
import com.videoshrink.pro.model.PhotoPreset
import com.videoshrink.pro.util.PhotoMetadataExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

data class PhotoCompressionOutput(
    val outputFile: File,
    val finalWidth: Int,
    val finalHeight: Int,
    val usedQuality: Int
)

class PhotoCompressorEngine(private val context: Context) {

    suspend fun compress(
        photo: PhotoMetadata,
        config: PhotoCompressionConfig,
        outputTempFile: File
    ): PhotoCompressionOutput = withContext(Dispatchers.IO) {
        if (outputTempFile.exists()) outputTempFile.delete()
        outputTempFile.parentFile?.mkdirs()

        val uri = Uri.parse(photo.uriString)
        val resolver = context.contentResolver

        // 1. Read bounds and safe inSampleSize to prevent OOM on 48MP/108MP photos
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IllegalStateException("Unable to decode image ${photo.displayName}")
        }

        val orientation = PhotoMetadataExtractor.readExifOrientation(resolver, uri)
        val maxLongSide = config.maxDimension.maxPx
        val inSample = if (maxLongSide != null) {
            var s = 1
            val rawLong = max(bounds.outWidth, bounds.outHeight)
            while ((rawLong / (s * 2)) >= maxLongSide) {
                s *= 2
            }
            s
        } else 1

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = inSample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val rawBitmap = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: throw IllegalStateException("Failed to load image bytes")

        val uprightBitmap = PhotoMetadataExtractor.applyExifOrientation(rawBitmap, orientation)

        val (targetW, targetH, downscale) = PhotoEstimator.computeTargetDimensions(
            width = uprightBitmap.width,
            height = uprightBitmap.height,
            maxLongSidePx = maxLongSide
        )

        var workingBitmap = if (downscale && targetW > 0 && targetH > 0 &&
            (targetW != uprightBitmap.width || targetH != uprightBitmap.height)
        ) {
            val scaled = Bitmap.createScaledBitmap(uprightBitmap, targetW, targetH, true)
            if (scaled != uprightBitmap) uprightBitmap.recycle()
            scaled
        } else {
            uprightBitmap
        }

        val compressFormat = resolveCompressFormat(config.format)
        var finalQuality = config.quality.coerceIn(10, 100)

        try {
            if (config.preset == PhotoPreset.TARGET_KB && config.format != PhotoFormatOption.PNG) {
                val targetBytes = config.targetKb.toLong().coerceAtLeast(20L) * 1024L
                var bestBytes = encodeToByteArray(workingBitmap, compressFormat, 90)
                finalQuality = 90

                if (bestBytes.size > targetBytes) {
                    var low = 20
                    var high = 90
                    while (low <= high) {
                        val mid = (low + high) / 2
                        val attempt = encodeToByteArray(workingBitmap, compressFormat, mid)
                        if (attempt.size <= targetBytes) {
                            bestBytes = attempt
                            finalQuality = mid
                            low = mid + 1
                        } else {
                            high = mid - 1
                        }
                    }

                    // If still above target even at quality 20, step dimensions down once or twice
                    var step = 0
                    while (bestBytes.size > targetBytes && step < 3 && max(workingBitmap.width, workingBitmap.height) > 480) {
                        step++
                        val newW = (workingBitmap.width * 0.78f).toInt().coerceAtLeast(320)
                        val newH = (workingBitmap.height * 0.78f).toInt().coerceAtLeast(320)
                        val smaller = Bitmap.createScaledBitmap(workingBitmap, newW, newH, true)
                        if (smaller != workingBitmap) workingBitmap.recycle()
                        workingBitmap = smaller
                        finalQuality = 55
                        bestBytes = encodeToByteArray(workingBitmap, compressFormat, finalQuality)
                        if (bestBytes.size > targetBytes) {
                            finalQuality = 30
                            bestBytes = encodeToByteArray(workingBitmap, compressFormat, finalQuality)
                        }
                    }
                }

                FileOutputStream(outputTempFile).use { it.write(bestBytes) }
            } else {
                FileOutputStream(outputTempFile).use { out ->
                    workingBitmap.compress(compressFormat, finalQuality, out)
                }
            }

            val finalW = workingBitmap.width
            val finalH = workingBitmap.height

            // Preserve EXIF tags (except orientation which is now upright, and GPS if stripped)
            if (config.preserveExifMetadata && config.format != PhotoFormatOption.PNG) {
                copyExifMetadata(
                    resolver = resolver,
                    sourceUri = uri,
                    destFile = outputTempFile,
                    stripGps = config.stripGpsMetadata
                )
            }

            PhotoCompressionOutput(
                outputFile = outputTempFile,
                finalWidth = finalW,
                finalHeight = finalH,
                usedQuality = finalQuality
            )
        } finally {
            if (!workingBitmap.isRecycled) {
                workingBitmap.recycle()
            }
        }
    }

    private fun encodeToByteArray(
        bitmap: Bitmap,
        format: Bitmap.CompressFormat,
        quality: Int
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        bitmap.compress(format, quality, baos)
        return baos.toByteArray()
    }

    @Suppress("DEPRECATION")
    private fun resolveCompressFormat(format: PhotoFormatOption): Bitmap.CompressFormat {
        return when (format) {
            PhotoFormatOption.JPEG -> Bitmap.CompressFormat.JPEG
            PhotoFormatOption.PNG -> Bitmap.CompressFormat.PNG
            PhotoFormatOption.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                Bitmap.CompressFormat.WEBP
            }
        }
    }

    private fun copyExifMetadata(
        resolver: android.content.ContentResolver,
        sourceUri: Uri,
        destFile: File,
        stripGps: Boolean
    ) {
        runCatching {
            val srcExif = resolver.openInputStream(sourceUri)?.use { ExifInterface(it) } ?: return
            val dstExif = ExifInterface(destFile.absolutePath)

            val standardTags = listOf(
                ExifInterface.TAG_DATETIME,
                ExifInterface.TAG_DATETIME_ORIGINAL,
                ExifInterface.TAG_DATETIME_DIGITIZED,
                ExifInterface.TAG_SUBSEC_TIME,
                ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
                ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,
                ExifInterface.TAG_OFFSET_TIME,
                ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
                ExifInterface.TAG_MAKE,
                ExifInterface.TAG_MODEL,
                ExifInterface.TAG_F_NUMBER,
                ExifInterface.TAG_EXPOSURE_TIME,
                ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
                ExifInterface.TAG_FOCAL_LENGTH,
                ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
                ExifInterface.TAG_FLASH,
                ExifInterface.TAG_WHITE_BALANCE,
                ExifInterface.TAG_LENS_MAKE,
                ExifInterface.TAG_LENS_MODEL,
                ExifInterface.TAG_IMAGE_DESCRIPTION,
                ExifInterface.TAG_ARTIST,
                ExifInterface.TAG_COPYRIGHT
            )
            for (tag in standardTags) {
                srcExif.getAttribute(tag)?.let { dstExif.setAttribute(tag, it) }
            }

            if (!stripGps) {
                val gpsTags = listOf(
                    ExifInterface.TAG_GPS_LATITUDE,
                    ExifInterface.TAG_GPS_LATITUDE_REF,
                    ExifInterface.TAG_GPS_LONGITUDE,
                    ExifInterface.TAG_GPS_LONGITUDE_REF,
                    ExifInterface.TAG_GPS_ALTITUDE,
                    ExifInterface.TAG_GPS_ALTITUDE_REF,
                    ExifInterface.TAG_GPS_TIMESTAMP,
                    ExifInterface.TAG_GPS_DATESTAMP
                )
                for (tag in gpsTags) {
                    srcExif.getAttribute(tag)?.let { dstExif.setAttribute(tag, it) }
                }
            }

            // Pixels were already rotated upright
            dstExif.setAttribute(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL.toString()
            )
            dstExif.saveAttributes()
        }
    }
}
