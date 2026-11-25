package com.example.buyorbye.ui.home

import org.junit.Assert.assertEquals
import org.junit.Test

class ReadPriceFormatterTest {
    @Test fun usdUsesExistingMinorUnitFormatter() {
        assertEquals("$249", formatReadPrice(24_900, "USD"))
        assertEquals("$249.99", formatReadPrice(24_999, "USD"))
    }

    @Test fun otherCurrencyIsNotSilentlyConvertedOrRelabeledUsd() {
        assertEquals("KRW 799 minor units", formatReadPrice(799, "KRW"))
        assertEquals("Unsupported currency", formatReadPrice(799, "unknown"))
    }
}
