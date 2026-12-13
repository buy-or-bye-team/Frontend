package com.example.buyorbye.data.feed.write

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseWishDeleteRepositoryTest {
    private val request = DeleteWishRequest("owner-uid", "wish-id")

    @Test fun rejectsInvalidIdsAndUnauthenticatedOrMismatchedUidBeforeGateway() = runBlocking {
        val gateway = FakeGateway()
        val repo = FirebaseWishDeleteRepository(gateway)
        assertEquals(DeleteWishResult.InvalidRequest, repo.delete(request.copy(wishId = "a/b")))
        assertEquals(DeleteWishResult.InvalidRequest, repo.delete(request.copy(wishId = "")))
        gateway.uid = null
        assertEquals(DeleteWishResult.AuthenticationFailure, repo.delete(request))
        gateway.uid = "other-uid"
        assertEquals(DeleteWishResult.AuthenticationFailure, repo.delete(request))
        assertEquals(0, gateway.calls)
    }

    @Test fun confirmedSuccessUsesActualIdsAndDoesNotRepeatRemoteDelete() = runBlocking {
        val gateway = FakeGateway().apply { result = DeleteWishResult.Success("owner-uid", "wish-id") }
        val repo = FirebaseWishDeleteRepository(gateway)
        assertEquals(DeleteWishResult.Success("owner-uid", "wish-id"), repo.delete(request))
        assertEquals(DeleteWishResult.Success("owner-uid", "wish-id"), repo.delete(request))
        assertEquals(request, gateway.lastRequest)
        assertEquals(1, gateway.calls)
    }

    @Test fun missingPermissionAndConfirmedFailureRemainDistinctFromSuccess() = runBlocking {
        for (result in listOf(DeleteWishResult.Missing, DeleteWishResult.NotOwner,
            DeleteWishResult.ConfirmedFailure)) {
            val gateway = FakeGateway().apply { this.result = result }
            val repo = FirebaseWishDeleteRepository(gateway)
            assertEquals(result, repo.delete(request))
            assertEquals(1, gateway.calls)
        }
    }

    @Test fun unknownResultBlocksSameWishButAllowsIndependentWish() = runBlocking {
        val gateway = FakeGateway().apply { result = DeleteWishResult.OutcomeUnknown("owner-uid", "wish-id") }
        val repo = FirebaseWishDeleteRepository(gateway)
        val unknown = repo.delete(request)
        assertTrue(unknown is DeleteWishResult.OutcomeUnknown)
        assertEquals(unknown, repo.delete(request))
        assertEquals(1, gateway.calls)
        gateway.result = DeleteWishResult.Success("owner-uid", "other-wish")
        assertEquals(DeleteWishResult.Success("owner-uid", "other-wish"),
            repo.delete(request.copy(wishId = "other-wish")))
        assertEquals(2, gateway.calls)
    }

    @Test fun concurrentDeleteIsRejectedAndCancellationLeavesUnknownLedger() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val hold = CompletableDeferred<DeleteWishResult>()
        val gateway = FakeGateway().apply { onDelete = { _, _ -> started.complete(Unit); hold.await() } }
        val repo = FirebaseWishDeleteRepository(gateway)
        val running = async { repo.delete(request) }
        started.await()
        assertEquals(DeleteWishResult.AlreadyInProgress, repo.delete(request))
        running.cancel()
        try { running.await() } catch (_: CancellationException) { }
        assertTrue(repo.delete(request) is DeleteWishResult.OutcomeUnknown)
        assertEquals(1, gateway.calls)
    }

    @Test fun changedUidAfterRemoteSuccessCannotBecomeCurrentUserSuccess() = runBlocking {
        val gateway = FakeGateway().apply {
            onDelete = { uid, wish ->
                this.uid = "other-uid"
                DeleteWishResult.Success(uid, wish)
            }
        }
        val repo = FirebaseWishDeleteRepository(gateway)
        assertEquals(DeleteWishResult.CompletedForPreviousUser("owner-uid", "wish-id"), repo.delete(request))
        assertEquals(DeleteWishResult.AuthenticationFailure, repo.delete(request))
        assertEquals(1, gateway.calls)
    }

    private class FakeGateway : WishDeleteGateway {
        var uid: String? = "owner-uid"
        var result: DeleteWishResult = DeleteWishResult.ConfirmedFailure
        var calls = 0
        var lastRequest: DeleteWishRequest? = null
        var onDelete: (suspend (String, String) -> DeleteWishResult)? = null
        override val authenticatedUserId get() = uid
        override suspend fun deleteWish(userId: String, wishId: String): DeleteWishResult {
            calls++
            lastRequest = DeleteWishRequest(userId, wishId)
            return onDelete?.invoke(userId, wishId) ?: result
        }
    }
}
