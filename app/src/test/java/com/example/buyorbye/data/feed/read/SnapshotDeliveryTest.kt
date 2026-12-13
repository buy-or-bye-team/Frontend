package com.example.buyorbye.data.feed.read

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SnapshotDeliveryTest {
    @Test fun fullChannelClosesWithAnErrorInsteadOfSilentlyDroppingLatestSnapshot() = runBlocking {
        val channel = Channel<Int>(capacity = 2)
        assertTrue(channel.trySendSnapshotOrClose(1))
        assertTrue(channel.trySendSnapshotOrClose(2))
        assertFalse(channel.trySendSnapshotOrClose(3))
        assertEquals(1, channel.receive())
        assertEquals(2, channel.receive())
        val terminal = channel.receiveCatching()
        assertTrue(terminal.isClosed)
        assertTrue(terminal.exceptionOrNull() is SnapshotDeliveryException)
    }

    @Test fun cancelledListenerDoesNotTurnIntoDeliveryFailure() = runBlocking {
        val channel = Channel<Int>(capacity = 1)
        channel.cancel()
        assertFalse(channel.trySendSnapshotOrClose(1))
        assertFalse(channel.receiveCatching().exceptionOrNull() is SnapshotDeliveryException)
    }
}
