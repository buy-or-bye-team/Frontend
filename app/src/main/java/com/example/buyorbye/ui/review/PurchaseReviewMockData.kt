package com.example.buyorbye.ui.review

data class PurchaseReviewProduct(
    val name: String,
    val result: String,
)

object PurchaseReviewMockData {
    val product = PurchaseReviewProduct(
        name = "AirPods Pro (2nd gen)",
        result = "Result: Buy 62%",
    )
}
