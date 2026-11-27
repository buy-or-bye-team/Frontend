package com.example.buyorbye.data.feed.vote

import com.example.buyorbye.data.feed.VoteChoice
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseVoteWriteRepositoryTest {
    @Test fun votePolicyFirstSameSwitchAndCombinedReward() {
        val first = VoteTransactionPolicy.effect(null, VoteChoice.Buy, 0, 0, false)
        assertEquals(VoteEffect(true, true, 1, 0, 10), first)
        assertEquals(VoteEffect(true, true, 0, 1, 20),
            VoteTransactionPolicy.effect(null, VoteChoice.Bye, 0, 0, true))
        assertEquals(VoteEffect(false, false, 1, 0, 0),
            VoteTransactionPolicy.effect(VoteChoice.Buy, VoteChoice.Buy, 1, 0, false))
        assertEquals(VoteEffect(true, false, 0, 1, 0),
            VoteTransactionPolicy.effect(VoteChoice.Buy, VoteChoice.Bye, 1, 0, true))
        assertEquals(VoteEffect(true, false, 1, 0, 0),
            VoteTransactionPolicy.effect(VoteChoice.Bye, VoteChoice.Buy, 0, 1, false))
    }

    @Test fun oneCombinedRequestIsTrimmedAndNoSeparateRewardDispatch() = runBlocking {
        val gateway = FakeGateway()
        val repo = FirebaseVoteWriteRepository(gateway)
        val result = repo.submit(VoteWriteRequest("voter", "wish", VoteChoice.Bye,
            "  I would wait  "))
        assertEquals(VoteWriteResult.Success(20, true), result)
        assertEquals(1, gateway.calls.size)
        assertEquals("I would wait", gateway.calls.single().commentText)
        assertEquals(VoteChoice.Bye, gateway.calls.single().choice)
    }

    @Test fun invalidAuthenticationAndWishNeverDispatch() = runBlocking {
        val gateway = FakeGateway()
        val repo = FirebaseVoteWriteRepository(gateway)
        assertTrue(repo.submit(VoteWriteRequest("other", "wish", VoteChoice.Buy)) is
            VoteWriteResult.ConfirmedFailure)
        assertTrue(repo.submit(VoteWriteRequest("voter", "bad/id", VoteChoice.Buy)) is
            VoteWriteResult.ConfirmedFailure)
        assertTrue(gateway.calls.isEmpty())
    }

    @Test fun duplicateDuringFlightIsBlockedAndUnknownCannotBeReplayed() = runBlocking {
        val gateway = FakeGateway()
        val completion = CompletableDeferred<VoteWriteResult>()
        gateway.next = { completion.await() }
        val repo = FirebaseVoteWriteRepository(gateway)
        val request = VoteWriteRequest("voter", "wish", VoteChoice.Buy, "comment")
        val first = async { repo.submit(request) }
        yield()
        assertEquals(VoteWriteResult.AlreadyInProgress, repo.submit(request))
        completion.complete(VoteWriteResult.OutcomeUnknown)
        assertEquals(VoteWriteResult.OutcomeUnknown, first.await())
        assertEquals(VoteWriteResult.OutcomeUnknown, repo.submit(request))
        assertEquals(1, gateway.calls.size)
    }

    @Test fun confirmedFailureCanBeRetriedButThrownErrorIsUnknown() = runBlocking {
        val gateway = FakeGateway()
        val repo = FirebaseVoteWriteRepository(gateway)
        val request = VoteWriteRequest("voter", "wish", VoteChoice.Buy)
        gateway.next = { VoteWriteResult.ConfirmedFailure("Permission denied") }
        assertTrue(repo.submit(request) is VoteWriteResult.ConfirmedFailure)
        gateway.next = { throw IllegalStateException("lost response") }
        assertEquals(VoteWriteResult.OutcomeUnknown, repo.submit(request))
        assertEquals(VoteWriteResult.OutcomeUnknown, repo.submit(request))
        assertEquals(2, gateway.calls.size)
    }

    @Test fun cancellationAfterDispatchDoesNotAuthorizeReplay() = runBlocking {
        val gateway = FakeGateway()
        gateway.next = { throw CancellationException("lost caller") }
        val repo = FirebaseVoteWriteRepository(gateway)
        val request = VoteWriteRequest("voter", "wish", VoteChoice.Buy, "comment")
        assertEquals(VoteWriteResult.OutcomeUnknown, repo.submit(request))
        assertEquals(VoteWriteResult.OutcomeUnknown, repo.submit(request))
        assertEquals(1, gateway.calls.size)
    }

    private class FakeGateway : VoteTransactionGateway {
        override val authenticatedUserId = "voter"
        val calls = mutableListOf<VoteWriteRequest>()
        var next: suspend () -> VoteWriteResult = { VoteWriteResult.Success(20, true) }
        override suspend fun submit(request: VoteWriteRequest): VoteWriteResult {
            calls += request
            return next()
        }
    }
}
