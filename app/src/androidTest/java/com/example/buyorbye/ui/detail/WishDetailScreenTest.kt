package com.example.buyorbye.ui.detail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso
import com.example.buyorbye.data.feed.MockCommentRepository
import com.example.buyorbye.data.feed.MockFeedRepository
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class WishDetailScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val clock = Clock.fixed(
        Instant.parse("2026-11-07T00:00:00Z"),
        ZoneOffset.UTC,
    )

    @Test
    fun multiplePhotosSwipeAndResetWhenWishOrImageListChanges() {
        var wish by mutableStateOf(MockFeedRepository(clock).getWishes().first()
            .copy(photoUriStrings = listOf("content://first", "content://second")))
        composeRule.setContent {
            WishDetailScreen(WishDetailUiState(wish, emptyList(), clock.instant()),
                commentDraft = "", onCommentDraftChange = {}, onSubmitComment = { false },
                onBack = {}, onVote = {}, onWishAuthorClick = null)
        }
        composeRule.onNodeWithTag("detail_image_page").assert(androidx.compose.ui.test.hasContentDescription("Image 1 of 2"))
        composeRule.onNodeWithTag("detail_image_dot_0").assertIsSelected()
        composeRule.onNodeWithTag("detail_image_dot_1").assertIsNotSelected()
        composeRule.onNodeWithTag("detail_image_dot_2").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_image_pager").performTouchInput { swipeLeft() }
        composeRule.onNodeWithTag("detail_image_page").assert(androidx.compose.ui.test.hasContentDescription("Image 2 of 2"))
        composeRule.onNodeWithTag("detail_image_dot_1").assertIsSelected()
        composeRule.runOnIdle { wish = wish.copy(id = "next", photoUriStrings = List(5) { "content://$it" }) }
        composeRule.onNodeWithTag("detail_image_page").assert(androidx.compose.ui.test.hasContentDescription("Image 1 of 5"))
        (0..4).forEach { composeRule.onNodeWithTag("detail_image_dot_$it").assertExists() }
        composeRule.onNodeWithTag("detail_image_dot_5").assertDoesNotExist()
        (3..4).forEach { count ->
            composeRule.runOnIdle { wish = wish.copy(photoUriStrings = List(count) { "content://$it" }) }
            (0 until count).forEach { composeRule.onNodeWithTag("detail_image_dot_$it").assertExists() }
            composeRule.onNodeWithTag("detail_image_dot_$count").assertDoesNotExist()
            composeRule.onNodeWithTag("detail_image_dot_0").assertIsSelected()
        }
        composeRule.runOnIdle { wish = wish.copy(photoUriStrings = listOf("content://single")) }
        composeRule.onNodeWithTag("detail_image_page").assertDoesNotExist()
        composeRule.runOnIdle { wish = wish.copy(photoUriStrings = emptyList()) }
        composeRule.onNodeWithTag("detail_image_page").assertDoesNotExist()
    }

    @Test
    fun selectedWishSharedCountsSummaryAndInitialCommentsAreDisplayed() {
        val feedRepository = MockFeedRepository(clock)
        val commentRepository = MockCommentRepository()
        val airPods = feedRepository.getWishes()
            .first { it.id == MockFeedRepository.AIRPODS_ID }

        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                WishDetailScreen(
                    uiState = WishDetailUiState(
                        wish = airPods,
                        visibleComments = commentRepository.getVisibleComments(airPods.id),
                        referenceTime = feedRepository.referenceTime,
                    ),
                    commentDraft = "",
                    onCommentDraftChange = {},
                    onSubmitComment = { false },
                    onBack = {},
                    onVote = {},
                 onWishAuthorClick = null)
            }
        }

        composeRule.onNodeWithText("Wish details").assertIsDisplayed()
        composeRule.onNodeWithText("AirPods Pro (2nd gen)").assertIsDisplayed()
        composeRule.onNodeWithText("$249").assertIsDisplayed()
        composeRule.onNodeWithText("@mina").assertIsDisplayed()
        composeRule.onNodeWithText("Electronics").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_category").assertIsDisplayed()
        composeRule.onNodeWithText("62 votes").assertIsDisplayed()
        composeRule.onNodeWithText("38 votes").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_comment_count", useUnmergedTree = true)
            .assertTextEquals("2 comments")
        composeRule.onNodeWithTag("detail_meta_separator", useUnmergedTree = true)
            .assertTextEquals("·")
        composeRule.onNodeWithTag("detail_total_votes", useUnmergedTree = true)
            .assertTextEquals("100 votes")

        composeRule.onNodeWithTag("detail_comment_summary")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("AI summary is available in Firebase mode.").assertIsDisplayed()
        composeRule.onNodeWithText("Comments (2)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("@jisoo").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("You will use them daily, so go for it.")
            .assertIsDisplayed()
        composeRule.onNodeWithText("@theo").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Do you already have a similar pair?")
            .assertIsDisplayed()
        composeRule.onNodeWithTag("detail_send_comment")
            .assertIsDisplayed()
            .assertIsNotEnabled()
        composeRule.onNodeWithTag("comment_menu_airpods-jisoo").assertDoesNotExist()

        val deadlineText = composeRule.onNodeWithTag("detail_deadline")
            .performScrollTo()
            .fetchSemanticsNode()
            .config[SemanticsProperties.Text]
            .single()
        val boldRange = deadlineText.spanStyles.first { range ->
            range.item.fontWeight == FontWeight.Bold
        }
        val regularRange = deadlineText.spanStyles.first { range ->
            range.item.fontWeight == FontWeight.Normal
        }
        assertTrue(deadlineText.text.contains("·"))
        assertTrue(
            boldRange.start == 0 && boldRange.end == regularRange.start,
        )
        assertTrue(
            regularRange.end == deadlineText.length,
        )
    }

    @Test
    fun voteAndImeCommentSubmissionUpdateDetailAndBlankSubmissionIsNoOp() {
        val feedRepository = MockFeedRepository(clock)
        val commentRepository = MockCommentRepository()
        var state by mutableStateOf(detailState(feedRepository, commentRepository))
        var submittedComments = 0

        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                WishDetailRoute(
                    uiState = state,
                    onBack = {},
                    onVote = { choice ->
                        val wishes = feedRepository.vote(state.wish.id, choice)
                        state = state.copy(wish = wishes.first { it.id == state.wish.id })
                    },
                    onSubmitComment = submit@ { draft ->
                        val comment = commentRepository.addComment(state.wish.id, "me", draft)
                            ?: return@submit false
                        val wishes = feedRepository.incrementCommentCount(state.wish.id)
                        state = state.copy(
                            wish = wishes.first { it.id == state.wish.id },
                            visibleComments = commentRepository.getVisibleComments(state.wish.id),
                        )
                        submittedComments++
                        comment.content.isNotBlank()
                    },
                 onWishAuthorClick = null)
            }
        }

        composeRule.onNodeWithTag("detail_vote_bye").performClick().assertIsSelected()
        composeRule.onNodeWithText("39 votes").assertIsDisplayed()
        composeRule.onNodeWithText("Buy 61%").assertIsDisplayed()
        composeRule.onNodeWithText("Bye 39%").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_voted", useUnmergedTree = true)
            .performScrollTo().assertTextEquals("✓ Voted: Bye")
        composeRule.onNodeWithTag("detail_body").performScrollToIndex(2)
        composeRule.onNodeWithTag("detail_total_votes", useUnmergedTree = true)
            .assertTextEquals("101 votes")
        composeRule.onNodeWithTag("detail_vote_bye").performScrollTo().assertTextEquals("✓ Bye (your vote)")
        composeRule.onNodeWithTag("detail_vote_buy").assertIsEnabled()
        composeRule.onNodeWithTag("detail_vote_bye").performClick()
        composeRule.runOnIdle { assertEquals(101, state.wish.buyVotes + state.wish.byeVotes) }
        composeRule.onNodeWithTag("detail_vote_buy").performClick().assertIsSelected()
        composeRule.onNodeWithTag("detail_vote_buy").assertTextEquals("✓ Buy (your vote)")
        composeRule.onNodeWithTag("detail_vote_bye").assertIsEnabled()
        composeRule.onNodeWithTag("detail_voted", useUnmergedTree = true)
            .performScrollTo().assertTextEquals("✓ Voted: Buy")

        composeRule.onNodeWithTag("detail_comment_input").performTextInput("   ")
        composeRule.onNodeWithTag("detail_send_comment").assertIsNotEnabled()
        composeRule.onNodeWithTag("detail_comment_input").performImeAction()
        composeRule.runOnIdle { assertEquals(0, submittedComments) }
        composeRule.onAllNodesWithText("@me").fetchSemanticsNodes().also {
            assertEquals(0, it.size)
        }

        composeRule.onNodeWithTag("detail_comment_input")
            .performTextInput("  Great choice.  ")
        composeRule.onNodeWithTag("detail_send_comment").assertIsEnabled().performClick()

        composeRule.onNodeWithText("Comments (3)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("detail_body").performScrollToIndex(2)
        composeRule.onNodeWithTag("detail_comment_count", useUnmergedTree = true)
            .assertTextEquals("3 comments")
        composeRule.onNodeWithText("@me").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Great choice.").assertIsDisplayed()
        composeRule.onNodeWithText("Write a comment").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(1, submittedComments) }

        composeRule.onNodeWithTag("detail_comment_input").performTextInput("IME comment")
        composeRule.onNodeWithTag("detail_comment_input").performImeAction()
        composeRule.onNodeWithText("Comments (4)").performScrollTo().assertIsDisplayed()
        composeRule.runOnIdle {
            assertEquals(2, submittedComments)
            assertEquals(4, state.visibleComments.size)
            assertEquals(4, state.wish.commentCount)
            assertEquals("IME comment", state.visibleComments.last().content)
        }
    }

    @Test
    fun ownedCommentUsesComposerEditingAndImmediateDeleteWithUndo() {
        val feedRepository = MockFeedRepository(clock)
        val commentRepository = MockCommentRepository()
        val owned = commentRepository.addComment(
            MockFeedRepository.AIRPODS_ID,
            "me",
            "Original comment",
        )!!
        feedRepository.incrementCommentCount(MockFeedRepository.AIRPODS_ID)
        var state by mutableStateOf(detailState(feedRepository, commentRepository))

        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                WishDetailRoute(
                    uiState = state,
                    onBack = {},
                    onVote = {},
                    onSubmitComment = { false },
                    onEditComment = { commentId, content ->
                        val updated = commentRepository.updateOwnedComment(
                            state.wish.id,
                            commentId,
                            content,
                        ) ?: return@WishDetailRoute false
                        state = state.copy(
                            visibleComments = commentRepository.getVisibleComments(updated.wishId),
                        )
                        true
                    },
                    onDeleteComment = { commentId ->
                        val deleted = commentRepository.deleteOwnedComment(
                            state.wish.id,
                            commentId,
                        ) ?: return@WishDetailRoute null
                        val wishes = feedRepository.decrementCommentCount(state.wish.id)
                        state = state.copy(
                            wish = wishes.first { it.id == state.wish.id },
                            visibleComments = commentRepository.getVisibleComments(state.wish.id),
                        )
                        deleted
                    },
                    onUndoDeleteComment = { deleted ->
                        if (!commentRepository.restoreDeletedComment(deleted)) {
                            return@WishDetailRoute false
                        }
                        val wishes = feedRepository.incrementCommentCount(state.wish.id)
                        state = state.copy(
                            wish = wishes.first { it.id == state.wish.id },
                            visibleComments = commentRepository.getVisibleComments(state.wish.id),
                        )
                        true
                    },
                 onWishAuthorClick = null)
            }
        }

        composeRule.onNodeWithTag("comment_menu_airpods-jisoo").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_comment_input").performTextInput("Unsent draft")
        composeRule.onNodeWithTag("detail_comment_input").assertTextEquals("Unsent draft")
        Espresso.closeSoftKeyboard()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail_comment_input").assertTextEquals("Unsent draft")
        val menuTag = "comment_menu_${owned.id}"
        composeRule.onNodeWithTag(menuTag).performScrollTo()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(menuTag).assertIsDisplayed().assert(hasClickAction())
        composeRule.onNodeWithTag(menuTag).performClick()
        composeRule.onNodeWithTag("comment_menu_popup_${owned.id}")
            .assertIsDisplayed()
            .assertWidthIsEqualTo(108.dp)
        composeRule.onNodeWithTag("comment_edit_${owned.id}")
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("comment_delete_${owned.id}")
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("comment_menu_divider_${owned.id}").assertIsDisplayed()
        composeRule.onNodeWithTag("comment_edit_${owned.id}").performClick()
        composeRule.onNodeWithTag("edit_comment_dialog").assertDoesNotExist()
        composeRule.onNodeWithTag("comment_editing_status").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_comment_input")
            .assertTextEquals("Original comment")
            .assertIsFocused()
        composeRule.onNodeWithTag("detail_comment_input").performTextReplacement("Canceled edit")
        composeRule.onNodeWithTag("edit_comment_cancel").performClick()
        composeRule.onNodeWithTag("comment_editing_status").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_comment_input")
            .assertTextEquals("Unsent draft")
            .assertIsNotFocused()
        composeRule.onNodeWithText("Original comment").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("comment_menu_${owned.id}").performScrollTo().performClick()
        composeRule.onNodeWithTag("comment_edit_${owned.id}").performClick()
        composeRule.onNodeWithTag("detail_send_comment").assertIsNotEnabled()
        composeRule.onNodeWithTag("detail_comment_input").performImeAction()
        composeRule.onNodeWithTag("comment_editing_status").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_comment_input")
            .performTextReplacement("  Original comment  ")
        composeRule.onNodeWithTag("detail_send_comment").assertIsNotEnabled()
        composeRule.onNodeWithTag("detail_comment_input").performTextClearance()
        composeRule.onNodeWithTag("detail_send_comment").assertIsNotEnabled()
        composeRule.onNodeWithTag("detail_comment_input").performTextInput("Edited comment")
        composeRule.onNodeWithTag("detail_send_comment").assertIsEnabled().performClick()
        composeRule.onNodeWithText("Edited comment").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Comments (3)").assertIsDisplayed()
        composeRule.onNodeWithTag("comment_editing_status").assertDoesNotExist()
        assertEquals(
            "",
            composeRule.onNodeWithTag("detail_comment_input")
                .fetchSemanticsNode()
                .config[SemanticsProperties.EditableText]
                .text,
        )

        composeRule.onNodeWithTag("comment_menu_${owned.id}").performScrollTo().performClick()
        composeRule.onNodeWithTag("comment_delete_${owned.id}").performClick()
        composeRule.onNodeWithTag("delete_comment_dialog").assertDoesNotExist()
        composeRule.onNodeWithText("Comments (2)").assertIsDisplayed()
        composeRule.onAllNodesWithText("Edited comment").fetchSemanticsNodes().also {
            assertEquals(0, it.size)
        }
        composeRule.onNodeWithText("Comment deleted.").assertIsDisplayed()
        composeRule.onNodeWithText("Undo").performClick()
        composeRule.onNodeWithText("Comments (3)").assertIsDisplayed()
        composeRule.onNodeWithText("Edited comment").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("comment_menu_${owned.id}").assertIsDisplayed()
    }

    @Test
    fun editingStateDoesNotLeakWhenWishChanges() {
        val feedRepository = MockFeedRepository(clock)
        val commentRepository = MockCommentRepository()
        val owned = commentRepository.addComment(
            MockFeedRepository.AIRPODS_ID,
            "me",
            "AirPods draft",
        )!!
        var state by mutableStateOf(detailState(feedRepository, commentRepository))

        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                WishDetailRoute(
                    uiState = state,
                    onBack = {},
                    onVote = {},
                    onSubmitComment = { false },
                 onWishAuthorClick = null)
            }
        }

        composeRule.onNodeWithTag("comment_menu_${owned.id}").performScrollTo().performClick()
        composeRule.onNodeWithTag("comment_edit_${owned.id}").performClick()
        composeRule.onNodeWithTag("comment_editing_status").assertIsDisplayed()

        composeRule.runOnIdle {
            val keyboard = feedRepository.getWishes()
                .first { it.id == MockFeedRepository.MECHANICAL_KEYBOARD_ID }
            state = WishDetailUiState(
                wish = keyboard,
                visibleComments = commentRepository.getVisibleComments(keyboard.id),
                referenceTime = feedRepository.referenceTime,
            )
        }
        composeRule.onNodeWithTag("comment_editing_status").assertDoesNotExist()
        assertEquals(
            "",
            composeRule.onNodeWithTag("detail_comment_input")
                .fetchSemanticsNode()
                .config[SemanticsProperties.EditableText]
                .text,
        )
    }

    private fun detailState(
        feedRepository: MockFeedRepository,
        commentRepository: MockCommentRepository,
    ): WishDetailUiState {
        val airPods = feedRepository.getWishes()
            .first { it.id == MockFeedRepository.AIRPODS_ID }
        return WishDetailUiState(
            wish = airPods,
            visibleComments = commentRepository.getVisibleComments(airPods.id),
            referenceTime = feedRepository.referenceTime,
        )
    }
}
