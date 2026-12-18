package com.yatha.moneytracker.domain.money

import java.math.BigInteger

/**
 * Formats an amount in minor units (paise) for display, using integer arithmetic only.
 *
 * - INR uses the ₹ symbol and Indian digit grouping: `12345678` -> `₹1,23,456.78`.
 * - Other currencies use the code and international grouping: `123456` (USD) -> `USD 1,234.56`.
 * - Whole amounts have no decimal places: `10000` -> `₹100`, `10000000` -> `₹1,00,000`.
 * - Any other amount shows both paise digits: `4950` -> `₹49.50`, `1` -> `₹0.01`.
 *
 * Nothing is ever rounded or dropped: the text always states the exact number of paise.
 * See docs/DECISIONS.md (D-013).
 *
 * Grouping is implemented here instead of with `java.text.NumberFormat`, because the JVM
 * (used by unit tests) and Android format Indian grouping differently.
 */
object MoneyFormatter {

    private const val INR = "INR"
    private const val RUPEE_SYMBOL = "₹"

    fun format(amountMinor: Long, currencyCode: String): String =
        format(BigInteger.valueOf(amountMinor), currencyCode)

    /** Formats an exact aggregate that may be larger than [Long.MAX_VALUE]. */
    fun format(amountMinor: BigInteger, currencyCode: String): String {
        val absolute = amountMinor.abs()
        val parts = absolute.divideAndRemainder(BigInteger.valueOf(100L))
        val major = parts[0]
        val minor = parts[1].toInt()
        val sign = if (amountMinor.signum() < 0) "-" else ""

        val isInr = currencyCode == INR
        val groupedMajor = if (isInr) groupIndian(major.toString()) else groupThousands(major.toString())
        val prefix = if (isInr) RUPEE_SYMBOL else "$currencyCode "
        return "$sign$prefix$groupedMajor${fractionSuffix(minor.toLong())}"
    }

    /**
     * Plain text for an editable amount field: ASCII digits and an optional `.`, with no
     * currency symbol or digit grouping.
     *
     * - Whole rupees have no decimals: `10000` -> `"100"`.
     * - Otherwise two decimals are shown: `12550` -> `"125.50"`, `5` -> `"0.05"`.
     *
     * The result always parses back to the same number of paise with [RupeeAmountParser.parse].
     */
    fun formatForInput(amountMinor: Long): String {
        require(amountMinor >= 0) { "Amount must not be negative, but was $amountMinor" }
        return "${amountMinor / 100}${fractionSuffix(amountMinor % 100)}"
    }

    /** `0` -> `""` (whole amount); otherwise exactly two digits: `5` -> `".05"`, `50` -> `".50"`. */
    private fun fractionSuffix(minor: Long): String =
        if (minor == 0L) "" else "." + minor.toString().padStart(2, '0')

    /** `12345678` -> `1,23,45,678`: last three digits, then groups of two. */
    private fun groupIndian(digits: String): String {
        if (digits.length <= 3) return digits
        val lastThree = digits.takeLast(3)
        val rest = digits.dropLast(3)
        val restGroups = rest.reversed().chunked(2).joinToString(",").reversed()
        return "$restGroups,$lastThree"
    }

    /** `1234567` -> `1,234,567`. */
    private fun groupThousands(digits: String): String =
        digits.reversed().chunked(3).joinToString(",").reversed()
}
