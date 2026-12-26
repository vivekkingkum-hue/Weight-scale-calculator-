package com.example.export

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.math.BigDecimal
import java.math.RoundingMode
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object QrCodeGenerator {

    fun isValidUpiId(upiId: String): Boolean {
        val trimmed = upiId.trim()
        if (trimmed.isEmpty()) return false
        return Regex("^[a-zA-Z0-9._\\-]{2,}@[a-zA-Z0-9.\\-]{2,}$").matches(trimmed)
    }

    /**
     * Builds a standard NPCI UPI deep link URI (`upi://pay?...`).
     * Omits `am` when amountRupees is null or <= 0 so the payer can enter the amount manually.
     */
    fun buildUpiUri(
        upiId: String,
        payeeName: String,
        amountRupees: Double? = null,
        note: String = "Weight Scale Bill"
    ): String {
        val cleanId = upiId.trim()
        val cleanName = payeeName.trim().ifEmpty { "Weight Scale Calculator" }
        val cleanNote = note.trim().ifEmpty { "Weight Scale Bill" }

        val params = buildList {
            add("pa=${encode(cleanId)}")
            add("pn=${encode(cleanName)}")
            if (amountRupees != null && amountRupees > 0.0) {
                val formattedAmount = BigDecimal.valueOf(amountRupees)
                    .setScale(2, RoundingMode.HALF_UP)
                    .toPlainString()
                add("am=$formattedAmount")
            }
            add("cu=INR")
            add("tn=${encode(cleanNote)}")
        }
        return "upi://pay?${params.joinToString("&")}"
    }

    fun generateQrBitmap(content: String, sizePx: Int = 360): Bitmap? {
        if (content.isBlank() || sizePx <= 0) return null
        return runCatching {
            val hints = mapOf(
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 1,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val width = matrix.width
            val height = matrix.height
            val pixels = IntArray(width * height)
            for (y in 0 until height) {
                val offset = y * width
                for (x in 0 until width) {
                    pixels[offset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
                }
            }
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, width, 0, 0, width, height)
            }
        }.getOrNull()
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")
}
