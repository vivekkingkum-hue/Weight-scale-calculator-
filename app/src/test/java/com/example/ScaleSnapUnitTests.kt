package com.example

import com.example.calculator.CalculatorEngine
import com.example.data.model.DecimalMode
import com.example.data.model.WeightUnit
import com.example.ocr.WeightParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScaleSnapUnitTests {

    @Test
    fun weightParser_defaultThreeDecimals_insertsDotBeforeLastThreeDigits() {
        val result = WeightParser.parse("12345 kg", DecimalMode.FIXED_3, WeightUnit.KG)
        assertNotNull(result)
        assertEquals(12.345, result!!.weightKg, 0.0001)
        assertEquals(3, result.decimalPlacesUsed)
    }

    @Test
    fun weightParser_shortDigits_threeDecimalsPadsZero() {
        val r1 = WeightParser.parse("500", DecimalMode.FIXED_3, WeightUnit.KG)
        assertNotNull(r1)
        assertEquals(0.500, r1!!.weightKg, 0.0001)

        val r2 = WeightParser.parse("4520", DecimalMode.FIXED_3, WeightUnit.KG)
        assertNotNull(r2)
        assertEquals(4.520, r2!!.weightKg, 0.0001)
    }

    @Test
    fun weightParser_editableDecimalModesWork() {
        val twoDec = WeightParser.parse("12345", DecimalMode.FIXED_2, WeightUnit.KG)
        assertEquals(123.45, twoDec!!.weightKg, 0.0001)

        val oneDec = WeightParser.parse("12345", DecimalMode.FIXED_1, WeightUnit.KG)
        assertEquals(1234.5, oneDec!!.weightKg, 0.0001)

        val zeroDec = WeightParser.parse("12345", DecimalMode.FIXED_0, WeightUnit.KG)
        assertEquals(12345.0, zeroDec!!.weightKg, 0.0001)

        val autoDot = WeightParser.parse("12.50 kg", DecimalMode.AUTO_DOT, WeightUnit.KG)
        assertEquals(12.5, autoDot!!.weightKg, 0.0001)
    }

    @Test
    fun weightParser_handlesLookalikesAndUserRules() {
        val r = WeightParser.parse("12O4S kg", DecimalMode.FIXED_3, WeightUnit.KG)
        assertNotNull(r)
        assertEquals(12.045, r!!.weightKg, 0.0001)

        val custom = WeightParser.parse(
            rawText = "12A45",
            decimalMode = DecimalMode.FIXED_3,
            defaultUnit = WeightUnit.KG,
            customReplacements = mapOf('A' to '3')
        )
        assertNotNull(custom)
        assertEquals(12.345, custom!!.weightKg, 0.0001)
    }

    @Test
    fun weightParser_convertsGramsAndPoundsToKg() {
        val grams = WeightParser.parse("2500 g", DecimalMode.FIXED_0, WeightUnit.KG)
        assertNotNull(grams)
        assertEquals(WeightUnit.G, grams!!.unit)
        assertEquals(2.5, grams.weightKg, 0.0001)

        val pounds = WeightParser.parse("10.00 lb", DecimalMode.FIXED_2, WeightUnit.KG)
        assertNotNull(pounds)
        assertEquals(WeightUnit.LB, pounds!!.unit)
        assertEquals(4.5359, pounds.weightKg, 0.001)
    }

    @Test
    fun calculatorEngine_handlesPrecedenceParenthesesAndPercentages() {
        val sumMul = CalculatorEngine.evaluate("12.345 + 8.500 * 2").getOrThrow()
        assertEquals("29.345", CalculatorEngine.formatResult(sumMul))

        val parens = CalculatorEngine.evaluate("(12.345 + 7.655) × 42").getOrThrow()
        assertEquals("840", CalculatorEngine.formatResult(parens))

        val discount = CalculatorEngine.evaluate("1000 − 5%").getOrThrow()
        assertEquals("950", CalculatorEngine.formatResult(discount))

        val div = CalculatorEngine.evaluate("100 ÷ 4").getOrThrow()
        assertEquals("25", CalculatorEngine.formatResult(div))

        assertTrue(CalculatorEngine.evaluate("10 ÷ 0").isFailure)
    }
}
