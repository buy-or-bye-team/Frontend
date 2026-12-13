package com.example.buyorbye.ui.newwish

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NewWishValidatorTest {
    private val now = Instant.parse("2026-11-08T00:00:00Z")

    @Test
    fun productNameAndPriceAreRequiredInOrder() {
        assertInvalid(NewWishUiState(), NewWishValidator.PRODUCT_NAME_REQUIRED)
        assertInvalid(
            NewWishUiState(productName = "Headphones"),
            NewWishValidator.PRICE_REQUIRED,
        )
    }

    @Test
    fun invalidZeroNegativeMalformedAndOverScaledPricesAreRejected() {
        listOf("0", "0.00", "-1", "abc", ".50", "1..2").forEach { price ->
            assertTrue(validate(price) is NewWishValidationResult.Invalid)
        }
        assertInvalid(validState(price = "1.001"), NewWishValidator.PRICE_SCALE)
    }

    @Test
    fun exactDecimalPriceConvertsToMinorUnitsWithoutDoubleRounding() {
        val result = validate("249.99") as NewWishValidationResult.Valid
        assertEquals(24_999L, result.value.priceMinorUnits)
        assertEquals("Headphones", result.value.productName)
    }

    @Test
    fun confirmedDollarInputsConvertToExactCentsWithoutProductCap() {
        val examples = mapOf("0.01" to 1L, "7" to 700L, "7.9" to 790L,
            "7.99" to 799L, "799.00" to 79_900L, "1000000.00" to 100_000_000L)
        examples.forEach { (price, cents) ->
            assertEquals(cents, (validate(price) as NewWishValidationResult.Valid).value.priceMinorUnits)
        }
    }

    @Test
    fun overflowingPriceAndPastEndTimeAreRejected() {
        assertInvalid(
            validState(price = "999999999999999999999999.99"),
            NewWishValidator.PRICE_OVERFLOW,
        )
        assertInvalid(
            validState().copy(
                endTimeMode = EndTimeMode.SetEndTime,
                selectedEndTime = now,
            ),
            NewWishValidator.END_TIME_REQUIRED,
        )
    }

    @Test
    fun optionalDescriptionPhotosAndFutureEndTimeAreAccepted() {
        val state = validState().copy(
            description = "  Optional description  ",
            selectedPhotoUris = listOf("content://one", "content://two"),
            endTimeMode = EndTimeMode.SetEndTime,
            selectedEndTime = now.plusSeconds(60),
        )
        val result = NewWishValidator.validate(state, now) as NewWishValidationResult.Valid
        assertEquals("Optional description", result.value.description)
    }

    @Test
    fun moreThanFivePhotosIsRejected() {
        assertInvalid(
            validState().copy(selectedPhotoUris = List(6) { "content://$it" }),
            NewWishValidator.MAX_PHOTOS,
        )
    }

    private fun validate(price: String) = NewWishValidator.validate(validState(price), now)

    private fun validState(price: String = "249.99") = NewWishUiState(
        productName = "  Headphones  ",
        priceInput = price,
    )

    private fun assertInvalid(state: NewWishUiState, message: String) {
        val result = NewWishValidator.validate(state, now) as NewWishValidationResult.Invalid
        assertEquals(message, result.error.message)
    }
}
