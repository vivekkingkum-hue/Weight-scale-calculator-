package com.example.ocr

import com.example.data.model.DecimalMode
import com.example.data.model.OcrConfidence
import com.example.data.model.WeightUnit
import java.math.BigDecimal
import java.math.RoundingMode

data class OcrElementBox(
    val text: String,
    val height: Int,
    val width: Int
)

data class ParsedWeightResult(
    val rawText: String,
    val matchedToken: String,
    val digitsOnly: String,
    val value: Double,
    val unit: WeightUnit,
    val weightKg: Double,
    val decimalPlacesUsed: Int,
    val confidence: OcrConfidence,
    val hadAmbiguousDot: Boolean = false
)

object WeightParser {
    private val ignoredWords = setOf(
        "tare", "zero", "hold", "stable", "net", "gross", "pcs", "count",
        "max", "min", "unit", "mode", "cal", "err", "low", "bat", "price", "total", "cap"
    )

    private val defaultLookalikes = mapOf(
        'O' to '0', 'o' to '0', 'Q' to '0', 'D' to '0',
        'I' to '1', 'l' to '1', '|' to '1', '!' to '1',
        'Z' to '2', 'z' to '2',
        'S' to '5', 's' to '5',
        'B' to '8',
        'b' to '6', 'G' to '6',
        'q' to '9'
    )

    fun parse(
        rawText: String,
        decimalMode: DecimalMode,
        defaultUnit: WeightUnit,
        customReplacements: Map<Char, Char> = emptyMap()
    ): ParsedWeightResult? = parseWithLayout(
        rawText = rawText,
        elements = emptyList(),
        decimalMode = decimalMode,
        defaultUnit = defaultUnit,
        customReplacements = customReplacements
    )

    /**
     * Parses OCR text while preferring the tallest/largest bounding-box digits
     * (the main LED/LCD weight readout) over small printed labels like "MAX 100kg" or "d=5g".
     */
    fun parseWithLayout(
        rawText: String,
        elements: List<OcrElementBox>,
        decimalMode: DecimalMode,
        defaultUnit: WeightUnit,
        customReplacements: Map<Char, Char> = emptyMap()
    ): ParsedWeightResult? {
        if (rawText.isBlank() && elements.isEmpty()) return null

        val detectedUnit = WeightUnit.detectFromText(rawText) ?: defaultUnit
        val maxElementHeight = elements.maxOfOrNull { it.height }?.coerceAtLeast(1) ?: 1

        data class RawCandidate(
            val text: String,
            val heightRatio: Float
        )

        val elementCandidates = elements.map { el ->
            RawCandidate(
                text = el.text.trim().trim(':', ';', '(', ')', '-', '_'),
                heightRatio = (el.height.toFloat() / maxElementHeight).coerceIn(0f, 1f)
            )
        }.filter { it.text.isNotEmpty() }

        val tokens = rawText
            .replace('\n', ' ')
            .replace('\r', ' ')
            .split(Regex("\\s+"))
            .map { it.trim().trim(':', ';', '(', ')', '-', '_') }
            .filter { it.isNotEmpty() }
            .map { RawCandidate(it, 0.5f) }

        val lineCandidates = rawText
            .split('\n', '\r')
            .map { line ->
                line.replace(Regex("(?i)\\b(kg|kgs|kilo|lb|lbs|gm|g|grams?|tare|zero|hold|net|gross|max|min|cap)\\b"), "")
                    .replace(" ", "")
                    .trim()
            }
            .filter { it.length in 2..10 }
            .map { RawCandidate(it, 0.55f) }

        val bestHeightByToken = mutableMapOf<String, Float>()
        (elementCandidates + tokens + lineCandidates).forEach { cand ->
            val prev = bestHeightByToken[cand.text]
            if (prev == null || cand.heightRatio > prev) {
                bestHeightByToken[cand.text] = cand.heightRatio
            }
        }

        data class ScoredCandidate(
            val raw: String,
            val normalized: String,
            val digits: String,
            val score: Int,
            val hadReplacements: Boolean
        )

        val scored = bestHeightByToken.entries.mapNotNull { (token, heightRatio) ->
            val lower = token.lowercase()
            if (lower in ignoredWords) return@mapNotNull null

            val strippedUnit = token.replace(Regex("(?i)(kg|kgs|lb|lbs|gm|g)$"), "")
            if (strippedUnit.isEmpty()) return@mapNotNull null

            var replacedCount = 0
            val sb = StringBuilder()
            var digitCount = 0
            var alphaNoise = 0

            for (ch in strippedUnit) {
                when {
                    ch.isDigit() -> {
                        sb.append(ch)
                        digitCount++
                    }
                    ch == '.' || ch == ',' -> sb.append('.')
                    customReplacements.containsKey(ch) -> {
                        sb.append(customReplacements[ch])
                        replacedCount++
                    }
                    defaultLookalikes.containsKey(ch) -> {
                        sb.append(defaultLookalikes[ch])
                        replacedCount++
                    }
                    else -> alphaNoise++
                }
            }

            if (digitCount == 0) return@mapNotNull null
            if (alphaNoise > 0 && alphaNoise >= digitCount) return@mapNotNull null
            if (replacedCount > digitCount && digitCount < 2) return@mapNotNull null

            val normalized = collapseDots(sb.toString())
            val digits = normalized.filter { it.isDigit() }
            if (digits.isEmpty() || digits.length > 9) return@mapNotNull null

            var score = digitCount * 10
            if (digits.length in 3..6) score += 22
            if (normalized.contains('.')) score += 12
            if (token.lowercase().endsWith("kg") || token.lowercase().endsWith("g") || token.lowercase().endsWith("lb")) {
                score += 18
            }

            // Strongly favor large primary display digits when bounding-box layout is available
            if (elements.isNotEmpty()) {
                score += (heightRatio * 45).toInt()
                if (heightRatio < 0.35f) score -= 25
            }

            score -= replacedCount * 6
            score -= alphaNoise * 8
            if (Regex("^\\d{4}$").matches(digits) && (digits.startsWith("202") || digits.startsWith("199"))) {
                score -= 25
            }

            ScoredCandidate(
                raw = token,
                normalized = normalized,
                digits = digits,
                score = score,
                hadReplacements = replacedCount > 0
            )
        }

        val best = scored.maxByOrNull { it.score } ?: return null
        val (value, decimalsUsed, ambiguousDot) = applyDecimalRule(
            normalizedWithDot = best.normalized,
            digitsOnly = best.digits,
            decimalMode = decimalMode
        )

        val weightKg = BigDecimal.valueOf(detectedUnit.toKg(value))
            .setScale(4, RoundingMode.HALF_UP)
            .toDouble()

        val confidence = when {
            best.hadReplacements || ambiguousDot -> OcrConfidence.MEDIUM
            best.digits.length >= 2 -> OcrConfidence.HIGH
            else -> OcrConfidence.MEDIUM
        }

        return ParsedWeightResult(
            rawText = rawText.trim(),
            matchedToken = best.raw,
            digitsOnly = best.digits,
            value = value,
            unit = detectedUnit,
            weightKg = weightKg,
            decimalPlacesUsed = decimalsUsed,
            confidence = confidence,
            hadAmbiguousDot = ambiguousDot
        )
    }

    /**
     * Applies the user's editable decimal rule.
     * In FIXED_3 (default), "12345" -> 12.345, "4520" -> 4.520, "500" -> 0.500.
     * In AUTO_DOT, preserves the visible decimal point whenever present.
     */
    fun applyDecimalRule(
        normalizedWithDot: String,
        digitsOnly: String,
        decimalMode: DecimalMode
    ): Triple<Double, Int, Boolean> {
        val cleanDigits = digitsOnly.filter { it.isDigit() }
        if (cleanDigits.isEmpty()) return Triple(0.0, 0, true)

        val hasDot = normalizedWithDot.contains('.')
        val dotDecimals = if (hasDot) {
            normalizedWithDot.substringAfter('.').length
        } else {
            null
        }

        val fixed = decimalMode.digitsAfterDecimal
        return if (fixed == null) {
            val parsed = normalizedWithDot.toDoubleOrNull() ?: cleanDigits.toDoubleOrNull() ?: 0.0
            val used = (dotDecimals ?: 0).coerceIn(0, 4)
            Triple(parsed, used, !hasDot && cleanDigits.length >= 4)
        } else {
            val ambiguous = dotDecimals != null && dotDecimals != fixed
            val value = shiftDecimalLeft(cleanDigits, fixed)
            Triple(value, fixed, ambiguous)
        }
    }

    fun shiftDecimalLeft(digitsOnly: String, places: Int): Double {
        val clean = digitsOnly.filter { it.isDigit() }.ifEmpty { "0" }
        val bd = BigDecimal(clean).movePointLeft(places.coerceIn(0, 4))
        return bd.toDouble()
    }

    private fun collapseDots(input: String): String {
        val lastDot = input.lastIndexOf('.')
        if (lastDot == -1) return input
        val before = input.substring(0, lastDot).replace(".", "")
        val after = input.substring(lastDot + 1).replace(".", "")
        return if (after.isEmpty()) before else "$before.$after"
    }
}
