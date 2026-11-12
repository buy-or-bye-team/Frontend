package com.example.buyorbye.ui.newwish

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso
import com.example.buyorbye.data.feed.MockCommentRepository
import com.example.buyorbye.data.feed.MockFeedRepository
import com.example.buyorbye.ui.home.HomeFeedViewModel
import com.example.buyorbye.ui.home.HomeFlow
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

class NewWishFlowTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val clock = Clock.fixed(Instant.parse("2026-11-08T10:00:00Z"), ZoneOffset.UTC)

    @Test
    fun postCreatesSharedWishOpensDetailAndRemainsOnHome() {
        val feedViewModel = HomeFeedViewModel(
            MockFeedRepository(clock),
            MockCommentRepository(),
        )
        val newWishViewModel = NewWishViewModel(clock)

        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                HomeFlow(
                    onNewWishClick = {},
                    onWishClick = {},
                    viewModel = feedViewModel,
                    newWishViewModel = newWishViewModel,
                )
            }
        }

        composeRule.onNodeWithTag("new_wish").performClick()
        composeRule.onNodeWithTag("new_wish_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("new_wish_product_name").performTextInput("Process-local camera")
        composeRule.onNodeWithTag("new_wish_price").performTextInput("249.99")
        composeRule.onNodeWithTag("new_wish_price").assertTextEquals("249.99")
        Espresso.closeSoftKeyboard()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("new_wish_price").assertTextEquals("249.99")
        composeRule.onNodeWithTag("new_wish_category_Other").performClick().assertIsSelected()
        composeRule.onNodeWithTag("new_wish_post").performScrollTo()
        composeRule.onNodeWithTag("new_wish_post")
            .assertIsDisplayed()
            .assertIsEnabled()
            .assert(hasClickAction())
        composeRule.onNodeWithTag("new_wish_post").performClick()

        composeRule.onNodeWithText("Wish details").assertIsDisplayed()
        composeRule.onNodeWithText("Process-local camera").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_deadline")
            .performScrollTo()
            .assertTextEquals("No end time · Voting stays open until you close it.")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithText("3 wishes").assertIsDisplayed()
        composeRule.onNodeWithTag("category_row").performScrollToNode(
            androidx.compose.ui.test.hasText("Other"))
        composeRule.onNodeWithTag("category_Other").performClick().assertIsSelected()
        composeRule.onNodeWithText("1 wish").assertIsDisplayed()
        composeRule.onNodeWithText("Process-local camera").assertIsDisplayed()
        composeRule.onNodeWithText("AirPods Pro (2nd gen)").assertDoesNotExist()
        composeRule.onNodeWithTag("category_row").performScrollToNode(
            androidx.compose.ui.test.hasText("All"))
        composeRule.onNodeWithTag("category_All").performClick().assertIsSelected()
        composeRule.onNodeWithText("3 wishes").assertIsDisplayed()
        composeRule.runOnIdle {
            assertTrue(feedViewModel.uiState.value.allWishes.any { it.id == "new-wish-1" })
        }
    }

    @Test
    fun discardClearsDirtyDraftAndReturnsHome() {
        val feedViewModel = HomeFeedViewModel(
            MockFeedRepository(clock),
            MockCommentRepository(),
        )
        val newWishViewModel = NewWishViewModel(clock)

        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                HomeFlow(
                    onNewWishClick = {},
                    onWishClick = {},
                    viewModel = feedViewModel,
                    newWishViewModel = newWishViewModel,
                )
            }
        }

        composeRule.onNodeWithTag("new_wish").performClick()
        composeRule.onNodeWithTag("new_wish_product_name").performTextInput("Draft camera")
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithTag("new_wish_discard_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("new_wish_discard_confirm").performClick()

        composeRule.onNodeWithTag("new_wish").assertIsDisplayed()
        composeRule.runOnIdle {
            assertFalse(newWishViewModel.uiState.value.isDirty)
            assertTrue(newWishViewModel.uiState.value.productName.isEmpty())
        }
    }
}
