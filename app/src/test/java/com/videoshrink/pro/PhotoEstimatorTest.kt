package com.videoshrink.pro

import com.videoshrink.pro.model.PhotoCompressionConfig
import com.videoshrink.pro.model.PhotoEstimator
import com.videoshrink.pro.model.PhotoFormatOption
import com.videoshrink.pro.model.PhotoMetadata
import com.videoshrink.pro.model.PhotoPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoEstimatorTest {

    private fun sample48MpPhoto() = PhotoMetadata(
        uriString = "content://media/external/images/media/42",
        displayName = "IMG_20261127_120000.jpg",
        sizeBytes = 12L * 1024L * 1024L,
        width = 8000,
        height = 6000
    )

    @Test
    fun `high medium small photo presets shrink monotonically`() {
        val photo = sample48MpPhoto()
        val high = PhotoEstimator.estimate(photo, PhotoCompressionConfig.fromPreset(PhotoPreset.HIGH))
        val medium = PhotoEstimator.estimate(photo, PhotoCompressionConfig.fromPreset(PhotoPreset.MEDIUM))
        val small = PhotoEstimator.estimate(photo, PhotoCompressionConfig.fromPreset(PhotoPreset.SMALL))

        assertTrue(high.estimatedBytes < photo.sizeBytes)
        assertTrue(medium.estimatedBytes < high.estimatedBytes)
        assertTrue(small.estimatedBytes < medium.estimatedBytes)
        assertEquals(2560, high.targetWidth)
        assertEquals(1920, high.targetHeight)
    }

    @Test
    fun `target kb mode caps estimated bytes to requested kb`() {
        val photo = sample48MpPhoto()
        val target = PhotoEstimator.estimate(
            photo,
            PhotoCompressionConfig.fromPreset(PhotoPreset.TARGET_KB, targetKb = 250)
        )
        assertTrue(target.estimatedBytes <= 250L * 1024L)
        assertTrue(target.estimatedSavingsPercent >= 95)
    }

    @Test
    fun `webp estimates smaller than jpeg at same quality`() {
        val photo = sample48MpPhoto()
        val jpeg = PhotoEstimator.estimate(
            photo,
            PhotoCompressionConfig.fromPreset(PhotoPreset.MEDIUM, format = PhotoFormatOption.JPEG)
        )
        val webp = PhotoEstimator.estimate(
            photo,
            PhotoCompressionConfig.fromPreset(PhotoPreset.MEDIUM, format = PhotoFormatOption.WEBP)
        )
        assertTrue(webp.estimatedBytes < jpeg.estimatedBytes)
    }

    @Test
    fun `small photo does not upscale`() {
        val (w, h, downscaled) = PhotoEstimator.computeTargetDimensions(
            width = 1024,
            height = 768,
            maxLongSidePx = 2560
        )
        assertFalse(downscaled)
        assertEquals(1024, w)
        assertEquals(768, h)
    }
}
