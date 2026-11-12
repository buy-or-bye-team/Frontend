package com.example.buyorbye.ui.my

import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.example.buyorbye.ui.points.PointsMockData
import com.example.buyorbye.data.feed.MockFeedRepository
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MyPageScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private fun showScreen(
        modifier: Modifier = Modifier,
        onWishClick: ((String) -> Unit)? = null,
        onReviewClick: ((String) -> Unit)? = null,
    ) {
        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                MyPageScreen(MyPageMockData.sample, modifier,
                    onWishClick = onWishClick, onReviewClick = onReviewClick)
            }
        }
    }

    @Test
    fun wishAndVoteRowsOpenMappedWishButReviewUsesItsOwnAction() {
        val openedWishes = mutableListOf<String>()
        val openedReviews = mutableListOf<String>()
        showScreen(onWishClick = { openedWishes += it },
            onReviewClick = { openedReviews += it })
        composeRule.onNodeWithTag("my_wish_row_my-wish-airpods").performClick()
        composeRule.onNodeWithTag("my_review_my-wish-airpods").performClick()
        composeRule.onNodeWithTag("my_wish_row_my-wish-vacuum").performScrollTo().performClick()
        composeRule.onNodeWithTag("my_tab_Votes").performScrollTo().performClick()
        composeRule.onNodeWithTag("my_vote_row_my-vote-keyboard").performScrollTo().performClick()
        composeRule.onNodeWithTag("my_vote_row_my-vote-headphones").performScrollTo().performClick()
        composeRule.runOnIdle {
            assertEquals(listOf(MockFeedRepository.AIRPODS_ID, MockFeedRepository.ROBOT_VACUUM_ID,
                MockFeedRepository.MECHANICAL_KEYBOARD_ID, MockFeedRepository.WIRELESS_HEADPHONES_ID),
                openedWishes)
            assertEquals(listOf("my-wish-airpods"), openedReviews)
        }
    }

    @Test
    fun initialProfileStatsAndPointShortcutMatchMockData() {
        showScreen()
        composeRule.onAllNodesWithText("My").assertCountEquals(2)
        composeRule.onNodeWithTag("my_menu_button").performClick()
        composeRule.onNodeWithText("Log out").assertIsDisplayed()
        composeRule.onNodeWithTag("my_menu_button").performClick()
        composeRule.onNodeWithTag("my_profile_avatar").assertIsDisplayed()
        composeRule.onNodeWithText("@nickname").assertIsDisplayed()
        composeRule.onNodeWithText("Add a short bio").assertIsDisplayed()
        composeRule.onNodeWithText("2").assertIsDisplayed()
        composeRule.onNodeWithText("Wishes").assertIsDisplayed()
        composeRule.onNodeWithText("5").assertIsDisplayed()
        composeRule.onNodeWithText("Followers").assertIsDisplayed()
        composeRule.onNodeWithText("3").assertIsDisplayed()
        composeRule.onNodeWithText("Following").assertIsDisplayed()
        composeRule.onNodeWithText("Balance").assertIsDisplayed()
        composeRule.onNodeWithText(PointsMockData.sample.balance).assertIsDisplayed()
        composeRule.onNodeWithText("History >").assertIsDisplayed()
        assertEquals(2, MyPageMockData.sample.wishesCount)
        assertEquals(5, MyPageMockData.sample.followersCount)
        assertEquals(3, MyPageMockData.sample.followingCount)
    }

    @Test
    fun initialWishesShowTwoDistinctRowsAndDisplayOnlyReviewLabels() {
        showScreen()
        composeRule.onNodeWithTag("my_tab_Wishes").assertIsSelected()
        composeRule.onNodeWithTag("my_tab_Votes").assertIsNotSelected()
        composeRule.onNodeWithTag("my_wish_row_my-wish-airpods").assertIsDisplayed()
        composeRule.onNodeWithText("AirPods Pro (2nd gen)").assertIsDisplayed()
        composeRule.onNodeWithText("Buy 62% · 12 comments").assertIsDisplayed()
        composeRule.onNodeWithTag("my_wish_row_my-wish-vacuum").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Budget robot vacuum").assertIsDisplayed()
        composeRule.onNodeWithText("Bye 65% · 8 comments").assertIsDisplayed()
        composeRule.onAllNodesWithText("Review").assertCountEquals(2)
        MyPageMockData.sample.wishes.forEach { wish ->
            composeRule.onNodeWithTag("my_wish_row_${wish.id}").assert(!hasClickAction())
            composeRule.onNodeWithTag("my_review_${wish.id}").assert(!hasClickAction())
        }
        listOf("my_profile", "my_stats", "my_point_shortcut", "my_history")
            .forEach { tag -> composeRule.onNodeWithTag(tag).assert(!hasClickAction()) }
        composeRule.onNodeWithTag("my_menu_button").performClick()
        composeRule.onNodeWithTag("my_logout").assert(!hasClickAction())
    }

    @Test
    fun votesTabShowsSeparateMockActivityAndSwitchesBackToWishes() {
        showScreen()
        composeRule.onNodeWithTag("my_tab_Votes").performScrollTo().performClick().assertIsSelected()
        composeRule.onNodeWithTag("my_tab_Wishes").assertIsNotSelected()
        composeRule.onNodeWithTag("my_vote_row_my-vote-keyboard").assertExists()
        composeRule.onNodeWithText("Mechanical keyboard").assertIsDisplayed()
        composeRule.onNodeWithText("My vote: Buy").assertIsDisplayed()
        composeRule.onNodeWithTag("my_vote_row_my-vote-headphones").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Wireless headphones").assertIsDisplayed()
        composeRule.onNodeWithText("My vote: Bye").assertIsDisplayed()
        composeRule.onAllNodesWithText("Review").assertCountEquals(0)
        composeRule.onNodeWithTag("my_wish_row_my-wish-airpods").assertDoesNotExist()
        composeRule.onNodeWithTag("my_tab_Wishes").performScrollTo().performClick().assertIsSelected()
        composeRule.onNodeWithTag("my_wish_row_my-wish-airpods").assertExists()
        composeRule.onNodeWithTag("my_vote_row_my-vote-keyboard").assertDoesNotExist()
    }

    @Test
    fun selectedTabRemainsVotesWhileBodyScrolls() {
        showScreen(Modifier.height(320.dp))
        composeRule.onNodeWithTag("my_tab_Votes").performScrollTo()
        composeRule.onNodeWithTag("my_tab_Votes").performClick().assertIsSelected()
        composeRule.onNodeWithTag("my_vote_row_my-vote-headphones").performScrollTo()
        composeRule.onNodeWithTag("my_tab_Votes").assertIsSelected()
        composeRule.onNodeWithTag("my_vote_row_my-vote-keyboard").assertExists()
    }

    @Test
    fun bottomNavigationStaysVisibleWhileSmallScreenBodyScrolls() {
        showScreen(Modifier.height(320.dp))
        composeRule.onNodeWithTag("my_bottom_My").assertIsSelected().assertIsDisplayed()
        listOf("Home", "Friends", "Alerts").forEach { item ->
            composeRule.onNodeWithTag("my_bottom_$item").assertIsNotSelected()
                .assert(!hasClickAction())
        }
        composeRule.onNodeWithTag("my_wish_row_my-wish-vacuum").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("my_bottom_My").assertIsDisplayed()
        composeRule.onNodeWithTag("my_page_screen").assertExists()
    }
}
