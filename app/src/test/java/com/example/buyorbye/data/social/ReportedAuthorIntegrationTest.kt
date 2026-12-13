package com.example.buyorbye.data.social

import com.example.buyorbye.data.feed.*
import com.example.buyorbye.data.feed.read.*
import com.example.buyorbye.data.model.UserDto
import com.example.buyorbye.data.personal.*
import com.example.buyorbye.data.profile.*
import com.example.buyorbye.ui.home.*
import com.example.buyorbye.ui.my.mockHiddenEntries
import com.example.buyorbye.ui.profile.UserProfileMockData
import com.example.buyorbye.ui.profile.toUi
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.junit.Assert.*
import org.junit.Test

class ReportedAuthorIntegrationTest {
    @Test fun mockAuthorFilterCoversBothHomeTabsProfileVotesAndHiddenWithoutDeletingRecords() {
        val a1 = MockFeedRepository().getWishes().first().copy(id = "a1", authorUserId = "mina", localVote = VoteChoice.Buy)
        val a2 = a1.copy(id = "a2", title = "Second Wish")
        val other = a1.copy(id = "other", authorUserId = "theo")
        val actions = WishInteractionState("viewer")
        val before = HomeFeedUiState(viewerId = "viewer", followingIds = setOf("mina", "theo"),
            allWishes = listOf(a1, a2, other), referenceTime = a1.createdAt)
        assertEquals(listOf("a1", "a2", "other"), before.visibleWishes.map { it.id }.sorted())
        assertEquals(3, before.copy(selectedTab = HomeTab.Following).visibleWishes.size)
        assertEquals(2, before.mockProfile(UserProfileMockData.mina).wishes.size)
        assertFalse(before.mockProfile(UserProfileMockData.mina).reviews.isEmpty())
        actions.toggleLiked(a1.id); actions.hide(a2.id)
        assertEquals(1, before.mockHiddenEntries(actions.hiddenIds).size)
        assertTrue(actions.report(a1, " Spam ").isSuccess)
        val after = before.copy(reportedUserIds = actions.reportedUserIds)
        assertEquals(listOf("other"), after.visibleWishes.map { it.id })
        assertEquals(listOf("other"), after.copy(selectedTab = HomeTab.Following).visibleWishes.map { it.id })
        assertEquals(0, after.mockProfile(UserProfileMockData.mina).wishesCount)
        assertTrue(after.mockProfile(UserProfileMockData.mina).reviews.isEmpty())
        assertEquals(listOf("other"), after.mockMyVotes().map { it.feedWishId })
        assertTrue(after.mockHiddenEntries(actions.hiddenIds).isEmpty())
        assertEquals(setOf("a1"), actions.likedIds); assertEquals(setOf("a2"), actions.hiddenIds)
        assertEquals(3, after.allWishes.size); assertTrue(after.canRead(a1))
        actions.restore(a2.id)
        assertEquals(setOf("mina"), actions.reportedUserIds)
        assertTrue(after.copy(followingIds = emptySet()).byReportedAuthor(a1))
        assertTrue(after.copy(followingIds = setOf("mina")).byReportedAuthor(a2))
        assertEquals(0, after.mockProfile(UserProfileMockData.mina).wishes.size)
    }

    @Test fun reversibleHideOnlyChangesOneWishAndNeverReportsItsAuthor() {
        val actions = WishInteractionState("viewer")
        actions.hide("a1")
        assertEquals(setOf("a1"), actions.hiddenIds)
        assertFalse("a2" in actions.hiddenIds); assertTrue(actions.reportedUserIds.isEmpty())
        actions.restore("a1")
        assertTrue(actions.hiddenIds.isEmpty()); assertTrue(actions.reportedIds.isEmpty())
    }

    @Test fun mockViewerIsolationOwnBlankAuthorUidAndReasonGuardsAreExact() {
        val wish = MockFeedRepository().getWishes().first().copy(authorUserId = "author", authorNickname = "viewer")
        val b = WishInteractionState("viewer"); val c = WishInteractionState("other-viewer")
        assertEquals("Please enter a reason for the report.", b.report(wish, "  ").exceptionOrNull()?.message)
        assertEquals("You cannot report your own wish.", b.report(wish.copy(authorUserId = "viewer"), "Spam").exceptionOrNull()?.message)
        assertTrue(b.reportedIds.isEmpty()); assertTrue(b.report(wish, "Spam").isSuccess)
        assertEquals(setOf("author"), b.reportedUserIds); assertTrue(c.reportedUserIds.isEmpty())
        assertTrue(b.report(wish, "Spam").isFailure)
        assertFalse(isByReportedAuthor("viewer", "viewer", setOf("viewer")))
        assertFalse(isByReportedAuthor("", "viewer", setOf("")))
        assertFalse(isByReportedAuthor(null, "viewer", setOf("author")))
        assertFalse(isByReportedAuthor("else", "viewer", setOf("author")))
        assertTrue(b.report(wish.copy(id = "legacy", authorUserId = ""), "Spam").isSuccess)
        assertEquals(setOf("author"), b.reportedUserIds)
        b.clear(); assertTrue(b.reportedUserIds.isEmpty()); assertTrue(b.reportedIds.isEmpty())
        assertTrue(WishInteractionState("viewer").reportedUserIds.isEmpty())
    }

    @Test fun reportResolvesActualAuthorNormalizesFieldsAndMissingWishStillRecords() = runBlocking {
        val calls = mutableListOf<ReportRequest>(); val lookups = mutableListOf<String>()
        val repo = FirebaseReportRepository({ "viewer" }, { lookups += it; if (it == "deleted") null else "author-uid" }) {
            calls += it; "r${calls.size}"
        }
        repo.reportTarget("viewer", " wish ", "a1", reason = "  Spam  ").getOrThrow()
        assertEquals(ReportRequest("viewer", "WISH", "a1", "a1", "Spam", "author-uid"), calls.first())
        repo.reportTarget("viewer", "WISH", "deleted", reason = "Spam").getOrThrow()
        assertEquals("", calls.last().reportedUserId)
        assertEquals(1, reportBatchWrites("r", calls.last(), 1).size)
        repo.reportTarget("viewer", "comment", "comment-id", "a1", "Spam").getOrThrow()
        assertEquals(listOf("a1", "deleted"), lookups)
        assertEquals(listOf("reports/r"), reportBatchWrites("r", calls.last(), 1).map { it.path })
        assertTrue(calls.all { reportBatchWrites("r", it, 1).none { w -> "hiddenWishes" in w.path } })
    }

    @Test fun reportSelfEmptyReasonAndSessionChangeBeforeWriteNeverMutate() = runBlocking {
        var uid = "viewer"; var writes = 0
        val own = FirebaseReportRepository({ uid }, { "viewer" }) { writes++; "r" }
        assertEquals("You cannot report your own wish.", own.reportTarget(uid, "WISH", "a", reason = "Spam").exceptionOrNull()?.message)
        assertEquals("Please enter a reason for the report.", own.reportTarget(uid, "WISH", "a", reason = " ").exceptionOrNull()?.message)
        val stale = FirebaseReportRepository({ uid }, { uid = "other"; "author" }) { writes++; "r" }
        assertEquals("Session changed.", stale.reportTarget("viewer", "WISH", "a", reason = "Spam").exceptionOrNull()?.message)
        assertEquals(0, writes)
    }

    private class Gateway : WishReadGateway, PersonalWishGateway, UserProfileReadGateway, PersonalDataGateway {
        override var authenticatedUserId: String? = "viewer"
        val reported = MutableStateFlow(ReadSnapshot(emptySet<String>(), false))
        var failReported = false
        var activeReported = 0
        val rows = MutableStateFlow(ReadSnapshot(listOf(doc("a1"), doc("a2"), doc("review", result = "BOUGHT"), doc("b", "other")), false))
        val following = MutableStateFlow(ReadSnapshot(setOf("author"), false))
        val mirrors = MutableStateFlow(ReadSnapshot(listOf("a1", "a2", "b").map {
            VoteReadDocument(it, mapOf("choice" to "BUY", "userId" to "viewer")) }, false))
        val hiddenIds = MutableStateFlow(ReadSnapshot(emptySet<String>(), false))
        var hiddenRecords = listOf(HiddenRecord("a2", 1))
        val profile = MutableStateFlow(ReadSnapshot<UserDto?>(UserDto(uid = "viewer", nickname = "Viewer", followingIds = listOf("author")), false))
        override fun observeReportedUserIds(userId: String): Flow<ReadSnapshot<Set<String>>> = flow {
            activeReported++
            try { reported.collect { check(!failReported) { "Reported users unavailable" }; emit(it) } }
            finally { activeReported-- }
        }
        override fun observeWishes() = rows
        override fun observeUserVotes(userId: String) = mirrors
        override fun observeHiddenWishIds(userId: String) = hiddenIds
        override fun observeFollowingIds(userId: String) = following
        override fun observeWishById(wishId: String) = rows.map { s -> ReadSnapshot(s.value.firstOrNull { it.documentId == wishId }, s.fromCache, s.hasPendingWrites) }
        override suspend fun liked(uid: String) = rows.value.value
        override suspend fun owned(uid: String) = emptyList<WishReadDocument>()
        override suspend fun votes(uid: String) = mirrors.value.value
        override suspend fun byIds(uid: String, ids: List<String>) = rows.value.value.filter { it.documentId in ids }
        override fun observeParents(uid: String, ids: List<String>) = rows.map { it.copy(value = it.value.filter { d -> d.documentId in ids }) }
        override fun observeVotes(viewer: String) = mirrors
        override fun observeFollowing(viewer: String) = following
        override fun observeUser(viewer: String, target: String) = flowOf(ReadSnapshot<PublicUserProfile?>(PublicUserProfile(target, "Author", null, setOf("viewer"), emptySet()), false))
        override fun observeAuthorWishes(viewer: String, target: String, includeFollowers: Boolean) = rows.map { it.copy(value = it.value.filter { d -> d.fields["authorId"] == target }) }
        override fun history(uid: String) = flowOf(ReadSnapshot(emptyList<com.example.buyorbye.data.model.PointHistoryDto>(), false))
        override suspend fun hidden(uid: String) = hiddenRecords
        override suspend fun comments(uid: String) = listOf(checkNotNull(CommentReadMapper.map(CommentReadDocument("c", mapOf("authorId" to uid, "content" to "My comment", "createdAt" to 1L)), "a1", uid)))
        companion object {
            fun doc(id: String, author: String = "author", result: String = "VOTING") = WishReadDocument(id, mapOf(
                "title" to id, "authorId" to author, "authorNickname" to "Display name is not UID", "visibility" to "ALL",
                "price" to 100L, "createdAt" to 1L, "status" to result, "purchaseReview" to "Actual review",
                "likedUserIds" to listOf("viewer")))
        }
    }
    private suspend fun <T> Flow<T>.matching(predicate: (T) -> Boolean): T = withTimeout(3000) { first(predicate) }

    @Test fun firebaseFakeFiltersSevenSurfacesRetainsRecordsAndKeepsDirectDetailAndComments() = runBlocking {
        val g = Gateway(); val data = PersonalDataRepository(g, g) { g.profile }
        suspend fun feed() = FirebaseWishReadRepository(g).observeFeed("viewer").matching { it is WishFeedReadState.Content } as WishFeedReadState.Content
        suspend fun profile() = UserProfileReadRepository(g).observe("viewer", "author").matching { it is UserProfileReadState.Content } as UserProfileReadState.Content
        suspend fun votes() = PersonalWishReadRepository(g) { g.profile }.observe("viewer").matching { it is PersonalReadState.Content } as PersonalReadState.Content
        assertTrue(feed().items.map { it.wish.id }.containsAll(listOf("a1", "a2")))
        assertEquals(3, profile().wishes.size); assertEquals(1, profile().toUi().reviews.size)
        assertEquals(3, votes().voted.size)
        assertEquals(4, data.getLikedWishes("viewer").getOrThrow().size)
        assertEquals(1, (data.hidden("viewer").matching { it is PersonalDataState.Content } as PersonalDataState.Content).value.size)
        g.reported.value = ReadSnapshot(setOf("author"), false)
        val filtered = feed()
        assertEquals(listOf("b"), filtered.items.map { it.wish.id })
        val home = FirebaseHomeUiState(uid = "viewer", feed = filtered)
        assertEquals(listOf("b"), home.visibleItems.map { it.wish.id })
        assertTrue(home.copy(selectedTab = HomeTab.Following).visibleItems.isEmpty())
        assertEquals("author", profile().profile.uid)
        assertEquals(0, profile().toUi().wishesCount); assertTrue(profile().toUi().reviews.isEmpty())
        assertEquals(listOf("b"), votes().voted.map { it.wish.id })
        assertEquals(listOf("b"), data.getLikedWishes("viewer").getOrThrow().map { it.id })
        assertTrue((data.hidden("viewer").matching { it is PersonalDataState.Content } as PersonalDataState.Content).value.isEmpty())
        assertEquals(3, g.mirrors.value.value.size); assertEquals(1, g.hiddenRecords.size); assertEquals(4, g.rows.value.value.size)
        val comments = data.comments("viewer", null).matching { it is PersonalDataState.Content } as PersonalDataState.Content
        assertEquals("a1", comments.value.rows.single().wish.id); assertTrue(comments.value.rows.single().wish.isAccessible)
        val emptyComments = object : CommentReadGateway {
            override val authenticatedUserId = "viewer"
            override fun observeComments(wishId: String) = flowOf(ReadSnapshot(emptyList<CommentReadDocument>(), false))
        }
        val detail = FirebaseWishDetailReadRepository(g, emptyComments).observeDetail("viewer", "a1").matching { it is WishDetailReadState.Content } as WishDetailReadState.Content
        assertEquals("a1", detail.item.wish.id)
        assertEquals(1, UserProfileReadRepository(g).observe("viewer", "other").matching { it is UserProfileReadState.Content }.let { (it as UserProfileReadState.Content).wishes.size })
        assertEquals(0, g.activeReported)
    }

    @Test fun liveReportedSnapshotsRevokeContentAndErrorsNeverBecomeEmptyReports() = runBlocking {
        val g = Gateway(); val state = MutableStateFlow<WishFeedReadState>(WishFeedReadState.Loading)
        val job = launch { FirebaseWishReadRepository(g).observeFeed("viewer").collect { state.value = it } }
        suspend fun until(check: () -> Boolean) = withTimeout(3000) { while (!check()) delay(5) }
        try {
            until { state.value is WishFeedReadState.Content }
            assertTrue((state.value as WishFeedReadState.Content).items.any { it.wish.id == "a2" })
            g.reported.value = ReadSnapshot(setOf("author"), false)
            until { (state.value as? WishFeedReadState.Content)?.items?.map { it.wish.id } == listOf("b") }
            g.reported.value = ReadSnapshot(setOf("author"), true)
            until { state.value == WishFeedReadState.Loading }
            g.failReported = true; g.reported.value = ReadSnapshot(setOf("author"), false)
            until { state.value is WishFeedReadState.Error }
            assertEquals(WishFeedReadState.Error(WishReadSource.Reported), state.value)
        } finally { job.cancelAndJoin() }
        assertEquals(0, g.activeReported)
        assertEquals(UserProfileReadState.Error, UserProfileReadRepository(g).observe("viewer", "author").matching { it == UserProfileReadState.Error })
        assertEquals(PersonalReadState.Error, PersonalWishReadRepository(g) { g.profile }.observe("viewer").matching { it == PersonalReadState.Error })
        val data = PersonalDataRepository(g, g) { g.profile }
        assertTrue(data.getLikedWishes("viewer").isFailure)
        assertEquals(PersonalDataState.Error, data.hidden("viewer").matching { it == PersonalDataState.Error })
        assertEquals(0, g.activeReported)
    }
}
