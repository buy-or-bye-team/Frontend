package com.example.buyorbye.data.feed

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

internal fun formatUsdPrice(priceMinorUnits: Long): String {
    val hasCents = priceMinorUnits % 100L != 0L
    val formatter = DecimalFormat("#,##0", DecimalFormatSymbols(Locale.US)).apply {
        positivePrefix = "\$"
        negativePrefix = "-\$"
        minimumFractionDigits = if (hasCents) 2 else 0
        maximumFractionDigits = if (hasCents) 2 else 0
        roundingMode = RoundingMode.UNNECESSARY
    }
    return formatter.format(BigDecimal.valueOf(priceMinorUnits, 2))
}
