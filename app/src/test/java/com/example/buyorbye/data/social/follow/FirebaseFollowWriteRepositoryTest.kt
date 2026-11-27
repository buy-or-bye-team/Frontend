package com.example.buyorbye.data.social.follow

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseFollowWriteRepositoryTest {
    @Test fun togglePassesActualUidPairAndBothDirections() = runBlocking {
        val gateway = FakeGateway()
        val repo = FirebaseFollowWriteRepository(gateway)
        assertEquals(FollowWriteResult.Toggled(true), repo.toggle("viewer", "target"))
        gateway.answer = { FollowWriteResult.Toggled(false) }
        assertEquals(FollowWriteResult.Toggled(false), repo.toggle("viewer", "target"))
        assertEquals(listOf("viewer:target", "viewer:target"), gateway.calls)
    }

    @Test fun invalidAuthSelfAndTargetNeverDispatch() = runBlocking {
        val gateway = FakeGateway()
        val repo = FirebaseFollowWriteRepository(gateway)
        assertTrue(repo.toggle("other", "target") is FollowWriteResult.ConfirmedFailure)
        assertTrue(repo.toggle("viewer", "viewer") is FollowWriteResult.ConfirmedFailure)
        assertTrue(repo.toggle("viewer", "bad/id") is FollowWriteResult.ConfirmedFailure)
        assertTrue(gateway.calls.isEmpty())
    }

    @Test fun duplicateAndUnknownDoNotReplayToggle() = runBlocking {
        val gateway = FakeGateway()
        val pending = CompletableDeferred<FollowWriteResult>()
        gateway.answer = { pending.await() }
        val repo = FirebaseFollowWriteRepository(gateway)
        val first = async { repo.toggle("viewer", "target") }
        yield()
        assertEquals(FollowWriteResult.AlreadyInProgress, repo.toggle("viewer", "target"))
        pending.complete(FollowWriteResult.OutcomeUnknown)
        assertEquals(FollowWriteResult.OutcomeUnknown, first.await())
        assertEquals(FollowWriteResult.OutcomeUnknown, repo.toggle("viewer", "target"))
        assertEquals(1, gateway.calls.size)
    }

    @Test fun confirmedFailureMayRetryButCancellationCannot() = runBlocking {
        val gateway = FakeGateway()
        gateway.answer = { FollowWriteResult.ConfirmedFailure("denied") }
        val repo = FirebaseFollowWriteRepository(gateway)
        assertTrue(repo.toggle("viewer", "target") is FollowWriteResult.ConfirmedFailure)
        gateway.answer = { FollowWriteResult.Toggled(true) }
        assertEquals(FollowWriteResult.Toggled(true), repo.toggle("viewer", "target"))
        val canceledGateway = FakeGateway()
        canceledGateway.answer = { throw CancellationException("lost result") }
        val canceled = FirebaseFollowWriteRepository(canceledGateway)
        assertEquals(FollowWriteResult.OutcomeUnknown, canceled.toggle("viewer", "target"))
        assertEquals(FollowWriteResult.OutcomeUnknown, canceled.toggle("viewer", "target"))
        assertEquals(1, canceledGateway.calls.size)
    }

    private class FakeGateway : FollowTransactionGateway {
        override val authenticatedUserId = "viewer"
        val calls = mutableListOf<String>()
        var answer: suspend () -> FollowWriteResult = { FollowWriteResult.Toggled(true) }
        override suspend fun toggle(userId: String, targetUserId: String): FollowWriteResult {
            calls += "$userId:$targetUserId"
            return answer()
        }
    }
}
