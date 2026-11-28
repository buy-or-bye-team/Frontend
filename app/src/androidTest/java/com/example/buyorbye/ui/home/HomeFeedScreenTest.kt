package com.example.buyorbye.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.buyorbye.data.feed.FeedCategoryFilter
import com.example.buyorbye.data.feed.FeedScope
import com.example.buyorbye.data.feed.MockFeedRepository
import com.example.buyorbye.data.feed.VoteChoice
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
                followingIds = setOf("mina", "joon"),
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
                    onTabSelected = { state = state.copy(selectedTab = it) },
                    onCategorySelected = { state = state.copy(selectedCategory = it) },
                    onSortClick = {},
                    onVote = { _, _ -> },
                )
            }
        }

        composeRule.onNodeWithText("Buy or Bye").assertIsDisplayed()
        composeRule.onNodeWithText("3 wishes").assertIsDisplayed()
        composeRule.onNodeWithText("AirPods Pro (2nd gen)").assertIsDisplayed()
        composeRule.onAllNodesWithTag("wish_unified_style", useUnmergedTree = true)
            .assertCountEquals(3)
        composeRule.onNodeWithTag("scope_All").assertIsSelected()
        composeRule.onNodeWithTag("new_wish").performClick()
        composeRule.runOnIdle { assertEquals(1, newClicks) }

        composeRule.onNodeWithTag("scope_Following").performClick()
        composeRule.onNodeWithText("2 wishes").assertIsDisplayed()
        composeRule.onNodeWithText("Budget robot vacuum").assertIsDisplayed()
        composeRule.onAllNodesWithTag("wish_unified_style", useUnmergedTree = true)
            .assertCountEquals(2)
        composeRule.onNodeWithTag("scope_Following").assertIsSelected()

        composeRule.onNodeWithTag("category_row").performScrollToNode(hasText("Hobby"))
        composeRule.onNodeWithText("Hobby").assertIsDisplayed()
        composeRule.onNodeWithTag("category_row").performScrollToNode(hasText("Other"))
        composeRule.onNodeWithTag("category_Other").assertIsDisplayed().performClick().assertIsSelected()
        composeRule.onNodeWithText("0 wishes").assertIsDisplayed()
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
                followingIds = setOf("mina", "joon"),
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
                    onTabSelected = { state = state.copy(selectedTab = it) },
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

        composeRule.onNodeWithTag("scope_Following").performClick()
        composeRule.onNodeWithText("Buy 61%").assertIsDisplayed()
        composeRule.onNodeWithText("Bye 39%").assertIsDisplayed()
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

    @Test
    fun filtersShareCardStartLineAndMetaCountsStayOnOneLineAtNarrowWidth() {
        val repository = MockFeedRepository(clock)
        val id = MockFeedRepository.AIRPODS_ID
        var state by mutableStateOf(HomeFeedUiState(
            allWishes = repository.getWishes(),
                followingIds = setOf("mina", "joon"), referenceTime = repository.referenceTime))
        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                Box(Modifier.width(280.dp)) {
                    HomeFeedScreen(
                        uiState = state,
                        onNewWishClick = {},
                        onWishClick = {},
                        onTabSelected = { state = state.copy(selectedTab = it) },
                        onCategorySelected = { state = state.copy(selectedCategory = it) },
                        onSortClick = {},
                        onVote = { wishId, choice ->
                            state = state.copy(allWishes = repository.vote(wishId, choice))
                        },
                    )
                }
            }
        }
        val startTags = listOf("scope_All", "category_All", "sort_button", "wish_card_$id")
        val starts = startTags.map { composeRule.onNodeWithTag(it).fetchSemanticsNode().boundsInRoot.left }
        starts.forEach { assertEquals(starts.first(), it, 1f) }

        fun assertMetaLine(comments: String, votes: String) {
            val commentNode = composeRule.onNodeWithTag("wish_comment_count_$id", useUnmergedTree = true)
            val separatorNode = composeRule.onNodeWithTag("wish_meta_separator_$id", useUnmergedTree = true)
            val voteNode = composeRule.onNodeWithTag("wish_total_votes_$id", useUnmergedTree = true)
            commentNode.assertTextEquals(comments)
            separatorNode.assertTextEquals("·")
            voteNode.assertTextEquals(votes)
            val commentBounds = commentNode.fetchSemanticsNode().boundsInRoot
            val separatorBounds = separatorNode.fetchSemanticsNode().boundsInRoot
            val voteBounds = voteNode.fetchSemanticsNode().boundsInRoot
            val rowBounds = composeRule.onNodeWithTag("wish_engagement_meta_$id", useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot
            assertTrue(commentBounds.right <= separatorBounds.left + 1f)
            assertTrue(separatorBounds.right <= voteBounds.left + 1f)
            assertEquals(commentBounds.center.y, separatorBounds.center.y, 2f)
            assertEquals(separatorBounds.center.y, voteBounds.center.y, 2f)
            assertTrue(voteBounds.right <= rowBounds.right + 1f)
        }
        assertMetaLine("12 comments", "100 votes")
        composeRule.onNodeWithTag("vote_bye_$id").performClick()
        assertMetaLine("12 comments", "101 votes")
        composeRule.runOnIdle { state = state.copy(allWishes = repository.incrementCommentCount(id)) }
        assertMetaLine("13 comments", "101 votes")
    }
}
