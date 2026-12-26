package com.example.ocr

import kotlin.math.abs

enum class HybridStatus {
    MATCH,
    MISMATCH,
    OCR_ONLY,
    AI_ONLY,
    BOTH_FAILED
}

data class HybridResolution(
    val status: HybridStatus,
    val ocrResult: ParsedWeightResult?,
    val aiResult: ParsedWeightResult?,
    val aiError: String?,
    val message: String
)

object HybridWeightResolver {
    private const val MATCH_TOLERANCE_KG = 0.0005

    /**
     * Combines on-device OCR and Gemini Vision AI readings.
     * - MATCH: auto-save immediately with verified OCR+AI badge.
     * - MISMATCH: open review panel immediately so user picks OCR, AI, or edits manually.
     * - Single reading or both failed: NEVER auto-save 0.000 — open review panel immediately.
     */
    fun resolve(
        ocr: ParsedWeightResult?,
        ai: ParsedWeightResult?,
        aiError: String? = null
    ): HybridResolution {
        return when {
            ocr != null && ai != null && abs(ocr.weightKg - ai.weightKg) <= MATCH_TOLERANCE_KG ->
                HybridResolution(
                    status = HybridStatus.MATCH,
                    ocrResult = ocr,
                    aiResult = ai,
                    aiError = null,
                    message = "OCR and AI both agreed"
                )

            ocr != null && ai != null ->
                HybridResolution(
                    status = HybridStatus.MISMATCH,
                    ocrResult = ocr,
                    aiResult = ai,
                    aiError = null,
                    message = "OCR and AI gave different weights — choose the right one"
                )

            ocr != null && ai == null ->
                HybridResolution(
                    status = HybridStatus.OCR_ONLY,
                    ocrResult = ocr,
                    aiResult = null,
                    aiError = aiError,
                    message = aiError?.takeIf { it.isNotBlank() }?.let {
                        "$it Please confirm the OCR reading."
                    } ?: "AI check unavailable — please confirm the OCR reading."
                )

            ocr == null && ai != null ->
                HybridResolution(
                    status = HybridStatus.AI_ONLY,
                    ocrResult = null,
                    aiResult = ai,
                    aiError = null,
                    message = "Offline OCR missed it — please confirm the AI reading."
                )

            else ->
                HybridResolution(
                    status = HybridStatus.BOTH_FAILED,
                    ocrResult = null,
                    aiResult = null,
                    aiError = aiError,
                    message = aiError?.takeIf { it.isNotBlank() }?.let {
                        "Could not read weight ($it). Enter it manually."
                    } ?: "Could not read a clear weight. Enter it manually or discard."
                )
        }
    }
}
