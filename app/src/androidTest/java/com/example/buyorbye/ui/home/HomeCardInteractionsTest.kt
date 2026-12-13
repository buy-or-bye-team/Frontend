package com.example.buyorbye.ui.home

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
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
    fun likedToggleAndHideRestoreUseSharedWishIdWithoutOpeningDetail() {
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
        rule.onNodeWithTag("wish_like_$id").assertIsDisplayed()
            .assertContentDescriptionEquals("Like AirPods Pro (2nd gen), 0 likes")
        com.example.buyorbye.ui.c3LikeBounds(rule.onNodeWithTag("wish_like_$id"), "home-like-before")
        com.example.buyorbye.ui.c3Screenshot(rule, "home-like")
        com.example.buyorbye.ui.c3CheckLikeTouch(rule, rule.onNodeWithTag("wish_like_$id")) {
            rule.runOnIdle { assertEquals(0, detailClicks) }
        }
        rule.runOnIdle { assertTrue(interactions.likedIds.isEmpty()) }
        rule.onNodeWithTag("wish_like_${id}_icon_outline", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("wish_like_${id}_count", useUnmergedTree = true).assertTextEquals("0")
        rule.onNodeWithTag("wish_like_$id").performClick()
        rule.onNodeWithTag("wish_like_$id").assertIsSelected()
            .assertContentDescriptionEquals("Unlike AirPods Pro (2nd gen), 1 like")
        rule.onNodeWithTag("wish_like_${id}_icon_filled", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("wish_like_${id}_count", useUnmergedTree = true).assertTextEquals("1")
        rule.runOnIdle {
            assertEquals(setOf(id), interactions.likedIds)
            assertEquals(0, detailClicks)
        }
        rule.onNodeWithTag("wish_like_$id").assertIsSelected().performClick()
        rule.onNodeWithTag("wish_like_$id")
            .assertContentDescriptionEquals("Like AirPods Pro (2nd gen), 0 likes")
        rule.runOnIdle { assertTrue(interactions.likedIds.isEmpty()) }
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
    fun likeSurvivesFeedScrollAndCardMenuHasOnlyHideAndReport() {
        val interactions = WishInteractionState()
        val viewModel = HomeFeedViewModel(MockFeedRepository(clock))
        rule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                HomeFeedRoute({}, {}, viewModel = viewModel, wishInteractions = interactions)
            }
        }
        rule.onNodeWithTag("wish_like_$id").performClick().assertIsSelected()
        rule.onNodeWithTag("wish_feed").performScrollToIndex(4)
        rule.onNodeWithTag("wish_feed").performScrollToIndex(3)
        rule.onNodeWithTag("wish_like_$id").assertIsSelected()
            .assertContentDescriptionEquals("Unlike AirPods Pro (2nd gen), 1 like")
        rule.onNodeWithTag("wish_menu_$id").performClick()
        rule.onNodeWithTag("wish_not_interested_$id").assertIsDisplayed()
        rule.onNodeWithTag("wish_report_$id").assertIsDisplayed()
        rule.onNodeWithText("Interested").assertDoesNotExist()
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
        rule.onNodeWithTag("report_confirm").assertIsEnabled()
        rule.onNodeWithTag("report_cancel").performClick()
        rule.runOnIdle { assertTrue(interactions.reportedIds.isEmpty()) }
        openReport()
        rule.onNodeWithTag("report_reason").assertDoesNotExist()
        rule.onNodeWithTag("report_confirm").performClick()
        rule.runOnIdle {
            assertEquals(setOf(id), interactions.reportedIds)
            assertEquals(listOf("Mock report submitted."), messages)
        }
        rule.onNodeWithTag("wish_card_$id").assertDoesNotExist()
        rule.runOnIdle {
            assertTrue(interactions.hiddenIds.isEmpty())
            assertEquals(setOf("mina"), interactions.reportedUserIds)
            // The current UI hides a successfully reported card. Exercise the SAME production
            // duplicate guard at its state boundary rather than inventing a hidden UI route.
            assertTrue(interactions.report(viewModel.uiState.value.allWishes.first { it.id == id }, "Spam").isFailure)
            assertEquals(setOf(id), interactions.reportedIds)
            assertTrue(interactions.hiddenIds.isEmpty())
            assertEquals(setOf("mina"), interactions.reportedUserIds)
            assertEquals(listOf("Mock report submitted."), messages)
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
        rule.onNodeWithTag("wish_follow_$id").assertTextEquals("Following").assertIsDisplayed()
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
        rule.onNodeWithText("Interested").assertDoesNotExist()
        assertEquals(Color(0xFF111827), textColor("Not interested"))
        assertEquals(Color(0xFF9CA3AF), textColor("Spam, scam or inappropriate"))
    }

    /** C043 revised for PR5: author exclusion cannot be restored through Not interested. */
    @Test
    fun reportedAuthorStaysExcludedAndNotInterestedCannotUndoReport() {
        val owner = com.example.buyorbye.ui.navigation.MockSessionViewModel()
        rule.setContent { BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
            com.example.buyorbye.ui.navigation.MainNavigation(onLogout = {},
                homeViewModel = owner.session.home, sessionOwner = owner)
        } }
        rule.onNodeWithTag("wish_menu_$id").performScrollTo().performClick()
        rule.onNodeWithTag("wish_report_$id").performClick()
        rule.onNodeWithTag("report_reason").assertDoesNotExist()
        rule.onNodeWithTag("report_confirm").performClick()
        rule.onNodeWithText("Mock report submitted.").assertIsDisplayed()
        rule.onNodeWithTag("wish_card_$id").assertDoesNotExist()
        rule.runOnIdle {
            assertEquals(setOf(id), owner.session.interactions.reportedIds)
            assertEquals(setOf("mina"), owner.session.interactions.reportedUserIds)
            assertTrue(owner.session.interactions.hiddenIds.isEmpty())
            val wish = owner.session.home.uiState.value.allWishes.first { it.id == id }
            assertEquals("You already reported this wish.", owner.session.interactions.report(wish, "Spam").exceptionOrNull()?.message)
        }
        rule.onNodeWithTag("main_bottom_My").performClick()
        rule.onNodeWithTag("my_menu_button").performClick()
        rule.onNodeWithTag("my_menu_not_interested").performClick()
        rule.onNodeWithTag("not_interested_empty").assertIsDisplayed()
        rule.onNodeWithTag("restore_wish_$id").assertDoesNotExist()
        rule.onNodeWithTag("my_subscreen_back").performClick()
        rule.onNodeWithTag("main_bottom_Home").performClick()
        rule.onNodeWithTag("wish_card_$id").assertDoesNotExist()
        rule.runOnIdle { assertEquals(setOf("mina"), owner.session.interactions.reportedUserIds) }
        com.example.buyorbye.ui.c3Screenshot(rule, "reported-author-no-restore")
    }
}
