package com.videoshrink.pro.model

import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class PhotoPreset(
    val title: String,
    val subtitle: String,
    val badge: String,
    val quality: Int,
    val maxLongSidePx: Int?
) {
    HIGH(
        title = "High Quality",
        subtitle = "Sharp 2560px • 88% quality • Great for prints & memories",
        badge = "~45–65% smaller",
        quality = 88,
        maxLongSidePx = 2560
    ),
    MEDIUM(
        title = "Medium Balanced",
        subtitle = "Full HD 1920px • 78% quality • Best everyday savings",
        badge = "~70–85% smaller",
        quality = 78,
        maxLongSidePx = 1920
    ),
    SMALL(
        title = "Small (Max Save)",
        subtitle = "Compact 1280px • 62% quality • Huge storage saver",
        badge = "~85–94% smaller",
        quality = 62,
        maxLongSidePx = 1280
    ),
    TARGET_KB(
        title = "Exact Target Size",
        subtitle = "Auto-tunes quality & size to stay under your KB/MB limit",
        badge = "Exact KB/MB",
        quality = 80,
        maxLongSidePx = 1920
    ),
    CUSTOM(
        title = "Custom Studio",
        subtitle = "Fine-tune quality slider, max resolution & format",
        badge = "Full control",
        quality = 80,
        maxLongSidePx = 1920
    )
}

enum class PhotoFormatOption(val label: String, val extension: String, val mimeType: String) {
    JPEG("JPEG", "jpg", "image/jpeg"),
    WEBP("WebP (Smaller)", "webp", "image/webp"),
    PNG("PNG (Lossless)", "png", "image/png")
}

enum class PhotoMaxDimension(val label: String, val maxPx: Int?) {
    ORIGINAL("Original", null),
    PX_2560("2560 px", 2560),
    PX_1920("1920 px", 1920),
    PX_1280("1280 px", 1280),
    PX_800("800 px", 800)
}

data class PhotoCompressionConfig(
    val preset: PhotoPreset = PhotoPreset.MEDIUM,
    val format: PhotoFormatOption = PhotoFormatOption.JPEG,
    val quality: Int = PhotoPreset.MEDIUM.quality,
    val maxDimension: PhotoMaxDimension = PhotoMaxDimension.PX_1920,
    val targetKb: Int = 500,
    val outputMode: OutputLocationMode = OutputLocationMode.SAME_AS_ORIGINAL,
    val preserveExifMetadata: Boolean = true,
    val stripGpsMetadata: Boolean = false
) {
    companion object {
        fun fromPreset(
            preset: PhotoPreset,
            format: PhotoFormatOption = PhotoFormatOption.JPEG,
            outputMode: OutputLocationMode = OutputLocationMode.SAME_AS_ORIGINAL,
            targetKb: Int = 500
        ): PhotoCompressionConfig {
            val dim = when (preset.maxLongSidePx) {
                2560 -> PhotoMaxDimension.PX_2560
                1920 -> PhotoMaxDimension.PX_1920
                1280 -> PhotoMaxDimension.PX_1280
                800 -> PhotoMaxDimension.PX_800
                else -> PhotoMaxDimension.ORIGINAL
            }
            return PhotoCompressionConfig(
                preset = preset,
                format = format,
                quality = preset.quality,
                maxDimension = dim,
                targetKb = targetKb,
                outputMode = outputMode
            )
        }
    }
}

data class PhotoMetadata(
    val uriString: String,
    val displayName: String,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val mimeType: String = "image/jpeg",
    val dateAddedSec: Long = 0L,
    val dateTakenMs: Long = 0L,
    val dateModifiedSec: Long = 0L,
    val bucketName: String = "",
    val relativePath: String = "",
    val filePath: String = "",
    val mediaStoreUriString: String = ""
) {
    val resolutionLabel: String
        get() = if (width > 0 && height > 0) "${width}×${height}" else "Unknown"
    val folderSummary: String
        get() = relativePath.trimEnd('/').ifBlank { bucketName.ifBlank { "Pictures/VideoShrink" } }
}

data class PhotoEstimateResult(
    val targetWidth: Int,
    val targetHeight: Int,
    val estimatedBytes: Long,
    val estimatedSavingsBytes: Long,
    val estimatedSavingsPercent: Int,
    val willDownscale: Boolean
)

object PhotoEstimator {

    fun computeTargetDimensions(
        width: Int,
        height: Int,
        maxLongSidePx: Int?
    ): Triple<Int, Int, Boolean> {
        if (width <= 0 || height <= 0) return Triple(0, 0, false)
        val longSide = max(width, height)
        if (maxLongSidePx == null || longSide <= maxLongSidePx) {
            return Triple(width, height, false)
        }
        val scale = maxLongSidePx.toDouble() / longSide.toDouble()
        val newW = (width * scale).roundToInt().coerceAtLeast(1)
        val newH = (height * scale).roundToInt().coerceAtLeast(1)
        return Triple(newW, newH, true)
    }

    fun estimate(photo: PhotoMetadata, config: PhotoCompressionConfig): PhotoEstimateResult {
        val (targetW, targetH, downscaled) = computeTargetDimensions(
            width = photo.width,
            height = photo.height,
            maxLongSidePx = config.maxDimension.maxPx
        )

        val estBytes: Long = if (config.preset == PhotoPreset.TARGET_KB) {
            val targetBytes = config.targetKb.toLong().coerceAtLeast(20L) * 1024L
            if (photo.sizeBytes > 0L) minOf(targetBytes, photo.sizeBytes) else targetBytes
        } else {
            val pixels = if (targetW > 0 && targetH > 0) targetW.toLong() * targetH.toLong() else 2_000_000L
            val bytesPerPixel = when (config.format) {
                PhotoFormatOption.PNG -> 1.15
                PhotoFormatOption.WEBP -> 0.045 + (config.quality / 100.0) * 0.16
                PhotoFormatOption.JPEG -> 0.06 + (config.quality / 100.0) * 0.22
            }
            val rawEst = (pixels * bytesPerPixel).roundToLong().coerceAtLeast(8_192L)
            if (photo.sizeBytes > 0L && config.format != PhotoFormatOption.PNG) {
                minOf(rawEst, (photo.sizeBytes * 0.95).roundToLong())
            } else {
                rawEst
            }
        }

        val savings = (photo.sizeBytes - estBytes).coerceAtLeast(0L)
        val pct = if (photo.sizeBytes > 0L) {
            ((savings.toDouble() / photo.sizeBytes.toDouble()) * 100.0).roundToInt().coerceIn(0, 99)
        } else 0

        return PhotoEstimateResult(
            targetWidth = targetW,
            targetHeight = targetH,
            estimatedBytes = estBytes,
            estimatedSavingsBytes = savings,
            estimatedSavingsPercent = pct,
            willDownscale = downscaled
        )
    }
}
