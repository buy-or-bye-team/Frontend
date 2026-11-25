package com.example.buyorbye.ui.detail

import com.example.buyorbye.data.feed.write.DeleteWishRequest
import com.example.buyorbye.data.feed.write.DeleteWishResult
import com.example.buyorbye.data.feed.write.WishDeleteRepository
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

class FirebaseWishDeleteStateHolderTest {
    @Test fun onlyServerConfirmedOwnerWithMatchingAuthCanOpenConfirmation() = runBlocking {
        val repo = FakeRepository()
        val holder = FirebaseWishDeleteStateHolder("owner", "wish", repo, this)
        assertFalse(holder.requestConfirmation("owner", serverConfirmed = false))
        assertFalse(holder.requestConfirmation(null, serverConfirmed = true))
        assertFalse(holder.requestConfirmation("other", serverConfirmed = true))
        repo.uid = null
        assertFalse(holder.requestConfirmation("owner", serverConfirmed = true))
        assertEquals(0, repo.calls)
        repo.uid = "owner"
        assertTrue(holder.requestConfirmation("owner", serverConfirmed = true))
        assertEquals(FirebaseWishDeletePhase.Confirming, holder.state.value.phase)
        assertEquals(0, repo.calls)
        holder.cancelConfirmation()
        assertEquals(FirebaseWishDeletePhase.Idle, holder.state.value.phase)
        assertEquals(0, repo.calls)
    }

    @Test fun confirmationStartsExactlyOneDeleteAndSuccessEventUsesRealWishId() = runBlocking {
        val repo = FakeRepository()
        val holder = FirebaseWishDeleteStateHolder("owner", "wish", repo, this)
        assertTrue(holder.requestConfirmation("owner", serverConfirmed = true))
        holder.confirm()
        holder.confirm()
        assertFalse(holder.canLeave())
        yield()
        assertEquals(DeleteWishRequest("owner", "wish"), repo.lastRequest)
        assertEquals(1, repo.calls)
        repo.complete(DeleteWishResult.Success("owner", "wish"))
        assertEquals(FirebaseWishDeletedEvent("owner", "wish"),
            withTimeout(2000) { holder.events.first() })
        assertEquals(FirebaseWishDeletePhase.Success, holder.state.value.phase)
        holder.confirm()
        assertEquals(1, repo.calls)
        assertNull(withTimeoutOrNull(50) { holder.events.first() })
    }

    @Test fun typedFailuresKeepDetailOpenAndMissingIsNotSuccess() = runBlocking {
        for ((result, phase) in listOf(
            DeleteWishResult.NotOwner to FirebaseWishDeletePhase.Failure,
            DeleteWishResult.AuthenticationFailure to FirebaseWishDeletePhase.Failure,
            DeleteWishResult.ConfirmedFailure to FirebaseWishDeletePhase.Failure,
            DeleteWishResult.Missing to FirebaseWishDeletePhase.Missing,
        )) {
            val repo = FakeRepository()
            val holder = FirebaseWishDeleteStateHolder("owner", "wish", repo, this)
            holder.requestConfirmation("owner", serverConfirmed = true)
            holder.confirm()
            yield()
            repo.complete(result)
            withTimeout(2000) { holder.state.first { it.phase == phase } }
            assertEquals(result, holder.state.value.result)
            assertTrue(holder.canLeave())
            assertNull(withTimeoutOrNull(30) { holder.events.first() })
        }
    }

    @Test fun unknownLocksDeleteAndDoesNotNavigate() = runBlocking {
        val repo = FakeRepository()
        val holder = FirebaseWishDeleteStateHolder("owner", "wish", repo, this)
        holder.requestConfirmation("owner", serverConfirmed = true)
        holder.confirm()
        yield()
        repo.complete(DeleteWishResult.OutcomeUnknown("owner", "wish"))
        withTimeout(2000) { holder.state.first { it.phase == FirebaseWishDeletePhase.Unknown } }
        assertFalse(holder.requestConfirmation("owner", serverConfirmed = true))
        holder.confirm()
        assertEquals(1, repo.calls)
        assertNull(withTimeoutOrNull(50) { holder.events.first() })
    }

    @Test fun changedUidOrMismatchedSuccessResultNeverNavigates() = runBlocking {
        for (changeAuth in listOf(true, false)) {
            val repo = FakeRepository()
            val holder = FirebaseWishDeleteStateHolder("owner", "wish", repo, this)
            holder.requestConfirmation("owner", serverConfirmed = true)
            holder.confirm()
            yield()
            if (changeAuth) repo.uid = "another-user"
            repo.complete(DeleteWishResult.Success("owner", if (changeAuth) "wish" else "other-wish"))
            withTimeout(2000) { holder.state.first { it.phase == FirebaseWishDeletePhase.Unknown } }
            assertNull(withTimeoutOrNull(50) { holder.events.first() })
        }
    }

    @Test fun logoutInvalidationDropsLateDeleteSuccess() = runBlocking {
        val repo = FakeRepository().apply { completeAfterCancellation = true }
        val holder = FirebaseWishDeleteStateHolder("owner", "wish", repo, this)
        holder.requestConfirmation("owner", serverConfirmed = true)
        holder.confirm()
        yield()
        holder.invalidate()
        repo.complete(DeleteWishResult.Success("owner", "wish"))
        delay(20)
        assertEquals(FirebaseWishDeletePhase.Idle, holder.state.value.phase)
        assertNull(withTimeoutOrNull(50) { holder.events.first() })
    }

    private class FakeRepository : WishDeleteRepository {
        var uid: String? = "owner"
        var calls = 0
        var lastRequest: DeleteWishRequest? = null
        var completeAfterCancellation = false
        private val answer = CompletableDeferred<DeleteWishResult>()
        override val authenticatedUserId get() = uid
        override suspend fun delete(request: DeleteWishRequest): DeleteWishResult {
            calls++
            lastRequest = request
            return if (completeAfterCancellation) withContext(NonCancellable) { answer.await() }
                else answer.await()
        }
        fun complete(result: DeleteWishResult) { answer.complete(result) }
    }
}
