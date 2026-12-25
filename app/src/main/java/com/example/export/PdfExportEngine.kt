package com.example.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.data.local.CalcTapeEntity
import com.example.data.local.WeightEntryEntity
import com.example.data.model.WeightFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PdfExportEngine {
    private const val PAGE_WIDTH = 595 // A4 points @72dpi
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 34f

    suspend fun exportPdf(
        context: Context,
        businessName: String,
        rangeLabel: String,
        entries: List<WeightEntryEntity>,
        calcTape: List<CalcTapeEntity>,
        includePhotos: Boolean
    ): File = withContext(Dispatchers.IO) {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val file = File(exportDir, "WeightScaleCalc_${stamp}.pdf")

        val sorted = entries.sortedBy { it.timestamp }
        val totalGross = sorted.sumOf { it.weightKg }
        val totalTare = sorted.sumOf { it.tareKg }
        val totalNet = sorted.sumOf { it.netWeightKg }

        val pdf = PdfDocument()
        var pageNumber = 1
        var pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
        var page = pdf.startPage(pageInfo)
        var canvas = page.canvas

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CFD8DC")
            textSize = 10f
        }
        val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#18252D")
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D96B0C")
        }
        val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F5F6F3")
        }
        val cardBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#DCE1DB")
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#546168")
            textSize = 8.5f
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#11171A")
            textSize = 14f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val tableHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 9f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D262B")
            textSize = 9f
        }
        val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#11171A")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        val monoBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0E6B64")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E3E7E1")
            strokeWidth = 0.8f
        }

        // Draw report banner
        val bannerRect = RectF(MARGIN, MARGIN, PAGE_WIDTH - MARGIN, MARGIN + 72f)
        canvas.drawRoundRect(bannerRect, 10f, 10f, headerBgPaint)
        canvas.drawRoundRect(
            RectF(MARGIN, MARGIN + 66f, PAGE_WIDTH - MARGIN, MARGIN + 72f),
            3f,
            3f,
            accentPaint
        )
        canvas.drawText(businessName, MARGIN + 18f, MARGIN + 30f, titlePaint)
        canvas.drawText(
            "Period: $rangeLabel  •  Generated ${WeightFormat.displayDateTime(System.currentTimeMillis())}",
            MARGIN + 18f,
            MARGIN + 50f,
            subtitlePaint
        )

        // Summary KPI cards
        var y = MARGIN + 88f
        val contentWidth = PAGE_WIDTH - MARGIN * 2
        val gap = 10f
        val cardWidth = (contentWidth - gap * 3) / 4f
        val kpis = listOf(
            "ENTRIES" to "${sorted.size}",
            "GROSS (KG)" to WeightFormat.formatWeight(totalGross, 3),
            "TARE (KG)" to WeightFormat.formatWeight(totalTare, 3),
            "NET TOTAL (KG)" to WeightFormat.formatWeight(totalNet, 3)
        )
        kpis.forEachIndexed { idx, (k, v) ->
            val left = MARGIN + idx * (cardWidth + gap)
            val rect = RectF(left, y, left + cardWidth, y + 48f)
            canvas.drawRoundRect(rect, 8f, 8f, cardBgPaint)
            canvas.drawRoundRect(rect, 8f, 8f, cardBorderPaint)
            canvas.drawText(k, left + 10f, y + 17f, labelPaint)
            val p = if (idx == 3) Paint(valuePaint).apply { color = Color.parseColor("#0E6B64") } else valuePaint
            canvas.drawText(v, left + 10f, y + 36f, p)
        }
        y += 64f

        fun drawTableHeader(topY: Float): Float {
            canvas.drawRoundRect(RectF(MARGIN, topY, PAGE_WIDTH - MARGIN, topY + 24f), 4f, 4f, headerBgPaint)
            canvas.drawText("#", MARGIN + 8f, topY + 15f, tableHeaderPaint)
            canvas.drawText("DATE / TIME", MARGIN + 32f, topY + 15f, tableHeaderPaint)
            canvas.drawText("GROSS", MARGIN + 150f, topY + 15f, tableHeaderPaint)
            canvas.drawText("TARE", MARGIN + 225f, topY + 15f, tableHeaderPaint)
            canvas.drawText("NET (KG)", MARGIN + 290f, topY + 15f, tableHeaderPaint)
            canvas.drawText("NOTE", MARGIN + 370f, topY + 15f, tableHeaderPaint)
            if (includePhotos) {
                canvas.drawText("PHOTO", PAGE_WIDTH - MARGIN - 46f, topY + 15f, tableHeaderPaint)
            }
            return topY + 24f
        }

        fun finishAndStartNewPage(): Float {
            canvas.drawText("Page $pageNumber", PAGE_WIDTH - MARGIN - 40f, PAGE_HEIGHT - 18f, labelPaint)
            pdf.finishPage(page)
            pageNumber++
            pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            page = pdf.startPage(pageInfo)
            canvas = page.canvas
            return drawTableHeader(MARGIN)
        }

        y = drawTableHeader(y)
        val rowHeight = if (includePhotos) 38f else 24f

        sorted.forEachIndexed { index, entry ->
            if (y + rowHeight > PAGE_HEIGHT - 65f) {
                y = finishAndStartNewPage()
            }
            if (index % 2 == 1) {
                canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + rowHeight, cardBgPaint)
            }
            val baseline = y + (rowHeight / 2f) + 3.5f
            canvas.drawText("${index + 1}", MARGIN + 8f, baseline, bodyPaint)
            canvas.drawText(
                "${entry.dateKey} ${WeightFormat.displayTime(entry.timestamp)}",
                MARGIN + 32f,
                baseline,
                bodyPaint
            )
            canvas.drawText(WeightFormat.formatWeight(entry.weightKg, 3), MARGIN + 150f, baseline, monoPaint)
            canvas.drawText(WeightFormat.formatWeight(entry.tareKg, 3), MARGIN + 225f, baseline, monoPaint)
            canvas.drawText(WeightFormat.formatWeight(entry.netWeightKg, 3), MARGIN + 290f, baseline, monoBoldPaint)

            val noteMaxChars = if (includePhotos) 18 else 28
            val noteText = entry.note.ifBlank { entry.confidence }
                .let { if (it.length > noteMaxChars) it.take(noteMaxChars - 1) + "…" else it }
            canvas.drawText(noteText, MARGIN + 370f, baseline, bodyPaint)

            if (includePhotos && !entry.photoPath.isNullOrBlank()) {
                drawThumbnail(canvas, entry.photoPath, PAGE_WIDTH - MARGIN - 48f, y + 4f, 42f, rowHeight - 8f)
            }

            y += rowHeight
            canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
        }

        // Grand Total Bar
        if (y + 34f > PAGE_HEIGHT - 45f) {
            y = finishAndStartNewPage()
        }
        y += 6f
        canvas.drawRoundRect(RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 28f), 6f, 6f, headerBgPaint)
        canvas.drawText("GRAND TOTAL", MARGIN + 32f, y + 18f, tableHeaderPaint)
        val totalWhiteMono = Paint(monoPaint).apply {
            color = Color.WHITE
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText(WeightFormat.formatWeight(totalGross, 3), MARGIN + 150f, y + 18f, totalWhiteMono)
        canvas.drawText(WeightFormat.formatWeight(totalTare, 3), MARGIN + 225f, y + 18f, totalWhiteMono)
        canvas.drawText(
            "${WeightFormat.formatWeight(totalNet, 3)} kg",
            MARGIN + 290f,
            y + 18f,
            Paint(totalWhiteMono).apply { color = Color.parseColor("#FF9E3D") }
        )
        y += 44f

        // Optional recent calculations section
        if (calcTape.isNotEmpty() && y + 48f < PAGE_HEIGHT - 45f) {
            val sectionTitle = Paint(bodyPaint).apply {
                textSize = 11f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText("Saved Calculations", MARGIN, y, sectionTitle)
            y += 14f
            calcTape.take(6).forEach { tape ->
                if (y + 18f > PAGE_HEIGHT - 36f) return@forEach
                val line = "${tape.expression}  =  ${tape.result}"
                val truncated = if (line.length > 72) line.take(70) + "…" else line
                canvas.drawText(truncated, MARGIN + 8f, y, monoPaint)
                y += 16f
            }
        }

        canvas.drawText("Weight Scale Calculator Report  •  Page $pageNumber", MARGIN, PAGE_HEIGHT - 18f, labelPaint)
        pdf.finishPage(page)

        FileOutputStream(file).use { pdf.writeTo(it) }
        pdf.close()
        file
    }

    private fun drawThumbnail(canvas: Canvas, path: String, left: Float, top: Float, width: Float, height: Float) {
        val bitmap = decodeThumb(path, 96, 72) ?: return
        val src = Rect(0, 0, bitmap.width, bitmap.height)
        val dst = RectF(left, top, left + width, top + height)
        canvas.drawBitmap(bitmap, src, dst, null)
        bitmap.recycle()
    }

    private fun decodeThumb(path: String, reqW: Int, reqH: Int): Bitmap? {
        return runCatching {
            val file = File(path)
            if (!file.exists()) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            var sample = 1
            while (bounds.outHeight / sample > reqH * 2 && bounds.outWidth / sample > reqW * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(path, opts)
        }.getOrNull()
    }
}
