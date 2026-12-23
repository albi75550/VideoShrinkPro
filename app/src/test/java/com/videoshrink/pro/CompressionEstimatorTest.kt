package com.videoshrink.pro

import com.videoshrink.pro.model.AspectRatioOption
import com.videoshrink.pro.model.CompressionConfig
import com.videoshrink.pro.model.CompressionEstimator
import com.videoshrink.pro.model.CompressionPreset
import com.videoshrink.pro.model.OutputLocationMode
import com.videoshrink.pro.model.SpeedOption
import com.videoshrink.pro.model.VideoCodecOption
import com.videoshrink.pro.model.VideoMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompressionEstimatorTest {

    private fun sample4kLandscape() = VideoMetadata(
        uriString = "content://media/external/video/media/1",
        displayName = "vacation_4k.mp4",
        sizeBytes = 240L * 1024L * 1024L,
        durationMs = 60_000L,
        width = 3840,
        height = 2160,
        bitrateBps = 32_000_000,
        fps = 60f
    )

    @Test
    fun `high medium small presets produce monotonically smaller estimated sizes`() {
        val video = sample4kLandscape()
        val high = CompressionEstimator.estimate(video, CompressionConfig.fromPreset(CompressionPreset.HIGH))
        val medium = CompressionEstimator.estimate(video, CompressionConfig.fromPreset(CompressionPreset.MEDIUM))
        val small = CompressionEstimator.estimate(video, CompressionConfig.fromPreset(CompressionPreset.SMALL))

        assertTrue(high.estimatedBytes < video.sizeBytes)
        assertTrue(medium.estimatedBytes < high.estimatedBytes)
        assertTrue(small.estimatedBytes < medium.estimatedBytes)
        assertTrue(small.estimatedSavingsPercent > medium.estimatedSavingsPercent)
        assertTrue(medium.estimatedSavingsPercent > high.estimatedSavingsPercent)
    }

    @Test
    fun `exact target mb and discord presets stay within target budget`() {
        val video = sample4kLandscape()
        val target10Mb = CompressionEstimator.estimate(
            video,
            CompressionConfig.fromPreset(CompressionPreset.TARGET_SIZE, targetSizeMb = 10f)
        )
        val discord = CompressionEstimator.estimate(
            video,
            CompressionConfig.fromPreset(CompressionPreset.DISCORD)
        )

        assertTrue(target10Mb.estimatedBytes <= 10L * 1024L * 1024L)
        assertTrue(discord.estimatedBytes <= 10L * 1024L * 1024L)
    }

    @Test
    fun `audio only mode removes video bitrate and saves over 90 percent`() {
        val video = sample4kLandscape()
        val audioOnly = CompressionEstimator.estimate(
            video,
            CompressionConfig.fromPreset(CompressionPreset.AUDIO_ONLY)
        )
        assertTrue(audioOnly.isAudioOnly)
        assertEquals(0, audioOnly.effectiveVideoBitrateBps)
        assertTrue(audioOnly.estimatedSavingsPercent >= 90)
    }

    @Test
    fun `portrait video downscales using short side and keeps even dimensions`() {
        val (w, h, downscaled) = CompressionEstimator.computeTargetDimensions(
            width = 1081,
            height = 1921,
            targetShortSide = 720
        )
        assertTrue(downscaled)
        assertEquals(0, w % 2)
        assertEquals(0, h % 2)
        assertEquals(720, w)
        assertTrue(h in 1278..1282)
    }

    @Test
    fun `aspect ratio crop produces expected portrait 9 by 16 even dimensions`() {
        val (w, h, downscaled) = CompressionEstimator.computeTargetDimensions(
            width = 1920,
            height = 1080,
            targetShortSide = 720,
            aspectRatio = AspectRatioOption.RATIO_9_16.ratio
        )
        assertTrue(downscaled)
        assertEquals(0, w % 2)
        assertEquals(0, h % 2)
        assertTrue(h > w)
    }

    @Test
    fun `small video does not upscale when target short side is larger`() {
        val (w, h, downscaled) = CompressionEstimator.computeTargetDimensions(
            width = 640,
            height = 480,
            targetShortSide = 1080
        )
        assertFalse(downscaled)
        assertEquals(640, w)
        assertEquals(480, h)
    }

    @Test
    fun `hevc codec and mute audio further reduce estimated size`() {
        val video = sample4kLandscape()
        val base = CompressionEstimator.estimate(
            video,
            CompressionConfig.fromPreset(CompressionPreset.MEDIUM, codec = VideoCodecOption.H264)
        )
        val hevcMuted = CompressionEstimator.estimate(
            video,
            CompressionConfig.fromPreset(CompressionPreset.MEDIUM, codec = VideoCodecOption.H265)
                .copy(removeAudio = true)
        )
        assertTrue(hevcMuted.estimatedBytes < base.estimatedBytes)
        assertEquals(0, hevcMuted.effectiveAudioBitrateBps)
    }

    @Test
    fun `trimming and 2x speed reduce estimated output size`() {
        val video = sample4kLandscape()
        val full = CompressionEstimator.estimate(
            video,
            CompressionConfig.fromPreset(CompressionPreset.MEDIUM)
        )
        val halfTrim = CompressionEstimator.estimate(
            video,
            CompressionConfig.fromPreset(CompressionPreset.MEDIUM).copy(trimStartMs = 15_000L, trimEndMs = 45_000L)
        )
        val doubleSpeed = CompressionEstimator.estimate(
            video,
            CompressionConfig.fromPreset(CompressionPreset.MEDIUM).copy(speed = SpeedOption.X2_0)
        )
        assertTrue(halfTrim.estimatedBytes < (full.estimatedBytes * 0.6).toLong())
        assertTrue(doubleSpeed.estimatedBytes < (full.estimatedBytes * 0.6).toLong())
    }

    @Test
    fun `already optimized guard flags tiny low-bitrate video`() {
        val tiny = VideoMetadata(
            uriString = "content://media/external/video/media/9",
            displayName = "tiny_clip.mp4",
            sizeBytes = 2_000_000L, // ~266 kbps for 60s
            durationMs = 60_000L,
            width = 640,
            height = 360,
            bitrateBps = 266_000,
            fps = 24f
        )
        val highEst = CompressionEstimator.estimate(tiny, CompressionConfig.fromPreset(CompressionPreset.HIGH))
        assertTrue(highEst.isAlreadyOptimized)
    }

    @Test
    fun `per item preset override takes precedence over global preset`() {
        val video = sample4kLandscape().copy(perItemPresetOverride = CompressionPreset.SMALL)
        val globalHigh = CompressionConfig.fromPreset(CompressionPreset.HIGH)
        val resolved = CompressionEstimator.resolveConfigForVideo(video, globalHigh)
        assertEquals(CompressionPreset.SMALL, resolved.preset)
    }

    @Test
    fun `format helpers produce readable output`() {
        assertEquals("0 B", CompressionEstimator.formatBytes(0))
        assertEquals("1.0 MB", CompressionEstimator.formatBytes(1024L * 1024L))
        assertEquals("01:05", CompressionEstimator.formatDuration(65_000L))
        assertEquals("1:01:05", CompressionEstimator.formatDuration(3_665_000L))
        assertEquals("2.5 Mbps", CompressionEstimator.formatBitrate(2_500_000))
    }

    @Test
    fun `iso6709 location parser and relative path helper work accurately`() {
        val parsed = CompressionEstimator.parseIso6709Location("+23.8103+090.4125/")
        assertEquals(23.8103f, parsed!!.first, 0.001f)
        assertEquals(90.4125f, parsed.second, 0.001f)
        assertEquals(null, CompressionEstimator.parseIso6709Location("invalid"))

        assertEquals("DCIM/Camera/", CompressionEstimator.deriveRelativePath("DCIM/Camera", null))
        assertEquals(
            "Movies/Instagram/",
            CompressionEstimator.deriveRelativePath(null, "/storage/emulated/0/Movies/Instagram/clip.mp4")
        )
    }

    @Test
    fun `per item override preserves replace original output mode`() {
        val video = sample4kLandscape().copy(perItemPresetOverride = CompressionPreset.SMALL)
        val base = CompressionConfig.fromPreset(
            preset = CompressionPreset.MEDIUM,
            outputMode = OutputLocationMode.REPLACE_ORIGINAL
        )
        val resolved = CompressionEstimator.resolveConfigForVideo(video, base)
        assertEquals(OutputLocationMode.REPLACE_ORIGINAL, resolved.outputMode)
        assertEquals(CompressionPreset.SMALL, resolved.preset)
    }
}
