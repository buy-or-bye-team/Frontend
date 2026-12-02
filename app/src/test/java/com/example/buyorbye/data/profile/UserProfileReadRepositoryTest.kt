package com.example.buyorbye.data.profile

import com.example.buyorbye.data.feed.read.*
import com.example.buyorbye.ui.profile.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import org.junit.Assert.*
import org.junit.Test

class UserProfileReadRepositoryTest {
    private class Gateway : UserProfileReadGateway {
        override fun observeReportedUserIds(userId: String) = kotlinx.coroutines.flow.flowOf(com.example.buyorbye.data.feed.read.ReadSnapshot(emptySet<String>(), false))
        override var authenticatedUserId: String? = "viewer"
        val user = MutableStateFlow(ReadSnapshot<PublicUserProfile?>(PublicUserProfile("owner", "Actual nickname", "avatar",
            setOf("viewer", "other"), setOf("other")), false))
        val following = MutableStateFlow(ReadSnapshot(emptySet<String>(), false))
        val rows = MutableStateFlow(ReadSnapshot(emptyList<WishReadDocument>(), false))
        val votes = MutableStateFlow(ReadSnapshot(emptyList<VoteReadDocument>(), false))
        val scopes = mutableListOf<Boolean>()
        var active = 0
        var fail = false
        override fun observeUser(viewer: String, target: String) = user
        override fun observeFollowing(viewer: String) = following
        override fun observeVotes(viewer: String) = votes
        override fun observeAuthorWishes(viewer: String, target: String, includeFollowers: Boolean): Flow<ReadSnapshot<List<WishReadDocument>>> = flow {
            scopes += includeFollowers; active++
            try { check(!fail); emitAll(rows) } finally { active-- }
        }
    }
    private fun wish(id: String, visibility: String = "ALL", author: String = "owner") = WishReadDocument(id,
        mapOf("wishId" to id, "title" to "Real $id", "authorId" to author, "visibility" to visibility,
            "price" to 100L, "createdAt" to 1L, "imageUrls" to listOf("https://example.test/$id.jpg")))
    private suspend fun Flow<UserProfileReadState>.settled() = withTimeout(2000) { first { it != UserProfileReadState.Loading } }
    private suspend fun until(check: () -> Boolean) = withTimeout(2000) { while (!check()) delay(5) }

    @Test fun publicProjectionUsesRealIdentityCountsAndOnlyAccessibleAuthorRows() = runBlocking {
        val g = Gateway(); g.rows.value = ReadSnapshot(listOf(wish("public"), wish("private", "FRIENDS")), false)
        val content = UserProfileReadRepository(g).observe("viewer", "owner").settled() as UserProfileReadState.Content
        val ui = content.toUi()
        assertEquals("Actual nickname", ui.nickname); assertEquals("avatar", ui.profileImageUrl)
        assertEquals("", ui.bio); assertEquals(2, ui.followersCount); assertEquals(1, ui.followingCount)
        assertEquals(listOf("public"), ui.wishes.map { it.feedWishId }); assertEquals(ui.wishes.size, ui.wishesCount)
        assertEquals(listOf(false), g.scopes); assertEquals(0, g.active)
    }
    @Test fun followingChangesCancelOldScopeAndRevokePrivateContentBeforeReplacement() = runBlocking {
        val g = Gateway(); g.rows.value = ReadSnapshot(listOf(wish("public"), wish("private", "FOLLOWERS")), false)
        val state = MutableStateFlow<UserProfileReadState>(UserProfileReadState.Loading)
        val job = launch { UserProfileReadRepository(g).observe("viewer", "owner").collect { state.value = it } }
        try {
            until { state.value is UserProfileReadState.Content }
            assertEquals(1, (state.value as UserProfileReadState.Content).wishes.size)
            g.following.value = ReadSnapshot(setOf("owner"), false)
            until { (state.value as? UserProfileReadState.Content)?.wishes?.size == 2 }
            g.following.value = ReadSnapshot(emptySet(), false)
            until { (state.value as? UserProfileReadState.Content)?.wishes?.size == 1 }
            assertEquals(listOf(false, true, false), g.scopes)
            assertEquals(1, g.active)
        } finally { job.cancelAndJoin() }
        assertEquals(0, g.active); assertEquals(0, g.following.subscriptionCount.value)
    }
    @Test fun ownerCanQueryFollowersWithoutFollowingSelf() = runBlocking {
        val g = Gateway(); g.authenticatedUserId = "owner"
        g.rows.value = ReadSnapshot(listOf(wish("private", "FRIENDS")), false)
        val c = UserProfileReadRepository(g).observe("owner", "owner").settled() as UserProfileReadState.Content
        assertEquals(1, c.wishes.size); assertEquals(listOf(true), g.scopes)
    }
    @Test fun confirmedMissingUserIsUnavailableAndConfirmedZeroWishesIsEmptyContent() = runBlocking {
        val g = Gateway(); g.user.value = ReadSnapshot(null, false)
        assertEquals(UserProfileReadState.Unavailable, UserProfileReadRepository(g).observe("viewer", "owner").settled())
        assertTrue(g.scopes.isEmpty())
        g.user.value = ReadSnapshot(PublicUserProfile("owner", "Actual", null, emptySet(), emptySet()), false)
        assertEquals(0, (UserProfileReadRepository(g).observe("viewer", "owner").settled() as UserProfileReadState.Content).toUi().wishesCount)
    }
    @Test fun unconfirmedRelationsDoNotStartAnyAuthorQuery() = runBlocking {
        val g = Gateway(); g.following.value = ReadSnapshot(setOf("owner"), true)
        val job = launch { UserProfileReadRepository(g).observe("viewer", "owner").collect() }
        until { g.following.subscriptionCount.value == 1 }
        delay(20); assertTrue(g.scopes.isEmpty())
        g.following.value = ReadSnapshot(setOf("owner"), false, true)
        delay(20); assertTrue(g.scopes.isEmpty())
        job.cancelAndJoin()
    }
    @Test fun malformedWishWrongAuthorAndReadFailureNeverBecomeMockOrEmptyContent() = runBlocking {
        for (row in listOf(wish("bad", "UNKNOWN"), wish("wrong", author = "other"))) {
            val g = Gateway(); g.rows.value = ReadSnapshot(listOf(row), false)
            assertEquals(UserProfileReadState.Error, UserProfileReadRepository(g).observe("viewer", "owner").settled())
        }
        val g = Gateway(); g.fail = true
        assertEquals(UserProfileReadState.Error, UserProfileReadRepository(g).observe("viewer", "owner").settled())
    }
    @Test fun accountMismatchAndLateOldUserSnapshotAreRejected() = runBlocking {
        val g = Gateway(); g.authenticatedUserId = "next"
        assertEquals(UserProfileReadState.Error, UserProfileReadRepository(g).observe("viewer", "owner").settled())
        g.authenticatedUserId = "viewer"
        g.user.value = ReadSnapshot(PublicUserProfile("another-target", "Wrong", null, emptySet(), emptySet()), false)
        assertEquals(UserProfileReadState.Error, UserProfileReadRepository(g).observe("viewer", "owner").settled())
    }
    @Test fun parentDeletionAndRealVoteChoiceUpdateCountAndVotedBadge() = runBlocking {
        val g = Gateway(); g.rows.value = ReadSnapshot(listOf(wish("p")), false)
        val state = MutableStateFlow<UserProfileReadState>(UserProfileReadState.Loading)
        val job = launch { UserProfileReadRepository(g).observe("viewer", "owner").collect { state.value = it } }
        try {
            until { state.value is UserProfileReadState.Content }
            assertFalse((state.value as UserProfileReadState.Content).toUi().wishes.single().isVoted)
            g.votes.value = ReadSnapshot(listOf(VoteReadDocument("p", mapOf("userId" to "viewer", "choice" to "BUY"))), false)
            until { (state.value as? UserProfileReadState.Content)?.toUi()?.wishes?.singleOrNull()?.isVoted == true }
            g.rows.value = ReadSnapshot(emptyList(), false)
            until { (state.value as? UserProfileReadState.Content)?.toUi()?.wishesCount == 0 }
        } finally { job.cancelAndJoin() }
    }
    @Test fun holderDropsOldTargetAndClearsListenersOnSessionEnd() = runBlocking {
        val g = Gateway(); val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val holder = FirebaseUserProfileStateHolder(UserProfileReadRepository(g), scope)
        try {
            holder.bind("viewer", "owner")
            until { holder.state.value.read is UserProfileReadState.Content }
            g.user.value = ReadSnapshot(PublicUserProfile("next", "Next", null, emptySet(), emptySet()), false)
            holder.bind("viewer", "next")
            assertEquals("next", holder.state.value.target)
            until { (holder.state.value.read as? UserProfileReadState.Content)?.profile?.uid == "next" }
            holder.clear()
            until { g.active == 0 }
            assertNull(holder.state.value.viewer); assertEquals(UserProfileReadState.Loading, holder.state.value.read)
        } finally { scope.cancel() }
    }
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test fun cacheOrPendingParentDoesNotExposeContent() = runBlocking {
        val g = Gateway(); g.rows.value = ReadSnapshot(listOf(wish("p")), true)
        val states = Channel<UserProfileReadState>(Channel.UNLIMITED)
        val job = launch { UserProfileReadRepository(g).observe("viewer", "owner").collect { states.send(it) } }
        until { g.active == 1 }; delay(20)
        while (!states.isEmpty) assertEquals(UserProfileReadState.Loading, states.receive())
        g.rows.value = ReadSnapshot(listOf(wish("p")), false, true)
        delay(20)
        while (!states.isEmpty) assertEquals(UserProfileReadState.Loading, states.receive())
        job.cancelAndJoin()
    }
    @Test fun oldScreenCleanupCannotClearTheNewTargetBinding() = runBlocking {
        val g = Gateway(); val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val holder = FirebaseUserProfileStateHolder(UserProfileReadRepository(g), scope)
        try {
            holder.bind("viewer", "owner")
            until { holder.state.value.read is UserProfileReadState.Content }
            g.user.value = ReadSnapshot(PublicUserProfile("next", "Next", null, emptySet(), emptySet()), false)
            holder.bind("viewer", "next")
            until { (holder.state.value.read as? UserProfileReadState.Content)?.profile?.uid == "next" }
            holder.clearIfBoundTo("viewer", "owner")
            assertEquals("next", holder.state.value.target)
            assertTrue(holder.state.value.read is UserProfileReadState.Content)
            holder.clearIfBoundTo("viewer", "next")
            assertNull(holder.state.value.target)
        } finally { scope.cancel() }
    }
}
