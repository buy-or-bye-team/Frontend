package com.example.buyorbye.ui.profile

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
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.example.buyorbye.ui.follow.FollowState
import com.example.buyorbye.ui.friends.FriendsMockData
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class UserProfileScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private fun showScreen(
        data: UserProfileUiData = UserProfileMockData.mina,
        isFollowing: Boolean = false,
        onFollowToggle: (String) -> Unit = {},
        onBack: () -> Unit = {},
        modifier: Modifier = Modifier,
    ) {
        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                UserProfileScreen(data, isFollowing, onFollowToggle, onBack, modifier)
            }
        }
    }

    @Test
    fun profileShowsFigmaIdentityStatsAndIndependentWishRows() {
        showScreen()

        composeRule.onNodeWithText("Profile").assertIsDisplayed()
        composeRule.onNodeWithText("@mina").assertIsDisplayed()
        composeRule.onNodeWithText("Gadget lover. I always ask before I buy.").assertIsDisplayed()
        listOf("18", "124", "87", "Followers", "Following").forEach { text ->
            composeRule.onNodeWithText(text).assertIsDisplayed()
        }
        composeRule.onNodeWithTag("user_profile_tab_Wishes").assertIsSelected()
        composeRule.onNodeWithTag("user_profile_tab_Reviews").assertIsNotSelected()
        composeRule.onNodeWithTag("user_profile_wish_profile-airpods").assertIsDisplayed()
        composeRule.onNodeWithText("AirPods Pro (2nd gen)").assertIsDisplayed()
        composeRule.onNodeWithText("Buy 62% · 12 comments").assertIsDisplayed()
        composeRule.onNodeWithTag("user_profile_wish_profile-vacuum").assertIsDisplayed()
        composeRule.onNodeWithText("Budget robot vacuum").assertIsDisplayed()
        composeRule.onNodeWithText("Bye 65% · 8 comments").assertIsDisplayed()
        composeRule.onNodeWithTag("user_profile_vote_profile-airpods").assert(!hasClickAction())
        composeRule.onNodeWithTag("user_profile_vote_profile-vacuum").assert(!hasClickAction())
        composeRule.onNodeWithText("Vote").assertIsDisplayed()
        composeRule.onNodeWithText("✓ Voted").assertIsDisplayed()
    }

    @Test
    fun followUsesExternalStateAndPassesExactUserId() {
        var following by mutableStateOf(false)
        val toggledIds = mutableListOf<String>()
        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                UserProfileScreen(
                    data = UserProfileMockData.mina,
                    isFollowing = following,
                    onFollowToggle = { id ->
                        toggledIds += id
                        following = !following
                    },
                    onBack = {},
                )
            }
        }

        composeRule.onNodeWithTag("user_profile_follow").assertTextEquals("Follow")
        composeRule.onNodeWithTag("user_profile_follow").performClick()
        composeRule.onNodeWithTag("user_profile_follow").assertTextEquals("Following")
        composeRule.onNodeWithTag("user_profile_follow").performClick()
        composeRule.onNodeWithTag("user_profile_follow").assertTextEquals("Follow")
        composeRule.runOnIdle { assertEquals(listOf("mina", "mina"), toggledIds) }
    }

    @Test
    fun followersDisplayUsesInitialFollowDeltaWhileKeepingMockDataUnchanged() {
        val initialIds = FriendsMockData.users.filter { it.initiallyFollowing }.map { it.id }.toSet()
        val state = FollowState(initialIds)
        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                UserProfileScreen(
                    data = UserProfileMockData.mina,
                    isFollowing = state.isFollowing("mina"),
                    onFollowToggle = state::toggle,
                    onBack = {},
                    displayFollowersCount = state.displayFollowers("mina", UserProfileMockData.mina.followersCount),
                )
            }
        }

        composeRule.onNodeWithText("124").assertIsDisplayed()
        composeRule.onNodeWithTag("user_profile_follow").performClick()
        composeRule.onNodeWithText("123").assertIsDisplayed()
        composeRule.onNodeWithTag("user_profile_follow").performClick()
        composeRule.onNodeWithText("124").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(124, UserProfileMockData.mina.followersCount) }
    }

    @Test
    fun followingInitialStateAndReviewsTabRenderTwoMockReviews() {
        showScreen(isFollowing = true)
        composeRule.onNodeWithTag("user_profile_follow").assertTextEquals("Following")
        composeRule.onNodeWithTag("user_profile_tab_Reviews").performClick().assertIsSelected()
        composeRule.onNodeWithTag("user_profile_tab_Wishes").assertIsNotSelected()
        composeRule.onNodeWithTag("user_profile_wish_profile-airpods").assertDoesNotExist()
        composeRule.onNodeWithTag("user_profile_review_profile-review-airpods").assertIsDisplayed()
        composeRule.onNodeWithText("Great sound and noise cancelling.").assertIsDisplayed()
        composeRule.onNodeWithTag("user_profile_review_profile-review-vacuum").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("I decided to wait for a quieter model.").assertIsDisplayed()
        composeRule.onNodeWithTag("user_profile_tab_Wishes").performClick().assertIsSelected()
        composeRule.onNodeWithTag("user_profile_wish_profile-airpods").assertExists()
    }

    @Test
    fun backInvokesCallbackAndNoMenuOrBottomNavigationExists() {
        var backCount = 0
        showScreen(onBack = { backCount++ })

        composeRule.onNodeWithTag("user_profile_back").performClick()
        composeRule.runOnIdle { assertEquals(1, backCount) }
        composeRule.onNodeWithContentDescription("Menu").assertDoesNotExist()
        listOf("user_profile_menu", "user_profile_bottom_navigation", "friends_bottom_navigation").forEach { tag ->
            composeRule.onNodeWithTag(tag).assertDoesNotExist()
        }
    }

    @Test
    fun smallScreenCanScrollToReviewsAndLongTextDoesNotRemoveBack() {
        val longData = UserProfileMockData.mina.copy(
            nickname = "@" + "verylongnickname".repeat(5),
            bio = "A long profile biography. ".repeat(8),
            reviews = UserProfileMockData.mina.reviews.map { it.copy(review = it.review.repeat(5)) },
        )
        showScreen(data = longData, modifier = Modifier.height(320.dp))

        composeRule.onNodeWithTag("user_profile_tab_Reviews").performScrollTo()
        composeRule.onNodeWithTag("user_profile_tab_Reviews")
            .assertIsDisplayed()
            .assert(hasClickAction())
        composeRule.onNodeWithTag("user_profile_tab_Reviews").performClick().assertIsSelected()
        composeRule.onNodeWithTag("user_profile_review_profile-review-vacuum").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("user_profile_back").assertIsDisplayed()
        composeRule.onNodeWithTag("user_profile_bottom_navigation").assertDoesNotExist()
    }
}
