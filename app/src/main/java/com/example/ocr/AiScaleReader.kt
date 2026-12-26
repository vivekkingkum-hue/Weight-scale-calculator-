package com.example.ocr

import android.graphics.Bitmap
import android.util.Log
import com.example.data.local.ScaleProfileEntity
import com.example.data.model.DecimalMode
import com.example.data.model.OcrConfidence
import com.example.data.model.WeightUnit
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.max
import kotlin.math.min

private const val TAG = "AiScaleReader"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

sealed interface AiReadResult {
    data class Success(val parsed: ParsedWeightResult) : AiReadResult
    data class Unavailable(val reason: String) : AiReadResult
}

class AiScaleReader {
    private val readingSchema = Schema.obj(
        properties = mapOf(
            "readable" to Schema.boolean(description = "True if a numeric weight display reading is clearly visible"),
            "displayText" to Schema.string(description = "Exact primary weight number shown on the scale display, including any decimal point if visible (e.g. '12.345' or '12345'). Empty if unreadable."),
            "unit" to Schema.enumeration(
                values = listOf("KG", "G", "LB", "UNKNOWN"),
                description = "Visible unit label beside the main reading"
            ),
            "confidence" to Schema.enumeration(
                values = listOf("HIGH", "LOW"),
                description = "HIGH if every digit is crisp and unambiguous, LOW otherwise"
            )
        )
    )

    private val sharedSystemInstruction = content {
        text(
            "You read digital weighing scale displays (7-segment red/green/amber/white LEDs, LCD screens, or printed weight slips). " +
                "Read ONLY the main primary weight number in the center. Ignore small stickers like MAX, MIN, d=, e=, price, rate, total, or date/time. " +
                "Do not invent digits. If no weight reading is clearly visible, set readable=false and displayText=''."
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = readingSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = sharedSystemInstruction
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = sharedSystemInstruction
        )
    }

    suspend fun readWeight(
        bitmap: Bitmap,
        profile: ScaleProfileEntity
    ): AiReadResult = withContext(Dispatchers.Default) {
        val decimalMode = DecimalMode.fromName(profile.decimalMode)
        val defaultUnit = WeightUnit.fromName(profile.defaultUnit)
        val scaledBitmap = downscaleIfNeeded(bitmap, maxDim = 1024)
        val ownsScaled = scaledBitmap !== bitmap

        try {
            val prompt = content {
                image(scaledBitmap)
                text(
                    "Read the main weight number shown on this scale display. " +
                        "Default unit if no label is visible: ${defaultUnit.symbol}. " +
                        "Active decimal rule: ${decimalMode.label} (${decimalMode.example})."
                )
            }

            val jsonText = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
                buffer.toString()
            }

            if (jsonText.isBlank()) {
                return@withContext AiReadResult.Unavailable("AI returned an empty response.")
            }

            val json = JSONObject(jsonText)
            val readable = json.optBoolean("readable", false)
            val displayText = json.optString("displayText", "").trim()
            val unitRaw = json.optString("unit", "UNKNOWN").uppercase()
            val aiConfidence = json.optString("confidence", "LOW").uppercase()

            if (!readable || displayText.isBlank()) {
                return@withContext AiReadResult.Unavailable("AI could not read a clear weight number.")
            }

            val unit = when (unitRaw) {
                "KG" -> WeightUnit.KG
                "G" -> WeightUnit.G
                "LB" -> WeightUnit.LB
                else -> defaultUnit
            }

            val cleaned = displayText
                .replace(",", ".")
                .filter { it.isDigit() || it == '.' }
            val digitsOnly = cleaned.filter { it.isDigit() }
            if (digitsOnly.isEmpty()) {
                return@withContext AiReadResult.Unavailable("AI did not return valid digits.")
            }

            val (value, decimalsUsed, ambiguous) = WeightParser.applyDecimalRule(
                normalizedWithDot = cleaned,
                digitsOnly = digitsOnly,
                decimalMode = decimalMode
            )
            val weightKg = BigDecimal.valueOf(unit.toKg(value))
                .setScale(4, RoundingMode.HALF_UP)
                .toDouble()

            val mappedConfidence = if (aiConfidence == "HIGH" && !ambiguous) {
                OcrConfidence.AI_ONLY
            } else {
                OcrConfidence.MEDIUM
            }

            AiReadResult.Success(
                ParsedWeightResult(
                    rawText = displayText,
                    matchedToken = displayText,
                    digitsOnly = digitsOnly,
                    value = value,
                    unit = unit,
                    weightKg = weightKg,
                    decimalPlacesUsed = decimalsUsed,
                    confidence = mappedConfidence,
                    hadAmbiguousDot = ambiguous
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI scale reading timed out after fallback", e)
            AiReadResult.Unavailable("AI timed out. Check internet or verify manually.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI scale reading failed", e)
            AiReadResult.Unavailable(friendlyError(e))
        } finally {
            if (ownsScaled && !scaledBitmap.isRecycled) {
                scaledBitmap.recycle()
            }
        }
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary AI model timed out; failing over to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary AI model transient error; failing over to flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private fun friendlyError(e: Exception): String {
        val msg = e.message.orEmpty().lowercase()
        return when {
            "app check" in msg || "403" in msg -> "AI verification unavailable on this build (App Check)."
            "network" in msg || "unable to resolve" in msg || "unknownhost" in msg -> "Offline — AI unavailable."
            "quota" in msg || "429" in msg -> "AI rate limit reached. Try again shortly."
            else -> e.localizedMessage?.take(90) ?: "AI check unavailable."
        }
    }

    private fun downscaleIfNeeded(source: Bitmap, maxDim: Int): Bitmap {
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
}
