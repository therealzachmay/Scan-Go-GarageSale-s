package com.example.util

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlin.random.Random

object QrCodeGenerator {
    /**
     * Generates a high-contrast QR bitmap using ErrorCorrectionLevel.H (30% damage recovery)
     * so posters remain scannable despite glare, tape edges, or outdoor rain droplets.
     */
    fun generateBitmap(
        content: String,
        sizePx: Int = 640,
        quietZoneModules: Int = 3,
        foregroundColor: Int = Color.BLACK,
        backgroundColor: Int = Color.WHITE
    ): Bitmap {
        require(content.isNotBlank()) { "QR content must not be blank for a live QR code." }
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.H,
            EncodeHintType.MARGIN to quietZoneModules,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val matrix = QRCodeWriter().encode(
            content,
            BarcodeFormat.QR_CODE,
            sizePx,
            sizePx,
            hints
        )
        val width = matrix.width
        val height = matrix.height
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val offset = y * width
            for (x in 0 until width) {
                pixels[offset + x] = if (matrix.get(x, y)) foregroundColor else backgroundColor
            }
        }
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
    }

    /**
     * Generates a heavily blurred, frosted placeholder graphic for unpaid draft previews.
     * Contains NO real QR matrix, NO finder patterns, and NO encoded URL so it cannot be
     * scanned by any camera or decoder on any Android API level.
     */
    fun generateBlurredPreviewBitmap(sizePx: Int = 420): Bitmap {
        val gridSize = 19
        val rng = Random(0x5A1E_7200)
        val gridPixels = IntArray(gridSize * gridSize)
        val bg = Color.rgb(248, 250, 252)
        val darkSlate = Color.rgb(51, 65, 85)
        val midSlate = Color.rgb(100, 116, 139)
        val softSlate = Color.rgb(148, 163, 184)

        for (y in 0 until gridSize) {
            for (x in 0 until gridSize) {
                val isBorder = x == 0 || y == 0 || x == gridSize - 1 || y == gridSize - 1
                val inCornerZone =
                    (x in 1..4 && y in 1..4) ||
                        (x in (gridSize - 5) until (gridSize - 1) && y in 1..4) ||
                        (x in 1..4 && y in (gridSize - 5) until (gridSize - 1))
                gridPixels[y * gridSize + x] = when {
                    isBorder -> bg
                    inCornerZone -> if (rng.nextFloat() < 0.58f) midSlate else softSlate
                    else -> when {
                        rng.nextFloat() < 0.30f -> darkSlate
                        rng.nextFloat() < 0.45f -> midSlate
                        else -> bg
                    }
                }
            }
        }

        val gridBitmap = Bitmap.createBitmap(gridSize, gridSize, Bitmap.Config.ARGB_8888).apply {
            setPixels(gridPixels, 0, gridSize, 0, 0, gridSize, gridSize)
        }

        val blurDim = 96
        val workBitmap = Bitmap.createScaledBitmap(gridBitmap, blurDim, blurDim, true)
        gridBitmap.recycle()

        val blurredPixels = IntArray(blurDim * blurDim)
        workBitmap.getPixels(blurredPixels, 0, blurDim, 0, 0, blurDim, blurDim)
        workBitmap.recycle()

        // Three separable box-blur passes emulate a heavy Gaussian blur on all API levels.
        val temp = IntArray(blurredPixels.size)
        repeat(3) {
            boxBlurPass(blurredPixels, temp, blurDim, blurDim, radius = 5, horizontal = true)
            boxBlurPass(temp, blurredPixels, blurDim, blurDim, radius = 5, horizontal = false)
        }

        // Frost slightly toward off-white so it reads unmistakably as obscured/locked.
        for (i in blurredPixels.indices) {
            val c = blurredPixels[i]
            val r = (Color.red(c) * 0.72f + 248f * 0.28f).toInt().coerceIn(0, 255)
            val g = (Color.green(c) * 0.72f + 250f * 0.28f).toInt().coerceIn(0, 255)
            val b = (Color.blue(c) * 0.72f + 252f * 0.28f).toInt().coerceIn(0, 255)
            blurredPixels[i] = Color.rgb(r, g, b)
        }

        val softBitmap = Bitmap.createBitmap(blurDim, blurDim, Bitmap.Config.ARGB_8888).apply {
            setPixels(blurredPixels, 0, blurDim, 0, 0, blurDim, blurDim)
        }
        val finalBitmap = Bitmap.createScaledBitmap(softBitmap, sizePx, sizePx, true)
        if (finalBitmap !== softBitmap) {
            softBitmap.recycle()
        }
        return finalBitmap
    }

    private fun boxBlurPass(
        src: IntArray,
        dst: IntArray,
        width: Int,
        height: Int,
        radius: Int,
        horizontal: Boolean
    ) {
        val window = radius * 2 + 1
        if (horizontal) {
            for (y in 0 until height) {
                val rowOffset = y * width
                for (x in 0 until width) {
                    var sumR = 0
                    var sumG = 0
                    var sumB = 0
                    for (k in -radius..radius) {
                        val sx = (x + k).coerceIn(0, width - 1)
                        val p = src[rowOffset + sx]
                        sumR += Color.red(p)
                        sumG += Color.green(p)
                        sumB += Color.blue(p)
                    }
                    dst[rowOffset + x] = Color.rgb(sumR / window, sumG / window, sumB / window)
                }
            }
        } else {
            for (y in 0 until height) {
                for (x in 0 until width) {
                    var sumR = 0
                    var sumG = 0
                    var sumB = 0
                    for (k in -radius..radius) {
                        val sy = (y + k).coerceIn(0, height - 1)
                        val p = src[sy * width + x]
                        sumR += Color.red(p)
                        sumG += Color.green(p)
                        sumB += Color.blue(p)
                    }
                    dst[y * width + x] = Color.rgb(sumR / window, sumG / window, sumB / window)
                }
            }
        }
    }
}
