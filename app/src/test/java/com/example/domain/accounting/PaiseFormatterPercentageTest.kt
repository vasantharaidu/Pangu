package com.example.domain.accounting

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PaiseFormatterPercentageTest {

    @Test
    fun splitsPercentageSharesWithoutLosingPaise() {
        val shares = PaiseFormatter.splitByPercentages(
            totalPaise = 10_001L,
            percentages = mapOf(
                "alice" to BigDecimal("33.33"),
                "bob" to BigDecimal("33.33"),
                "cara" to BigDecimal("33.34")
            )
        )
        assertEquals(10_001L, shares.values.sum())
        assertEquals(3_333L, shares["alice"])
        assertEquals(3_333L, shares["bob"])
        assertEquals(3_335L, shares["cara"])
    }

    @Test
    fun distributesOnePaiseRemainderDeterministically() {
        val shares = PaiseFormatter.splitByPercentages(
            totalPaise = 1L,
            percentages = mapOf(
                "bob" to BigDecimal("50"),
                "alice" to BigDecimal("50")
            )
        )
        assertEquals(1L, shares.values.sum())
        assertEquals(1L, shares["alice"])
        assertEquals(0L, shares["bob"])
    }

    @Test
    fun rejectsPercentagesThatDoNotTotalOneHundred() {
        assertThrows(IllegalArgumentException::class.java) {
            PaiseFormatter.splitByPercentages(
                totalPaise = 100L,
                percentages = mapOf(
                    "alice" to BigDecimal("60"),
                    "bob" to BigDecimal("39.99")
                )
            )
        }
    }
}
