package com.example.buyorbye.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.buyorbye.data.feed.FeedCategoryFilter
import com.example.buyorbye.data.feed.FeedScope
import com.example.buyorbye.data.feed.MockFeedRepository
import com.example.buyorbye.data.feed.VoteChoice
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class HomeFeedScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val clock = Clock.fixed(
        Instant.parse("2026-11-07T00:00:00Z"),
        ZoneOffset.UTC,
    )

    @Test
    fun appBarFiltersCountEmptyStateAndHorizontalCategoriesWork() {
        val repository = MockFeedRepository(clock)
        var state by mutableStateOf(
            HomeFeedUiState(
                allWishes = repository.getWishes(),
                referenceTime = repository.referenceTime,
            ),
        )
        var newClicks = 0

        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                HomeFeedScreen(
                    uiState = state,
                    onNewWishClick = { newClicks++ },
                    onWishClick = {},
                    onScopeSelected = { state = state.copy(selectedScope = it) },
                    onCategorySelected = { state = state.copy(selectedCategory = it) },
                    onSortClick = {},
                    onVote = { _, _ -> },
                )
            }
        }

        composeRule.onNodeWithText("Buy or Bye").assertIsDisplayed()
        composeRule.onNodeWithText("2 wishes").assertIsDisplayed()
        composeRule.onNodeWithText("AirPods Pro (2nd gen)").assertIsDisplayed()
        composeRule.onAllNodesWithTag("wish_unified_style", useUnmergedTree = true)
            .assertCountEquals(2)
        composeRule.onNodeWithTag("scope_Public").assertIsSelected()
        composeRule.onNodeWithTag("new_wish").performClick()
        composeRule.runOnIdle { assertEquals(1, newClicks) }

        composeRule.onNodeWithTag("scope_Friends").performClick()
        composeRule.onNodeWithText("2 wishes").assertIsDisplayed()
        composeRule.onNodeWithText("Wireless headphones").assertIsDisplayed()
        composeRule.onAllNodesWithTag("wish_unified_style", useUnmergedTree = true)
            .assertCountEquals(2)
        composeRule.onNodeWithTag("scope_Friends").assertIsSelected()

        composeRule.onNodeWithTag("category_row").performScrollToNode(hasText("Hobby"))
        composeRule.onNodeWithText("Hobby").assertIsDisplayed()
        composeRule.onNodeWithText("Beauty").performClick()
        composeRule.onNodeWithText("0 wishes").assertIsDisplayed()
        composeRule.onNodeWithText("No wishes found.").assertIsDisplayed()
        composeRule.onAllNodesWithText("AirPods Pro (2nd gen)").assertCountEquals(0)
        composeRule.onNodeWithTag("bottom_navigation").assertDoesNotExist()
    }

    @Test
    fun cardBodyAndVoteButtonsUseSeparateCallbacksAndUpdateResults() {
        val repository = MockFeedRepository(clock)
        var state by mutableStateOf(
            HomeFeedUiState(
                allWishes = repository.getWishes(),
                referenceTime = repository.referenceTime,
            ),
        )
        var cardClicks = 0
        val authorIds = mutableListOf<String>()

        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                HomeFeedScreen(
                    uiState = state,
                    onNewWishClick = {},
                    onWishClick = { cardClicks++ },
                    onAuthorClick = { authorIds += it },
                    onScopeSelected = { state = state.copy(selectedScope = it) },
                    onCategorySelected = { state = state.copy(selectedCategory = it) },
                    onSortClick = {},
                    onVote = { id, choice ->
                        state = state.copy(allWishes = repository.vote(id, choice))
                    },
                )
            }
        }

        composeRule.onNodeWithTag("wish_card_${MockFeedRepository.AIRPODS_ID}")
            .performClick()
        composeRule.runOnIdle { assertEquals(1, cardClicks) }

        composeRule.onNodeWithTag("wish_author_avatar_${MockFeedRepository.AIRPODS_ID}")
            .performClick()
        composeRule.onNodeWithTag("wish_author_name_${MockFeedRepository.AIRPODS_ID}")
            .performClick()
        composeRule.runOnIdle {
            assertEquals(listOf("mina", "mina"), authorIds)
            assertEquals(1, cardClicks)
        }

        composeRule.onNodeWithTag("vote_bye_${MockFeedRepository.AIRPODS_ID}")
            .performClick()
        composeRule.onNodeWithText("Buy 61%").assertIsDisplayed()
        composeRule.onNodeWithText("Bye 39%").assertIsDisplayed()
        composeRule.onNodeWithTag("vote_bye_${MockFeedRepository.AIRPODS_ID}")
            .assertIsSelected()
        composeRule.runOnIdle { assertEquals(1, cardClicks) }

        composeRule.onNodeWithTag("scope_Friends").performClick()
        composeRule.onNodeWithText("Buy 60%").assertIsDisplayed()
        composeRule.onNodeWithText("Bye 40%").assertIsDisplayed()
        composeRule.onNodeWithTag("wish_card_${MockFeedRepository.ROBOT_VACUUM_ID}")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("wish_author_name_${MockFeedRepository.ROBOT_VACUUM_ID}")
            .performClick()
        composeRule.runOnIdle {
            assertEquals(listOf("mina", "mina", "joon"), authorIds)
            assertEquals(1, cardClicks)
        }
        composeRule.onNodeWithText("Buy 35%").assertIsDisplayed()
        composeRule.onNodeWithText("Bye 65%").assertIsDisplayed()
    }
}
