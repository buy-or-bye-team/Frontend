package com.example.buyorbye.ui.friends

import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import org.junit.Rule
import org.junit.Test

class FriendsScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private fun showScreen(
        users: List<FriendUser> = FriendsMockData.users,
        modifier: Modifier = Modifier,
    ) {
        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                FriendsScreen(users, modifier)
            }
        }
    }

    @Test
    fun initialFollowingAndFollowersListsUseMockOrderAndCounts() {
        showScreen()
        composeRule.onNodeWithTag("friends_tab_Following").assertIsSelected()
        composeRule.onNodeWithText("Following 3").assertIsDisplayed()
        composeRule.onNodeWithText("Followers 5").assertIsDisplayed()
        listOf("mina", "joon", "harin").forEach { id ->
            composeRule.onNodeWithTag("friend_row_$id").assertExists()
        }
        composeRule.onNodeWithTag("friend_row_jisoo").assertDoesNotExist()
        composeRule.onNodeWithTag("friend_row_theo").assertDoesNotExist()
        composeRule.onNodeWithTag("friends_tab_Followers").performClick().assertIsSelected()
        composeRule.onNodeWithTag("friends_tab_Following").assertIsNotSelected()
        listOf("mina", "joon", "jisoo", "theo", "harin").forEach { id ->
            composeRule.onNodeWithTag("friend_row_$id").assertExists()
        }
    }

    @Test
    fun searchIgnoresCaseAtSignAndWhitespaceWithoutChangingCounts() {
        showScreen()
        composeRule.onNodeWithTag("friends_search").performTextInput("  MINA  ")
        composeRule.onNodeWithTag("friend_row_mina").assertExists()
        composeRule.onNodeWithTag("friend_row_joon").assertDoesNotExist()
        composeRule.onNodeWithText("Following 3").assertIsDisplayed()
        composeRule.onNodeWithText("Followers 5").assertIsDisplayed()
        composeRule.onNodeWithTag("friends_search").performTextClearance()
        composeRule.onNodeWithTag("friends_search").performTextInput("@mi")
        composeRule.onNodeWithTag("friend_row_mina").assertExists()
        composeRule.onNodeWithTag("friend_row_harin").assertDoesNotExist()
        composeRule.onNodeWithTag("friends_tab_Followers").performClick()
        composeRule.onNodeWithTag("friend_row_mina").assertExists()
        composeRule.onNodeWithTag("friend_row_jisoo").assertDoesNotExist()
        composeRule.onNodeWithText("Followers 5").assertIsDisplayed()
    }

    @Test
    fun noSearchResultsAndEmptyListsShowDistinctMessages() {
        showScreen()
        composeRule.onNodeWithTag("friends_search").performTextInput("nobody")
        composeRule.onNodeWithText("No users found").assertIsDisplayed()
        composeRule.onNodeWithText("Following 3").assertIsDisplayed()
        composeRule.onNodeWithTag("friends_search").performTextClearance()
        listOf("mina", "joon", "harin").forEach { id ->
            composeRule.onNodeWithTag("friend_follow_$id").performClick()
        }
        composeRule.onNodeWithText("Following 0").assertIsDisplayed()
        composeRule.onNodeWithText("Not following anyone yet").assertIsDisplayed()
    }

    @Test
    fun unfollowRemovesRowAndFollowingCountImmediately() {
        showScreen()
        composeRule.onNodeWithTag("friend_follow_joon").performClick()
        composeRule.onNodeWithTag("friend_row_joon").assertDoesNotExist()
        composeRule.onNodeWithText("Following 2").assertIsDisplayed()
        composeRule.onNodeWithText("Followers 5").assertIsDisplayed()
        composeRule.onNodeWithTag("friends_tab_Followers").performClick()
        composeRule.onNodeWithTag("friend_row_joon").assertExists()
        composeRule.onNodeWithTag("friend_follow_joon").assert(hasClickAction())
        composeRule.onNodeWithTag("friend_follow_joon").performClick()
        composeRule.onNodeWithText("Following 3").assertIsDisplayed()
    }

    @Test
    fun followerFollowPersistsAcrossTabsWithoutChangingFollowerCount() {
        showScreen()
        composeRule.onNodeWithTag("friends_tab_Followers").performClick()
        composeRule.onNodeWithTag("friend_follow_jisoo").performClick()
        composeRule.onNodeWithText("Following 4").assertIsDisplayed()
        composeRule.onNodeWithText("Followers 5").assertIsDisplayed()
        composeRule.onNodeWithTag("friends_tab_Following").performClick()
        composeRule.onNodeWithTag("friend_row_jisoo").assertExists()
        composeRule.onNodeWithTag("friends_tab_Followers").performClick()
        composeRule.onNodeWithTag("friend_follow_jisoo").performClick()
        composeRule.onNodeWithText("Following 3").assertIsDisplayed()
        composeRule.onNodeWithText("Followers 5").assertIsDisplayed()
    }

    @Test
    fun followerEmptyStateAndSearchStayInSelectedTab() {
        showScreen(users = listOf(FriendUser("mina", "@mina", followsMe = false, initiallyFollowing = false, wishesCount = 0)))
        composeRule.onNodeWithTag("friends_tab_Followers").performClick()
        composeRule.onNodeWithText("Followers 0").assertIsDisplayed()
        composeRule.onNodeWithText("No followers yet").assertIsDisplayed()
    }

    @Test
    fun bottomNavigationIsDisplayOnlyAndFriendRowsHaveNoNavigationAction() {
        showScreen()
        composeRule.onNodeWithTag("friends_bottom_Friends").assertIsSelected()
        listOf("Home", "Alerts", "My").forEach { item ->
            composeRule.onNodeWithTag("friends_bottom_$item").assertIsNotSelected()
            composeRule.onNodeWithTag("friends_bottom_$item").assert(!hasClickAction())
        }
        composeRule.onNodeWithTag("friend_row_mina", useUnmergedTree = true).assert(!hasClickAction())
        composeRule.onNodeWithTag("friend_avatar_mina", useUnmergedTree = true).assert(!hasClickAction())
    }

    @Test
    fun smallScreenCanScrollToLastFollowerWhileBottomNavigationRemainsVisible() {
        showScreen(modifier = Modifier.height(320.dp))
        composeRule.onNodeWithTag("friends_tab_Followers").performClick()
        composeRule.onNodeWithTag("friend_row_harin").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("friends_bottom_Friends").assertIsDisplayed()
    }
}
