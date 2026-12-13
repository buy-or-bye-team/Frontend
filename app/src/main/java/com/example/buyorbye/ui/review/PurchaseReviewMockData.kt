package com.example.buyorbye.ui.review

data class PurchaseReviewProduct(
    val name: String,
    val result: String,
    val imageUri: String? = null,
)

object PurchaseReviewMockData {
    fun forMyWishId(myWishId: String): PurchaseReviewProduct? = when (myWishId) {
        "my-wish-airpods" -> product
        else -> null
    }

    val product = PurchaseReviewProduct(
        name = "AirPods Pro (2nd gen)",
        result = "Result: Buy 62%",
    )
}
