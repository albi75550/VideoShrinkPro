package com.videoshrink.pro.model

import androidx.media3.common.MimeTypes
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class StudioMode(val label: String) {
    QUALITY("Quality Tiers"),
    TARGET_MB("Target MB"),
    SOCIAL("Social Apps"),
    AUDIO_ONLY("Audio M4A")
}

enum class OutputLocationMode(val title: String, val subtitle: String) {
    SAME_AS_ORIGINAL(
        title = "Same Folder as Original",
        subtitle = "Saves compressed copy in original path with original metadata"
    ),
    REPLACE_ORIGINAL(
        title = "Compress & Replace Original",
        subtitle = "Overwrites original file in-place (same path, name & metadata)"
    ),
    VIDEOSHRINK_FOLDER(
        title = "Movies/VideoShrink Folder",
        subtitle = "Saves all outputs together in Movies/VideoShrink"
    ),
    APP_PRIVATE(
        title = "App Private Storage",
        subtitle = "Keep inside app storage only (hidden from Gallery)"
    )
}

enum class CompressionPreset(
    val title: String,
    val subtitle: String,
    val badge: String,
    val targetShortSide: Int?,
    val defaultVideoBitrateBps: Int,
    val defaultAudioBitrateBps: Int,
    val maxFps: Int?,
    val maxTargetMb: Float? = null,
    val defaultAspectRatio: AspectRatioOption = AspectRatioOption.ORIGINAL,
    val isAudioOnly: Boolean = false
) {
    HIGH(
        title = "High Quality",
        subtitle = "Crisp visual clarity • Ideal for memories & 4K→1080p",
        badge = "~35–50% smaller",
        targetShortSide = 1080,
        defaultVideoBitrateBps = 4_200_000,
        defaultAudioBitrateBps = 160_000,
        maxFps = null
    ),
    MEDIUM(
        title = "Medium Balanced",
        subtitle = "Sharp 720p HD • Best balance of size & quality",
        badge = "~60–75% smaller",
        targetShortSide = 720,
        defaultVideoBitrateBps = 1_800_000,
        defaultAudioBitrateBps = 128_000,
        maxFps = 30
    ),
    SMALL(
        title = "Small (Max Save)",
        subtitle = "Compact 480p • Maximum mobile storage savings",
        badge = "~80–90% smaller",
        targetShortSide = 480,
        defaultVideoBitrateBps = 750_000,
        defaultAudioBitrateBps = 96_000,
        maxFps = 30
    ),
    CUSTOM(
        title = "Custom Studio",
        subtitle = "Fine-tune resolution, bitrate, codec, FPS, crop & speed",
        badge = "Full control",
        targetShortSide = 720,
        defaultVideoBitrateBps = 2_000_000,
        defaultAudioBitrateBps = 128_000,
        maxFps = 30
    ),
    TARGET_SIZE(
        title = "Exact Target Size",
        subtitle = "Auto-calculates bitrate & resolution to hit your MB limit",
        badge = "Exact MB fit",
        targetShortSide = 720,
        defaultVideoBitrateBps = 1_500_000,
        defaultAudioBitrateBps = 96_000,
        maxFps = 30,
        maxTargetMb = 16f
    ),
    WHATSAPP(
        title = "WhatsApp Share",
        subtitle = "Fits comfortably under 16 MB for fast sending",
        badge = "< 16 MB",
        targetShortSide = 480,
        defaultVideoBitrateBps = 1_100_000,
        defaultAudioBitrateBps = 96_000,
        maxFps = 30,
        maxTargetMb = 15.5f
    ),
    DISCORD(
        title = "Discord Free Tier",
        subtitle = "Fits cleanly under 10 MB upload limit",
        badge = "< 10 MB",
        targetShortSide = 480,
        defaultVideoBitrateBps = 800_000,
        defaultAudioBitrateBps = 96_000,
        maxFps = 30,
        maxTargetMb = 9.5f
    ),
    TELEGRAM(
        title = "Telegram HD",
        subtitle = "Smooth 720p H.264 optimized for fast streaming",
        badge = "720p Stream",
        targetShortSide = 720,
        defaultVideoBitrateBps = 1_600_000,
        defaultAudioBitrateBps = 128_000,
        maxFps = 30
    ),
    INSTAGRAM_REELS(
        title = "Reels / Shorts (9:16)",
        subtitle = "Vertical 9:16 crop at crisp 1080p 30fps",
        badge = "9:16 Crop",
        targetShortSide = 1080,
        defaultVideoBitrateBps = 3_500_000,
        defaultAudioBitrateBps = 160_000,
        maxFps = 30,
        defaultAspectRatio = AspectRatioOption.RATIO_9_16
    ),
    AUDIO_ONLY(
        title = "Extract Audio (M4A)",
        subtitle = "Removes video track & saves crisp AAC audio only",
        badge = "~92% smaller",
        targetShortSide = null,
        defaultVideoBitrateBps = 0,
        defaultAudioBitrateBps = 128_000,
        maxFps = null,
        isAudioOnly = true
    )
}

enum class VideoCodecOption(val label: String, val mimeType: String, val efficiencyFactor: Float) {
    H264("H.264 (Universal)", MimeTypes.VIDEO_H264, 1.0f),
    H265("H.265 / HEVC (Smaller)", MimeTypes.VIDEO_H265, 0.72f)
}

enum class ResolutionCap(val label: String, val shortSidePx: Int?) {
    ORIGINAL("Original", null),
    P1080("1080p", 1080),
    P720("720p", 720),
    P480("480p", 480),
    P360("360p", 360)
}

enum class FpsCap(val label: String, val fps: Int?) {
    ORIGINAL("Original", null),
    FPS_30("30 fps", 30),
    FPS_24("24 fps", 24)
}

enum class AspectRatioOption(val label: String, val ratio: Float?) {
    ORIGINAL("Original", null),
    RATIO_16_9("16:9", 16f / 9f),
    RATIO_9_16("9:16", 9f / 16f),
    RATIO_1_1("1:1", 1f),
    RATIO_4_5("4:5", 4f / 5f)
}

enum class SpeedOption(val label: String, val multiplier: Float) {
    X0_5("0.5×", 0.5f),
    X1_0("1.0×", 1.0f),
    X1_5("1.5×", 1.5f),
    X2_0("2.0×", 2.0f),
    X4_0("4.0×", 4.0f)
}

data class CompressionConfig(
    val studioMode: StudioMode = StudioMode.QUALITY,
    val preset: CompressionPreset = CompressionPreset.MEDIUM,
    val targetSizeMb: Float = 16f,
    val resolutionCap: ResolutionCap = ResolutionCap.P720,
    val videoBitrateBps: Int = CompressionPreset.MEDIUM.defaultVideoBitrateBps,
    val audioBitrateBps: Int = CompressionPreset.MEDIUM.defaultAudioBitrateBps,
    val codec: VideoCodecOption = VideoCodecOption.H264,
    val fpsCap: FpsCap = FpsCap.FPS_30,
    val aspectRatio: AspectRatioOption = AspectRatioOption.ORIGINAL,
    val speed: SpeedOption = SpeedOption.X1_0,
    val removeAudio: Boolean = false,
    val audioOnly: Boolean = false,
    val skipAlreadyOptimized: Boolean = false,
    val preserveOriginalDate: Boolean = true,
    val stripGpsMetadata: Boolean = false,
    val outputMode: OutputLocationMode = OutputLocationMode.SAME_AS_ORIGINAL,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long? = null
) {
    val saveToGallery: Boolean
        get() = outputMode != OutputLocationMode.APP_PRIVATE

    companion object {
        fun fromPreset(
            preset: CompressionPreset,
            codec: VideoCodecOption = VideoCodecOption.H264,
            outputMode: OutputLocationMode = OutputLocationMode.SAME_AS_ORIGINAL,
            targetSizeMb: Float = preset.maxTargetMb ?: 16f
        ): CompressionConfig {
            val resCap = when (preset.targetShortSide) {
                1080 -> ResolutionCap.P1080
                720 -> ResolutionCap.P720
                480 -> ResolutionCap.P480
                360 -> ResolutionCap.P360
                else -> ResolutionCap.ORIGINAL
            }
            val fpsCap = when (preset.maxFps) {
                30 -> FpsCap.FPS_30
                24 -> FpsCap.FPS_24
                else -> FpsCap.ORIGINAL
            }
            val mode = when (preset) {
                CompressionPreset.TARGET_SIZE -> StudioMode.TARGET_MB
                CompressionPreset.WHATSAPP,
                CompressionPreset.DISCORD,
                CompressionPreset.TELEGRAM,
                CompressionPreset.INSTAGRAM_REELS -> StudioMode.SOCIAL
                CompressionPreset.AUDIO_ONLY -> StudioMode.AUDIO_ONLY
                else -> StudioMode.QUALITY
            }
            return CompressionConfig(
                studioMode = mode,
                preset = preset,
                targetSizeMb = targetSizeMb,
                resolutionCap = resCap,
                videoBitrateBps = preset.defaultVideoBitrateBps,
                audioBitrateBps = preset.defaultAudioBitrateBps,
                codec = codec,
                fpsCap = fpsCap,
                aspectRatio = preset.defaultAspectRatio,
                speed = SpeedOption.X1_0,
                removeAudio = false,
                audioOnly = preset.isAudioOnly,
                outputMode = outputMode
            )
        }
    }
}

data class VideoMetadata(
    val uriString: String,
    val displayName: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val bitrateBps: Int,
    val fps: Float,
    val mimeType: String = "video/mp4",
    val dateAddedSec: Long = 0L,
    val dateTakenMs: Long = 0L,
    val dateModifiedSec: Long = 0L,
    val bucketName: String = "",
    val relativePath: String = "",
    val filePath: String = "",
    val locationIso6709: String? = null,
    val mediaStoreUriString: String = "",
    val perItemPresetOverride: CompressionPreset? = null
) {
    val shortSide: Int get() = minOf(width, height).coerceAtLeast(0)
    val resolutionLabel: String
        get() = if (width > 0 && height > 0) "${width}×${height}" else "Unknown"
    val folderSummary: String
        get() = relativePath.trimEnd('/').ifBlank { bucketName.ifBlank { "Movies/VideoShrink" } }
}

enum class CompressionJobState {
    IDLE,
    RUNNING,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class CompressionProgress(
    val state: CompressionJobState = CompressionJobState.IDLE,
    val currentIndex: Int = 0,
    val totalCount: Int = 0,
    val currentFileName: String = "",
    val percent: Int = 0,
    val elapsedMs: Long = 0L,
    val estimatedRemainingMs: Long = 0L,
    val skippedCount: Int = 0,
    val errorMessage: String? = null,
    val lastCompletedRecord: CompressionRecord? = null,
    val batchRecords: List<CompressionRecord> = emptyList()
)

data class CompressionRecord(
    val id: String,
    val originalName: String,
    val originalUri: String,
    val originalSizeBytes: Long,
    val outputUri: String,
    val outputDisplayName: String,
    val compressedSizeBytes: Long,
    val presetTitle: String,
    val outputResolution: String,
    val codecLabel: String,
    val durationMs: Long,
    val createdAtMs: Long,
    val savedToGallery: Boolean,
    val isAudioOnly: Boolean = false,
    val outputFolderLabel: String = "Movies/VideoShrink",
    val replacedOriginal: Boolean = false,
    val isPhoto: Boolean = false,
    val replaceNote: String? = null
) {
    val savedBytes: Long get() = (originalSizeBytes - compressedSizeBytes).coerceAtLeast(0L)
    val savedPercent: Int
        get() = if (originalSizeBytes > 0L) {
            (((originalSizeBytes - compressedSizeBytes).toDouble() / originalSizeBytes.toDouble()) * 100.0)
                .roundToInt()
                .coerceIn(0, 99)
        } else 0
}

data class EstimateResult(
    val effectiveVideoBitrateBps: Int,
    val effectiveAudioBitrateBps: Int,
    val effectiveResolutionCap: ResolutionCap,
    val estimatedBytes: Long,
    val estimatedSavingsBytes: Long,
    val estimatedSavingsPercent: Int,
    val targetWidth: Int,
    val targetHeight: Int,
    val willDownscale: Boolean,
    val isAlreadyOptimized: Boolean,
    val optimizationNote: String? = null,
    val isAudioOnly: Boolean = false
)

object CompressionEstimator {

    fun resolveConfigForVideo(video: VideoMetadata, baseConfig: CompressionConfig): CompressionConfig {
        val override = video.perItemPresetOverride ?: return baseConfig
        return CompressionConfig.fromPreset(
            preset = override,
            codec = baseConfig.codec,
            outputMode = baseConfig.outputMode,
            targetSizeMb = baseConfig.targetSizeMb
        ).copy(
            removeAudio = baseConfig.removeAudio && !override.isAudioOnly,
            skipAlreadyOptimized = baseConfig.skipAlreadyOptimized,
            preserveOriginalDate = baseConfig.preserveOriginalDate,
            stripGpsMetadata = baseConfig.stripGpsMetadata
        )
    }

    fun parseIso6709Location(location: String?): Pair<Float, Float>? {
        if (location.isNullOrBlank()) return null
        val match = Regex("""([+-]\d+(?:\.\d+)?)([+-]\d+(?:\.\d+)?)""").find(location.trim()) ?: return null
        val lat = match.groupValues[1].toFloatOrNull() ?: return null
        val lon = match.groupValues[2].toFloatOrNull() ?: return null
        if (lat !in -90f..90f || lon !in -180f..180f) return null
        return lat to lon
    }

    fun deriveRelativePath(relativePath: String?, dataPath: String?): String {
        val rel = relativePath?.trim()?.replace('\\', '/') ?: ""
        if (rel.isNotBlank()) return if (rel.endsWith("/")) rel else "$rel/"
        val data = dataPath?.trim()?.replace('\\', '/') ?: ""
        if (data.isBlank()) return ""
        val marker = "/0/"
        val idx = data.indexOf(marker)
        if (idx >= 0) {
            val sub = data.substring(idx + marker.length)
            val parent = sub.substringBeforeLast('/', "")
            if (parent.isNotBlank()) return "$parent/"
        }
        return ""
    }

    fun estimate(video: VideoMetadata, config: CompressionConfig): EstimateResult {
        val trimStart = config.trimStartMs.coerceIn(0L, video.durationMs)
        val trimEnd = (config.trimEndMs ?: video.durationMs).coerceIn(trimStart, video.durationMs)
        val trimmedDurationMs = (trimEnd - trimStart).coerceAtLeast(1_000L)
        val effectiveDurationMs = (trimmedDurationMs / config.speed.multiplier.toDouble())
            .roundToLong()
            .coerceAtLeast(500L)

        if (config.audioOnly || config.preset == CompressionPreset.AUDIO_ONLY) {
            val audioBps = config.audioBitrateBps.coerceIn(64_000, 256_000)
            val estBytes = (((audioBps.toLong() * effectiveDurationMs) / 8_000.0) * 1.02)
                .roundToLong()
                .coerceAtLeast(8_192L)
            val savings = (video.sizeBytes - estBytes).coerceAtLeast(0L)
            val pct = if (video.sizeBytes > 0L) {
                ((savings.toDouble() / video.sizeBytes.toDouble()) * 100.0).roundToInt().coerceIn(0, 99)
            } else 0
            return EstimateResult(
                effectiveVideoBitrateBps = 0,
                effectiveAudioBitrateBps = audioBps,
                effectiveResolutionCap = ResolutionCap.ORIGINAL,
                estimatedBytes = estBytes,
                estimatedSavingsBytes = savings,
                estimatedSavingsPercent = pct,
                targetWidth = 0,
                targetHeight = 0,
                willDownscale = false,
                isAlreadyOptimized = false,
                isAudioOnly = true
            )
        }

        val sourceBitrate = if (video.bitrateBps > 0) video.bitrateBps else {
            if (video.durationMs > 0) ((video.sizeBytes * 8.0 * 1000.0) / video.durationMs).roundToInt()
            else 4_000_000
        }

        val effectiveAudioBitrate = if (config.removeAudio) 0 else config.audioBitrateBps

        val isTargetSizeDriven = config.preset == CompressionPreset.TARGET_SIZE ||
            config.preset == CompressionPreset.WHATSAPP ||
            config.preset == CompressionPreset.DISCORD

        val effectiveVideoBitrate: Int
        val resolvedResCap: ResolutionCap

        if (isTargetSizeDriven) {
            val targetMb = when (config.preset) {
                CompressionPreset.WHATSAPP -> 15.5f
                CompressionPreset.DISCORD -> 9.5f
                else -> config.targetSizeMb.coerceAtLeast(1f)
            }
            val targetBytes = (targetMb * 1024.0 * 1024.0 * 0.96).roundToLong()
            val totalAllowedBps = ((targetBytes * 8_000.0) / effectiveDurationMs.toDouble()).roundToLong()
            val rawVideoBps = (totalAllowedBps - effectiveAudioBitrate).coerceAtLeast(180_000L)
            val ceiling = (sourceBitrate * 0.92).roundToLong().coerceAtLeast(180_000L)
            effectiveVideoBitrate = min(rawVideoBps, ceiling).toInt().coerceIn(180_000, 12_000_000)

            resolvedResCap = when {
                effectiveVideoBitrate < 550_000 -> ResolutionCap.P360
                effectiveVideoBitrate < 1_150_000 -> ResolutionCap.P480
                effectiveVideoBitrate < 2_400_000 -> ResolutionCap.P720
                else -> ResolutionCap.P1080
            }
        } else {
            val codecScaledTarget = (config.videoBitrateBps * config.codec.efficiencyFactor).roundToInt()
            effectiveVideoBitrate = if (config.preset == CompressionPreset.CUSTOM) {
                codecScaledTarget.coerceAtLeast(200_000)
            } else {
                val ceiling = (sourceBitrate * 0.85f).roundToInt().coerceAtLeast(250_000)
                min(codecScaledTarget, ceiling).coerceAtLeast(250_000)
            }
            resolvedResCap = config.resolutionCap
        }

        val totalBps = effectiveVideoBitrate.toLong() + effectiveAudioBitrate.toLong()
        val rawEstimatedBytes = ((totalBps * effectiveDurationMs) / 8_000.0).roundToLong()
        val containerEstimatedBytes = (rawEstimatedBytes * 1.02).roundToLong().coerceAtLeast(16_384L)

        val (targetW, targetH, downscaled) = computeTargetDimensions(
            width = video.width,
            height = video.height,
            targetShortSide = resolvedResCap.shortSidePx,
            aspectRatio = config.aspectRatio.ratio
        )

        val estimatedSavings = (video.sizeBytes - containerEstimatedBytes).coerceAtLeast(0L)
        val savingsPercent = if (video.sizeBytes > 0L) {
            ((estimatedSavings.toDouble() / video.sizeBytes.toDouble()) * 100.0)
                .roundToInt()
                .coerceIn(0, 99)
        } else 0

        val isEditingClip = trimStart > 0L ||
            (config.trimEndMs != null && config.trimEndMs < video.durationMs - 500L) ||
            config.speed != SpeedOption.X1_0 ||
            config.aspectRatio != AspectRatioOption.ORIGINAL ||
            config.removeAudio

        val alreadyOptimized = !isEditingClip &&
            video.sizeBytes > 0L &&
            (containerEstimatedBytes >= (video.sizeBytes * 0.92).roundToLong() || savingsPercent < 8)

        val note = if (alreadyOptimized) {
            "This video is already compact (${formatBitrate(sourceBitrate)}). Try Small, Target MB, or Audio Only to save more."
        } else null

        return EstimateResult(
            effectiveVideoBitrateBps = effectiveVideoBitrate,
            effectiveAudioBitrateBps = effectiveAudioBitrate,
            effectiveResolutionCap = resolvedResCap,
            estimatedBytes = containerEstimatedBytes,
            estimatedSavingsBytes = estimatedSavings,
            estimatedSavingsPercent = savingsPercent,
            targetWidth = targetW,
            targetHeight = targetH,
            willDownscale = downscaled,
            isAlreadyOptimized = alreadyOptimized,
            optimizationNote = note,
            isAudioOnly = false
        )
    }

    fun computeTargetDimensions(
        width: Int,
        height: Int,
        targetShortSide: Int?,
        aspectRatio: Float? = null
    ): Triple<Int, Int, Boolean> {
        if (width <= 0 || height <= 0) return Triple(0, 0, false)
        var baseW = width
        var baseH = height
        if (aspectRatio != null && aspectRatio > 0f) {
            val currentRatio = width.toFloat() / height.toFloat()
            if (currentRatio > aspectRatio) {
                baseW = (height * aspectRatio).roundToInt()
            } else {
                baseH = (width / aspectRatio).roundToInt()
            }
        }
        val shortSide = min(baseW, baseH)
        if (targetShortSide == null || shortSide <= targetShortSide) {
            return Triple(makeEven(baseW), makeEven(baseH), aspectRatio != null)
        }
        val scale = targetShortSide.toDouble() / shortSide.toDouble()
        val newW = makeEven((baseW * scale).roundToInt().coerceAtLeast(160))
        val newH = makeEven((baseH * scale).roundToInt().coerceAtLeast(160))
        return Triple(newW, newH, true)
    }

    private fun makeEven(value: Int): Int = if (value % 2 == 0) value else (value - 1).coerceAtLeast(2)

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatBitrate(bps: Int): String {
        return when {
            bps >= 1_000_000 -> String.format(Locale.US, "%.1f Mbps", bps / 1_000_000.0)
            bps >= 1_000 -> "${bps / 1_000} kbps"
            else -> "$bps bps"
        }
    }
}
