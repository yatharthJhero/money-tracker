package com.yatha.moneytracker.domain.analytics

/** Formats exact basis points without floating-point conversion. */
object PercentageFormatter {
    fun format(basisPoints: Int): String {
        require(basisPoints in 0..10_000) { "basisPoints must be 0..10000, was $basisPoints" }
        val whole = basisPoints / 100
        val fraction = basisPoints % 100
        return when {
            fraction == 0 -> "$whole%"
            fraction % 10 == 0 -> "$whole.${fraction / 10}%"
            else -> "$whole.${fraction.toString().padStart(2, '0')}%"
        }
    }
}
