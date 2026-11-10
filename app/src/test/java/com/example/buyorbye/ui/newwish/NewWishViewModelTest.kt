package com.example.buyorbye.ui.newwish

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NewWishViewModelTest {
    private val viewModel = NewWishViewModel(
        Clock.fixed(Instant.parse("2026-11-08T00:00:00Z"), ZoneOffset.UTC),
    )

    @Test
    fun defaultsMatchApprovedFormPolicy() {
        val state = viewModel.uiState.value
        assertEquals(EndTimeMode.NoEndTime, state.endTimeMode)
        assertEquals(com.example.buyorbye.data.feed.WishCategory.Electronics, state.category)
        assertEquals(com.example.buyorbye.data.feed.FeedScope.Public, state.visibility)
        assertFalse(state.isDirty)
    }

    @Test
    fun photoSelectionsAreDeduplicatedCappedAndRemovable() {
        viewModel.onPhotosSelected(
            listOf("content://1", "content://2", "content://2", "content://3"),
        )
        viewModel.onPhotosSelected(listOf("content://4", "content://5", "content://6"))

        assertEquals(5, viewModel.uiState.value.selectedPhotoUris.size)
        assertEquals(5, viewModel.uiState.value.selectedPhotoUris.distinct().size)
        viewModel.onPhotoRemoved("content://2")
        assertFalse("content://2" in viewModel.uiState.value.selectedPhotoUris)
        assertTrue(viewModel.uiState.value.isDirty)
    }

    @Test
    fun submitRevalidatesAnEndTimeThatExpiredWhileEditing() {
        val initialNow = Instant.parse("2026-11-08T10:00:00Z")
        val mutableClock = MutableClock(initialNow, ZoneOffset.UTC)
        val mutableClockViewModel = NewWishViewModel(mutableClock)
        mutableClockViewModel.onProductNameChange("Camera")
        mutableClockViewModel.onPriceChange("249.99")
        mutableClockViewModel.onEndTimeConfirmed(initialNow.plusSeconds(60))

        mutableClock.currentInstant = initialNow.plusSeconds(60)
        mutableClockViewModel.submit()

        val state = mutableClockViewModel.uiState.value
        assertFalse(state.isSubmitting)
        assertEquals(NewWishValidator.END_TIME_REQUIRED, state.validationError?.message)
        assertEquals(initialNow.plusSeconds(60), state.selectedEndTime)
    }

    @Test
    fun submitAcceptsNoEndTimeWithoutAnInstant() = runBlocking {
        viewModel.onProductNameChange("Camera")
        viewModel.onPriceChange("249.99")

        viewModel.submit()

        assertTrue(viewModel.uiState.value.isSubmitting)
        assertEquals(null, viewModel.uiState.value.selectedEndTime)
        val request = (viewModel.events.first() as NewWishEvent.Submit).request
        assertEquals("me", request.authorNickname)
        assertEquals("mock-user-me", request.authorUserId)
    }

    private class MutableClock(
        var currentInstant: Instant,
        private val currentZone: ZoneId,
    ) : Clock() {
        override fun getZone(): ZoneId = currentZone

        override fun withZone(zone: ZoneId): Clock = MutableClock(currentInstant, zone)

        override fun instant(): Instant = currentInstant
    }
}
