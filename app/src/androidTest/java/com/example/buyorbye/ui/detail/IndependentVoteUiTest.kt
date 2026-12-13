package com.example.buyorbye.ui.detail

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.runtime.*
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.unit.sp
import com.example.buyorbye.data.feed.MockFeedRepository
import com.example.buyorbye.data.feed.read.*
import com.example.buyorbye.ui.comment.FirebaseCommentUiState
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import com.example.buyorbye.ui.vote.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class IndependentVoteUiTest {
    @get:Rule val rule = createComposeRule()
    @Test fun successfulVoteCopyIsHiddenButActualFailureRemains() {
        val wish = MockFeedRepository().getWishes().first()
        var vote by mutableStateOf(FirebaseVoteWishState(phase = FirebaseVotePhase.Success, message = "Vote saved · +10P."))
        rule.setContent { BuyOrByeTheme {
            FirebaseWishDetailContent(WishReadItem(wish, WishReadMetadata(null, 0, false, wish.purchaseStatus, null, null, null, null)),
                CommentReadState.Content(emptyList(), 0), {}, {}, {}, voteState = vote, onWishAuthorClick = null)
        } }
        rule.onNodeWithTag("firebase_detail_body").performScrollToNode(hasTestTag("detail_vote_buy"))
        rule.onNodeWithTag("detail_vote_buy").assertIsDisplayed()
        rule.onNodeWithTag("firebase_vote_status").assertDoesNotExist()
        rule.runOnIdle { vote = vote.copy(message = "Vote saved · no additional points.") }
        rule.onNodeWithTag("firebase_vote_status").assertDoesNotExist()
        rule.runOnIdle { vote = vote.copy(phase = FirebaseVotePhase.ConfirmedFailure, message = "Permission denied") }
        rule.onNodeWithTag("firebase_detail_body").performScrollToNode(hasTestTag("firebase_vote_status"))
        rule.onNodeWithText("Permission denied").assertIsDisplayed()
    }
    @Test fun descriptionUsesReadableBodyScaleWithoutChangingData() {
        val description = "A genuine product description"
        val wish = MockFeedRepository().getWishes().first().copy(description = description)
        rule.setContent { BuyOrByeTheme {
            FirebaseWishDetailContent(WishReadItem(wish, WishReadMetadata(null, 0, false, wish.purchaseStatus, null, null, null, null)),
                CommentReadState.Content(emptyList(), 0), {}, {}, {}, onWishAuthorClick = null)
        } }
        rule.onNodeWithTag("firebase_detail_body").performScrollToNode(hasText(description))
        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(description).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals(14.sp, layouts.single().layoutInput.style.fontSize)
        assertEquals(20.sp, layouts.single().layoutInput.style.lineHeight)
        assertEquals(description, wish.description)
    }
    @Test fun firebaseVoteSendsNoCommentAndLeavesOrdinaryDraftUntouched() {
        val wish = MockFeedRepository().getWishes().first()
        val submissions = mutableListOf<com.example.buyorbye.data.feed.VoteChoice>(); var commentSends = 0
        rule.setContent { BuyOrByeTheme {
            FirebaseWishDetailContent(
                WishReadItem(wish, WishReadMetadata(null, 0, false, wish.purchaseStatus, null, null, null, null)),
                CommentReadState.Content(emptyList(), 0), onBack = {}, onLogout = {}, onRetryComments = {},
                voteEnabled = true, onVote = { choice -> submissions += choice },
                commentState = FirebaseCommentUiState(draft = "Only Send submits this"),
                commentEnabled = true, onCommentSubmit = { commentSends++; true }, onWishAuthorClick = null)
        } }
        rule.onNodeWithTag("firebase_vote_comment").assertDoesNotExist()
        rule.onNodeWithText("Tap Buy or Bye to submit both in one transaction.").assertDoesNotExist()
        rule.onNodeWithTag("detail_vote_buy").performScrollTo().performClick()
        rule.onNodeWithTag("detail_comment_input").assertTextContains("Only Send submits this")
        rule.runOnIdle { assertEquals(listOf(com.example.buyorbye.data.feed.VoteChoice.Buy), submissions); assertEquals(0, commentSends) }
        rule.onNodeWithTag("detail_send_comment").performClick()
        rule.runOnIdle { assertEquals(1, commentSends) }
    }
}
