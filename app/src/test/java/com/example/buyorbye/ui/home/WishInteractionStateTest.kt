package com.example.buyorbye.ui.home

import com.example.buyorbye.data.feed.MockFeedRepository
import com.example.buyorbye.ui.my.mockHiddenEntries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WishInteractionStateTest {
    private fun wish(id: String) = MockFeedRepository().getWishes().first().copy(id = id, authorUserId = "author")
    @Test
    fun likedCountIsIndependentPerWishAndTogglesWithoutGoingNegative() {
        val state = WishInteractionState()
        assertEquals(0, state.likeCount("a"))
        assertEquals(0, state.likeCount("b"))
        state.toggleLiked("a")
        assertEquals(1, state.likeCount("a"))
        assertEquals(0, state.likeCount("b"))
        state.toggleLiked("b")
        assertEquals(setOf("a", "b"), state.likedIds)
        state.toggleLiked("a")
        assertEquals(setOf("b"), state.likedIds)
        assertEquals(0, state.likeCount("a"))
        assertEquals(1, state.likeCount("b"))
        repeat(4) { state.toggleLiked("a") }
        assertEquals(0, state.likeCount("a"))
        assertEquals(1, state.likeCount("b"))
    }

    @Test
    fun hidingRestoringAndDuplicateReportingKeepStableIds() {
        val state = WishInteractionState()
        state.hide("a")
        state.hide("a")
        assertEquals(setOf("a"), state.hiddenIds)
        assertTrue(state.report(wish("a"), "Spam").isSuccess)
        assertFalse(state.report(wish("a"), "Spam").isSuccess)
        assertEquals(setOf("a"), state.reportedIds)
        state.restore("a")
        assertTrue(state.hiddenIds.isEmpty())
        assertEquals(setOf("a"), state.reportedIds)
    }

    @Test
    fun hiddenFollowersWishKeepsItsRestoreIdWhileAccessChanges() {
        val wishes = MockFeedRepository().getWishes()
        val privateWish = wishes.single { it.id == MockFeedRepository.ROBOT_VACUUM_ID }
        val publicWish = wishes.single { it.id == MockFeedRepository.AIRPODS_ID }
        val following = HomeFeedUiState(allWishes = wishes, followingIds = setOf(requireNotNull(privateWish.authorUserId)))
        val unfollowed = following.copy(followingIds = emptySet())
        val actions = WishInteractionState()
        actions.hide(privateWish.id)
        actions.hide(publicWish.id)

        assertEquals(privateWish, following.mockHiddenEntries(actions.hiddenIds)
            .single { it.record.wishId == privateWish.id }.visibleWish)
        val entries = unfollowed.mockHiddenEntries(actions.hiddenIds).associateBy { it.record.wishId }
        assertEquals(setOf(privateWish.id, publicWish.id), entries.keys)
        val restricted = entries.getValue(privateWish.id)
        assertNull(restricted.visibleWish)
        assertEquals(publicWish, entries.getValue(publicWish.id).visibleWish)
        assertEquals(privateWish, following.mockHiddenEntries(actions.hiddenIds)
            .single { it.record == restricted.record }.visibleWish)

        actions.restore(restricted.record.wishId)
        assertEquals(listOf(publicWish), unfollowed.mockHiddenEntries(actions.hiddenIds).map { it.visibleWish })
        assertFalse(unfollowed.canRead(privateWish))
    }

    @Test
    fun logoutClearsAllSessionInteractions() {
        val state = WishInteractionState()
        state.toggleLiked("a")
        state.hide("b")
        state.report(wish("c"), "Spam").isSuccess
        state.clear()
        assertTrue(state.likedIds.isEmpty())
        assertEquals(0, state.likeCount("a"))
        assertTrue(state.hiddenIds.isEmpty())
        assertTrue(state.reportedIds.isEmpty())
    }

    @Test
    fun likeAndHideRemainIndependentInEitherOrder() {
        val state = WishInteractionState()
        state.hide("a")
        state.toggleLiked("a")
        state.toggleLiked("b")
        state.hide("b")
        assertEquals(setOf("a","b"), state.likedIds)
        assertEquals(setOf("a","b"), state.hiddenIds)
        state.restore("b")
        state.toggleLiked("a")
        assertEquals(setOf("b"), state.likedIds)
        assertEquals(setOf("a"), state.hiddenIds)
    }

    @Test
    fun restorePreservesLikeAndReport() {
        val state = WishInteractionState()
        state.toggleLiked("a")
        state.report(wish("a"), "Spam").isSuccess
        state.hide("a")
        state.restore("a")
        assertEquals(setOf("a"), state.likedIds)
        assertTrue(state.hiddenIds.isEmpty())
        assertEquals(setOf("a"), state.reportedIds)
    }
}
