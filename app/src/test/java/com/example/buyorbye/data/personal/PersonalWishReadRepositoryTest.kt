package com.example.buyorbye.data.personal

import com.example.buyorbye.data.feed.read.ReadSnapshot
import com.example.buyorbye.data.feed.read.VoteReadDocument
import com.example.buyorbye.data.feed.read.WishReadDocument
import com.example.buyorbye.data.model.UserDto
import com.example.buyorbye.ui.my.MyPageVoteChoice
import com.example.buyorbye.ui.my.toMyPage
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class PersonalWishReadRepositoryTest {
    private class Gateway : PersonalWishGateway {
        override fun observeReportedUserIds(userId: String) = kotlinx.coroutines.flow.flowOf(com.example.buyorbye.data.feed.read.ReadSnapshot(emptySet<String>(), false))
        override var authenticatedUserId: String? = "viewer"
        var ownRows = emptyList<WishReadDocument>()
        var voteRows = emptyList<VoteReadDocument>()
        var targets = emptyList<WishReadDocument>()
        var requestedIds = emptyList<String>()
        var loads = 0
        var fail = false

        override suspend fun liked(uid: String): List<WishReadDocument> = error("Unexpected Liked query")
        override suspend fun owned(uid: String) = ownRows.also { check(uid == authenticatedUserId) }
        override suspend fun votes(uid: String) = voteRows.also {
            check(uid == authenticatedUserId && !fail)
            loads++
        }
        override suspend fun byIds(uid: String, ids: List<String>): List<WishReadDocument> {
            check(uid == authenticatedUserId)
            requestedIds = ids
            return targets.filter { it.documentId in ids }
        }
    }

    private val gateway = Gateway()
    private val profile = UserDto(uid = "viewer", nickname = "Jamie", points = 10,
        followerIds = listOf("a", "a"), followingIds = listOf("friend"))
    private val user = MutableStateFlow(ReadSnapshot<UserDto?>(profile, false))
    private fun observe(uid: String = "viewer", profileReads: Flow<ReadSnapshot<UserDto?>> = user) =
        PersonalWishReadRepository(gateway, { profileReads }).observe(uid)

    private suspend fun settled(uid: String = "viewer") =
        withTimeout(3000) { observe(uid).first { it != PersonalReadState.Loading } }

    /** Live parent rebinding may report Loading before its server-confirmed content. */
    private suspend fun Channel<PersonalReadState>.confirmedContent(): PersonalReadState.Content {
        var next = receive()
        while (next == PersonalReadState.Loading) next = receive()
        assertTrue("Expected confirmed content, got $next", next is PersonalReadState.Content)
        return next as PersonalReadState.Content
    }

    private fun wish(id: String, author: String, visibility: String = "ALL", created: Long = 1L) =
        WishReadDocument(id, mapOf("title" to "Product $id", "authorId" to author, "visibility" to visibility,
            "createdAt" to created, "price" to 1234L, "status" to "BOUGHT", "deadlineMillis" to 1000L))
    private fun vote(id: String, choice: String, created: Long = 1L, updated: Long = 0L) =
        VoteReadDocument(id, mapOf("userId" to "viewer", "choice" to choice,
            "createdAt" to created, "updatedAt" to updated))

    @Test fun currentProfileAmountsCountsAndOwnedWishMapping() = runBlocking {
        gateway.ownRows = listOf(wish("old", "viewer"), wish("new", "viewer", "FRIENDS", 2))
        val content = settled() as PersonalReadState.Content
        val ui = content.toMyPage()
        assertEquals("Jamie", ui.profile.nickname)
        assertEquals("", ui.profile.bio)
        assertEquals("10 P", ui.balance)
        assertEquals(1, ui.followersCount)
        assertEquals(1, ui.followingCount)
        assertEquals(listOf("new", "old"), ui.wishes.map { it.feedWishId })
        assertEquals("new", ui.wishes.first().id)
        assertEquals("Product new", ui.wishes.first().name)
        assertEquals("Buy 0% · 0 comments", ui.wishes.first().summary)
        assertEquals(com.example.buyorbye.data.feed.FeedScope.Friends, content.owned.first().wish.scope)
        assertEquals(com.example.buyorbye.data.feed.PurchaseStatus.Bought, content.owned.first().wish.purchaseStatus)
        assertEquals(1000L, content.owned.first().wish.endsAt?.toEpochMilli())
        assertEquals(1234L, content.owned.first().wish.priceMinorUnits)
    }

    @Test fun voteOrderUsesLatestTimeThenIdAndDropsDeletedParents() = runBlocking {
        gateway.voteRows = listOf(vote("a", "BUY", 2), vote("c", "BYE", updated = 9),
            vote("b", "BUY", 9), vote("deleted", "BUY"), vote("bad", "other"),
            VoteReadDocument("other-user", mapOf("choice" to "BUY", "userId" to "someone-else")))
        gateway.targets = listOf(wish("a", "owner"), wish("b", "friend", "FRIEND"), wish("c", "owner"))
        val votes = (settled() as PersonalReadState.Content).toMyPage().votes
        assertEquals(listOf("b", "c", "a"), votes.map { it.id })
        assertEquals(votes.map { it.id }, votes.map { it.feedWishId })
        assertEquals(MyPageVoteChoice.Bye, votes[1].choice)
        assertEquals(setOf("a","b","c","deleted"), gateway.requestedIds.toSet())
    }

    @Test fun pendingProfileAndRevokedFollowChangeRowsWithoutReloadingLists() = runBlocking {
        gateway.voteRows = listOf(vote("f", "BUY"), vote("a", "BYE"))
        gateway.targets = listOf(wish("f", "friend", "친구"), wish("a", "public"))
        user.value = ReadSnapshot(profile, fromCache = true)
        val events = Channel<PersonalReadState>(Channel.UNLIMITED)
        val job = launch { observe().collect { events.send(it) } }
        try {
            withTimeout(3000) {
                assertEquals(PersonalReadState.Loading, events.receive())
                assertEquals(PersonalReadState.Loading, events.receive())
                user.value = ReadSnapshot(profile, false)
                fun PersonalReadState.ids() = (this as PersonalReadState.Content).voted.map { it.wish.id }
                assertEquals(listOf("a","f"), events.confirmedContent().ids())
                user.value = ReadSnapshot(profile, false, hasPendingWrites = true)
                assertEquals(PersonalReadState.Loading, events.receive())
                user.value = ReadSnapshot(profile.copy(followingIds = emptyList(), points = 130), false)
                val revoked = events.confirmedContent()
                assertEquals(listOf("a","f"), revoked.ids())
                assertEquals(listOf("a"), revoked.voted.filter { it.wish.isAccessible }.map { it.wish.id })
                assertEquals("130 P", revoked.toMyPage().balance)
                user.value = ReadSnapshot(profile, false)
                assertEquals(listOf("a","f"), events.confirmedContent().ids())
            }
            assertEquals(1, gateway.loads)
        } finally {
            job.cancelAndJoin()
        }
        assertEquals(0, user.subscriptionCount.value)
    }

    @Test fun missingProfileAndWrongOwnerAreErrorsRatherThanVerifiedEmpty() = runBlocking {
        user.value = ReadSnapshot(null, false)
        assertEquals(PersonalReadState.Error, settled())
        user.value = ReadSnapshot(profile, false)
        gateway.ownRows = listOf(wish("private", "wrong", "FRIENDS"))
        assertEquals(PersonalReadState.Error, settled())
    }

    @Test fun successfulEmptyListsAreDistinctFromReadOrPermissionFailure() = runBlocking {
        assertTrue((settled() as PersonalReadState.Content).owned.isEmpty())
        gateway.fail = true
        assertEquals(PersonalReadState.Error, settled())
        gateway.fail = false
        val denied = user.onSubscription { throw IllegalStateException("permission denied") }
        assertEquals(PersonalReadState.Error, observe(profileReads = denied).first { it != PersonalReadState.Loading })
    }

    @Test fun accountSwitchRejectsOldProfileAndLogoutRejectsOldUid() = runBlocking {
        gateway.authenticatedUserId = "next"
        assertEquals(PersonalReadState.Error, settled("viewer"))
        assertEquals(PersonalReadState.Error, settled("next"))
        user.value = ReadSnapshot(profile.copy(uid = "next", nickname = "Alex", points = 0), false)
        assertEquals("0 P", (settled("next") as PersonalReadState.Content).toMyPage().balance)
        gateway.authenticatedUserId = null
        assertEquals(PersonalReadState.Error, settled("next"))
    }

    @Test fun reentryRequeriesOwnedWishesAfterDetailDeletion() = runBlocking {
        gateway.ownRows = listOf(wish("gone", "viewer"))
        assertEquals(1, (settled() as PersonalReadState.Content).owned.size)
        gateway.ownRows = emptyList()
        assertTrue((settled() as PersonalReadState.Content).owned.isEmpty())
        assertEquals(2, gateway.loads)
    }

    @Test fun waitsForAccessBeforeFirstRowAndClearsContentIfAccessListenerFails() = runBlocking {
        gateway.voteRows = listOf(vote("private", "BUY"))
        gateway.targets = listOf(wish("private", "friend", "FRIENDS"))
        val permissions = MutableSharedFlow<Result<ReadSnapshot<UserDto?>>>()
        val events = Channel<PersonalReadState>(Channel.UNLIMITED)
        val job = launch { observe(profileReads = permissions.map { it.getOrThrow() }).collect { events.send(it) } }
        try {
            withTimeout(3000) {
                assertEquals(PersonalReadState.Loading, events.receive())
                permissions.subscriptionCount.first { it == 1 }
                assertTrue(events.tryReceive().isFailure)
                permissions.emit(Result.success(ReadSnapshot(profile, false)))
                assertEquals("private", events.confirmedContent().voted.single().wish.id)
                permissions.emit(Result.failure(IllegalStateException("permission revoked")))
                assertEquals(PersonalReadState.Error, events.receive())
            }
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test fun unknownVisibilityNeverReachesPersonalUi() = runBlocking {
        gateway.voteRows = listOf(vote("private", "BYE"))
        gateway.targets = listOf(wish("private", "friend", "UNKNOWN"))
        assertEquals(PersonalReadState.Error, settled())
    }
}
