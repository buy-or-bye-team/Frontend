package com.example.buyorbye.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WishInteractionStateTest {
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
        assertTrue(state.report("a"))
        assertFalse(state.report("a"))
        assertEquals(setOf("a"), state.reportedIds)
        state.restore("a")
        assertTrue(state.hiddenIds.isEmpty())
        assertEquals(setOf("a"), state.reportedIds)
    }

    @Test
    fun logoutClearsAllSessionInteractions() {
        val state = WishInteractionState()
        state.toggleLiked("a")
        state.hide("b")
        state.report("c")
        state.clear()
        assertTrue(state.likedIds.isEmpty())
        assertEquals(0, state.likeCount("a"))
        assertTrue(state.hiddenIds.isEmpty())
        assertTrue(state.reportedIds.isEmpty())
    }

    @Test
    fun likedAndHiddenAreMutuallyExclusiveForEachWish() {
        val state = WishInteractionState()
        state.hide("a")
        state.toggleLiked("a")
        assertEquals(setOf("a"), state.likedIds)
        assertTrue(state.hiddenIds.isEmpty())

        state.toggleLiked("b")
        state.hide("a")
        assertEquals(setOf("b"), state.likedIds)
        assertEquals(setOf("a"), state.hiddenIds)

        state.hide("b")
        assertTrue(state.likedIds.isEmpty())
        assertEquals(setOf("a", "b"), state.hiddenIds)
        state.toggleLiked("a")
        assertEquals(setOf("a"), state.likedIds)
        assertEquals(setOf("b"), state.hiddenIds)
        state.toggleLiked("a")
        assertTrue(state.likedIds.isEmpty())
        assertEquals(setOf("b"), state.hiddenIds)
        state.restore("b")
        assertTrue(state.likedIds.isEmpty())
        assertTrue(state.hiddenIds.isEmpty())
    }

    @Test
    fun undoDoesNotRestorePreviousInterestOrAffectReports() {
        val state = WishInteractionState()
        state.toggleLiked("a")
        state.report("a")
        state.hide("a")
        state.restore("a")
        assertTrue(state.likedIds.isEmpty())
        assertTrue(state.hiddenIds.isEmpty())
        assertEquals(setOf("a"), state.reportedIds)
    }
}
