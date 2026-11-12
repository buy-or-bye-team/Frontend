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
}
