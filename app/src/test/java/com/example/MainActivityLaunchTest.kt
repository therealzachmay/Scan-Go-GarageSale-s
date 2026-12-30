package com.example

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.example.data.model.PosterTemplate
import com.example.data.model.calculateLegibilityScore
import com.example.util.QrCodeGenerator
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MainActivityLaunchTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun coldStart_rendersAuthScreenWithoutCrash() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("google_sign_in_button").assertExists()
        composeRule.onNodeWithTag("auth_privacy_policy_button").assertExists()
    }

    @Test
    fun qrGenerator_createsValidBitmap() {
        val url = "https://project-9aefe9c7-e8c2-484d-8ca.web.app/s/SG-TEST12"
        val bmp = QrCodeGenerator.generateBitmap(url, sizePx = 256)
        assertNotNull(bmp)
        assertTrue(bmp.width >= 256 && bmp.height >= 256)
        val pixels = IntArray(bmp.width * bmp.height)
        bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        val decoded = MultiFormatReader().decode(
            BinaryBitmap(HybridBinarizer(RGBLuminanceSource(bmp.width, bmp.height, pixels)))
        )
        assertEquals(url, decoded.text)
    }

    @Test
    fun blurredPreviewQr_isUnscannableByZxing() {
        val bmp = QrCodeGenerator.generateBlurredPreviewBitmap(sizePx = 420)
        assertEquals(420, bmp.width)
        assertEquals(420, bmp.height)
        val pixels = IntArray(bmp.width * bmp.height)
        bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        val binaryBitmap = BinaryBitmap(
            HybridBinarizer(RGBLuminanceSource(bmp.width, bmp.height, pixels))
        )
        try {
            val result = MultiFormatReader().decode(binaryBitmap)
            fail("Blurred draft preview must NOT be scannable, but decoded: ${result.text}")
        } catch (_: NotFoundException) {
            // Expected: draft preview contains no scannable QR code
        }
    }

    @Test
    fun legibilityScore_scoresShortHeadlineHigh() {
        val score = calculateLegibilityScore(
            title = "GARAGE SALE",
            address = "742 Evergreen Terrace",
            dailyHours = "Sat 8AM-2PM",
            highlights = listOf("Tools", "Bikes"),
            template = PosterTemplate.HIGHWAY_AMBER
        )
        assertTrue("Expected high score for short headline, got ${score.score}", score.score >= 90)
    }
}
