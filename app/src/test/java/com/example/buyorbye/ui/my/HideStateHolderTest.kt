package com.example.buyorbye.ui.my

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test

class HideStateHolderTest {
    @Test fun oneWritePerUidAndWishUntilConfirmedHidden() = runBlocking {
        val calls = mutableListOf<Pair<String, String>>()
        val reply = CompletableDeferred<Result<Unit>>()
        val holder = HideStateHolder("viewer", this, { "viewer" }, { uid, id ->
            calls += uid to id
            reply.await()
        }, { false })
        holder.submit("wish")
        holder.submit("wish")
        yield()
        assertEquals(listOf("viewer" to "wish"), calls)
        assertEquals(HidePhase.Saving, holder.state.value.phases["wish"])
        reply.complete(Result.success(Unit))
        yield()
        holder.acknowledge(emptySet())
        assertEquals(HidePhase.AwaitingSnapshot, holder.state.value.phases["wish"])
        holder.acknowledge(setOf("wish"))
        assertTrue(holder.state.value.phases.isEmpty())
    }

    @Test fun confirmedFailureAllowsManualRetryAndUncertainWriteStaysLocked() = runBlocking {
        var count = 0
        val holder = HideStateHolder("viewer", this, { "viewer" }, { _, _ ->
            if (++count == 1) Result.failure(IllegalArgumentException()) else throw IllegalStateException()
        }, { it is IllegalArgumentException })
        holder.submit("a/b")
        holder.submit("wish")
        yield()
        assertEquals(HidePhase.Failed, holder.state.value.phases["wish"])
        holder.submit("wish")
        yield()
        holder.submit("wish")
        assertEquals(HidePhase.Unknown, holder.state.value.phases["wish"])
        assertEquals(2, count)
    }

    @Test fun accountChangeInvalidatesPendingCompletionEvenAfterSameUidReturns() = runBlocking {
        var user = "one"
        var count = 0
        val reply = CompletableDeferred<Result<Unit>>()
        val holder = HideStateHolder("one", this, { user }, { _, _ -> count++; reply.await() }, { false })
        holder.submit("wish")
        yield()
        user = "two"
        holder.endSession()
        holder.submit("other")
        holder.acknowledge(setOf("wish"))
        user = "one"
        reply.complete(Result.success(Unit))
        yield()
        holder.submit("wish")
        assertEquals(1, count)
        assertEquals(HidePhase.Unknown, holder.state.value.phases["wish"])
    }
}
