package com.example.buyorbye.ui.navigation

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.example.buyorbye.data.feed.*
import com.example.buyorbye.data.review.PurchaseReviewInput
import org.junit.Assert.*
import org.junit.Test

class MockSessionOwnerTest {
    private fun owner(store: ViewModelStore) = ViewModelProvider(store,
        ViewModelProvider.NewInstanceFactory())[MockSessionViewModel::class.java]

    @Test fun retainedStoreKeepsEveryBusinessRecordAndUndoWithoutDuplicateReward() {
        val store = ViewModelStore(); val first = owner(store); val session = first.session; val m = session.home
        val id = MockFeedRepository.AIRPODS_ID
        m.onVote(id, VoteChoice.Buy); m.onCommentSubmit(id, "owned")
        m.onVote(MockFeedRepository.MECHANICAL_KEYBOARD_ID, VoteChoice.Bye)
        session.follow.toggle("joon"); m.updateFollowing(session.follow.followingIds)
        session.interactions.toggleLiked(id); session.interactions.hide(MockFeedRepository.MECHANICAL_KEYBOARD_ID)
        val own = m.onWishCreate(CreateWishRequest("me", FeedScope.Public, WishCategory.Other,
            "Retained photo Wish", 100, "USD", "", listOf("content://one", "content://two"), null))
        m.saveReview(own.id, PurchaseReviewInput(false, 0f, ""))
        val c = m.uiState.value.visibleCommentsByWishId[id]!!.last()
        val undo = m.onCommentDelete(id, c.id)!!
        val snapshot = m.uiState.value
        val restored = owner(store)
        assertSame(first, restored); assertSame(session, restored.session); assertSame(m, restored.session.home)
        assertEquals(snapshot, restored.session.home.uiState.value)
        assertFalse(restored.session.follow.isFollowing("joon"))
        assertTrue(id in restored.session.interactions.likedIds)
        assertTrue(MockFeedRepository.MECHANICAL_KEYBOARD_ID in restored.session.interactions.hiddenIds)
        assertEquals(215, snapshot.pointBalance)
        assertEquals(5, snapshot.points.transactions.size)
        assertEquals(listOf("content://one", "content://two"), snapshot.allWishes.single { it.id == own.id }.photoUriStrings)
        assertEquals(PurchaseStatus.NotBought, snapshot.allWishes.single { it.id == own.id }.purchaseStatus)
        assertTrue(m.onCommentUndoDelete(undo)); m.onCommentSubmit(id, "again")
        assertEquals(215, m.uiState.value.pointBalance)
        store.clear(); assertTrue(m.uiState.value.allWishes.isEmpty())
    }

    @Test fun logoutStartsIndependentSessionAndRejectsOldUndoAndCallbacks() {
        val store = ViewModelStore(); val vm = owner(store); val old = vm.session
        val id = MockFeedRepository.AIRPODS_ID
        old.home.onCommentSubmit(id, "old")
        val undo = old.home.onCommentDelete(id, old.home.uiState.value.visibleCommentsByWishId[id]!!.last().id)!!
        old.follow.toggle("joon"); old.interactions.toggleLiked(id)
        vm.logout(); val next = vm.session
        assertNotSame(old, next); assertEquals(200, next.home.uiState.value.pointBalance)
        assertTrue(next.home.uiState.value.points.transactions.isEmpty())
        assertTrue(next.follow.isFollowing("joon")); assertTrue(next.interactions.likedIds.isEmpty())
        assertFalse(old.home.onCommentSubmit(id, "late")); assertFalse(next.home.onCommentUndoDelete(undo))
        assertTrue(next.home.onCommentSubmit(id, "new session")); assertEquals(210, next.home.uiState.value.pointBalance)
        store.clear()
    }
}
