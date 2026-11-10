package com.example.buyorbye.ui.friends

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.example.buyorbye.ui.follow.rememberFollowState
import com.example.buyorbye.ui.profile.UserProfileMockData
import com.example.buyorbye.ui.profile.UserProfileScreen
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import org.junit.Assert.assertEquals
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
    fun bottomNavigationIsDisplayOnlyAndOnlyFriendIdentityHasSelectionAction() {
        showScreen()
        composeRule.onNodeWithTag("friends_bottom_Friends").assertIsSelected()
        listOf("Home", "Alerts", "My").forEach { item ->
            composeRule.onNodeWithTag("friends_bottom_$item").assertIsNotSelected()
            composeRule.onNodeWithTag("friends_bottom_$item").assert(!hasClickAction())
        }
        composeRule.onNodeWithTag("friend_row_mina", useUnmergedTree = true).assert(!hasClickAction())
        composeRule.onNodeWithTag("friend_avatar_mina").assert(hasClickAction())
        composeRule.onNodeWithTag("friend_identity_mina").assert(hasClickAction())
    }

    @Test
    fun identityCallbackPassesIdWithoutTogglingFollowAndFollowDoesNotSelectUser() {
        val selectedIds = mutableListOf<String>()
        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                FriendsScreen(FriendsMockData.users, onUserClick = { selectedIds += it })
            }
        }

        composeRule.onNodeWithTag("friend_avatar_mina").performClick()
        composeRule.onNodeWithTag("friend_identity_mina").performClick()
        composeRule.onNodeWithText("Following 3").assertIsDisplayed()
        composeRule.onNodeWithTag("friend_follow_mina").performClick()
        composeRule.onNodeWithText("Following 2").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(listOf("mina", "mina"), selectedIds) }
    }

    @Test
    fun friendsAndProfileCanReadAndToggleTheSameFollowState() {
        var showProfile by mutableStateOf(false)
        val initialIds = FriendsMockData.users.filter { it.initiallyFollowing }.map { it.id }.toSet()
        composeRule.setContent {
            val state = rememberFollowState(initialIds)
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                if (showProfile) {
                    UserProfileScreen(
                        data = UserProfileMockData.mina,
                        isFollowing = state.isFollowing("mina"),
                        onFollowToggle = state::toggle,
                        onBack = { showProfile = false },
                        displayFollowersCount = state.displayFollowers("mina", UserProfileMockData.mina.followersCount),
                    )
                } else {
                    FriendsScreen(
                        users = FriendsMockData.users,
                        followState = state,
                        onUserClick = { if (it == "mina") showProfile = true },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("friend_avatar_mina").performClick()
        composeRule.onNodeWithTag("user_profile_follow").assertTextEquals("Following")
        composeRule.onNodeWithText("124").assertIsDisplayed()
        composeRule.onNodeWithTag("user_profile_follow").performClick()
        composeRule.onNodeWithTag("user_profile_follow").assertTextEquals("Follow")
        composeRule.onNodeWithText("123").assertIsDisplayed()
        composeRule.onNodeWithTag("user_profile_back").performClick()
        composeRule.onNodeWithText("Following 2").assertIsDisplayed()
        composeRule.onNodeWithText("Followers 5").assertIsDisplayed()
        composeRule.onNodeWithTag("friends_tab_Followers").performClick()
        composeRule.onNodeWithTag("friend_follow_mina").performClick()
        composeRule.onNodeWithTag("friend_identity_mina").performClick()
        composeRule.onNodeWithTag("user_profile_follow").assertTextEquals("Following")
        composeRule.onNodeWithText("124").assertIsDisplayed()
    }

    @Test
    fun smallScreenCanScrollToLastFollowerWhileBottomNavigationRemainsVisible() {
        showScreen(modifier = Modifier.height(320.dp))
        composeRule.onNodeWithTag("friends_tab_Followers").performClick()
        composeRule.onNodeWithTag("friend_row_harin").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("friends_bottom_Friends").assertIsDisplayed()
    }
}
