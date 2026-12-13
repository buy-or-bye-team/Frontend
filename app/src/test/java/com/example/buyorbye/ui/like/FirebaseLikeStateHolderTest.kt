package com.example.buyorbye.ui.like

import com.example.buyorbye.data.feed.like.LikeWriteRepository
import com.example.buyorbye.data.feed.like.LikeWriteResult
import com.example.buyorbye.data.feed.read.WishReadDocument
import com.example.buyorbye.data.feed.read.WishReadItem
import com.example.buyorbye.data.feed.read.WishReadMapper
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

class FirebaseLikeStateHolderTest {
    @Test fun homeAndDetailShareServerReadAcknowledgement() = runBlocking {
        val repo = FakeRepository()
        val holder = holder(repo)
        holder.bind("viewer")
        val before = item("wish", emptyList())
        holder.toggle("viewer", before)
        yield()
        assertFalse(holder.canToggle("viewer", before))
        holder.acknowledgeRead("viewer", before)
        assertFalse(holder.canToggle("viewer", before))
        val detailRead = item("wish", listOf("viewer"))
        holder.acknowledgeRead("viewer", detailRead)
        assertTrue(holder.canToggle("viewer", detailRead))
        assertFalse(holder.canToggle("viewer", before)) // Home has not caught up yet.
        repo.next = LikeWriteResult.Toggled(false)
        holder.toggle("viewer", detailRead)
        yield()
        holder.acknowledgeRead("viewer", item("wish", emptyList()))
        assertTrue(holder.canToggle("viewer", before))
        assertEquals(listOf("viewer:wish", "viewer:wish"), repo.calls)
    }

    @Test fun missingLikeDataAndWrongUserCannotToggle() = runBlocking {
        val repo = FakeRepository()
        val holder = holder(repo)
        holder.bind("viewer")
        assertFalse(holder.canToggle("viewer", item("wish", null)))
        holder.toggle("viewer", item("wish", null))
        holder.toggle("other", item("wish", emptyList()))
        assertTrue(repo.calls.isEmpty())
    }

    @Test fun pendingUnknownAndWishIdentityAreIsolated() = runBlocking {
        val repo = FakeRepository()
        val pending = CompletableDeferred<LikeWriteResult>()
        repo.pending = pending
        val holder = holder(repo)
        holder.bind("viewer")
        val first = item("wish-1", emptyList())
        val other = item("wish-2", emptyList())
        holder.toggle("viewer", first)
        holder.toggle("viewer", first)
        assertTrue(holder.canToggle("viewer", other))
        pending.complete(LikeWriteResult.OutcomeUnknown)
        yield()
        assertEquals(FirebaseLikePhase.OutcomeUnknown, holder.state.value.forWish("wish-1").phase)
        holder.toggle("viewer", first)
        assertEquals(1, repo.calls.size)
    }

    @Test fun confirmedFailureDoesNotForgeStateAndAccountChangeClearsIt() = runBlocking {
        val repo = FakeRepository()
        repo.next = LikeWriteResult.ConfirmedFailure("denied")
        val holder = holder(repo)
        holder.bind("viewer")
        val wish = item("wish", emptyList())
        holder.toggle("viewer", wish)
        yield()
        assertTrue(holder.canToggle("viewer", wish))
        assertEquals(FirebaseLikePhase.ConfirmedFailure, holder.state.value.forWish("wish").phase)
        holder.bind("other")
        assertFalse(holder.canToggle("viewer", wish))
        assertTrue(holder.state.value.wishes.isEmpty())
    }

    @Test fun returnedStateEqualToOldReadNeedsChangedServerCount() = runBlocking {
        val repo = FakeRepository()
        repo.next = LikeWriteResult.Toggled(false)
        val holder = holder(repo)
        holder.bind("viewer")
        val old = item("wish", emptyList())
        holder.toggle("viewer", old)
        yield()
        holder.acknowledgeRead("viewer", old)
        assertFalse(holder.canToggle("viewer", old))
        val server = item("wish", listOf("someone"))
        holder.acknowledgeRead("viewer", server)
        assertTrue(holder.canToggle("viewer", server))
        assertFalse(holder.canToggle("viewer", old))
    }

    private fun holder(repo: LikeWriteRepository) = FirebaseLikeStateHolder(repo,
        CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))

    private fun item(id: String, likedIds: List<String>?): WishReadItem {
        val fields = mutableMapOf<String, Any?>("authorId" to "author", "title" to "Wish",
            "visibility" to "ALL", "price" to 100L, "createdAt" to 1L)
        if (likedIds != null) fields["likedUserIds"] = likedIds
        return requireNotNull(WishReadMapper.map(WishReadDocument(id, fields), "viewer", null))
    }

    private class FakeRepository : LikeWriteRepository {
        override val authenticatedUserId = "viewer"
        val calls = mutableListOf<String>()
        var next: LikeWriteResult = LikeWriteResult.Toggled(true)
        var pending: CompletableDeferred<LikeWriteResult>? = null
        override suspend fun toggle(userId: String, wishId: String): LikeWriteResult {
            calls += "$userId:$wishId"
            return pending?.await() ?: next
        }
    }
}
