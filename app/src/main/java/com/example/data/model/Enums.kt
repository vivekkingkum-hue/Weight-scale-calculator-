package com.example.data.model

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DecimalMode(
    val label: String,
    val shortLabel: String,
    val example: String,
    val digitsAfterDecimal: Int?
) {
    FIXED_3(
        label = "Last 3 digits (default)",
        shortLabel = "3 dec",
        example = "12345 → 12.345",
        digitsAfterDecimal = 3
    ),
    FIXED_2(
        label = "Last 2 digits",
        shortLabel = "2 dec",
        example = "12345 → 123.45",
        digitsAfterDecimal = 2
    ),
    FIXED_1(
        label = "Last 1 digit",
        shortLabel = "1 dec",
        example = "12345 → 1234.5",
        digitsAfterDecimal = 1
    ),
    FIXED_0(
        label = "Whole number",
        shortLabel = "0 dec",
        example = "12345 → 12345",
        digitsAfterDecimal = 0
    ),
    AUTO_DOT(
        label = "Auto detect dot",
        shortLabel = "Auto",
        example = "Uses visible dot",
        digitsAfterDecimal = null
    );

    companion object {
        fun fromName(name: String?): DecimalMode =
            entries.firstOrNull { it.name == name } ?: FIXED_3
    }
}

enum class WeightUnit(val symbol: String, val label: String, val toKgFactor: Double) {
    KG("kg", "Kilograms (kg)", 1.0),
    G("g", "Grams (g)", 0.001),
    LB("lb", "Pounds (lb)", 0.45359237);

    fun toKg(value: Double): Double = value * toKgFactor

    fun fromKg(kg: Double): Double = kg / toKgFactor

    companion object {
        fun fromName(name: String?): WeightUnit =
            entries.firstOrNull { it.name == name } ?: KG

        fun detectFromText(text: String): WeightUnit? {
            val lower = text.lowercase(Locale.ROOT)
            return when {
                Regex("\\bkg\\b|kgs|kilo").containsMatchIn(lower) -> KG
                Regex("\\blb\\b|lbs").containsMatchIn(lower) -> LB
                Regex("(?<![a-z])g\\b|gm|grams?").containsMatchIn(lower) &&
                    !lower.contains("kg") -> G
                else -> null
            }
        }
    }
}

enum class ScalePreset(val title: String, val description: String, val defaultContrast: Float) {
    AUTO("Universal Auto", "Works with mixed digital scales", 1.35f),
    LED_RED("Red / Orange LED", "7-segment red or amber displays", 1.8f),
    LED_GREEN("Green / Blue LED", "Bright green, blue, or white LEDs", 1.75f),
    LCD_DARK("LCD Display", "Black digits on grey or green screen", 1.5f),
    RECEIPT("Printed Slip", "Paper tickets and weight receipts", 1.3f);

    companion object {
        fun fromName(name: String?): ScalePreset =
            entries.firstOrNull { it.name == name } ?: AUTO
    }
}

enum class OcrConfidence(val label: String) {
    VERIFIED_HYBRID("OCR+AI"),
    HIGH("Verified"),
    AI_ONLY("AI"),
    MEDIUM("Check"),
    MANUAL("Manual");

    companion object {
        fun fromName(name: String?): OcrConfidence =
            entries.firstOrNull { it.name == name } ?: MANUAL
    }
}

enum class DateRangeFilter(val label: String) {
    NOW("Now"),
    TODAY("Today"),
    LAST_7("7 Days"),
    LAST_30("30 Days"),
    ALL("All")
}

object WeightFormat {
    private val symbols = DecimalFormatSymbols(Locale.US)

    fun formatWeight(value: Double, decimals: Int = 3): String {
        val clamped = decimals.coerceIn(0, 4)
        val pattern = if (clamped == 0) "0" else "0." + "0".repeat(clamped)
        return DecimalFormat(pattern, symbols).format(
            BigDecimal.valueOf(value).setScale(clamped, RoundingMode.HALF_UP)
        )
    }

    fun formatCompact(value: Double, maxDecimals: Int = 3): String {
        val bd = BigDecimal.valueOf(value)
            .setScale(maxDecimals.coerceIn(0, 6), RoundingMode.HALF_UP)
            .stripTrailingZeros()
        return bd.toPlainString()
    }

    fun formatKgWithUnit(kg: Double, decimals: Int = 3): String =
        "${formatWeight(kg, decimals)} kg"

    fun formatRupees(amount: Double): String {
        val rounded = BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP)
        val indiaFormat = DecimalFormat("#,##0.00", symbols)
        return "₹${indiaFormat.format(rounded)}"
    }

    fun formatRate(rate: Double): String {
        val bd = BigDecimal.valueOf(rate).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros()
        return "₹${bd.toPlainString()}/kg"
    }

    fun todayKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun dateKeyFor(timestamp: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timestamp))

    fun dateKeyDaysAgo(daysAgo: Int): String {
        val millis = System.currentTimeMillis() - daysAgo * 86_400_000L
        return dateKeyFor(millis)
    }

    fun displayDate(dateKey: String): String {
        return runCatching {
            val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateKey) ?: return dateKey
            val today = todayKey()
            val yesterday = dateKeyDaysAgo(1)
            when (dateKey) {
                today -> "Today"
                yesterday -> "Yesterday"
                else -> SimpleDateFormat("dd MMM yyyy", Locale.US).format(parsed)
            }
        }.getOrDefault(dateKey)
    }

    fun displayTime(timestamp: Long): String =
        SimpleDateFormat("hh:mm a", Locale.US).format(Date(timestamp))

    fun displayDateTime(timestamp: Long): String =
        SimpleDateFormat("dd MMM, hh:mm a", Locale.US).format(Date(timestamp))
}
