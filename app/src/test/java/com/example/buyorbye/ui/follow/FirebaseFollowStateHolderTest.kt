package com.example.buyorbye.ui.follow

import com.example.buyorbye.data.social.follow.FollowWriteRepository
import com.example.buyorbye.data.social.follow.FollowWriteResult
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

class FirebaseFollowStateHolderTest {
    @Test fun feedAndFriendsReadAcknowledgeSameTarget() = runBlocking {
        val repo = FakeRepository()
        val holder = holder(repo)
        holder.bind("viewer")
        holder.toggle("viewer", "target", false)
        yield()
        assertFalse(holder.canToggle("viewer", "target", false))
        holder.acknowledgeRead("viewer", emptySet())
        assertFalse(holder.canToggle("viewer", "target", false))
        holder.acknowledgeRead("viewer", setOf("target"))
        assertTrue(holder.canToggle("viewer", "target", true))
        assertFalse(holder.canToggle("viewer", "target", false))
        repo.next = FollowWriteResult.Toggled(false)
        holder.toggle("viewer", "target", true)
        yield()
        holder.acknowledgeRead("viewer", emptySet())
        assertTrue(holder.canToggle("viewer", "target", false))
        assertEquals(listOf("viewer:target", "viewer:target"), repo.calls)
    }

    @Test fun unknownAndPendingBlockDuplicateButAnotherTargetIsSeparate() = runBlocking {
        val repo = FakeRepository()
        val pending = CompletableDeferred<FollowWriteResult>()
        repo.pending = pending
        val holder = holder(repo)
        holder.bind("viewer")
        holder.toggle("viewer", "a", false)
        holder.toggle("viewer", "a", false)
        assertTrue(holder.canToggle("viewer", "b", false))
        pending.complete(FollowWriteResult.OutcomeUnknown)
        yield()
        assertEquals(FirebaseFollowPhase.OutcomeUnknown,
            holder.state.value.forTarget("a").phase)
        holder.toggle("viewer", "a", false)
        assertEquals(1, repo.calls.size)
    }

    @Test fun selfUnknownRelationAndWrongUserCannotDispatch() = runBlocking {
        val repo = FakeRepository()
        val holder = holder(repo)
        holder.bind("viewer")
        holder.toggle("viewer", "viewer", false)
        holder.toggle("viewer", "target", null)
        holder.toggle("other", "target", false)
        assertTrue(repo.calls.isEmpty())
    }

    @Test fun confirmedFailureAndAccountChangeDoNotForgeRelation() = runBlocking {
        val repo = FakeRepository()
        repo.next = FollowWriteResult.ConfirmedFailure("denied")
        val holder = holder(repo)
        holder.bind("viewer")
        holder.toggle("viewer", "target", false)
        yield()
        assertTrue(holder.canToggle("viewer", "target", false))
        holder.bind("other")
        assertTrue(holder.state.value.targets.isEmpty())
        assertFalse(holder.canToggle("viewer", "target", false))
    }

    @Test fun returnedStateEqualToOldReadDoesNotAcknowledgeStaleRelation() = runBlocking {
        val repo = FakeRepository()
        repo.next = FollowWriteResult.Toggled(false)
        val holder = holder(repo)
        holder.bind("viewer")
        holder.toggle("viewer", "target", false)
        yield()
        holder.acknowledgeRead("viewer", emptySet())
        assertFalse(holder.canToggle("viewer", "target", false))
    }

    private fun holder(repo: FollowWriteRepository) = FirebaseFollowStateHolder(repo,
        CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))

    private class FakeRepository : FollowWriteRepository {
        override val authenticatedUserId = "viewer"
        val calls = mutableListOf<String>()
        var next: FollowWriteResult = FollowWriteResult.Toggled(true)
        var pending: CompletableDeferred<FollowWriteResult>? = null
        override suspend fun toggle(userId: String, targetUserId: String): FollowWriteResult {
            calls += "$userId:$targetUserId"
            return pending?.await() ?: next
        }
    }
}
