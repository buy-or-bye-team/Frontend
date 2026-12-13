package com.example.buyorbye.data.feed.comment

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseCommentWriteRepositoryTest {
    @Test fun createTrimsAndDispatchesOnceWithoutVoteOrRewardOperation() = runBlocking {
        val gateway = FakeGateway()
        val repository = FirebaseCommentWriteRepository(gateway)
        assertEquals(CommentWriteResult.Created("server-id"),
            repository.create("author", "wish", "name", "avatar", "  text  "))
        assertEquals(listOf("create:author:wish:text"), gateway.calls)
    }

    @Test fun updateDeleteAndRestoreKeepRealIdAndOriginalData() = runBlocking {
        val gateway = FakeGateway()
        val repository = FirebaseCommentWriteRepository(gateway)
        assertEquals(CommentWriteResult.Updated,
            repository.update("author", "wish", "server-id", "  edited  "))
        val deleted = repository.delete("author", "wish", "server-id") as CommentWriteResult.Deleted
        assertEquals("server-id", deleted.snapshot.commentId)
        assertEquals(123L, deleted.snapshot.data["createdAt"])
        assertEquals(CommentWriteResult.Restored,
            repository.restore("author", deleted.snapshot))
        assertEquals(listOf("update:author:wish:server-id:edited",
            "delete:author:wish:server-id", "restore:author:wish:server-id:123"), gateway.calls)
    }

    @Test fun blankInvalidAndForeignSnapshotNeverDispatch() = runBlocking {
        val gateway = FakeGateway()
        val repository = FirebaseCommentWriteRepository(gateway)
        assertTrue(repository.create("author", "wish", "n", "", "   ") is CommentWriteResult.ConfirmedFailure)
        assertTrue(repository.update("author", "wish", "server-id", "  ") is CommentWriteResult.ConfirmedFailure)
        assertTrue(repository.delete("author", "wish", "bad/id") is CommentWriteResult.ConfirmedFailure)
        assertTrue(repository.restore("author", snapshot().copy(data = snapshot().data +
            ("authorId" to "other"))) is CommentWriteResult.ConfirmedFailure)
        assertTrue(gateway.calls.isEmpty())
    }

    @Test fun duplicateDispatchAndUnknownAreLockedButConfirmedFailureCanRetry() = runBlocking {
        val gateway = FakeGateway()
        val pending = CompletableDeferred<CommentWriteResult>()
        gateway.nextCreate = { pending.await() }
        val repository = FirebaseCommentWriteRepository(gateway)
        val first = async { repository.create("author", "wish", "n", "", "text") }
        yield()
        assertEquals(CommentWriteResult.AlreadyInProgress,
            repository.create("author", "wish", "n", "", "text"))
        pending.complete(CommentWriteResult.OutcomeUnknown)
        assertEquals(CommentWriteResult.OutcomeUnknown, first.await())
        assertEquals(CommentWriteResult.OutcomeUnknown,
            repository.create("author", "wish", "n", "", "text"))
        assertEquals(1, gateway.calls.size)

        val secondGateway = FakeGateway()
        secondGateway.nextCreate = { CommentWriteResult.ConfirmedFailure("denied") }
        val retryable = FirebaseCommentWriteRepository(secondGateway)
        assertTrue(retryable.create("author", "wish", "n", "", "text") is CommentWriteResult.ConfirmedFailure)
        secondGateway.nextCreate = { CommentWriteResult.Created("server-id") }
        assertTrue(retryable.create("author", "wish", "n", "", "text") is CommentWriteResult.Created)
        assertEquals(2, secondGateway.calls.size)
    }

    @Test fun cancellationAfterDispatchIsUnknownAndCannotReplay() = runBlocking {
        val gateway = FakeGateway()
        gateway.nextCreate = { throw CancellationException("caller canceled") }
        val repository = FirebaseCommentWriteRepository(gateway)
        assertEquals(CommentWriteResult.OutcomeUnknown,
            repository.create("author", "wish", "n", "", "text"))
        assertEquals(CommentWriteResult.OutcomeUnknown,
            repository.create("author", "wish", "n", "", "text"))
        assertEquals(1, gateway.calls.size)
    }

    private fun snapshot() = DeletedFirebaseComment("wish", "server-id", mapOf(
        "commentId" to "server-id", "wishId" to "wish", "authorId" to "author",
        "content" to "text", "createdAt" to 123L))

    private class FakeGateway : CommentTransactionGateway {
        override val authenticatedUserId = "author"
        val calls = mutableListOf<String>()
        var nextCreate: suspend () -> CommentWriteResult = { CommentWriteResult.Created("server-id") }
        override suspend fun create(userId: String, wishId: String, nickname: String,
            profileUrl: String, content: String): CommentWriteResult {
            calls += "create:$userId:$wishId:$content"
            return nextCreate()
        }
        override suspend fun update(userId: String, wishId: String, commentId: String,
            content: String): CommentWriteResult {
            calls += "update:$userId:$wishId:$commentId:$content"
            return CommentWriteResult.Updated
        }
        override suspend fun delete(userId: String, wishId: String,
            commentId: String): CommentWriteResult {
            calls += "delete:$userId:$wishId:$commentId"
            return CommentWriteResult.Deleted(DeletedFirebaseComment(wishId, commentId, mapOf(
                "commentId" to commentId, "wishId" to wishId, "authorId" to userId,
                "content" to "text", "createdAt" to 123L)))
        }
        override suspend fun restore(userId: String, snapshot: DeletedFirebaseComment): CommentWriteResult {
            calls += "restore:$userId:${snapshot.wishId}:${snapshot.commentId}:${snapshot.data["createdAt"]}"
            return CommentWriteResult.Restored
        }
    }
}
