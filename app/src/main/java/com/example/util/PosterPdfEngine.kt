package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.model.ArrowDirection
import com.example.data.model.GarageSale
import com.example.data.model.PrintFormat
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Locale

object PosterPdfEngine {

    private fun displayTypeface(context: Context): Typeface =
        ResourcesCompat.getFont(context, R.font.archivo_black) ?: Typeface.DEFAULT_BOLD

    private fun bodyTypeface(context: Context): Typeface =
        ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) ?: Typeface.SANS_SERIF

    fun generatePosterPdf(
        context: Context,
        sale: GarageSale,
        format: PrintFormat,
        qrBaseUrl: String,
        isUnlocked: Boolean
    ): File {
        val dir = File(context.cacheDir, "posters").apply { mkdirs() }
        val safeCode = sale.saleCode.replace(Regex("[^A-Za-z0-9_-]"), "").ifBlank { "draft" }
        val outputFile = File(dir, "ScanGo_${safeCode}_${format.name}.pdf")

        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(format.widthPt, format.heightPt, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas

        when (format) {
            PrintFormat.LETTER -> drawSinglePoster(context, canvas, 0f, 0f, format.widthPt.toFloat(), format.heightPt.toFloat(), sale, qrBaseUrl, isUnlocked)
            PrintFormat.TABLOID -> drawSinglePoster(context, canvas, 0f, 0f, format.widthPt.toFloat(), format.heightPt.toFloat(), sale, qrBaseUrl, isUnlocked)
            PrintFormat.HALF_SHEET_2UP -> {
                val halfH = format.heightPt / 2f
                drawSinglePoster(context, canvas, 0f, 0f, format.widthPt.toFloat(), halfH - 4f, sale, qrBaseUrl, isUnlocked, compact = true)
                val cutPaint = Paint().apply {
                    color = Color.GRAY
                    strokeWidth = 1.5f
                    pathEffect = android.graphics.DashPathEffect(floatArrayOf(8f, 6f), 0f)
                }
                canvas.drawLine(18f, halfH, format.widthPt - 18f, halfH, cutPaint)
                drawSinglePoster(context, canvas, 0f, halfH + 4f, format.widthPt.toFloat(), halfH - 4f, sale, qrBaseUrl, isUnlocked, compact = true)
            }
            PrintFormat.ARROW_SIGN -> drawCornerArrowSign(context, canvas, format.widthPt.toFloat(), format.heightPt.toFloat(), sale, qrBaseUrl, isUnlocked)
        }

        doc.finishPage(page)
        FileOutputStream(outputFile).use { fos ->
            doc.writeTo(fos)
        }
        doc.close()
        return outputFile
    }

    private fun drawSinglePoster(
        context: Context,
        canvas: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        sale: GarageSale,
        qrBaseUrl: String,
        isUnlocked: Boolean,
        compact: Boolean = false
    ) {
        val template = sale.template()
        val displayTf = displayTypeface(context)
        val bodyTf = bodyTypeface(context)
        val margin = if (compact) width * 0.045f else width * 0.055f

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = template.bgHex }
        canvas.drawRect(left, top, left + width, top + height, bgPaint)

        // Heavy outer poster border
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = template.borderHex
            style = Paint.Style.STROKE
            strokeWidth = width * 0.018f
        }
        canvas.drawRect(
            left + margin * 0.55f,
            top + margin * 0.55f,
            left + width - margin * 0.55f,
            top + height - margin * 0.55f,
            borderPaint
        )

        // Top Accent Banner
        val bandH = if (compact) height * 0.14f else height * 0.11f
        val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = template.accentHex }
        canvas.drawRect(left + margin * 0.55f, top + margin * 0.55f, left + width - margin * 0.55f, top + margin * 0.55f + bandH, bandPaint)

        val r = Color.red(template.accentHex) / 255.0
        val g = Color.green(template.accentHex) / 255.0
        val b = Color.blue(template.accentHex) / 255.0
        val lum = 0.2126 * r + 0.7152 * g + 0.0722 * b
        val bandTextColor = if (lum > 0.6) Color.BLACK else Color.WHITE
        val bandTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bandTextColor
            typeface = displayTf
            textAlign = Paint.Align.CENTER
            textSize = if (compact) height * 0.068f else height * 0.052f
        }
        canvas.drawText(
            "SCAN FOR GPS",
            left + width / 2f,
            top + margin * 0.55f + bandH * 0.72f,
            bandTextPaint
        )

        // Main Headline
        val headlineText = sale.title.ifBlank { "GARAGE SALE" }.uppercase()
        val headY = top + margin * 0.55f + bandH + (if (compact) height * 0.15f else height * 0.13f)
        val headPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = template.headlineHex
            typeface = displayTf
            textAlign = Paint.Align.CENTER
            textSize = fitTextSize(
                headlineText,
                displayTf,
                width - margin * 2.2f,
                if (compact) height * 0.105f else height * 0.082f
            )
        }
        canvas.drawText(headlineText, left + width / 2f, headY, headPaint)

        // Hours + Address
        val infoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = template.bodyHex
            typeface = Typeface.create(bodyTf, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            textSize = if (compact) height * 0.044f else height * 0.032f
        }
        val hoursText = sale.dailyHours.ifBlank { "Fri-Sun 8AM - 3PM" }
        canvas.drawText(hoursText, left + width / 2f, headY + height * 0.055f, infoPaint)

        val addrPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = template.headlineHex
            typeface = Typeface.create(bodyTf, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            textSize = fitTextSize(sale.address.ifBlank { "Add Street Address" }, bodyTf, width - margin * 2.2f, if (compact) height * 0.038f else height * 0.027f)
        }
        canvas.drawText(sale.address.ifBlank { "Add Street Address" }, left + width / 2f, headY + height * 0.102f, addrPaint)

        // High-Contrast QR Card with generous quiet zone
        val qrSize = if (compact) (height * 0.42f).coerceAtMost(width * 0.36f) else (width * 0.56f).coerceAtMost(height * 0.42f)
        val qrCardPad = qrSize * 0.08f
        val qrTop = headY + height * 0.13f
        val qrLeft = if (compact && sale.arrow() != ArrowDirection.NONE) {
            left + margin * 1.3f
        } else {
            left + (width - qrSize) / 2f
        }

        val qrCardRect = RectF(
            qrLeft - qrCardPad,
            qrTop - qrCardPad,
            qrLeft + qrSize + qrCardPad,
            qrTop + qrSize + qrCardPad
        )
        val qrCardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        canvas.drawRoundRect(qrCardRect, width * 0.025f, width * 0.025f, qrCardPaint)
        val qrBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = template.borderHex
            style = Paint.Style.STROKE
            strokeWidth = width * 0.008f
        }
        canvas.drawRoundRect(qrCardRect, width * 0.025f, width * 0.025f, qrBorderPaint)

        val qrRect = RectF(qrLeft, qrTop, qrLeft + qrSize, qrTop + qrSize)
        val qrBitmap = if (isUnlocked) {
            QrCodeGenerator.generateBitmap(sale.buildQrUrl(qrBaseUrl), sizePx = 700, quietZoneModules = 2)
        } else {
            QrCodeGenerator.generateBlurredPreviewBitmap(sizePx = 700)
        }
        canvas.drawBitmap(qrBitmap, null, qrRect, null)
        qrBitmap.recycle()
        if (!isUnlocked) {
            drawLockedQrOverlay(canvas, qrRect, displayTf)
        }

        // Optional Directional Arrow beside QR (compact) or below QR (full poster)
        if (sale.arrow() != ArrowDirection.NONE) {
            val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = template.headlineHex
                typeface = displayTf
                textAlign = Paint.Align.CENTER
                textSize = if (compact) height * 0.24f else height * 0.13f
            }
            if (compact) {
                canvas.drawText(sale.arrow().symbol, left + width * 0.72f, qrTop + qrSize * 0.72f, arrowPaint)
            } else {
                canvas.drawText(sale.arrow().symbol, left + width / 2f, qrCardRect.bottom + height * 0.115f, arrowPaint)
            }
        }

        // Highlights Row & Footer
        val tagsText = sale.highlights.take(4).joinToString("  •  ")
        if (tagsText.isNotBlank() && !compact) {
            val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = template.bodyHex
                typeface = Typeface.create(bodyTf, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
                textSize = fitTextSize(tagsText, bodyTf, width - margin * 2.2f, height * 0.026f)
            }
            canvas.drawText(tagsText, left + width / 2f, top + height - margin * 1.95f, tagPaint)
        }

        val expiryLabel = sale.expiresAt?.toDate()?.let { date ->
            val fmt = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
            "QR Active Until ${fmt.format(date)}  ·  Scan & Go GarageSale's"
        } ?: "DRAFT PREVIEW — Unlock 3-Day Pass ($3.99) to Activate QR"

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = template.bodyHex
            typeface = bodyTf
            textAlign = Paint.Align.CENTER
            textSize = if (compact) height * 0.028f else height * 0.017f
        }
        canvas.drawText(expiryLabel, left + width / 2f, top + height - margin * 1.0f, footerPaint)

        // Diagonal Watermark if Unpaid Draft
        if (!isUnlocked) {
            canvas.save()
            canvas.rotate(-32f, left + width / 2f, top + height / 2f)
            val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(115, 220, 38, 38)
                typeface = displayTf
                textAlign = Paint.Align.CENTER
                textSize = width * 0.095f
            }
            canvas.drawText("PREVIEW · $3.99 TO PRINT", left + width / 2f, top + height / 2f, wmPaint)
            canvas.restore()
        }
    }

    private fun drawCornerArrowSign(
        context: Context,
        canvas: Canvas,
        width: Float,
        height: Float,
        sale: GarageSale,
        qrBaseUrl: String,
        isUnlocked: Boolean
    ) {
        val template = sale.template()
        val displayTf = displayTypeface(context)
        canvas.drawColor(template.bgHex)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = template.borderHex
            style = Paint.Style.STROKE
            strokeWidth = 18f
        }
        canvas.drawRect(18f, 18f, width - 18f, height - 18f, borderPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = template.headlineHex
            typeface = displayTf
            textAlign = Paint.Align.CENTER
            textSize = fitTextSize(sale.title.ifBlank { "GARAGE SALE" }.uppercase(), displayTf, width * 0.86f, height * 0.14f)
        }
        canvas.drawText(sale.title.ifBlank { "GARAGE SALE" }.uppercase(), width / 2f, height * 0.2f, titlePaint)

        val symbol = sale.arrow().symbol.ifBlank { "→" }
        val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = template.headlineHex
            typeface = displayTf
            textAlign = Paint.Align.CENTER
            textSize = height * 0.44f
        }
        canvas.drawText(symbol, width * 0.34f, height * 0.68f, arrowPaint)

        val qrSize = height * 0.46f
        val qrLeft = width * 0.58f
        val qrTop = height * 0.31f
        val pad = 16f
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        canvas.drawRoundRect(RectF(qrLeft - pad, qrTop - pad, qrLeft + qrSize + pad, qrTop + qrSize + pad), 16f, 16f, cardPaint)
        val qrRect = RectF(qrLeft, qrTop, qrLeft + qrSize, qrTop + qrSize)
        val qrBmp = if (isUnlocked) {
            QrCodeGenerator.generateBitmap(sale.buildQrUrl(qrBaseUrl), sizePx = 600, quietZoneModules = 2)
        } else {
            QrCodeGenerator.generateBlurredPreviewBitmap(sizePx = 600)
        }
        canvas.drawBitmap(qrBmp, null, qrRect, null)
        qrBmp.recycle()
        if (!isUnlocked) {
            drawLockedQrOverlay(canvas, qrRect, displayTf)
        }

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = template.bodyHex
            typeface = displayTf
            textAlign = Paint.Align.CENTER
            textSize = height * 0.045f
        }
        canvas.drawText("SCAN FOR GPS", qrLeft + qrSize / 2f, qrTop + qrSize + 52f, labelPaint)

        if (!isUnlocked) {
            canvas.save()
            canvas.rotate(-22f, width / 2f, height / 2f)
            val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(120, 220, 38, 38)
                typeface = displayTf
                textAlign = Paint.Align.CENTER
                textSize = width * 0.08f
            }
            canvas.drawText("PREVIEW · $3.99 TO PRINT", width / 2f, height / 2f, wmPaint)
            canvas.restore()
        }
    }

    private fun drawLockedQrOverlay(canvas: Canvas, qrRect: RectF, displayTf: Typeface) {
        val pillWidth = qrRect.width() * 0.78f
        val pillHeight = (qrRect.height() * 0.22f).coerceAtLeast(24f)
        val cx = qrRect.centerX()
        val cy = qrRect.centerY()
        val pillRect = RectF(
            cx - pillWidth / 2f,
            cy - pillHeight / 2f,
            cx + pillWidth / 2f,
            cy + pillHeight / 2f
        )
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(215, 17, 24, 39)
        }
        canvas.drawRoundRect(pillRect, pillHeight / 2f, pillHeight / 2f, pillPaint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = displayTf
            textAlign = Paint.Align.CENTER
            textSize = fitTextSize("QR LOCKED", displayTf, pillWidth * 0.82f, pillHeight * 0.44f)
        }
        val textBaseline = cy - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText("QR LOCKED", cx, textBaseline, textPaint)
    }

    private fun fitTextSize(text: String, typeface: Typeface, maxWidth: Float, startSize: Float): Float {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = startSize
        }
        var size = startSize
        while (size > 14f && paint.measureText(text) > maxWidth) {
            size -= 2f
            paint.textSize = size
        }
        return size
    }

    fun printPdfFile(context: Context, pdfFile: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback?,
                extras: android.os.Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(pdfFile.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(1)
                    .build()
                callback?.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback?
            ) {
                try {
                    pdfFile.inputStream().use { input ->
                        ParcelFileDescriptor.AutoCloseOutputStream(destination).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback?.onWriteFailed(e.message)
                }
            }
        }
        printManager.print(jobName, adapter, PrintAttributes.Builder().build())
    }

    fun sharePdfFile(context: Context, pdfFile: File, title: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Garage Sale Poster: $title")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share Print-Ready Poster PDF"))
    }
}
