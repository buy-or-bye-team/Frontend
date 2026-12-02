package com.example.buyorbye.ui.components

import com.example.buyorbye.ui.comment.*
import com.example.buyorbye.ui.follow.*
import com.example.buyorbye.ui.like.*
import com.example.buyorbye.ui.vote.*
import org.junit.Assert.*
import org.junit.Test

class OperationFeedbackTest {
    @Test fun voteSuccessRewardsAndRepeatedChoicesAreSilentWithoutChangingState() {
        for (message in listOf("Vote saved · +10P. Checking points...", "Vote saved · +10P.",
            "Vote saved · no additional points.", "Vote saved. No additional points.")) {
            val state = FirebaseVoteWishState(phase = FirebaseVotePhase.Success, message = message,
                earnedPoints = 10, awaitingRead = true, completedSequence = 2)
            assertNull(state.visibleFeedback())
            assertEquals(message, state.message)
            assertEquals(10, state.earnedPoints)
            assertTrue(state.awaitingRead)
            assertEquals(2, state.completedSequence)
        }
    }
    @Test fun voteFailuresAndUncertainResultsRemainVisible() {
        for (phase in listOf(FirebaseVotePhase.ConfirmedFailure, FirebaseVotePhase.OutcomeUnknown))
            assertEquals("Check the current result", FirebaseVoteWishState(phase = phase,
                message = "Check the current result").visibleFeedback())
        assertEquals("Submitting vote...", FirebaseVoteWishState(phase = FirebaseVotePhase.Submitting,
            message = "Submitting vote...").visibleFeedback())
    }
    @Test fun voteRefreshFailureIsKeptWithoutSuccessPrefix() {
        assertEquals("Points balance could not be refreshed.", FirebaseVoteWishState(
            phase = FirebaseVotePhase.Success, message = "Vote saved. Points balance could not be refreshed.").visibleFeedback())
    }
    @Test fun commentAcknowledgementIsSilentWithoutChangingPendingGuards() {
        val state = FirebaseCommentUiState(phase = FirebaseCommentPhase.Success, message = "Comment updated. Waiting for server update.")
        assertNull(state.visibleFeedback())
        assertEquals("Comment updated. Waiting for server update.", state.message)
        assertNull(state.copy(phase = FirebaseCommentPhase.Submitting).visibleFeedback())
    }
    @Test fun commentRestrictionFailureAndUnknownRemainVisible() {
        for (phase in listOf(FirebaseCommentPhase.ConfirmedFailure, FirebaseCommentPhase.OutcomeUnknown))
            assertEquals("Do not repeat this request", FirebaseCommentUiState(phase = phase, message = "Do not repeat this request").visibleFeedback())
    }
    @Test fun followAndLikeOnlyExposeRealFailureOrUnknown() {
        for (phase in FirebaseFollowPhase.entries) {
            val state = FirebaseFollowTargetState(phase = phase, message = "feedback", awaitingRead = true)
            assertEquals(if (phase in setOf(FirebaseFollowPhase.ConfirmedFailure, FirebaseFollowPhase.OutcomeUnknown)) "feedback" else null, state.visibleFeedback())
            assertTrue(state.awaitingRead)
        }
        for (phase in FirebaseLikePhase.entries) {
            val state = FirebaseLikeWishState(phase = phase, message = "feedback", awaitingRead = true)
            assertEquals(if (phase in setOf(FirebaseLikePhase.ConfirmedFailure, FirebaseLikePhase.OutcomeUnknown)) "feedback" else null, state.visibleFeedback())
            assertTrue(state.awaitingRead)
        }
    }
}
