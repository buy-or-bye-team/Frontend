package com.example.buyorbye.ui.my

import com.example.buyorbye.data.personal.HiddenRecord
import com.example.buyorbye.data.personal.UnhideResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class UnhideStateHolderTest {
    private val record = HiddenRecord("wish", 123)

    @Test fun oneDeleteForCurrentUidAndIdThenWaitForConfirmedReload() = runBlocking {
        val result = CompletableDeferred<UnhideResult>()
        val calls = mutableListOf<Pair<String,String>>()
        val holder = UnhideStateHolder("viewer", this, { "viewer" }) { uid, wishId ->
            calls += uid to wishId
            result.await()
        }
        holder.submit(record)
        holder.submit(record)
        assertEquals(UnhideResult.Saving, holder.state.value.operations[record])
        result.complete(UnhideResult.Removed)
        withTimeout(2000) { holder.state.first { it.revision == 1 } }
        holder.submit(record)
        assertEquals(listOf("viewer" to "wish"), calls)
        holder.acknowledge(setOf(record))
        assertEquals(UnhideResult.Removed, holder.state.value.operations[record])
        holder.acknowledge(emptySet())
        assertTrue(holder.state.value.operations.isEmpty())
    }

    @Test fun confirmedDenialAllowsOnlyUserInitiatedRetry() = runBlocking {
        var calls = 0
        val holder = UnhideStateHolder("u",this,{ "u" }) { _, _ ->
            calls++
            if (calls == 1) UnhideResult.Failed else UnhideResult.Removed
        }
        holder.submit(record)
        withTimeout(2000) { holder.state.first { it.operations[record] == UnhideResult.Failed } }
        assertEquals(1,calls)
        assertEquals(0,holder.state.value.revision)
        holder.submit(record)
        withTimeout(2000) { holder.state.first { it.revision == 1 } }
        assertEquals(2,calls)
    }

    @Test fun switchAfterDispatchCannotPublishSuccessOrReplayAgainstLaterHide() = runBlocking {
        var uid: String? = "old"
        var calls = 0
        val started = CompletableDeferred<Unit>()
        val result = CompletableDeferred<UnhideResult>()
        val holder = UnhideStateHolder("old",this,{ uid }) { _,_ ->
            calls++
            started.complete(Unit)
            result.await()
        }
        holder.submit(record)
        started.await()
        uid = "next"
        result.complete(UnhideResult.Removed)
        withTimeout(2000) { holder.state.first { it.operations[record] == UnhideResult.Unknown } }
        assertEquals(0,holder.state.value.revision)
        holder.submit(HiddenRecord("another",1))
        holder.acknowledge(emptySet())
        uid = "old"
        holder.submit(record.copy(hiddenAt = 999))
        assertEquals(1, calls)
        assertEquals(setOf(record), holder.state.value.operations.keys)
    }

    @Test fun transportExceptionStaysUnknownAcrossReadRetry() = runBlocking {
        var calls = 0
        val holder = UnhideStateHolder("u",this,{ "u" }) { _,_ -> calls++; error("lost response") }
        holder.submit(record)
        withTimeout(2000) { holder.state.first { it.operations[record] == UnhideResult.Unknown } }
        holder.acknowledge(setOf(record))
        holder.submit(record)
        assertEquals(0,holder.state.value.revision)
        assertEquals(1,calls)
    }

    @Test fun previousSessionCompletionCannotUnlockSameUidAfterLogin() = runBlocking {
        val dispatched = CompletableDeferred<Unit>()
        val result = CompletableDeferred<UnhideResult>()
        val holder = UnhideStateHolder("u",this,{ "u" }) { _,_ ->
            dispatched.complete(Unit)
            result.await()
        }
        holder.submit(record)
        dispatched.await()
        holder.endSession()
        result.complete(UnhideResult.Removed)
        kotlinx.coroutines.yield()
        assertEquals(UnhideResult.Unknown, holder.state.value.operations[record])
        assertFalse(holder.state.value.canSubmit(record))
        assertEquals(0,holder.state.value.revision)
    }
}
