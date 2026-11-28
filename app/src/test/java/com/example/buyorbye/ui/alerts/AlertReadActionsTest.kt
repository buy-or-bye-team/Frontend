package com.example.buyorbye.ui.alerts

import com.example.buyorbye.data.alerts.AlertReceipt
import com.example.buyorbye.data.alerts.MarkReadResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test

class AlertReadActionsTest {
    private val receipt = AlertReceipt("server-doc", "viewer", 7, false)
    private var uid: String? = "viewer"
    private val calls = mutableListOf<Pair<String, String>>()
    private var response = CompletableDeferred<MarkReadResult>()
    private fun CoroutineScope.actions() = AlertReadActions("viewer", this, { uid }) { user, id ->
        calls += user to id
        response.await()
    }

    @Test fun receiptWithoutWishAccessCanBeMarkedAndSuccessWaitsForConfirmedRead() = runBlocking {
        val actions = actions()
        actions.submit(receipt)
        actions.submit(receipt)
        yield()
        assertEquals(listOf("viewer" to "server-doc"), calls)
        assertEquals(ReadPhase.Saving, actions.state.value[receipt.id])
        response.complete(MarkReadResult.Success)
        yield()
        actions.acknowledge(listOf(receipt))
        actions.submit(receipt)
        assertEquals(ReadPhase.AwaitingSnapshot, actions.state.value[receipt.id])
        assertFalse(receipt.isRead)
        actions.acknowledge(listOf(receipt.copy(isRead = true)))
        assertTrue(actions.state.value.isEmpty())
        assertEquals(1, calls.size)
    }

    @Test fun serverReadBeforeWriteResponseWinsEvenIfCompletionIsUncertain() = runBlocking {
        val actions = actions()
        actions.submit(receipt)
        yield()
        actions.acknowledge(listOf(receipt.copy(isRead = true)))
        response.complete(MarkReadResult.Unknown)
        yield()
        assertTrue(actions.state.value.isEmpty())
    }

    @Test fun readRecipientPathAndAuthGuardsDoNotDispatch() = runBlocking {
        val actions = actions()
        actions.submit(receipt.copy(isRead = true))
        actions.submit(receipt.copy(recipient = "other"))
        actions.submit(receipt.copy(id = "wrong/path"))
        uid = null
        actions.submit(receipt)
        yield()
        assertTrue(actions.state.value.isEmpty())
        assertTrue(calls.isEmpty())
    }

    @Test fun confirmedFailureAllowsManualSubmitWhileUnknownBlocksRepeats() = runBlocking {
        val actions = actions()
        actions.submit(receipt)
        response.complete(MarkReadResult.Failed)
        yield()
        assertEquals(ReadPhase.Failed, actions.state.value[receipt.id])
        assertEquals(1, calls.size)
        response = CompletableDeferred()
        actions.submit(receipt)
        response.complete(MarkReadResult.Unknown)
        yield()
        actions.submit(receipt)
        actions.acknowledge(emptyList())
        actions.submit(receipt)
        yield()
        assertEquals(ReadPhase.Unknown, actions.state.value[receipt.id])
        assertEquals(2, calls.size)
    }

    @Test fun latePreviousSessionCompletionCannotConfirmNewSession() = runBlocking {
        val actions = actions()
        actions.submit(receipt)
        yield()
        uid = "other"
        actions.endSession()
        response.complete(MarkReadResult.Success)
        yield()
        val other = AlertReadActions("other", this, { uid }) { _, _ -> error("unexpected") }
        assertTrue(other.state.value.isEmpty())
        assertEquals(ReadPhase.Unknown, actions.state.value[receipt.id])
        uid = "viewer"
        actions.submit(receipt)
        yield()
        assertEquals(1, calls.size)
    }
}
