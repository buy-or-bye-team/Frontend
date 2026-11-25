package com.example.buyorbye.ui.home

import com.example.buyorbye.data.feed.formatUsdPrice

/** Non-USD minor-unit scales are unknown; show the stored unit without conversion. */
internal fun formatReadPrice(minorUnits: Long, currencyCode: String): String {
    val code = currencyCode.trim().uppercase()
    if (code == "USD") return formatUsdPrice(minorUnits)
    return if (code.matches(Regex("[A-Z]{3}"))) "$code $minorUnits minor units" else "Unsupported currency"
}
