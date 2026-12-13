package com.example.buyorbye.ui.home

import com.example.buyorbye.data.feed.*
import com.example.buyorbye.ui.my.MyPageVoteChoice
import com.example.buyorbye.ui.profile.UserProfileMockData
import org.junit.Assert.*
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.Callable
import java.util.concurrent.Executors

class MockSessionConsistencyTest {
    private val now = Instant.parse("2026-11-29T03:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val airpods = MockFeedRepository.AIRPODS_ID
    private fun model() = HomeFeedViewModel(MockFeedRepository(clock))
    private fun HomeFeedViewModel.wish(id: String = airpods) = uiState.value.allWishes.single { it.id == id }
    private fun request() = CreateWishRequest("me", FeedScope.Public, WishCategory.Other, "Session product",
        100, "USD", "description", listOf("content://one", "content://two"), null)

    @Test fun firstVoteAddsOneCanonicalRowAndOneTenPointTransaction() {
        val m = model(); val old = m.wish()
        assertTrue(m.uiState.value.mockMyVotes().isEmpty())
        assertEquals(200, m.uiState.value.pointBalance)
        m.onVote(airpods, VoteChoice.Buy)
        val state = m.uiState.value
        assertEquals(old.buyVotes + 1, m.wish().buyVotes)
        assertEquals(old.totalVotes + 1, m.wish().totalVotes)
        assertEquals(MyPageVoteChoice.Buy, state.mockMyVotes().single().choice)
        assertEquals(airpods, state.mockMyVotes().single().feedWishId)
        assertEquals(210, state.pointBalance)
        assertEquals(10, state.points.transactions.single().amount)
        val ui = state.points.toUi(now, ZoneOffset.UTC)
        assertEquals("+10P", ui.earnedThisMonth); assertEquals("0P", ui.spentThisMonth)
        assertEquals(1, ui.history.size)
    }

    @Test fun switchSwitchBackAndSameChoiceKeepTotalRowAndRewardStable() {
        val m = model(); m.onVote(airpods, VoteChoice.Buy)
        val first = m.wish(); val history = m.uiState.value.points.transactions
        m.onVote(airpods, VoteChoice.Bye)
        assertEquals(first.buyVotes - 1, m.wish().buyVotes)
        assertEquals(first.byeVotes + 1, m.wish().byeVotes)
        assertEquals(first.totalVotes, m.wish().totalVotes)
        assertEquals(MyPageVoteChoice.Bye, m.uiState.value.mockMyVotes().single().choice)
        m.onVote(airpods, VoteChoice.Buy)
        assertEquals(first, m.wish())
        val state = m.uiState.value
        m.onVote(airpods, VoteChoice.Buy)
        assertSame(state, m.uiState.value)
        assertEquals(210, m.uiState.value.pointBalance)
        assertEquals(history, m.uiState.value.points.transactions)
        assertEquals(1, m.uiState.value.mockMyVotes().size)
    }

    @Test fun firstCombinedVoteAddsTrimmedCommentAndExactlyTwentyPoints() {
        val m = model(); val old = m.wish()
        assertTrue(m.onVoteWithComment(airpods, VoteChoice.Bye, "  useful  "))
        assertEquals(VoteChoice.Bye, m.wish().localVote)
        assertEquals(old.byeVotes + 1, m.wish().byeVotes)
        assertEquals(old.commentCount + 1, m.wish().commentCount)
        assertEquals("useful", m.uiState.value.visibleCommentsByWishId[airpods]!!.last().content)
        assertEquals(220, m.uiState.value.pointBalance)
        assertEquals(listOf(10, 10), m.uiState.value.points.transactions.map { it.amount })
        assertEquals("+20P", m.uiState.value.points.toUi(now, ZoneOffset.UTC).earnedThisMonth)
    }

    @Test fun voteOnlySwitchPreservesEveryExistingComment() {
        val m = model(); m.onVoteWithComment(airpods, VoteChoice.Buy, "snapshot")
        val comments = m.uiState.value.visibleCommentsByWishId[airpods]
        m.onVote(airpods, VoteChoice.Bye)
        assertEquals(comments, m.uiState.value.visibleCommentsByWishId[airpods])
        assertEquals(220, m.uiState.value.pointBalance)
        assertEquals(2, m.uiState.value.points.transactions.size)
    }

    @Test fun explicitCommentOnSameOrChangedVoteAddsNoFurtherReward() {
        val m = model(); m.onVote(airpods, VoteChoice.Buy)
        assertTrue(m.onVoteWithComment(airpods, VoteChoice.Buy, "same, new comment"))
        assertTrue(m.onVoteWithComment(airpods, VoteChoice.Bye, "changed, new comment"))
        assertEquals(4, m.wish().commentCount)
        assertEquals(220, m.uiState.value.pointBalance)
        assertEquals(2, m.uiState.value.points.transactions.size)
        assertEquals(MyPageVoteChoice.Bye, m.uiState.value.mockMyVotes().single().choice)
    }

    @Test fun independentCommentCrudAndUndoNeverUpgradeFirstVoteReward() {
        val m = model(); m.onVote(airpods, VoteChoice.Buy)
        assertTrue(m.onCommentSubmit(airpods, "standalone"))
        val c = m.uiState.value.visibleCommentsByWishId[airpods]!!.last()
        assertTrue(m.onCommentEdit(airpods, c.id, "edited"))
        val deleted = m.onCommentDelete(airpods, c.id)!!
        assertTrue(m.onCommentUndoDelete(deleted))
        assertFalse(m.onCommentUndoDelete(deleted))
        assertEquals(220, m.uiState.value.pointBalance)
        assertEquals(2, m.uiState.value.points.transactions.size)
    }

    @Test fun ownerDeadlineResultRevokedMissingAndUnknownAuthorRejectBothVoteAndReward() {
        val original = MockFeedRepository(clock).getWishes().first()
        val restricted = listOf(original.copy(authorUserId = MockViewerId),
            original.copy(endsAt = now), original.copy(purchaseStatus = PurchaseStatus.Bought),
            original.copy(scope = FeedScope.Friends, authorUserId = "stranger"),
            original.copy(authorUserId = null), original.copy(isAccessible = false))
        for (wish in restricted) {
            val repo = object : FeedRepository by MockFeedRepository(clock) {
                override fun getWishes() = listOf(wish)
            }
            val m = HomeFeedViewModel(repo); val state = m.uiState.value
            assertFalse(m.onVoteWithComment(wish.id, VoteChoice.Bye, "rejected"))
            assertFalse(m.onVoteWithComment("missing", VoteChoice.Buy, "rejected"))
            assertEquals(state, m.uiState.value)
            assertEquals(200, m.uiState.value.pointBalance)
            assertTrue(m.uiState.value.points.transactions.isEmpty())
        }
    }

    @Test fun deniedCommentDoesNotChangeVoteOrLedger() {
        val comments = object : CommentRepository by MockCommentRepository() {
            override fun addComment(wishId: String, authorNickname: String, content: String): WishComment? = null
        }
        val m = HomeFeedViewModel(MockFeedRepository(clock), comments); val state = m.uiState.value
        assertFalse(m.onVoteWithComment(airpods, VoteChoice.Buy, "rejected"))
        assertEquals(state, m.uiState.value)
    }

    @Test fun failedVoteRemovesItsProvisionalCommentAndPaysNothing() {
        val repo = object : FeedRepository by MockFeedRepository(clock) {
            override fun vote(wishId: String, choice: VoteChoice): List<Wish> = error("rejected")
        }
        val comments = MockCommentRepository()
        val m = HomeFeedViewModel(repo, comments); val before = comments.getVisibleComments(airpods)
        assertFalse(m.onVoteWithComment(airpods, VoteChoice.Buy, "must roll back"))
        assertEquals(before, comments.getVisibleComments(airpods))
        assertNull(m.wish().localVote); assertEquals(200, m.uiState.value.pointBalance)
        assertTrue(m.uiState.value.points.transactions.isEmpty())
    }

    @Test fun existingFixtureVoteAppearsButCannotEarnFirstRewardAgain() {
        val repo = MockFeedRepository(clock); repo.vote(airpods, VoteChoice.Buy)
        val m = HomeFeedViewModel(repo)
        assertEquals(MyPageVoteChoice.Buy, m.uiState.value.mockMyVotes().single().choice)
        m.onVote(airpods, VoteChoice.Bye)
        assertEquals(200, m.uiState.value.pointBalance)
        assertTrue(m.uiState.value.points.transactions.isEmpty())
    }

    @Test fun votesLockOnUnfollowAndUnlockOnRefollowWithoutLosingChoice() {
        val m = model(); val vacuum = MockFeedRepository.ROBOT_VACUUM_ID
        m.onVote(vacuum, VoteChoice.Bye)
        m.updateFollowing(emptySet())
        assertFalse(m.uiState.value.mockMyVotes().single().isAccessible)
        assertFalse(m.onVoteWithComment(vacuum, VoteChoice.Buy, "forbidden"))
        m.updateFollowing(setOf("joon"))
        assertTrue(m.uiState.value.mockMyVotes().single().isAccessible)
        assertEquals(MyPageVoteChoice.Bye, m.uiState.value.mockMyVotes().single().choice)
        m.onVote(vacuum, VoteChoice.Buy)
        assertEquals(210, m.uiState.value.pointBalance)
    }

    @Test fun profileProjectsActualAuthorAndListCountInsteadOfPreviewRows() {
        val m = model(); val base = UserProfileMockData.mina
        val profile = m.uiState.value.mockProfile(base)
        assertEquals(listOf(airpods), profile.wishes.map { it.feedWishId })
        assertEquals(profile.wishes.size, profile.wishesCount)
        assertFalse(profile.wishes.any { it.feedWishId == MockFeedRepository.ROBOT_VACUUM_ID })
        m.onVote(airpods, VoteChoice.Buy)
        assertTrue(m.uiState.value.mockProfile(base).wishes.single().isVoted)
    }

    @Test fun profileTracksVisibilityCreationDeletionAndEmptyState() {
        val delegate = MockFeedRepository(clock)
        val first = delegate.getWishes().first()
        var records = listOf(first.copy(scope = FeedScope.Friends), first.copy(id = "other", authorUserId = "joon"))
        val repo = object : FeedRepository by delegate { override fun getWishes() = records }
        val m = HomeFeedViewModel(repo)
        assertEquals(1, m.uiState.value.mockProfile(UserProfileMockData.mina).wishesCount)
        m.updateFollowing(emptySet())
        assertTrue(m.uiState.value.mockProfile(UserProfileMockData.mina).wishes.isEmpty())
        m.updateFollowing(setOf("mina"))
        records = records + first.copy(id = "new", createdAt = now)
        m.updateClock()
        assertEquals(2, m.uiState.value.mockProfile(UserProfileMockData.mina).wishesCount)
        records = emptyList(); m.updateClock()
        assertEquals(0, m.uiState.value.mockProfile(UserProfileMockData.mina).wishesCount)
    }

    @Test fun createdOwnWishCostsThirtyAndAppearsOnlyInAllAndActualMyWishes() {
        val m = model(); val own = m.onWishCreate(request())
        val state = m.uiState.value
        assertEquals(MockViewerId, own.authorUserId)
        assertTrue(state.visibleWishes.any { it.id == own.id })
        assertEquals(own.id, state.mockMyPage().wishes.single().feedWishId)
        m.updateFollowing(state.followingIds + MockViewerId)
        m.onTabSelected(HomeTab.Following)
        assertFalse(m.uiState.value.visibleWishes.any { it.id == own.id })
        assertEquals(170, m.uiState.value.pointBalance)
        val points = m.uiState.value.points.toUi(now, ZoneOffset.UTC)
        assertEquals("-30P", points.spentThisMonth); assertEquals("+0P", points.earnedThisMonth)
        assertEquals(1, points.history.size)
    }

    @Test fun deletedParentsDisappearFromVotesButPastRewardHistoryRemains() {
        val delegate = MockFeedRepository(clock); var deleted = false
        val repo = object : FeedRepository by delegate {
            override fun getWishes() = delegate.getWishes().filterNot { deleted && it.id == airpods }
        }
        val m = HomeFeedViewModel(repo); m.onVote(airpods, VoteChoice.Buy)
        deleted = true; m.updateClock()
        assertTrue(m.uiState.value.mockMyVotes().isEmpty())
        assertFalse(m.onVoteWithComment(airpods, VoteChoice.Bye, "deleted"))
        assertEquals(210, m.uiState.value.pointBalance)
        assertEquals(1, m.uiState.value.points.transactions.size)
    }

    @Test fun logoutAndIndependentAccountsDoNotShareRecordsLedgerOrUndoTokens() {
        val first = model(); first.onVoteWithComment(airpods, VoteChoice.Buy, "old session")
        val snapshot = first.onCommentDelete(airpods, first.uiState.value.visibleCommentsByWishId[airpods]!!.last().id)!!
        first.endSession()
        assertTrue(first.uiState.value.allWishes.isEmpty())
        assertTrue(first.uiState.value.points.transactions.isEmpty())
        assertFalse(first.onVoteWithComment(airpods, VoteChoice.Bye, "late"))
        assertFalse(first.onCommentUndoDelete(snapshot))
        val second = HomeFeedViewModel(MockFeedRepository(clock), viewerId = "another-user")
        assertTrue(second.uiState.value.mockMyVotes().isEmpty())
        assertEquals(200, second.uiState.value.pointBalance)
        assertFalse(second.onCommentUndoDelete(snapshot))
        assertEquals(2, second.wish().commentCount)
        assertEquals("another-user", second.onWishCreate(request()).authorUserId)
    }

    @Test fun simultaneousRepeatedVotesGrantExactlyOneRewardAndOneRow() {
        val m = model(); val initial = m.wish(); val pool = Executors.newFixedThreadPool(4)
        try {
            pool.invokeAll((1..20).map { Callable { m.onVote(airpods, VoteChoice.Buy) } }).forEach { it.get() }
        } finally { pool.shutdownNow() }
        assertEquals(initial.totalVotes + 1, m.wish().totalVotes)
        assertEquals(1, m.uiState.value.mockMyVotes().size)
        assertEquals(210, m.uiState.value.pointBalance)
        assertEquals(1, m.uiState.value.points.transactions.size)
    }
}
