package com.example.update

import org.junit.Assert.assertEquals
import org.junit.Test

class PanguVersionComparatorTest {
    @Test
    fun comparesNumericVersionParts() {
        assertEquals(1, PanguVersionComparator.compare("1.0.19", "1.0.18"))
        assertEquals(-1, PanguVersionComparator.compare("1.0.9", "1.0.10"))
        assertEquals(0, PanguVersionComparator.compare("v1.0.18", "1.0.18"))
    }
}
