package com.example.buyorbye.data.feed.like

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseLikeWriteRepositoryTest {
    @Test fun togglePassesActualUserAndWishWithoutOtherWrites() = runBlocking {
        val gateway = FakeGateway()
        val repo = FirebaseLikeWriteRepository(gateway)
        assertEquals(LikeWriteResult.Toggled(true), repo.toggle("viewer", "wish"))
        gateway.answer = { LikeWriteResult.Toggled(false) }
        assertEquals(LikeWriteResult.Toggled(false), repo.toggle("viewer", "wish"))
        assertEquals(listOf("viewer:wish", "viewer:wish"), gateway.calls)
    }

    @Test fun invalidAuthAndWishNeverDispatch() = runBlocking {
        val gateway = FakeGateway()
        val repo = FirebaseLikeWriteRepository(gateway)
        assertTrue(repo.toggle("other", "wish") is LikeWriteResult.ConfirmedFailure)
        assertTrue(repo.toggle("viewer", "bad/id") is LikeWriteResult.ConfirmedFailure)
        assertTrue(repo.toggle("viewer", " ") is LikeWriteResult.ConfirmedFailure)
        assertTrue(gateway.calls.isEmpty())
    }

    @Test fun duplicateAndUnknownNeverReplayToggle() = runBlocking {
        val gateway = FakeGateway()
        val pending = CompletableDeferred<LikeWriteResult>()
        gateway.answer = { pending.await() }
        val repo = FirebaseLikeWriteRepository(gateway)
        val first = async { repo.toggle("viewer", "wish") }
        yield()
        assertEquals(LikeWriteResult.AlreadyInProgress, repo.toggle("viewer", "wish"))
        pending.complete(LikeWriteResult.OutcomeUnknown)
        assertEquals(LikeWriteResult.OutcomeUnknown, first.await())
        assertEquals(LikeWriteResult.OutcomeUnknown, repo.toggle("viewer", "wish"))
        assertEquals(1, gateway.calls.size)
    }

    @Test fun confirmedFailureCanRetryButCancellationCannot() = runBlocking {
        val gateway = FakeGateway()
        gateway.answer = { LikeWriteResult.ConfirmedFailure("denied") }
        val repo = FirebaseLikeWriteRepository(gateway)
        assertTrue(repo.toggle("viewer", "wish") is LikeWriteResult.ConfirmedFailure)
        gateway.answer = { LikeWriteResult.Toggled(true) }
        assertEquals(LikeWriteResult.Toggled(true), repo.toggle("viewer", "wish"))
        val canceledGateway = FakeGateway()
        canceledGateway.answer = { throw CancellationException("lost response") }
        val canceled = FirebaseLikeWriteRepository(canceledGateway)
        assertEquals(LikeWriteResult.OutcomeUnknown, canceled.toggle("viewer", "wish"))
        assertEquals(LikeWriteResult.OutcomeUnknown, canceled.toggle("viewer", "wish"))
        assertEquals(1, canceledGateway.calls.size)
    }

    private class FakeGateway : LikeTransactionGateway {
        override val authenticatedUserId = "viewer"
        val calls = mutableListOf<String>()
        var answer: suspend () -> LikeWriteResult = { LikeWriteResult.Toggled(true) }
        override suspend fun toggle(userId: String, wishId: String): LikeWriteResult {
            calls += "$userId:$wishId"
            return answer()
        }
    }
}
