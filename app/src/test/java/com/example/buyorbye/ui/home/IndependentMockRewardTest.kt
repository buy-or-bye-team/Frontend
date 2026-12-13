package com.example.buyorbye.ui.home

import com.example.buyorbye.data.feed.*
import com.example.buyorbye.data.review.PurchaseReviewInput
import org.junit.Assert.*
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.Callable
import java.util.concurrent.Executors

class IndependentMockRewardTest {
    private val now = Instant.parse("2026-11-29T03:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val id = MockFeedRepository.AIRPODS_ID
    private fun model() = HomeFeedViewModel(MockFeedRepository(clock))
    private fun request() = CreateWishRequest("me", FeedScope.Public, WishCategory.Other, "Own",
        100, "USD", "", emptyList(), null)

    @Test fun voteThenCommentCreatesTwoIndependentTransactionsInActionOrder() {
        val m = model()
        m.onVote(id, VoteChoice.Buy); assertEquals(210, m.uiState.value.pointBalance)
        assertTrue(m.onCommentSubmit(id, "first")); assertEquals(220, m.uiState.value.pointBalance)
        assertEquals(listOf("Voted", "Commented"), m.uiState.value.points.transactions.map { it.reason })
        assertEquals(listOf(10, 10), m.uiState.value.points.transactions.map { it.amount })
        m.onVote(id, VoteChoice.Bye); m.onVote(id, VoteChoice.Buy); m.onVote(id, VoteChoice.Buy)
        m.onCommentSubmit(id, "second")
        assertEquals(220, m.uiState.value.pointBalance)
        assertEquals(2, m.uiState.value.points.transactions.size)
    }

    @Test fun commentThenVoteCreatesTheSameRewardsInReverseOrder() {
        val m = model()
        m.onCommentSubmit(id, "first"); assertEquals(210, m.uiState.value.pointBalance)
        m.onVote(id, VoteChoice.Bye); assertEquals(220, m.uiState.value.pointBalance)
        assertEquals(listOf("Commented", "Voted"), m.uiState.value.points.transactions.map { it.reason })
        assertEquals(2, m.uiState.value.points.transactions.map { it.historyId }.distinct().size)
    }

    @Test fun deleteRecreateEditAndUndoNeverResetCommentEligibility() {
        val m = model(); m.onCommentSubmit(id, "first")
        val c = m.uiState.value.visibleCommentsByWishId[id]!!.last()
        val deleted = m.onCommentDelete(id, c.id)!!
        assertTrue(m.onCommentSubmit(id, "replacement"))
        assertTrue(m.onCommentUndoDelete(deleted))
        assertTrue(m.onCommentEdit(id, c.id, "edited"))
        assertFalse(m.onCommentUndoDelete(deleted))
        assertEquals(210, m.uiState.value.pointBalance)
        assertEquals(1, m.uiState.value.points.transactions.size)
        assertEquals(4, m.uiState.value.allWishes.first { it.id == id }.commentCount)
    }

    @Test fun ownCommentCostsNothingAndOwnerVoteRemainsForbidden() {
        val m = model(); val wish = m.onWishCreate(request())
        assertTrue(m.onCommentSubmit(wish.id, "owner comment"))
        m.onVote(wish.id, VoteChoice.Buy)
        assertNull(m.uiState.value.allWishes.single { it.id == wish.id }.localVote)
        assertEquals(170, m.uiState.value.pointBalance)
        assertEquals(listOf(-30), m.uiState.value.points.transactions.map { it.amount })
    }

    @Test fun failedEmptyMissingOrRestrictedCommentsNeverPay() {
        val denied = object : CommentRepository by MockCommentRepository() {
            override fun addComment(wishId: String, authorNickname: String, content: String): WishComment? = null
        }
        val m = HomeFeedViewModel(MockFeedRepository(clock), denied)
        assertFalse(m.onCommentSubmit(id, "failure")); assertEquals(200, m.uiState.value.pointBalance)
        val normal = model()
        assertFalse(normal.onCommentSubmit(id, "  "))
        assertFalse(normal.onCommentSubmit("missing", "missing"))
        normal.updateFollowing(emptySet())
        assertFalse(normal.onCommentSubmit(MockFeedRepository.ROBOT_VACUUM_ID, "denied"))
        assertTrue(normal.uiState.value.points.transactions.isEmpty())
    }

    @Test fun deadlineAloneDoesNotBlockFirstCommentButConfirmedResultsDo() {
        val repo = MockFeedRepository(clock)
        val expired = repo.getWishes().first().copy(endsAt = now.minusSeconds(1))
        val feed = object : FeedRepository by repo { override fun getWishes() = listOf(expired) }
        val m = HomeFeedViewModel(feed)
        m.onVote(id, VoteChoice.Buy); assertEquals(200, m.uiState.value.pointBalance)
        assertTrue(m.onCommentSubmit(id, "after deadline")); assertEquals(210, m.uiState.value.pointBalance)
        for (result in listOf(PurchaseStatus.Bought, PurchaseStatus.NotBought)) {
            val closed = object : FeedRepository by repo {
                override fun getWishes() = listOf(expired.copy(purchaseStatus = result))
            }
            val blocked = HomeFeedViewModel(closed)
            assertFalse(blocked.onCommentSubmit(id, "closed"))
            assertTrue(blocked.uiState.value.points.transactions.isEmpty())
        }
    }

    @Test fun seedOwnedCommentsAndVotesAreNotRetroactivelyRewarded() {
        val repo = MockFeedRepository(clock); repo.vote(id, VoteChoice.Bye)
        val seeded = MockCommentRepository(); seeded.addComment(id, "me", "preexisting")
        val m = HomeFeedViewModel(repo, seeded)
        m.onVote(id, VoteChoice.Buy); assertTrue(m.onCommentSubmit(id, "additional"))
        assertEquals(200, m.uiState.value.pointBalance)
        assertTrue(m.uiState.value.points.transactions.isEmpty())
    }

    @Test fun concurrentCommentsOnlyRewardOneUserWishPair() {
        val m = model(); val pool = Executors.newFixedThreadPool(4)
        try { pool.invokeAll((1..12).map { n -> Callable { m.onCommentSubmit(id, "comment $n") } })
            .forEach { assertTrue(it.get()) } } finally { pool.shutdownNow() }
        assertEquals(210, m.uiState.value.pointBalance)
        assertEquals(1, m.uiState.value.points.transactions.size)
        assertEquals(14, m.uiState.value.allWishes.single { it.id == id }.commentCount)
    }

    @Test fun threeRewardsThenPostingPreserveAllFourLedgerEntriesAndMonthlyTotals() {
        val m = model(); m.onVote(id, VoteChoice.Buy); m.onCommentSubmit(id, "first")
        m.onVote(MockFeedRepository.MECHANICAL_KEYBOARD_ID, VoteChoice.Bye)
        assertEquals(230, m.uiState.value.pointBalance)
        m.onWishCreate(request()); assertEquals(200, m.uiState.value.pointBalance)
        val ui = m.uiState.value.points.toUi(now, ZoneOffset.UTC)
        assertEquals("+30P", ui.earnedThisMonth); assertEquals("-30P", ui.spentThisMonth)
        assertEquals(listOf(10, 10, 10, -30), m.uiState.value.points.transactions.map { it.amount })
        assertEquals(2, m.uiState.value.mockMyVotes().size)
        assertEquals(3, m.uiState.value.visibleCommentsByWishId[id]!!.size)
    }

    @Test fun firstPurchaseReviewPaysFifteenAndEditsPayZeroWithActualReviewProjection() {
        val m = model(); val wish = m.onWishCreate(request())
        assertTrue(m.uiState.value.mockMyPage().reviews!!.isEmpty())
        m.saveReview(wish.id, PurchaseReviewInput(false, 0f, ""))
        assertEquals(185, m.uiState.value.pointBalance)
        assertEquals(PurchaseStatus.NotBought, m.uiState.value.allWishes.single { it.id == wish.id }.purchaseStatus)
        assertEquals("Did not buy", m.uiState.value.mockMyPage().reviews!!.single().purchaseStatus)
        m.saveReview(wish.id, PurchaseReviewInput(true, 4f, "updated"))
        assertEquals(185, m.uiState.value.pointBalance)
        assertEquals(listOf(-30, 15), m.uiState.value.points.transactions.map { it.amount })
        assertEquals("updated", m.uiState.value.mockMyPage().reviews!!.single().review)
        m.saveReview(id, PurchaseReviewInput(false, 0f, ""))
        assertEquals(185, m.uiState.value.pointBalance)
    }
}
