package com.example.buyorbye.ui.newwish

import java.math.BigDecimal
import java.time.Instant

internal data class ValidatedNewWish(
    val productName: String,
    val priceMinorUnits: Long,
    val description: String,
)

internal sealed interface NewWishValidationResult {
    data class Valid(val value: ValidatedNewWish) : NewWishValidationResult
    data class Invalid(val error: NewWishValidationError) : NewWishValidationResult
}

internal object NewWishValidator {
    const val PRODUCT_NAME_REQUIRED = "Product name is required."
    const val PRICE_REQUIRED = "Price is required."
    const val PRICE_INVALID = "Enter a valid positive price."
    const val PRICE_SCALE = "Price can have up to two decimal places."
    const val PRICE_OVERFLOW = "Price is too large."
    const val END_TIME_REQUIRED = "End time must be in the future."
    const val MAX_PHOTOS = "Up to 5 photos are allowed."

    private val pricePattern = Regex("^[0-9]+(?:\\.[0-9]+)?$")

    fun validate(state: NewWishUiState, now: Instant): NewWishValidationResult {
        val productName = state.productName.trim()
        if (productName.isBlank()) {
            return invalid(PRODUCT_NAME_REQUIRED, NewWishField.ProductName)
        }

        val price = state.priceInput.trim()
        if (price.isBlank()) return invalid(PRICE_REQUIRED, NewWishField.Price)
        if (!pricePattern.matches(price)) return invalid(PRICE_INVALID, NewWishField.Price)

        val decimal = try {
            BigDecimal(price)
        } catch (_: NumberFormatException) {
            return invalid(PRICE_INVALID, NewWishField.Price)
        }
        if (decimal.scale() > 2) return invalid(PRICE_SCALE, NewWishField.Price)
        if (decimal <= BigDecimal.ZERO) return invalid(PRICE_INVALID, NewWishField.Price)

        val minorUnits = try {
            decimal.movePointRight(2).longValueExact()
        } catch (_: ArithmeticException) {
            return invalid(PRICE_OVERFLOW, NewWishField.Price)
        }

        if (state.selectedPhotoUris.size > 5) {
            return invalid(MAX_PHOTOS, NewWishField.Photos)
        }
        if (
            state.endTimeMode == EndTimeMode.SetEndTime &&
            (state.selectedEndTime == null || !state.selectedEndTime.isAfter(now))
        ) {
            return invalid(END_TIME_REQUIRED, NewWishField.EndTime)
        }

        return NewWishValidationResult.Valid(
            ValidatedNewWish(
                productName = productName,
                priceMinorUnits = minorUnits,
                description = state.description.trim(),
            ),
        )
    }

    private fun invalid(message: String, field: NewWishField) =
        NewWishValidationResult.Invalid(NewWishValidationError(message, field))
}
