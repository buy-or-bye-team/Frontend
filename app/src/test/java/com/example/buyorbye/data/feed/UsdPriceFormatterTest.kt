package com.example.buyorbye.data.feed

import org.junit.Assert.assertEquals
import org.junit.Test

class UsdPriceFormatterTest {
    @Test
    fun wholeDollarValuesOmitTheDecimalPortion() {
        assertEquals("\$0", formatUsdPrice(0))
        assertEquals("\$1", formatUsdPrice(100))
        assertEquals("\$23", formatUsdPrice(2_300))
        assertEquals("\$249", formatUsdPrice(24_900))
        assertEquals("\$1,000", formatUsdPrice(100_000))
    }

    @Test
    fun centValuesAlwaysShowTwoDigitsWithoutRounding() {
        assertEquals("\$0.01", formatUsdPrice(1))
        assertEquals("\$0.99", formatUsdPrice(99))
        assertEquals("\$1.50", formatUsdPrice(150))
        assertEquals("\$249.50", formatUsdPrice(24_950))
        assertEquals("\$249.99", formatUsdPrice(24_999))
    }

    @Test
    fun maximumSupportedMinorUnitsRemainExact() {
        assertEquals("\$92,233,720,368,547,758.07", formatUsdPrice(Long.MAX_VALUE))
    }
}
