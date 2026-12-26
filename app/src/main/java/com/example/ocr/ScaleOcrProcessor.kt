package com.example.ocr

import android.graphics.Bitmap
import android.graphics.Color
import com.example.data.local.ScaleProfileEntity
import com.example.data.model.DecimalMode
import com.example.data.model.OcrConfidence
import com.example.data.model.ScalePreset
import com.example.data.model.WeightUnit
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.min

private data class MlKitScanOutput(
    val fullText: String,
    val elements: List<OcrElementBox>
)

class ScaleOcrProcessor {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    suspend fun recognizeWeight(
        bitmap: Bitmap,
        profile: ScaleProfileEntity
    ): ParsedWeightResult? = withContext(Dispatchers.Default) {
        val preset = ScalePreset.fromName(profile.presetType)
        val decimalMode = DecimalMode.fromName(profile.decimalMode)
        val defaultUnit = WeightUnit.fromName(profile.defaultUnit)
        val replacements = profile.parsedReplacements()

        // Pass 1: Enhanced display-specific bitmap (great for glowing LED / low-contrast LCD)
        val enhanced = preprocessForScale(bitmap, preset, profile.contrastBoost)
        val enhancedScan = runMlKit(enhanced)
        val enhancedResult = WeightParser.parseWithLayout(
            rawText = enhancedScan.fullText,
            elements = enhancedScan.elements,
            decimalMode = decimalMode,
            defaultUnit = defaultUnit,
            customReplacements = replacements
        )
        if (enhanced != bitmap && !enhanced.isRecycled) {
            enhanced.recycle()
        }

        // Pass 2: Raw cropped bitmap (often best for crisp printed slips and clean LCDs)
        val rawScan = runMlKit(bitmap)
        val rawResult = WeightParser.parseWithLayout(
            rawText = rawScan.fullText,
            elements = rawScan.elements,
            decimalMode = decimalMode,
            defaultUnit = defaultUnit,
            customReplacements = replacements
        )

        val chosen = pickBest(enhancedResult, rawResult)
        if (chosen != null) return@withContext chosen

        // Pass 3: Inverted high-contrast pass for dark-background displays not yet caught
        val inverted = preprocessInverted(bitmap)
        val invertedScan = runMlKit(inverted)
        val invertedResult = WeightParser.parseWithLayout(
            rawText = invertedScan.fullText,
            elements = invertedScan.elements,
            decimalMode = decimalMode,
            defaultUnit = defaultUnit,
            customReplacements = replacements
        )
        if (inverted != bitmap && !inverted.isRecycled) {
            inverted.recycle()
        }
        invertedResult
    }

    private fun pickBest(a: ParsedWeightResult?, b: ParsedWeightResult?): ParsedWeightResult? {
        if (a == null) return b
        if (b == null) return a
        if (a.confidence == OcrConfidence.HIGH && b.confidence != OcrConfidence.HIGH) return a
        if (b.confidence == OcrConfidence.HIGH && a.confidence != OcrConfidence.HIGH) return b
        return if (a.digitsOnly.length >= b.digitsOnly.length) a else b
    }

    private suspend fun runMlKit(bitmap: Bitmap): MlKitScanOutput =
        suspendCancellableCoroutine { cont ->
            val image = InputImage.fromBitmap(bitmap, 0)
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    val boxes = mutableListOf<OcrElementBox>()
                    for (block in visionText.textBlocks) {
                        for (line in block.lines) {
                            val lineBox = line.boundingBox
                            if (lineBox != null && line.text.isNotBlank()) {
                                boxes.add(
                                    OcrElementBox(
                                        text = line.text,
                                        height = lineBox.height(),
                                        width = lineBox.width()
                                    )
                                )
                            }
                            for (el in line.elements) {
                                val b = el.boundingBox ?: continue
                                boxes.add(
                                    OcrElementBox(
                                        text = el.text,
                                        height = b.height(),
                                        width = b.width()
                                    )
                                )
                            }
                        }
                    }
                    if (cont.isActive) {
                        cont.resume(MlKitScanOutput(visionText.text ?: "", boxes))
                    }
                }
                .addOnFailureListener {
                    if (cont.isActive) cont.resume(MlKitScanOutput("", emptyList()))
                }
        }

    private fun preprocessForScale(
        source: Bitmap,
        preset: ScalePreset,
        contrastBoost: Float
    ): Bitmap {
        val scaled = downscaleForOcr(source, 960)
        val w = scaled.width
        val h = scaled.height
        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)

        var minLum = 255
        var maxLum = 0
        val lums = IntArray(pixels.size)

        for (i in pixels.indices) {
            val c = pixels[i]
            val r = Color.red(c)
            val g = Color.green(c)
            val b = Color.blue(c)
            val lum = when (preset) {
                ScalePreset.LED_RED -> ((r * 0.85f) + (g * 0.1f) + (b * 0.05f)).toInt()
                ScalePreset.LED_GREEN -> ((g * 0.72f) + (b * 0.2f) + (r * 0.08f)).toInt()
                ScalePreset.LCD_DARK -> ((r * 0.3f) + (g * 0.59f) + (b * 0.11f)).toInt()
                ScalePreset.RECEIPT -> ((r * 0.3f) + (g * 0.59f) + (b * 0.11f)).toInt()
                ScalePreset.AUTO -> ((r * 0.35f) + (g * 0.5f) + (b * 0.15f)).toInt()
            }.coerceIn(0, 255)
            lums[i] = lum
            if (lum < minLum) minLum = lum
            if (lum > maxLum) maxLum = lum
        }

        val range = (maxLum - minLum).coerceAtLeast(1)
        val invert = preset == ScalePreset.LED_RED || preset == ScalePreset.LED_GREEN
        val out = IntArray(pixels.size)

        for (i in lums.indices) {
            val normalized = ((lums[i] - minLum) * 255f / range)
            val contrasted = (((normalized - 128f) * contrastBoost) + 128f).coerceIn(0f, 255f)
            val finalV = if (invert) (255f - contrasted).toInt() else contrasted.toInt()
            val clamped = finalV.coerceIn(0, 255)
            out[i] = Color.rgb(clamped, clamped, clamped)
        }

        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        result.setPixels(out, 0, w, 0, 0, w, h)
        if (scaled != source && !scaled.isRecycled) {
            scaled.recycle()
        }
        return result
    }

    private fun preprocessInverted(source: Bitmap): Bitmap {
        val scaled = downscaleForOcr(source, 900)
        val w = scaled.width
        val h = scaled.height
        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)

        var sum = 0L
        val lums = IntArray(pixels.size)
        for (i in pixels.indices) {
            val c = pixels[i]
            val lum = (Color.red(c) * 30 + Color.green(c) * 59 + Color.blue(c) * 11) / 100
            lums[i] = lum
            sum += lum
        }
        val avg = (sum / pixels.size.coerceAtLeast(1)).toInt()
        val threshold = (avg + 15).coerceIn(40, 215)
        val out = IntArray(pixels.size)
        for (i in lums.indices) {
            val v = if (lums[i] > threshold) 0 else 255
            out[i] = Color.rgb(v, v, v)
        }

        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        result.setPixels(out, 0, w, 0, 0, w, h)
        if (scaled != source && !scaled.isRecycled) {
            scaled.recycle()
        }
        return result
    }

    private fun downscaleForOcr(source: Bitmap, maxDim: Int): Bitmap {
        val w = source.width
        val h = source.height
        val largest = max(w, h)
        if (largest <= maxDim) return source
        val scale = maxDim.toFloat() / largest
        return Bitmap.createScaledBitmap(
            source,
            min(maxDim, (w * scale).toInt().coerceAtLeast(1)),
            min(maxDim, (h * scale).toInt().coerceAtLeast(1)),
            true
        )
    }

    fun close() {
        runCatching { recognizer.close() }
    }
}
