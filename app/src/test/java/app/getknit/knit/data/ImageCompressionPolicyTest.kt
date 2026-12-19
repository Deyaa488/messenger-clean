package app.getknit.knit.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageCompressionPolicyTest {
    @Test
    fun `standard preset uses balanced 1024px 72 percent for regular photos`() {
        val enc =
            ImageCompressionPolicy.resolve(
                preset = ImageQualityPreset.STANDARD,
                sourceSizeBytes = 1_800_000L,
                isEdited = false,
                isTallScreenshot = false,
            )
        assertEquals(1024, enc.maxDimension)
        assertEquals(72, enc.jpegQuality)
        assertEquals(72, enc.webpQuality)
        assertFalse(enc.allowOriginalPassThrough)
    }

    @Test
    fun `low quality preset uses 800px 65 percent and keeps tall screenshots readable at 1280px`() {
        val regular =
            ImageCompressionPolicy.resolve(
                preset = ImageQualityPreset.LOW_QUALITY,
                sourceSizeBytes = 1_500_000L,
                isEdited = false,
                isTallScreenshot = false,
            )
        assertEquals(800, regular.maxDimension)
        assertEquals(65, regular.jpegQuality)
        assertFalse(regular.allowOriginalPassThrough)

        val tall =
            ImageCompressionPolicy.resolve(
                preset = ImageQualityPreset.LOW_QUALITY,
                sourceSizeBytes = 900_000L,
                isEdited = false,
                isTallScreenshot = true,
            )
        assertEquals(1280, tall.maxDimension)
        assertEquals(65, tall.jpegQuality)
    }

    @Test
    fun `hd unedited photo under 2_5 MB allows original pass-through`() {
        val enc =
            ImageCompressionPolicy.resolve(
                preset = ImageQualityPreset.HD,
                sourceSizeBytes = 2_400_000L,
                isEdited = false,
            )
        assertTrue(enc.allowOriginalPassThrough)
        assertEquals(ImageCompressionPolicy.HD_ORIGINAL_MAX_DIMENSION, enc.maxDimension)
    }

    @Test
    fun `hd edited photo under 2_5 MB uses 2560px at 96 percent without raw pass-through`() {
        val enc =
            ImageCompressionPolicy.resolve(
                preset = ImageQualityPreset.HD,
                sourceSizeBytes = 1_900_000L,
                isEdited = true,
            )
        assertFalse(enc.allowOriginalPassThrough)
        assertEquals(2560, enc.maxDimension)
        assertEquals(96, enc.jpegQuality)
    }

    @Test
    fun `hd medium and large photos use 2560px at 92 percent`() {
        val medium =
            ImageCompressionPolicy.resolve(
                preset = ImageQualityPreset.HD,
                sourceSizeBytes = 3_500_000L,
                isEdited = false,
            )
        assertFalse(medium.allowOriginalPassThrough)
        assertEquals(2560, medium.maxDimension)
        assertEquals(92, medium.jpegQuality)

        val large =
            ImageCompressionPolicy.resolve(
                preset = ImageQualityPreset.HD,
                sourceSizeBytes = 9_200_000L,
                isEdited = false,
            )
        assertFalse(large.allowOriginalPassThrough)
        assertEquals(2560, large.maxDimension)
        assertEquals(92, large.jpegQuality)
    }

    @Test
    fun `isTallScreenshot detects tall mobile aspect ratios accurately`() {
        assertTrue(ImageCompressionPolicy.isTallScreenshot(1080, 2400))
        assertTrue(ImageCompressionPolicy.isTallScreenshot(2400, 1080))
        assertFalse(ImageCompressionPolicy.isTallScreenshot(1080, 1920))
        assertFalse(ImageCompressionPolicy.isTallScreenshot(4000, 3000))
    }
}
