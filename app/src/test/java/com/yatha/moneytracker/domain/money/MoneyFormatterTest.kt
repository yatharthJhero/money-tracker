package com.yatha.moneytracker.domain.money

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger

class MoneyFormatterTest {

    private fun inr(paise: Long) = MoneyFormatter.format(paise, "INR")

    /** Amounts in the range a user can enter, plus boundaries: 1 paisa .. ₹99,99,99,999.99. */
    private val enterableSamples: List<Long> = (1L..20_000L) + listOf(
        99_999L, 100_000L, 100_001L, 100_099L, 100_100L,
        10_000_000L, 10_000_001L, 10_000_050L, 1_000_000_000L, 1_234_567_890L,
        RupeeAmountParser.MAX_AMOUNT_PAISE - 100L, RupeeAmountParser.MAX_AMOUNT_PAISE - 1L,
        RupeeAmountParser.MAX_AMOUNT_PAISE,
    )

    // --- Display: format() ---

    @Test
    fun requiredExamples() {
        assertEquals("₹100", inr(10_000L))
        assertEquals("₹250", inr(25_000L))
        assertEquals("₹49.50", inr(4_950L))
        assertEquals("₹199.99", inr(19_999L))
        assertEquals("₹0.01", inr(1L))
        assertEquals("₹1,00,000", inr(10_000_000L))
    }

    @Test
    fun wholeRupees_haveNoDecimalPlaces() {
        assertEquals("₹0", inr(0L))
        assertEquals("₹1", inr(100L))
        assertEquals("₹10", inr(1_000L))
        assertEquals("₹999", inr(99_900L))
        assertEquals("₹1,000", inr(100_000L))
    }

    @Test
    fun amountsWithPaise_alwaysShowBothDigits() {
        assertEquals("₹0.10", inr(10L)) // not "₹0.1"
        assertEquals("₹0.50", inr(50L))
        assertEquals("₹0.05", inr(5L))
        assertEquals("₹1.01", inr(101L))
        assertEquals("₹1.10", inr(110L))
        assertEquals("₹125.50", inr(12_550L))
        assertEquals("₹1,000.01", inr(100_001L))
        assertEquals("₹1,00,000.01", inr(10_000_001L)) // one paisa is never hidden or rounded away
        assertEquals("₹99,999.99", inr(9_999_999L)) // never rounded up to ₹1,00,000
    }

    @Test
    fun inrAmounts_useIndianDigitGrouping() {
        assertEquals("₹999.99", inr(99_999L))
        assertEquals("₹12,345.67", inr(1_234_567L))
        assertEquals("₹1,23,456.78", inr(12_345_678L))
        assertEquals("₹10,00,000", inr(100_000_000L)) // ten lakh
        assertEquals("₹1,00,00,000", inr(1_000_000_000L)) // one crore
        assertEquals("₹99,99,99,999.99", inr(RupeeAmountParser.MAX_AMOUNT_PAISE))
    }

    @Test
    fun extremeValues_doNotOverflow() {
        assertEquals("₹92,23,37,20,36,85,47,758.07", inr(Long.MAX_VALUE))
        assertEquals("-₹92,23,37,20,36,85,47,758.08", inr(Long.MIN_VALUE))
        assertEquals("-₹92,23,37,20,36,85,47,758", inr(Long.MIN_VALUE + 8L))
    }

    @Test
    fun exactAggregates_canExceedLongRange() {
        val beyondLong = BigInteger.valueOf(Long.MAX_VALUE).multiply(BigInteger.TWO)

        assertEquals("₹1,84,46,74,40,73,70,95,516.14", MoneyFormatter.format(beyondLong, "INR"))
        assertEquals("USD 184,467,440,737,095,516.14", MoneyFormatter.format(beyondLong, "USD"))
    }

    @Test
    fun negativeAmounts_keepTheSignInFront() {
        assertEquals("-₹125.50", inr(-12_550L))
        assertEquals("-₹0.01", inr(-1L))
        assertEquals("-₹100", inr(-10_000L))
    }

    @Test
    fun displayText_isExact_neverRoundedOrTruncated() {
        // Removing the symbol and grouping commas must give text that parses back to the very
        // same number of paise. Any rounding, truncation or dropped digit would break this.
        enterableSamples.forEach { paise ->
            val shown = inr(paise)
            val plain = shown.removePrefix("₹").replace(",", "")
            assertEquals("paise $paise shown as $shown", AmountParseResult.Valid(paise), RupeeAmountParser.parse(plain))
        }
    }

    @Test
    fun displayText_hasNoDecimalsOrExactlyTwo() {
        // Up to 3 digits, or Indian groups: 1-2 digits, then pairs, then a final group of 3.
        val shape = Regex("""₹(?:[0-9]{1,3}|[0-9]{1,2}(?:,[0-9]{2})*,[0-9]{3})(?:\.[0-9]{2})?""")
        enterableSamples.forEach { paise ->
            val shown = inr(paise)
            assertTrue("paise $paise shown as $shown", shape.matches(shown))
            assertEquals("decimals for $paise ($shown)", paise % 100 != 0L, shown.contains('.'))
        }
    }

    @Test
    fun otherCurrencies_followTheSameRule_withInternationalGrouping() {
        assertEquals("USD 1,234.56", MoneyFormatter.format(123_456L, "USD"))
        assertEquals("EUR 1,000,000", MoneyFormatter.format(100_000_000L, "EUR"))
        assertEquals("USD 0.05", MoneyFormatter.format(5L, "USD"))
        assertEquals("USD 12.30", MoneyFormatter.format(1_230L, "USD"))
    }

    // --- Edit field text: formatForInput() ---

    @Test
    fun formatForInput_usesPlainDigits_andOmitsZeroPaise() {
        assertEquals("100", MoneyFormatter.formatForInput(10_000L))
        assertEquals("250", MoneyFormatter.formatForInput(25_000L))
        assertEquals("49.50", MoneyFormatter.formatForInput(4_950L))
        assertEquals("199.99", MoneyFormatter.formatForInput(19_999L))
        assertEquals("0.01", MoneyFormatter.formatForInput(1L))
        assertEquals("100000", MoneyFormatter.formatForInput(10_000_000L)) // no grouping commas
        assertEquals("125.50", MoneyFormatter.formatForInput(12_550L))
        assertEquals("10.50", MoneyFormatter.formatForInput(1_050L))
        assertEquals("0.10", MoneyFormatter.formatForInput(10L))
        assertEquals("1", MoneyFormatter.formatForInput(100L))
        assertEquals("123456.78", MoneyFormatter.formatForInput(12_345_678L))
        assertEquals("999999999.99", MoneyFormatter.formatForInput(RupeeAmountParser.MAX_AMOUNT_PAISE))
    }

    @Test
    fun formatForInput_containsOnlyCharactersTheParserAccepts() {
        val plainNumber = Regex("""[0-9]+(\.[0-9]{2})?""")
        enterableSamples.forEach { paise ->
            val text = MoneyFormatter.formatForInput(paise)
            assertTrue("paise $paise gave \"$text\"", plainNumber.matches(text))
        }
    }

    @Test
    fun formatForInput_roundTripsThroughTheParser() {
        enterableSamples.forEach { paise ->
            assertEquals(
                "paise $paise",
                AmountParseResult.Valid(paise),
                RupeeAmountParser.parse(MoneyFormatter.formatForInput(paise)),
            )
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun formatForInput_rejectsNegativeAmounts() {
        MoneyFormatter.formatForInput(-1L)
    }
}
