package com.example.buyorbye.data.feed.read

import kotlinx.coroutines.channels.SendChannel

internal class SnapshotDeliveryException : IllegalStateException("Firestore snapshot delivery failed")

/** A full snapshot must either reach the collector or terminate the listener with an error. */
internal fun <T> SendChannel<T>.trySendSnapshotOrClose(snapshot: T): Boolean {
    val result = trySend(snapshot)
    if (result.isSuccess) return true
    if (!result.isClosed) close(SnapshotDeliveryException())
    return false
}
