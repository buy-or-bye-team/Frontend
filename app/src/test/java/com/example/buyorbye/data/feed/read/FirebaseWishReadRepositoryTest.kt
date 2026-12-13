package com.example.buyorbye.data.feed.read

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseWishReadRepositoryTest {
    private fun wish(id: String = "wish-1", author: String = "author", visibility: String = "ALL") =
        WishReadDocument(id, mapOf("authorId" to author, "title" to "Wish", "visibility" to visibility,
            "price" to 100.0, "createdAt" to 1234L))

    @Test fun distinguishesInitialCacheServerEmptyAndInvalidDocuments() = runBlocking {
        val fake = FakeGateway()
        val repo = FirebaseWishReadRepository(fake)
        assertEquals(listOf(WishFeedReadState.Loading, WishFeedReadState.Loading),
            withTimeout(2000) { repo.observeFeed("viewer").take(2).toList() })
        fake.server()
        assertEquals(WishFeedReadState.Content(emptyList(), 0),
            withTimeout(2000) { repo.observeFeed("viewer").first { it is WishFeedReadState.Content } })
        fake.wishes.value = ReadSnapshot(listOf(wish().copy(fields = wish().fields + ("price" to -1))), false)
        assertEquals(WishFeedReadState.Content(emptyList(), 1),
            withTimeout(2000) { repo.observeFeed("viewer").first { it is WishFeedReadState.Content } })
        assertEquals(0, fake.active)
    }

    @Test fun combinesVotesFollowingAndHiddenUpdatesWithoutNewSubscriptions() = runBlocking {
        val fake = FakeGateway()
        fake.server()
        fake.wishes.value = ReadSnapshot(listOf(wish(visibility = "FRIEND")), false)
        val repo = FirebaseWishReadRepository(fake)
        val states = mutableListOf<WishFeedReadState>()
        val job = launch { repo.observeFeed("viewer").collect { states += it } }
        withTimeout(2000) { while (states.none { it is WishFeedReadState.Content }) delay(10) }
        assertTrue((states.last() as WishFeedReadState.Content).items.isEmpty())
        fake.following.value = ReadSnapshot(setOf("author"), false)
        withTimeout(2000) { while ((states.last() as? WishFeedReadState.Content)?.items?.size != 1) delay(10) }
        assertEquals(setOf("author"), (states.last() as WishFeedReadState.Content).followingIds)
        fake.votes.value = ReadSnapshot(listOf(VoteReadDocument("wish-1", mapOf("choice" to "BYE"))), false)
        withTimeout(2000) { while ((states.last() as? WishFeedReadState.Content)?.items?.firstOrNull()?.wish?.localVote?.name != "Bye") delay(10) }
        fake.hidden.value = ReadSnapshot(setOf("wish-1"), false)
        withTimeout(2000) { while ((states.last() as? WishFeedReadState.Content)?.items?.isNotEmpty() != false) delay(10) }
        fake.hidden.value = ReadSnapshot(emptySet(), false)
        fake.following.value = ReadSnapshot(emptySet(), false)
        withTimeout(2000) { while ((states.last() as? WishFeedReadState.Content)?.followingIds?.isEmpty() != true) delay(10) }
        assertTrue((states.last() as WishFeedReadState.Content).items.isEmpty())
        assertEquals(5, fake.active)
        job.cancelAndJoin()
        assertEquals(0, fake.active)
        assertEquals(5, fake.starts)
    }

    @Test fun propagatesEachListenerFailureAndInvalidVote() = runBlocking {
        for (source in listOf(WishReadSource.Wishes, WishReadSource.Votes, WishReadSource.Hidden, WishReadSource.Following, WishReadSource.Reported)) {
            val fake = FakeGateway().apply { fail = source; server() }
            val result = withTimeout(2000) { FirebaseWishReadRepository(fake).observeFeed("viewer").first { it is WishFeedReadState.Error } }
            assertEquals(WishFeedReadState.Error(source), result)
            assertEquals(0, fake.active)
        }
        val invalid = FakeGateway().apply {
            server()
            votes.value = ReadSnapshot(listOf(VoteReadDocument("wish-1", mapOf("choice" to "INVALID"))), false)
        }
        assertEquals(WishFeedReadState.Error(WishReadSource.Votes),
            withTimeout(2000) { FirebaseWishReadRepository(invalid).observeFeed("viewer").first { it is WishFeedReadState.Error } })
    }

    @Test fun uidMismatchNeverReturnsPreviousUsersFeed() = runBlocking {
        val fake = FakeGateway().apply { server(); wishes.value = ReadSnapshot(listOf(wish()), false) }
        val repo = FirebaseWishReadRepository(fake)
        assertEquals(WishFeedReadState.Error(WishReadSource.Authentication), repo.observeFeed("other").first())
        assertEquals(1, (withTimeout(2000) { repo.observeFeed("viewer").first { it is WishFeedReadState.Content } } as WishFeedReadState.Content).items.size)
        fake.authId = "other"
        assertEquals(WishFeedReadState.Error(WishReadSource.Authentication), repo.observeFeed("viewer").first())
    }

    @Test fun accessExcludedDocumentsAreNotReportedAsMappingFailures() = runBlocking {
        val fake = FakeGateway().apply {
            server()
            wishes.value = ReadSnapshot(listOf(wish(visibility = "FRIEND"), wish("wish-2", visibility = "ALL")), false)
            hidden.value = ReadSnapshot(setOf("wish-2"), false)
        }
        val content = withTimeout(2000) {
            FirebaseWishReadRepository(fake).observeFeed("viewer").first { it is WishFeedReadState.Content }
        } as WishFeedReadState.Content
        assertTrue(content.items.isEmpty())
        assertEquals(0, content.rejectedDocumentCount)
        assertEquals(2, content.accessExcludedDocumentCount)
    }

    @Test fun pendingAccessChangesNeverGrantOrRetainConfirmedAccess() = runBlocking {
        val fake = FakeGateway().apply {
            server()
            wishes.value = ReadSnapshot(listOf(wish(visibility = "FRIENDS")), false)
            following.value = ReadSnapshot(setOf("author"), false, hasPendingWrites = true)
        }
        val repo = FirebaseWishReadRepository(fake)
        assertEquals(WishFeedReadState.Loading, repo.observeFeed("viewer").drop(1).first())
        fake.following.value = fake.following.value.copy(hasPendingWrites = false)
        assertEquals(1, (repo.observeFeed("viewer").first { it is WishFeedReadState.Content } as WishFeedReadState.Content).items.size)
        fake.hidden.value = ReadSnapshot(setOf("wish-1"), false, hasPendingWrites = true)
        assertEquals(WishFeedReadState.Loading, repo.observeFeed("viewer").drop(1).first())
        fake.hidden.value = fake.hidden.value.copy(hasPendingWrites = false)
        assertTrue((repo.observeFeed("viewer").first { it is WishFeedReadState.Content } as WishFeedReadState.Content).items.isEmpty())
    }

    @Test fun unrelatedPendingDocumentsDoNotHideConfirmedFeedItems() = runBlocking {
        val confirmed = wish("confirmed")
        val pending = wish("pending").copy(hasPendingWrites = true)
        val fake = FakeGateway().apply {
            server()
            wishes.value = ReadSnapshot(listOf(confirmed, pending), false, hasPendingWrites = true)
            votes.value = ReadSnapshot(listOf(VoteReadDocument("elsewhere", mapOf("choice" to "BUY"),
                hasPendingWrites = true)), false, hasPendingWrites = true)
        }
        val repo = FirebaseWishReadRepository(fake)
        val content = repo.observeFeed("viewer").first { it is WishFeedReadState.Content } as WishFeedReadState.Content
        assertEquals(listOf("confirmed"), content.items.map { it.wish.id })
        fake.votes.value = ReadSnapshot(listOf(VoteReadDocument("confirmed", mapOf("choice" to "BUY"),
            hasPendingWrites = true)), false, hasPendingWrites = true)
        assertEquals(WishFeedReadState.Loading, repo.observeFeed("viewer").drop(1).first())
        fake.wishes.value = ReadSnapshot(listOf(confirmed), false, hasPendingWrites = true)
        fake.votes.value = ReadSnapshot(emptyList(), false)
        assertEquals(WishFeedReadState.Loading, repo.observeFeed("viewer").drop(1).first())
        fake.wishes.value = ReadSnapshot(listOf(pending), false, hasPendingWrites = true)
        assertEquals(WishFeedReadState.Loading, repo.observeFeed("viewer").drop(1).first())
    }

    @Test fun metadataOnlyPendingTransitionRecoversOnTheSameSubscription() = runBlocking {
        val fake = FakeGateway().apply {
            server()
            wishes.value = ReadSnapshot(listOf(wish()), false)
        }
        val states = Channel<WishFeedReadState>(Channel.UNLIMITED)
        val job = launch {
            FirebaseWishReadRepository(fake).observeFeed("viewer").collect { states.send(it) }
        }
        assertEquals(WishFeedReadState.Loading, withTimeout(2000) { states.receive() })
        assertTrue(withTimeout(2000) { states.receive() } is WishFeedReadState.Content)
        fake.wishes.value = ReadSnapshot(listOf(wish().copy(hasPendingWrites = true)), false,
            hasPendingWrites = true)
        assertEquals(WishFeedReadState.Loading, withTimeout(2000) { states.receive() })
        fake.wishes.value = ReadSnapshot(listOf(wish()), false)
        assertTrue(withTimeout(2000) { states.receive() } is WishFeedReadState.Content)
        job.cancelAndJoin()
        assertEquals(0, fake.active)
    }

    private class FakeGateway : WishReadGateway {
        override fun observeReportedUserIds(userId: String) = tracked(WishReadSource.Reported, reported)
        var authId = "viewer"
        override val authenticatedUserId get() = authId
        var fail: WishReadSource? = null
        var active = 0
        var starts = 0
        val wishes = MutableStateFlow(ReadSnapshot(emptyList<WishReadDocument>(), true))
        val votes = MutableStateFlow(ReadSnapshot(emptyList<VoteReadDocument>(), true))
        val reported = MutableStateFlow(ReadSnapshot(emptySet<String>(), false))
        val hidden = MutableStateFlow(ReadSnapshot(emptySet<String>(), true))
        val following = MutableStateFlow(ReadSnapshot(emptySet<String>(), true))
        fun server() {
            wishes.value = wishes.value.copy(fromCache = false)
            votes.value = votes.value.copy(fromCache = false)
            hidden.value = hidden.value.copy(fromCache = false)
            following.value = following.value.copy(fromCache = false)
        }
        private fun <T> tracked(source: WishReadSource, values: Flow<T>): Flow<T> = flow {
            starts++
            active++
            try {
                if (fail == source) throw IllegalStateException("Test listener failure")
                emitAll(values)
            } finally { active-- }
        }
        override fun observeWishes() = tracked(WishReadSource.Wishes, wishes)
        override fun observeUserVotes(userId: String) = tracked(WishReadSource.Votes, votes)
        override fun observeHiddenWishIds(userId: String) = tracked(WishReadSource.Hidden, hidden)
        override fun observeFollowingIds(userId: String) = tracked(WishReadSource.Following, following)
        override fun observeWishById(wishId: String): Flow<ReadSnapshot<WishReadDocument?>> = flowOf(ReadSnapshot(null, false))
    }
}
