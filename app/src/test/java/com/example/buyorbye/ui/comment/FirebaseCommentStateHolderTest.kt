package com.example.buyorbye.ui.comment

import com.example.buyorbye.data.feed.WishComment
import com.example.buyorbye.data.feed.comment.CommentWriteRepository
import com.example.buyorbye.data.feed.comment.CommentWriteResult
import com.example.buyorbye.data.feed.comment.DeletedFirebaseComment
import com.example.buyorbye.data.feed.read.CommentReadItem
import com.example.buyorbye.data.feed.read.CommentReadState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseCommentStateHolderTest {
    @Test fun createWaitsForConfirmedReadAndKeepsRealId() = runBlocking {
        val repo = FakeRepository()
        val holder = holder(repo)
        holder.bind("author", "wish")
        holder.onDraftChange("  new comment  ")
        assertTrue(holder.submit("author", "wish", "nick", "avatar"))
        yield()
        assertEquals(listOf("create:new comment"), repo.calls)
        assertEquals("", holder.state.value.draft)
        assertFalse(holder.canMutate("author", "wish"))
        holder.acknowledgeRead("author", "wish", content(emptyList()))
        assertFalse(holder.canMutate("author", "wish"))
        holder.acknowledgeRead("author", "wish", content(listOf(item("server-id", "new comment"))))
        assertTrue(holder.canMutate("author", "wish"))
    }

    @Test fun existingRestoreIsSuccessfulWithoutWaitingForANewWrite() = runBlocking {
        val repo = FakeRepository()
        val holder = holder(repo)
        holder.bind("author", "wish")
        holder.delete("author", "wish", item("server-id", "old").comment)
        holder.acknowledgeRead("author", "wish", content(emptyList()))
        repo.nextRestore = CommentWriteResult.AlreadyRestored
        holder.restore("author", "wish")
        yield()
        assertEquals(FirebaseCommentPhase.Success, holder.state.value.phase)
        assertNull(holder.state.value.expectedRead)
        assertNull(holder.state.value.undoSnapshot)
    }

    @Test fun withdrawnAccessClosesOldEditorAndExpiresPreviouslyOfferedUndo() = runBlocking {
        val repo = FakeRepository()
        val holder = holder(repo)
        holder.bind("author", "wish")
        val comment = item("server-id", "old").comment
        holder.startEdit(comment)
        holder.onDraftChange("edited")
        holder.withdrawActions()
        assertNull(holder.state.value.editingCommentId)
        assertEquals("", holder.state.value.draft)
        holder.delete("author", "wish", comment)
        yield()
        holder.acknowledgeRead("author", "wish", content(emptyList()))
        assertTrue(holder.state.value.undoSnapshot != null)
        holder.withdrawActions()
        holder.restore("author", "wish")
        assertNull(holder.state.value.undoSnapshot)
        assertTrue(repo.calls.none { it.startsWith("restore") })
    }

    @Test fun editPreservesIdentityAndFailureKeepsDraft() = runBlocking {
        val repo = FakeRepository()
        val holder = holder(repo)
        holder.bind("author", "wish")
        holder.onDraftChange("unsent")
        holder.startEdit(item("server-id", "old").comment)
        holder.onDraftChange("edited")
        repo.nextUpdate = CommentWriteResult.ConfirmedFailure("denied")
        assertTrue(holder.submit("author", "wish", "nick", ""))
        yield()
        assertEquals("edited", holder.state.value.draft)
        assertEquals("server-id", holder.state.value.editingCommentId)
        repo.nextUpdate = CommentWriteResult.Updated
        assertTrue(holder.submit("author", "wish", "nick", ""))
        yield()
        assertEquals(CommentReadExpectation.Present("server-id", "edited"),
            holder.state.value.expectedRead)
        holder.acknowledgeRead("author", "wish", content(listOf(item("server-id", "edited"))))
        assertTrue(holder.canMutate("author", "wish"))
        assertEquals(listOf("update:server-id:edited", "update:server-id:edited"), repo.calls)
    }

    @Test fun deleteOffersUndoOnlyAfterSuccessAndRestoresSameTimestampOnce() = runBlocking {
        val repo = FakeRepository()
        val holder = holder(repo)
        holder.bind("author", "wish")
        repo.nextDelete = CommentWriteResult.ConfirmedFailure("denied")
        holder.delete("author", "wish", item("server-id", "old").comment)
        yield()
        assertNull(holder.state.value.undoSnapshot)
        repo.nextDelete = CommentWriteResult.Deleted(snapshot())
        holder.delete("author", "wish", item("server-id", "old").comment)
        yield()
        assertEquals("server-id", holder.state.value.undoSnapshot?.commentId)
        assertEquals(123L, holder.state.value.undoSnapshot?.data?.get("createdAt"))
        holder.acknowledgeRead("author", "wish", CommentReadState.Content(emptyList(), 0,
            hasPendingWrites = true))
        assertEquals(CommentReadExpectation.Absent("server-id"), holder.state.value.expectedRead)
        holder.acknowledgeRead("author", "wish", CommentReadState.Content(emptyList(), 1))
        assertEquals(CommentReadExpectation.Absent("server-id"), holder.state.value.expectedRead)
        holder.restore("author", "wish")
        yield()
        assertNull(holder.state.value.undoSnapshot)
        assertEquals(CommentReadExpectation.Present("server-id", "old", 123L),
            holder.state.value.expectedRead)
        holder.restore("author", "wish")
        assertEquals(1, repo.calls.count { it == "restore:server-id:123" })
        holder.acknowledgeRead("author", "wish", content(listOf(item("server-id", "old"))))
        assertTrue(holder.canMutate("author", "wish"))
    }

    @Test fun unknownAndInFlightBlockSecondMutationAndForeignCommentIsRejected() = runBlocking {
        val repo = FakeRepository()
        val pending = CompletableDeferred<CommentWriteResult>()
        repo.createDeferred = pending
        val holder = holder(repo)
        holder.bind("author", "wish")
        holder.onDraftChange("text")
        assertTrue(holder.submit("author", "wish", "nick", ""))
        assertFalse(holder.submit("author", "wish", "nick", ""))
        pending.complete(CommentWriteResult.OutcomeUnknown)
        yield()
        assertEquals(FirebaseCommentPhase.OutcomeUnknown, holder.state.value.phase)
        assertEquals("text", holder.state.value.draft)
        assertFalse(holder.submit("author", "wish", "nick", ""))
        holder.delete("author", "wish", item("foreign", "x", owner = false).comment)
        assertEquals(1, repo.calls.size)
    }

    private fun holder(repo: CommentWriteRepository) = FirebaseCommentStateHolder(repo,
        CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))

    private fun item(id: String, text: String, owner: Boolean = true) = CommentReadItem(
        WishComment(id, "wish", "nick", text, owner), "author", null, 123L, null)
    private fun content(items: List<CommentReadItem>) = CommentReadState.Content(items, 0)
    private fun snapshot() = DeletedFirebaseComment("wish", "server-id", mapOf(
        "commentId" to "server-id", "wishId" to "wish", "authorId" to "author",
        "content" to "old", "createdAt" to 123L))

    private class FakeRepository : CommentWriteRepository {
        override val authenticatedUserId = "author"
        val calls = mutableListOf<String>()
        var createDeferred: CompletableDeferred<CommentWriteResult>? = null
        var nextRestore: CommentWriteResult = CommentWriteResult.Restored
        var nextUpdate: CommentWriteResult = CommentWriteResult.Updated
        var nextDelete: CommentWriteResult = CommentWriteResult.Deleted(
            DeletedFirebaseComment("wish", "server-id", mapOf("commentId" to "server-id",
                "wishId" to "wish", "authorId" to "author", "content" to "old", "createdAt" to 123L)))
        override suspend fun create(userId: String, wishId: String, nickname: String,
            profileUrl: String, content: String): CommentWriteResult {
            calls += "create:$content"
            return createDeferred?.await() ?: CommentWriteResult.Created("server-id")
        }
        override suspend fun update(userId: String, wishId: String, commentId: String,
            content: String): CommentWriteResult {
            calls += "update:$commentId:$content"
            return nextUpdate
        }
        override suspend fun delete(userId: String, wishId: String,
            commentId: String): CommentWriteResult {
            calls += "delete:$commentId"
            return nextDelete
        }
        override suspend fun restore(userId: String, snapshot: DeletedFirebaseComment): CommentWriteResult {
            calls += "restore:${snapshot.commentId}:${snapshot.data["createdAt"]}"
            return nextRestore
        }
    }
}
