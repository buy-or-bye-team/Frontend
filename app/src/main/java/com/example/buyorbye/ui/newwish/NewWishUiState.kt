package com.example.buyorbye.ui.newwish

import com.example.buyorbye.data.feed.FeedScope
import com.example.buyorbye.data.feed.WishCategory
import java.time.Instant

enum class EndTimeMode {
    NoEndTime,
    SetEndTime,
}

enum class NewWishField {
    ProductName,
    Price,
    Category,
    EndTime,
    Photos,
}

data class NewWishValidationError(
    val message: String,
    val field: NewWishField,
)

data class NewWishUiState(
    val productName: String = "",
    val priceInput: String = "",
    val category: WishCategory = WishCategory.Electronics,
    val description: String = "",
    val visibility: FeedScope = FeedScope.Public,
    val endTimeMode: EndTimeMode = EndTimeMode.NoEndTime,
    val selectedEndTime: Instant? = null,
    val selectedPhotoUris: List<String> = emptyList(),
    val isSubmitting: Boolean = false,
    val validationError: NewWishValidationError? = null,
    val isDirty: Boolean = false,
)
