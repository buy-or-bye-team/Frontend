package com.example.buyorbye.ui.newwish

import com.example.buyorbye.data.feed.FeedScope
import com.example.buyorbye.data.feed.WishCategory
import com.example.buyorbye.data.feed.write.WishWriteAttempt
import com.example.buyorbye.data.feed.write.WishWriteRepository
import com.example.buyorbye.data.feed.write.WishWriteRequest
import com.example.buyorbye.data.feed.write.WishWriteResult
import com.example.buyorbye.data.feed.write.WishWriteStage
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseNewWishStateHolderTest {
    private val now = Instant.parse("2026-01-01T00:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)

    private fun filled(holder: FirebaseNewWishStateHolder) {
        holder.onProductNameChange("  Camera  ")
        holder.onPriceChange("7.99")
        holder.onDescriptionChange("  For travel  ")
        holder.onCategorySelected(WishCategory.Electronics)
        holder.onVisibilitySelected(FeedScope.Friends)
        holder.onEndTimeConfirmed(now.plusSeconds(3600))
        holder.onPhotosSelected(listOf("content://one", "content://two", "content://one"))
    }

    @Test fun mapsValidatedFormToActualUidCentsAndOrderedUris() = runBlocking {
        val fake = FakeWriteRepository()
        val holder = FirebaseNewWishStateHolder("real-uid", fake, this, clock) { "operation-1" }
        filled(holder)
        holder.submit()
        yield()
        val request = requireNotNull(fake.request)
        assertEquals("real-uid", request.userId)
        assertEquals("operation-1", request.operationId)
        assertEquals("Camera", request.title)
        assertEquals(799L, request.priceMinorUnits)
        assertEquals("For travel", request.description)
        assertEquals(listOf("content://one", "content://two"), request.photoUriStrings)
        assertEquals(FeedScope.Friends, request.visibility)
        assertEquals(now.plusSeconds(3600), request.endsAt)
        assertFalse(request.isUrgent)
        fake.complete(WishWriteResult.Success("real-uid", "real-wish-id", emptyList()))
        assertEquals(FirebaseNewWishEvent.Created("real-uid", "real-wish-id"),
            withTimeout(2000) { holder.events.first() })
        assertEquals(FirebaseNewWishPhase.ConfirmedSuccess, holder.state.value.phase)
        holder.submit()
        assertEquals(1, fake.calls)
        assertNull(withTimeoutOrNull(50) { holder.events.first() })
    }

    @Test fun validationAndUidMismatchNeverReachRepository() = runBlocking {
        val fake = FakeWriteRepository()
        val holder = FirebaseNewWishStateHolder("real-uid", fake, this, clock)
        holder.submit()
        assertEquals(FirebaseNewWishPhase.ValidationFailure, holder.state.value.phase)
        assertEquals(0, fake.calls)
        filled(holder)
        fake.authId = "different-uid"
        holder.submit()
        assertEquals(FirebaseNewWishPhase.ConfirmedFailure, holder.state.value.phase)
        assertTrue(holder.state.value.result is WishWriteResult.AuthenticationFailure)
        assertEquals(0, fake.calls)
    }

    @Test fun rapidSubmitAndEditsAreBlockedWhileRemoteWorkIsRunning() = runBlocking {
        val fake = FakeWriteRepository()
        val holder = FirebaseNewWishStateHolder("real-uid", fake, this, clock)
        filled(holder)
        holder.submit()
        holder.submit()
        holder.onPriceChange("799.00")
        holder.onPhotoRemoved("content://one")
        assertFalse(holder.canLeave())
        yield()
        assertEquals(1, fake.calls)
        assertEquals("7.99", holder.state.value.form.priceInput)
        assertEquals(2, holder.state.value.form.selectedPhotoUris.size)
        fake.complete(WishWriteResult.TransactionFailure("rejected", emptyList()))
        withTimeout(2000) { holder.state.first { it.phase == FirebaseNewWishPhase.ConfirmedFailure } }
        assertTrue(holder.canLeave())
    }

    @Test fun progressReflectsRepositoryAttemptStagesOnly() = runBlocking {
        val fake = FakeWriteRepository()
        val holder = FirebaseNewWishStateHolder("real-uid", fake, this, clock) { "operation-1" }
        filled(holder)
        holder.submit()
        yield()
        fake.stage = WishWriteStage.Uploading
        withTimeout(2000) { holder.state.first { it.phase == FirebaseNewWishPhase.Uploading } }
        assertEquals("Uploading photos...", holder.state.value.message)
        fake.stage = WishWriteStage.Submitting
        withTimeout(2000) { holder.state.first { it.phase == FirebaseNewWishPhase.Submitting } }
        fake.stage = WishWriteStage.CleaningUp
        withTimeout(2000) { holder.state.first { it.phase == FirebaseNewWishPhase.CleaningUp } }
        assertFalse(holder.canLeave())
        holder.submit()
        assertEquals(1, fake.calls)
        fake.complete(WishWriteResult.Success("real-uid", "wish", emptyList()))
        withTimeout(2000) { holder.state.first { it.phase == FirebaseNewWishPhase.ConfirmedSuccess } }
        Unit
    }

    @Test fun failuresKeepFormAndTypedResult() = runBlocking {
        val failures = listOf(
            WishWriteResult.ImageFailure("image", emptyList()),
            WishWriteResult.InsufficientPoints(12, emptyList()),
            WishWriteResult.TransactionFailure("transaction", emptyList()),
            WishWriteResult.ValidationFailure("price"),
        )
        for (failure in failures) {
            val fake = FakeWriteRepository()
            val holder = FirebaseNewWishStateHolder("real-uid", fake, this, clock)
            filled(holder)
            holder.submit()
            yield()
            fake.complete(failure)
            val expected = if (failure is WishWriteResult.ValidationFailure)
                FirebaseNewWishPhase.ValidationFailure else FirebaseNewWishPhase.ConfirmedFailure
            withTimeout(2000) { holder.state.first { it.phase == expected } }
            assertEquals(failure, holder.state.value.result)
            assertEquals("Camera", holder.state.value.form.productName.trim())
            assertEquals("7.99", holder.state.value.form.priceInput)
            assertFalse(holder.state.value.form.isSubmitting)
        }
    }

    @Test fun unknownAndInvalidSuccessIdNeverOfferAnotherSubmit() = runBlocking {
        for (result in listOf(
            WishWriteResult.OutcomeUnknown("real-uid", "operation-1", WishWriteStage.Submitting, emptyList()),
            WishWriteResult.Success("real-uid", "", emptyList()),
        )) {
            val fake = FakeWriteRepository()
            val holder = FirebaseNewWishStateHolder("real-uid", fake, this, clock)
            filled(holder)
            holder.submit()
            yield()
            fake.complete(result)
            withTimeout(2000) { holder.state.first { it.phase == FirebaseNewWishPhase.OutcomeUnknown } }
            assertTrue(holder.state.value.form.isSubmitting)
            holder.leave()
            holder.prepareForOpen()
            holder.submit()
            assertEquals(1, fake.calls)
            assertNull(withTimeoutOrNull(50) { holder.events.first { it is FirebaseNewWishEvent.Created } })
        }
    }

    @Test fun changedUidSuppressesLateSuccessNavigation() = runBlocking {
        val fake = FakeWriteRepository()
        val holder = FirebaseNewWishStateHolder("real-uid", fake, this, clock)
        filled(holder)
        holder.submit()
        yield()
        fake.authId = null
        fake.complete(WishWriteResult.Success("real-uid", "real-wish", emptyList()))
        withTimeout(2000) { holder.state.first { it.phase == FirebaseNewWishPhase.OutcomeUnknown } }
        assertNull(withTimeoutOrNull(50) { holder.events.first { it is FirebaseNewWishEvent.Created } })
    }

    @Test fun invalidationDuringLateResponseCannotNavigateOrChangeNewState() = runBlocking {
        val fake = FakeWriteRepository().apply { completeEvenAfterCancellation = true }
        val holder = FirebaseNewWishStateHolder("real-uid", fake, this, clock)
        filled(holder)
        holder.submit()
        yield()
        holder.invalidate()
        fake.complete(WishWriteResult.Success("real-uid", "late-wish", emptyList()))
        delay(20)
        assertEquals(FirebaseNewWishPhase.Idle, holder.state.value.phase)
        assertNull(withTimeoutOrNull(50) { holder.events.first { it is FirebaseNewWishEvent.Created } })
    }

    @Test fun reopeningAfterSuccessDropsAnUnconsumedOldNavigationEvent() = runBlocking {
        val fake = FakeWriteRepository()
        val holder = FirebaseNewWishStateHolder("real-uid", fake, this, clock)
        filled(holder)
        holder.submit()
        yield()
        fake.complete(WishWriteResult.Success("real-uid", "old-wish", emptyList()))
        withTimeout(2000) { holder.state.first { it.phase == FirebaseNewWishPhase.ConfirmedSuccess } }
        holder.prepareForOpen()
        assertEquals(FirebaseNewWishPhase.Idle, holder.state.value.phase)
        assertNull(withTimeoutOrNull(50) { holder.events.first { it is FirebaseNewWishEvent.Created } })
    }

    private class FakeWriteRepository : WishWriteRepository {
        var authId: String? = "real-uid"
        var request: WishWriteRequest? = null
        var calls = 0
        var stage: WishWriteStage = WishWriteStage.CheckingProfile
        var completeEvenAfterCancellation = false
        private val answer = CompletableDeferred<WishWriteResult>()
        override val authenticatedUserId get() = authId
        override fun attempt(userId: String, operationId: String): WishWriteAttempt? =
            request?.let { WishWriteAttempt(userId, operationId, stage) }
        override suspend fun submit(input: WishWriteRequest): WishWriteResult {
            calls++
            request = input
            return if (completeEvenAfterCancellation) withContext(NonCancellable) { answer.await() }
                else answer.await()
        }
        fun complete(result: WishWriteResult) { answer.complete(result) }
    }
}
