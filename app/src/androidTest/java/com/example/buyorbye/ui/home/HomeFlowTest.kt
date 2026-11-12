package com.example.buyorbye.ui.home

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso.pressBack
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

class HomeFlowTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val clock = Clock.fixed(
        Instant.parse("2026-11-07T00:00:00Z"),
        ZoneOffset.UTC,
    )

    @Test
    fun detailAndHomeShareVotesAndBothBackActionsReturnHome() {
        val viewModel = homeViewModel()

        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                HomeFlow(
                    onNewWishClick = {},
                    onWishClick = {},
                    viewModel = viewModel,
                )
            }
        }

        composeRule.onNodeWithTag("wish_card_${MockFeedRepository.AIRPODS_ID}")
            .performClick()
        composeRule.onNodeWithText("Wish details").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_vote_bye").performClick().assertIsSelected()
        composeRule.onNodeWithText("62 votes").assertIsDisplayed()
        composeRule.onNodeWithText("39 votes").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithText("Buy 61%").assertIsDisplayed()
        composeRule.onNodeWithText("Bye 39%").assertIsDisplayed()

        composeRule.onNodeWithTag("wish_card_${MockFeedRepository.AIRPODS_ID}")
            .performClick()
        composeRule.onNodeWithTag("detail_vote_bye").assertIsSelected()
        composeRule.onNodeWithTag("detail_vote_buy").performClick().assertIsSelected()
        composeRule.onNodeWithText("63 votes").assertIsDisplayed()
        composeRule.onNodeWithText("38 votes").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_vote_buy").performClick().assertIsSelected()
        composeRule.onNodeWithText("63 votes").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithText("Buy 62%").assertIsDisplayed()
        composeRule.onNodeWithText("Bye 38%").assertIsDisplayed()
        composeRule.onNodeWithText("Buy or Bye").assertIsDisplayed()
    }

    @Test
    fun externalDetailBackDoesNotComposeHomeBeforeNavigationPops() {
        var backCount = 0
        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                HomeFlow(
                    onNewWishClick = {},
                    onWishClick = {},
                    initialSelectedWishId = MockFeedRepository.AIRPODS_ID,
                    viewModel = homeViewModel(),
                    onDetailBack = { backCount++ },
                )
            }
        }

        composeRule.onNodeWithTag("detail_back").performClick()
        composeRule.runOnIdle { assertEquals(1, backCount) }
        composeRule.onNodeWithText("Wish details").assertIsDisplayed()
        composeRule.onNodeWithTag("wish_feed").assertDoesNotExist()
    }

    @Test
    fun deleteUndoKeepsDetailAndHomeCommentCountsConsistent() {
        val viewModel = homeViewModel()

        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                HomeFlow(
                    onNewWishClick = {},
                    onWishClick = {},
                    viewModel = viewModel,
                )
            }
        }

        composeRule.onNodeWithTag("wish_card_${MockFeedRepository.AIRPODS_ID}")
            .performClick()
        composeRule.onNodeWithTag("detail_comment_input").performTextInput("Undo me")
        composeRule.onNodeWithTag("detail_send_comment").performClick()
        composeRule.onNodeWithText("Comments (13)").performScrollTo().assertIsDisplayed()

        val ownedId = viewModel.uiState.value
            .visibleCommentsByWishId[MockFeedRepository.AIRPODS_ID]
            .orEmpty()
            .last()
            .id
        composeRule.onNodeWithTag("comment_menu_$ownedId").performScrollTo().performClick()
        composeRule.onNodeWithTag("comment_delete_$ownedId").performClick()
        composeRule.onNodeWithText("Comments (12)").assertIsDisplayed()
        composeRule.onNodeWithText("Undo").performClick()
        composeRule.onNodeWithText("Comments (13)").assertIsDisplayed()
        composeRule.onNodeWithText("Undo me").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithText("13 comments").assertIsDisplayed()
    }

    @Test
    fun categorySortScrollAndCommentCountSurviveDetailNavigation() {
        val viewModel = homeViewModel()
        val listState = LazyListState()
        var expectedIndex = 0
        var expectedOffset = 0

        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                HomeFlow(
                    onNewWishClick = {},
                    onWishClick = {},
                    viewModel = viewModel,
                    homeListState = listState,
                )
            }
        }

        composeRule.onNodeWithTag("category_Electronics").performClick().assertIsSelected()
        composeRule.onNodeWithTag("sort_button").performClick()
        composeRule.onNodeWithTag("sort_option_PriceHighToLow").performClick()
        composeRule.onNodeWithTag("sort_apply").performClick()
        composeRule.onNodeWithText("Sort: Price: high to low ▾").assertIsDisplayed()

        composeRule.onNodeWithTag("wish_card_${MockFeedRepository.MECHANICAL_KEYBOARD_ID}")
            .performScrollTo()
        composeRule.runOnIdle {
            expectedIndex = listState.firstVisibleItemIndex
            expectedOffset = listState.firstVisibleItemScrollOffset
            assertTrue(expectedIndex > 0 || expectedOffset > 0)
        }
        composeRule.onNodeWithTag("wish_card_${MockFeedRepository.MECHANICAL_KEYBOARD_ID}")
            .performClick()
        composeRule.onNodeWithText("Mechanical keyboard").assertIsDisplayed()
        composeRule.onNodeWithText("Comments (6)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("detail_comment_input").performTextInput("Works for me")
        composeRule.onNodeWithTag("detail_comment_input").performImeAction()
        composeRule.onNodeWithText("Comments (7)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("@me").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithTag("category_Electronics").assertIsSelected()
        composeRule.onNodeWithText("Sort: Price: high to low ▾").assertIsDisplayed()
        composeRule.onNodeWithText("7 comments").assertIsDisplayed()
        composeRule.runOnIdle {
            assertEquals(expectedIndex, listState.firstVisibleItemIndex)
            assertEquals(expectedOffset, listState.firstVisibleItemScrollOffset)
        }
    }

    @Test
    fun invalidInitialWishIdReturnsSafelyToHome() {
        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                HomeFlow(
                    onNewWishClick = {},
                    onWishClick = {},
                    initialSelectedWishId = "missing-wish",
                    viewModel = homeViewModel(),
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Buy or Bye").assertIsDisplayed()
        composeRule.onNodeWithText("2 wishes").assertIsDisplayed()
    }

    private fun homeViewModel() = HomeFeedViewModel(
        feedRepository = MockFeedRepository(clock),
        commentRepository = MockCommentRepository(),
    )
}
