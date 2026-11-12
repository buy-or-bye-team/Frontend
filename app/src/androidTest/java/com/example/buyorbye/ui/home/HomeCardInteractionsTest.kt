package com.example.buyorbye.ui.home

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.espresso.Espresso.pressBack
import com.example.buyorbye.data.feed.MockFeedRepository
import com.example.buyorbye.ui.follow.FollowState
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import com.example.buyorbye.ui.theme.DangerText
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class HomeCardInteractionsTest {
    @get:Rule val rule = createComposeRule()
    private val id = MockFeedRepository.AIRPODS_ID
    private val clock = Clock.fixed(Instant.parse("2026-11-07T00:00:00Z"), ZoneOffset.UTC)

    @Test
    fun interestedToggleAndHideRestoreUseSharedWishIdWithoutOpeningDetail() {
        val interactions = WishInteractionState()
        val follow = FollowState(emptySet())
        var detailClicks = 0
        val viewModel = HomeFeedViewModel(MockFeedRepository(clock))
        rule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                HomeFeedRoute({}, { detailClicks++ }, viewModel = viewModel,
                    followState = follow, wishInteractions = interactions)
            }
        }
        rule.onNodeWithTag("wish_menu_$id").performClick()
        rule.onNodeWithTag("wish_interested_$id").performClick()
        rule.runOnIdle {
            assertEquals(setOf(id), interactions.interestedIds)
            assertEquals(0, detailClicks)
        }
        rule.onNodeWithTag("wish_menu_$id").performClick()
        rule.onNodeWithTag("wish_interested_$id").assertIsSelected().performClick()
        rule.runOnIdle { assertTrue(interactions.interestedIds.isEmpty()) }
        rule.onNodeWithTag("wish_menu_$id").performClick()
        rule.onNodeWithTag("wish_not_interested_$id").performClick()
        rule.onNodeWithTag("wish_card_$id").assertDoesNotExist()
        rule.runOnIdle {
            assertEquals(setOf(id), interactions.hiddenIds)
            assertEquals(0, detailClicks)
            interactions.restore(id)
        }
        rule.onNodeWithTag("wish_card_$id").assertIsDisplayed()
    }

    @Test
    fun reportCancelConfirmAndDuplicateHaveDistinctMockResults() {
        val interactions = WishInteractionState()
        val messages = mutableListOf<String>()
        val viewModel = HomeFeedViewModel(MockFeedRepository(clock))
        rule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                HomeFeedRoute({}, {}, viewModel = viewModel, wishInteractions = interactions,
                    onReportFeedback = { messages += it })
            }
        }
        fun openReport() {
            rule.onNodeWithTag("wish_menu_$id").performClick()
            rule.onNodeWithTag("wish_report_$id").performClick()
        }
        openReport()
        rule.onNodeWithTag("report_dialog").assertIsDisplayed()
        rule.onNodeWithTag("report_cancel").performClick()
        rule.runOnIdle { assertTrue(interactions.reportedIds.isEmpty()) }
        openReport()
        rule.onNodeWithTag("report_confirm").performClick()
        rule.runOnIdle {
            assertEquals(setOf(id), interactions.reportedIds)
            assertEquals(listOf("Mock report submitted."), messages)
        }
        openReport()
        rule.onNodeWithTag("report_confirm").performClick()
        rule.runOnIdle {
            assertEquals(setOf(id), interactions.reportedIds)
            assertEquals("You already reported this wish.", messages.last())
        }
    }

    @Test
    fun followAndVoteUseSeparateActionsAndReflectSelectedState() {
        val follow = FollowState(emptySet())
        val viewModel = HomeFeedViewModel(MockFeedRepository(clock))
        var detailClicks = 0
        rule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                HomeFeedRoute({}, { detailClicks++ }, viewModel = viewModel, followState = follow)
            }
        }
        rule.onNodeWithTag("wish_follow_$id").performClick()
        rule.onNodeWithText("Following").assertIsDisplayed()
        rule.runOnIdle { assertTrue(follow.isFollowing("mina")) }
        rule.onNodeWithTag("vote_bye_$id").performClick()
        rule.onNodeWithTag("wish_voted_$id", useUnmergedTree = true)
            .performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("✓ Bye (your vote)").assertIsDisplayed()
        rule.onNodeWithTag("vote_bye_$id").assertIsSelected()
        rule.onNodeWithTag("wish_total_votes_$id", useUnmergedTree = true)
            .performScrollTo().assertIsDisplayed()
        rule.runOnIdle { assertEquals(101, viewModel.uiState.value.allWishes.first { it.id == id }.buyVotes +
            viewModel.uiState.value.allWishes.first { it.id == id }.byeVotes) }
        rule.onNodeWithTag("vote_buy_$id").performClick()
        rule.onNodeWithText("✓ Buy (your vote)").assertIsDisplayed()
        rule.runOnIdle {
            assertFalse(follow.isFollowing("joon"))
            assertEquals(0, detailClicks)
        }
    }

    @Test
    fun systemBackAndAnotherCardAndScrollDismissOnlyThePopup() {
        val viewModel = HomeFeedViewModel(MockFeedRepository(clock))
        rule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                HomeFeedRoute({}, {}, viewModel = viewModel)
            }
        }
        rule.onNodeWithTag("wish_menu_$id").performClick()
        rule.onNodeWithTag("wish_menu_popup_$id").assertIsDisplayed()
        pressBack()
        rule.onNodeWithTag("wish_menu_popup_$id").assertDoesNotExist()
        rule.onNodeWithTag("wish_feed").assertIsDisplayed()
        rule.onNodeWithTag("wish_menu_$id").performClick()
        val secondId = MockFeedRepository.MECHANICAL_KEYBOARD_ID
        rule.onNodeWithTag("wish_menu_$secondId").performScrollTo().performClick()
        rule.onNodeWithTag("wish_menu_popup_$id").assertDoesNotExist()
        rule.onNodeWithTag("wish_menu_popup_$secondId").assertIsDisplayed()
        rule.onNodeWithTag("wish_feed").performTouchInput { swipeUp() }
        rule.onNodeWithTag("wish_menu_popup_$secondId").assertDoesNotExist()
    }

    @Test
    fun reportUsesDangerTextWhileOtherMenuLabelsKeepTheirColors() {
        val viewModel = HomeFeedViewModel(MockFeedRepository(clock))
        rule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                HomeFeedRoute({}, {}, viewModel = viewModel)
            }
        }
        rule.onNodeWithTag("wish_menu_$id").performClick()
        fun textColor(label: String): Color {
            val results = mutableListOf<TextLayoutResult>()
            val action = rule.onNodeWithText(label, useUnmergedTree = true)
                .fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action
            assertTrue(action?.invoke(results) == true)
            return results.single().layoutInput.style.color
        }
        assertEquals(DangerText, textColor("Report"))
        assertEquals(Color(0xFF111827), textColor("Interested"))
        assertEquals(Color(0xFF111827), textColor("Not interested"))
        assertEquals(Color(0xFF9CA3AF), textColor("Spam, scam or inappropriate"))
    }
}
