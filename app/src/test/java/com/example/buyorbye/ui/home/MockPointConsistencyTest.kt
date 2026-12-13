package com.example.buyorbye.ui.home

import com.example.buyorbye.data.feed.*
import com.example.buyorbye.data.model.PointHistoryDto
import com.example.buyorbye.ui.points.MockPointState
import com.example.buyorbye.ui.my.MyPageMockData
import org.junit.Assert.*
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

class MockPointConsistencyTest {
    private val now = Instant.parse("2026-11-28T12:00:00Z")
    private val zone = ZoneId.of("Asia/Seoul")
    private val clock = Clock.fixed(now, zone)
    private fun request() = CreateWishRequest("me", FeedScope.Public, WishCategory.Other,
        "Test product", 100, "USD", "description", emptyList(), null)

    @Test fun openingBalanceHasNoInventedGrantOrHistory() {
        val points = MockPointState()
        assertEquals(200, points.balance)
        val ui = points.toUi(now, zone)
        assertEquals("200 P", ui.balance)
        assertEquals("+0P", ui.earnedThisMonth)
        assertEquals("0P", ui.spentThisMonth)
        assertTrue(ui.history.isEmpty())
    }

    @Test fun successfulPostDebitsOnceAndExistingActionsDoNotInventRewards() {
        val model = HomeFeedViewModel(MockFeedRepository(clock))
        val wish = model.onWishCreate(request())
        model.onVote(MockFeedRepository.AIRPODS_ID, VoteChoice.Buy)
        model.onCommentSubmit(MockFeedRepository.AIRPODS_ID, "hello")
        val points = model.uiState.value.points
        assertEquals(190, model.uiState.value.pointBalance)
        assertEquals(3, points.transactions.size)
        assertEquals(wish.id, points.transactions.first().historyId)
        assertEquals(-30, points.transactions.first().amount)
        assertEquals(10, points.transactions.last().amount)
        val ui = points.toUi(now, zone)
        assertEquals("190 P", ui.balance)
        assertEquals("-30P", ui.spentThisMonth)
        assertEquals("+20P", ui.earnedThisMonth)
        assertEquals(listOf("-30P", "+10P", "+10P"), ui.history.map { it.amount })
    }

    @Test fun failedOrUnsubmittedCreationHasNoTransaction() {
        val repository = object : FeedRepository by MockFeedRepository(clock) {
            override fun createWish(request: CreateWishRequest): Wish = error("rejected")
        }
        val model = HomeFeedViewModel(repository)
        assertTrue(model.uiState.value.points.transactions.isEmpty())
        try { model.onWishCreate(request()); fail("creation must fail") }
        catch (expected: IllegalStateException) { assertEquals("rejected", expected.message) }
        assertEquals(200, model.uiState.value.pointBalance)
        assertTrue(model.uiState.value.points.transactions.isEmpty())
    }

    @Test fun monthlyTotalsUseTransactionTimeInDisplayZoneAndKeepAllHistory() {
        val points = MockPointState(listOf(
            PointHistoryDto("nov", -30, "old", Instant.parse("2026-11-30T14:59:59Z").toEpochMilli()),
            PointHistoryDto("dec", -30, "new", Instant.parse("2026-11-30T15:00:00Z").toEpochMilli()),
            PointHistoryDto("earned", 7, "test aggregation input", Instant.parse("2026-12-01T00:00:00Z").toEpochMilli())))
        val ui = points.toUi(Instant.parse("2026-12-01T01:00:00Z"), zone)
        assertEquals("147 P", ui.balance)
        assertEquals("+7P", ui.earnedThisMonth)
        assertEquals("-30P", ui.spentThisMonth)
        assertEquals(listOf("earned", "dec", "nov"), ui.history.map { it.historyId })
    }

    @Test fun personalFixturesResolveToReadableWishesAndRevokeNormally() {
        val model = HomeFeedViewModel(MockFeedRepository(clock))
        val state = model.uiState.value
        (MyPageMockData.sample.votes.map { it.feedWishId } +
            MyPageMockData.sample.wishes.map { it.feedWishId }).forEach { id ->
            assertTrue(state.canRead(state.allWishes.single { it.id == id }))
        }
        val vacuum = state.allWishes.single { it.id == MockFeedRepository.ROBOT_VACUUM_ID }
        model.updateFollowing(state.followingIds - "joon")
        assertFalse(model.uiState.value.canRead(vacuum))
        assertNotNull(state.allWishes.single { it.id == MockFeedRepository.WIRELESS_HEADPHONES_ID })
        assertFalse(state.canRead(state.allWishes.single { it.id == MockFeedRepository.WIRELESS_HEADPHONES_ID }))
    }
}
