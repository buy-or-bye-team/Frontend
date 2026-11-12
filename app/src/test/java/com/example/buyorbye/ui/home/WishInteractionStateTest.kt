package com.example.buyorbye.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WishInteractionStateTest {
    @Test
    fun interestedIsIndependentPerWishAndToggles() {
        val state = WishInteractionState()
        state.toggleInterested("a")
        state.toggleInterested("b")
        assertEquals(setOf("a", "b"), state.interestedIds)
        state.toggleInterested("a")
        assertEquals(setOf("b"), state.interestedIds)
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
        state.toggleInterested("a")
        state.hide("b")
        state.report("c")
        state.clear()
        assertTrue(state.interestedIds.isEmpty())
        assertTrue(state.hiddenIds.isEmpty())
        assertTrue(state.reportedIds.isEmpty())
    }

    @Test
    fun interestedAndHiddenAreMutuallyExclusiveForEachWish() {
        val state = WishInteractionState()
        state.hide("a")
        state.toggleInterested("a")
        assertEquals(setOf("a"), state.interestedIds)
        assertTrue(state.hiddenIds.isEmpty())

        state.toggleInterested("b")
        state.hide("a")
        assertEquals(setOf("b"), state.interestedIds)
        assertEquals(setOf("a"), state.hiddenIds)

        state.hide("b")
        assertTrue(state.interestedIds.isEmpty())
        assertEquals(setOf("a", "b"), state.hiddenIds)
        state.toggleInterested("a")
        assertEquals(setOf("a"), state.interestedIds)
        assertEquals(setOf("b"), state.hiddenIds)
        state.toggleInterested("a")
        assertTrue(state.interestedIds.isEmpty())
        assertEquals(setOf("b"), state.hiddenIds)
        state.restore("b")
        assertTrue(state.interestedIds.isEmpty())
        assertTrue(state.hiddenIds.isEmpty())
    }

    @Test
    fun undoDoesNotRestorePreviousInterestOrAffectReports() {
        val state = WishInteractionState()
        state.toggleInterested("a")
        state.report("a")
        state.hide("a")
        state.restore("a")
        assertTrue(state.interestedIds.isEmpty())
        assertTrue(state.hiddenIds.isEmpty())
        assertEquals(setOf("a"), state.reportedIds)
    }
}
