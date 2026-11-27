package com.example.buyorbye.ui.vote

import com.example.buyorbye.data.feed.FeedScope
import com.example.buyorbye.data.feed.VoteChoice
import com.example.buyorbye.data.feed.Wish
import com.example.buyorbye.data.feed.WishCardVariant
import com.example.buyorbye.data.feed.WishCategory
import com.example.buyorbye.data.feed.vote.VoteWriteRepository
import com.example.buyorbye.data.feed.vote.VoteWriteRequest
import com.example.buyorbye.data.feed.vote.VoteWriteResult
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseVoteStateHolderTest {
    private val clock = Clock.fixed(Instant.parse("2026-11-25T00:00:00Z"), ZoneOffset.UTC)

    @Test fun successRefreshesProfileWithoutMakingAnotherVote() = runBlocking {
        val repository = FakeRepository()
        var refreshes = 0
        val holder = holder(repository) { refreshes++; Result.success(Unit) }
        holder.bind("voter")
        holder.submit("voter", wish(), VoteChoice.Buy)
        yield()
        assertEquals(FirebaseVotePhase.Success, holder.state.value.forWish("wish").phase)
        assertEquals(10, holder.state.value.forWish("wish").earnedPoints)
        assertEquals(1, refreshes)
        assertEquals(1, repository.calls.size)
        assertFalse(holder.canVote("voter", wish()))
        holder.acknowledgeRead("voter", wish())
        assertFalse(holder.canVote("voter", wish()))
        holder.acknowledgeRead("voter", wish().copy(localVote = VoteChoice.Buy))
        assertTrue(holder.canVote("voter", wish()))
    }

    @Test fun duplicateAndUnknownLeaveCommentProtected() = runBlocking {
        val repository = FakeRepository()
        val completion = CompletableDeferred<VoteWriteResult>()
        repository.next = { completion.await() }
        val holder = holder(repository) { Result.success(Unit) }
        holder.bind("voter")
        holder.submit("voter", wish(), VoteChoice.Bye, "hello")
        holder.submit("voter", wish(), VoteChoice.Bye, "hello")
        assertEquals(1, repository.calls.size)
        completion.complete(VoteWriteResult.OutcomeUnknown)
        yield()
        assertEquals(FirebaseVotePhase.OutcomeUnknown, holder.state.value.forWish("wish").phase)
        holder.submit("voter", wish(), VoteChoice.Bye, "hello")
        assertEquals(1, repository.calls.size)
    }

    @Test fun failureKeepsVoteAvailableAndRefreshFailureDoesNotEraseSuccess() = runBlocking {
        val repository = FakeRepository()
        repository.next = { VoteWriteResult.ConfirmedFailure("Permission denied") }
        val holder = holder(repository) { Result.failure(IllegalStateException()) }
        holder.bind("voter")
        holder.submit("voter", wish(), VoteChoice.Buy)
        yield()
        assertEquals(FirebaseVotePhase.ConfirmedFailure, holder.state.value.forWish("wish").phase)
        assertTrue(holder.canVote("voter", wish()))
        repository.next = { VoteWriteResult.Success(20, true) }
        holder.submit("voter", wish(), VoteChoice.Bye, "comment")
        yield()
        assertEquals(FirebaseVotePhase.Success, holder.state.value.forWish("wish").phase)
        assertTrue(holder.state.value.forWish("wish").message!!.contains("could not be refreshed"))
        assertEquals(2, repository.calls.size)
    }

    @Test fun selfDeadlineAndMissingSessionNeverDispatch() = runBlocking {
        val repository = FakeRepository()
        val holder = holder(repository) { Result.success(Unit) }
        holder.bind("voter")
        holder.submit("voter", wish(author = "voter"), VoteChoice.Buy)
        assertEquals(FirebaseVotePhase.ConfirmedFailure, holder.state.value.forWish("wish").phase)
        holder.submit("voter", wish(end = clock.instant()), VoteChoice.Buy)
        assertEquals(FirebaseVotePhase.ConfirmedFailure, holder.state.value.forWish("wish").phase)
        assertFalse(holder.canVote("other", wish()))
        assertTrue(repository.calls.isEmpty())
    }

    private fun holder(repository: VoteWriteRepository,
        refresh: suspend (String) -> Result<Unit>) = FirebaseVoteStateHolder(repository,
        CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), refresh, clock)

    private fun wish(author: String = "author", end: Instant? = null) = Wish(
        id = "wish", authorNickname = "author", scope = FeedScope.Public,
        category = WishCategory.Other, title = "Test", priceMinorUnits = 100,
        currencyCode = "USD", commentCount = 0, buyVotes = 0, byeVotes = 0,
        createdAt = clock.instant(), endsAt = end, cardVariant = WishCardVariant.SoftDualTone,
        authorUserId = author)

    private class FakeRepository : VoteWriteRepository {
        override val authenticatedUserId = "voter"
        val calls = mutableListOf<VoteWriteRequest>()
        var next: suspend () -> VoteWriteResult = { VoteWriteResult.Success(10, false) }
        override suspend fun submit(request: VoteWriteRequest): VoteWriteResult {
            calls += request
            return next()
        }
    }
}
