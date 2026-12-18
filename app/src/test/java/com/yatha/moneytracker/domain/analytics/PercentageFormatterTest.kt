package com.yatha.moneytracker.domain.analytics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PercentageFormatterTest {

    @Test
    fun formatsWholeTenthsAndHundredths_withoutFloatingPointArtifacts() {
        assertEquals("0%", PercentageFormatter.format(0))
        assertEquals("25%", PercentageFormatter.format(2_500))
        assertEquals("33.3%", PercentageFormatter.format(3_330))
        assertEquals("33.33%", PercentageFormatter.format(3_333))
        assertEquals("100%", PercentageFormatter.format(10_000))
    }

    @Test
    fun rejectsValuesOutsideAValidPercentage() {
        assertThrows(IllegalArgumentException::class.java) { PercentageFormatter.format(-1) }
        assertThrows(IllegalArgumentException::class.java) { PercentageFormatter.format(10_001) }
    }
}
