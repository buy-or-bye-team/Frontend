package com.example.buyorbye.data.feed.read

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseWishDetailReadRepositoryTest {
    private fun wish(visibility: String = "ALL") = WishReadDocument("wish-1", mapOf(
        "authorId" to "author", "title" to "Real wish", "visibility" to visibility,
        "price" to 100.0, "createdAt" to 1000L, "description" to "Details"))
    private fun server(fake: Wishes) {
        fake.wish.value = ReadSnapshot(wish(), false)
        fake.votes.value = ReadSnapshot(emptyList(), false)
        fake.hidden.value = ReadSnapshot(emptySet(), false)
        fake.following.value = ReadSnapshot(emptySet(), false)
    }

    @Test fun waitsForServerAndDistinguishesMissingInvalidAndRestricted() = runBlocking {
        val fake = Wishes()
        val repo = FirebaseWishDetailReadRepository(fake, Comments())
        assertEquals(WishDetailReadState.Loading, repo.observeDetail("viewer", "wish-1").first())
        server(fake)
        assertTrue(withTimeout(2000) { repo.observeDetail("viewer", "wish-1")
            .first { it is WishDetailReadState.Content } } is WishDetailReadState.Content)
        fake.wish.value = ReadSnapshot(null, false)
        assertEquals(WishDetailReadState.Missing, repo.observeDetail("viewer", "wish-1")
            .first { it != WishDetailReadState.Loading })
        fake.wish.value = ReadSnapshot(wish().copy(fields = wish().fields + ("price" to -1)), false)
        assertEquals(WishDetailReadState.Invalid, repo.observeDetail("viewer", "wish-1")
            .first { it != WishDetailReadState.Loading })
        fake.wish.value = ReadSnapshot(wish("FRIEND"), false)
        assertEquals(WishDetailReadState.Restricted, repo.observeDetail("viewer", "wish-1")
            .first { it != WishDetailReadState.Loading })
        fake.following.value = ReadSnapshot(setOf("author"), false)
        assertTrue(repo.observeDetail("viewer", "wish-1")
            .first { it is WishDetailReadState.Content } is WishDetailReadState.Content)
        fake.following.value = ReadSnapshot(emptySet(), false)
        assertEquals(WishDetailReadState.Restricted, repo.observeDetail("viewer", "wish-1")
            .first { it != WishDetailReadState.Loading })
        fake.following.value = ReadSnapshot(setOf("author"), false)
        fake.hidden.value = ReadSnapshot(setOf("wish-1"), false)
        assertEquals(WishDetailReadState.Restricted, repo.observeDetail("viewer", "wish-1")
            .first { it != WishDetailReadState.Loading })
    }

    @Test fun rejectsUidMismatchAndPropagatesListenerFailures() = runBlocking {
        val fake = Wishes().apply { failWish = true }
        val repo = FirebaseWishDetailReadRepository(fake, Comments())
        assertEquals(WishDetailReadState.Error(WishReadSource.Authentication),
            repo.observeDetail("other", "wish-1").first())
        assertEquals(WishDetailReadState.Error(WishReadSource.Wishes), withTimeout(2000) {
            repo.observeDetail("viewer", "wish-1").first { it is WishDetailReadState.Error }
        })
    }

    @Test fun commentsUseRealUidAndSeparateInvalidFromEmptyOrError() = runBlocking {
        val fake = Wishes()
        val comments = Comments()
        val repo = FirebaseWishDetailReadRepository(fake, comments)
        assertEquals(CommentReadState.Loading, repo.observeComments("viewer", "wish-1").first())
        comments.data.value = ReadSnapshot(emptyList(), false)
        assertEquals(CommentReadState.Content(emptyList(), 0), repo.observeComments("viewer", "wish-1")
            .first { it is CommentReadState.Content })
        comments.data.value = ReadSnapshot(listOf(
            CommentReadDocument("one", mapOf("content" to "Hello", "createdAt" to 10L,
                "authorId" to "viewer", "authorNickname" to "qa_viewer", "voteChoice" to "BUY")),
            CommentReadDocument("bad", mapOf("content" to "", "createdAt" to 12L)),
        ), false)
        val result = repo.observeComments("viewer", "wish-1")
            .first { it is CommentReadState.Content } as CommentReadState.Content
        assertEquals(1, result.items.size)
        assertEquals(1, result.rejectedDocumentCount)
        assertTrue(result.items.single().comment.isOwnedByCurrentUser)
        assertEquals("wish-1", result.items.single().comment.wishId)
        assertFalse(CommentReadMapper.map(CommentReadDocument("bad", mapOf(
            "content" to "x", "createdAt" to 1.5)), "wish-1", "viewer") != null)
        comments.fail = true
        assertEquals(CommentReadState.Error(WishReadSource.Comments), withTimeout(2000) {
            repo.observeComments("viewer", "wish-1").first { it is CommentReadState.Error }
        })
    }

    @Test fun pendingWishAndAccessMetadataKeepDetailUnconfirmed() = runBlocking {
        val fake = Wishes()
        server(fake)
        val repo = FirebaseWishDetailReadRepository(fake, Comments())
        fake.wish.value = ReadSnapshot(wish("FRIENDS").copy(hasPendingWrites = true), false,
            hasPendingWrites = true)
        assertEquals(WishDetailReadState.Loading, repo.observeDetail("viewer", "wish-1").drop(1).first())
        fake.wish.value = ReadSnapshot(wish("FRIENDS"), false)
        assertEquals(WishDetailReadState.Restricted, repo.observeDetail("viewer", "wish-1")
            .first { it != WishDetailReadState.Loading })
        fake.following.value = ReadSnapshot(setOf("author"), false, hasPendingWrites = true)
        assertEquals(WishDetailReadState.Loading, repo.observeDetail("viewer", "wish-1").drop(1).first())
        fake.following.value = fake.following.value.copy(hasPendingWrites = false)
        assertTrue(repo.observeDetail("viewer", "wish-1").first { it is WishDetailReadState.Content }
            is WishDetailReadState.Content)
        fake.hidden.value = ReadSnapshot(setOf("wish-1"), false, hasPendingWrites = true)
        assertEquals(WishDetailReadState.Loading, repo.observeDetail("viewer", "wish-1").drop(1).first())
        fake.hidden.value = fake.hidden.value.copy(hasPendingWrites = false)
        assertEquals(WishDetailReadState.Restricted, repo.observeDetail("viewer", "wish-1")
            .first { it != WishDetailReadState.Loading })
    }

    @Test fun unrelatedPendingVoteDoesNotBlockDetailButOwnPendingVoteDoes() = runBlocking {
        val fake = Wishes()
        server(fake)
        val repo = FirebaseWishDetailReadRepository(fake, Comments())
        fake.votes.value = ReadSnapshot(listOf(VoteReadDocument("other", mapOf("choice" to "BUY"),
            hasPendingWrites = true)), false, hasPendingWrites = true)
        assertTrue(repo.observeDetail("viewer", "wish-1").first { it is WishDetailReadState.Content }
            is WishDetailReadState.Content)
        fake.votes.value = ReadSnapshot(listOf(VoteReadDocument("wish-1", mapOf("choice" to "BUY"),
            hasPendingWrites = true)), false, hasPendingWrites = true)
        assertEquals(WishDetailReadState.Loading, repo.observeDetail("viewer", "wish-1").first())
        fake.votes.value = ReadSnapshot(emptyList(), false)
        assertTrue(repo.observeDetail("viewer", "wish-1").first { it is WishDetailReadState.Content }
            is WishDetailReadState.Content)
    }

    @Test fun pendingCommentIsExcludedUntilMetadataConfirmsIt() = runBlocking {
        val fake = Wishes()
        val comments = Comments()
        val repo = FirebaseWishDetailReadRepository(fake, comments)
        val confirmed = CommentReadDocument("confirmed", mapOf("content" to "One", "createdAt" to 1L))
        val pending = CommentReadDocument("pending", mapOf("content" to "Two", "createdAt" to 2L),
            hasPendingWrites = true)
        comments.data.value = ReadSnapshot(listOf(confirmed, pending), false, hasPendingWrites = true)
        val first = repo.observeComments("viewer", "wish-1").first { it is CommentReadState.Content } as CommentReadState.Content
        assertEquals(listOf("confirmed"), first.items.map { it.comment.id })
        assertTrue(first.hasPendingWrites)
        comments.data.value = ReadSnapshot(listOf(confirmed, pending.copy(hasPendingWrites = false)), false)
        val second = repo.observeComments("viewer", "wish-1").first { it is CommentReadState.Content } as CommentReadState.Content
        assertEquals(2, second.items.size)
        assertFalse(second.hasPendingWrites)
        comments.data.value = ReadSnapshot(listOf(confirmed), false, hasPendingWrites = true)
        assertEquals(CommentReadState.Loading, repo.observeComments("viewer", "wish-1").drop(1).first())
        comments.data.value = ReadSnapshot(listOf(pending), false, hasPendingWrites = true)
        assertEquals(CommentReadState.Loading, repo.observeComments("viewer", "wish-1").drop(1).first())
    }

    private class Wishes : WishReadGateway {
        override val authenticatedUserId get() = "viewer"
        var failWish = false
        val wish = MutableStateFlow(ReadSnapshot<WishReadDocument?>(null, true))
        val votes = MutableStateFlow(ReadSnapshot(emptyList<VoteReadDocument>(), true))
        val hidden = MutableStateFlow(ReadSnapshot(emptySet<String>(), true))
        val following = MutableStateFlow(ReadSnapshot(emptySet<String>(), true))
        override fun observeWishes(): Flow<ReadSnapshot<List<WishReadDocument>>> = flow { }
        override fun observeWishById(wishId: String): Flow<ReadSnapshot<WishReadDocument?>> =
            if (failWish) flow { throw IllegalStateException("wish failure") } else wish
        override fun observeUserVotes(userId: String) = votes
        override fun observeHiddenWishIds(userId: String) = hidden
        override fun observeFollowingIds(userId: String) = following
    }
    private class Comments : CommentReadGateway {
        override val authenticatedUserId get() = "viewer"
        var fail = false
        val data = MutableStateFlow(ReadSnapshot(emptyList<CommentReadDocument>(), true))
        override fun observeComments(wishId: String): Flow<ReadSnapshot<List<CommentReadDocument>>> =
            if (fail) flow { throw IllegalStateException("comment failure") } else data
    }
}
