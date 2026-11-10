package com.example.buyorbye.ui.navigation

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso.pressBack
import com.example.buyorbye.data.feed.MockFeedRepository
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertEquals

class MainNavigationTest {
    @get:Rule val composeRule = createComposeRule()

    private fun showMain() {
        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                MainNavigation(onLogout = {})
            }
        }
    }

    private fun tab(name: String) {
        composeRule.onNodeWithTag("main_bottom_$name").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun tabsHaveOneBottomBarAndRestoreStateOnReturn() {
        showMain()
        composeRule.onNodeWithTag("main_bottom_navigation").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_Home").assertIsSelected()
        tab("Friends")
        composeRule.onNodeWithTag("friends_bottom_navigation").assertDoesNotExist()
        composeRule.onNodeWithTag("friends_tab_Followers").performClick()
        composeRule.onNodeWithTag("friends_search").performTextInput("mina")
        tab("Friends") // Reselecting the current tab does not reset its state.
        composeRule.onNodeWithTag("friends_tab_Followers").assertIsSelected()
        composeRule.onNodeWithTag("friends_search").assertTextContains("mina")
        tab("Alerts")
        composeRule.onNodeWithTag("alerts_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("alerts_bottom_navigation").assertDoesNotExist()
        tab("My")
        composeRule.onNodeWithTag("my_bottom_navigation").assertDoesNotExist()
        composeRule.onNodeWithTag("my_tab_Votes").performClick()
        tab("Friends")
        composeRule.onNodeWithTag("friends_tab_Followers").assertIsSelected()
        composeRule.onNodeWithTag("friends_search").assertTextContains("mina")
        tab("My")
        composeRule.onNodeWithTag("my_tab_Votes").assertIsSelected()
        tab("Home")
        composeRule.onNodeWithTag("wish_feed").assertIsDisplayed()
    }

    @Test
    fun homeFeedScrollPositionSurvivesTabSwitch() {
        showMain()
        composeRule.onNodeWithTag("wish_feed").performScrollToIndex(1)
        val wishTag = "wish_card_${MockFeedRepository.MECHANICAL_KEYBOARD_ID}"
        val before = composeRule.onNodeWithTag(wishTag).fetchSemanticsNode().boundsInRoot.top
        tab("Friends")
        tab("Home")
        val after = composeRule.onNodeWithTag(wishTag).fetchSemanticsNode().boundsInRoot.top
        assertEquals(before, after, 1f)
    }

    @Test
    fun alertsInlineResultSurvivesTabSwitch() {
        showMain()
        tab("Alerts")
        composeRule.onNodeWithTag("alert_row_result-mina").performClick()
        composeRule.onNodeWithText("Worth every penny. The noise cancelling is great.", substring = true)
            .assertIsDisplayed()
        tab("Home")
        tab("Alerts")
        composeRule.onNodeWithText("Worth every penny. The noise cancelling is great.", substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun friendsProfileBackAndFollowShareTheSameState() {
        showMain()
        tab("Friends")
        composeRule.onNodeWithTag("friend_identity_mina").performClick()
        composeRule.onNodeWithTag("user_profile_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_navigation").assertDoesNotExist()
        composeRule.onNodeWithTag("user_profile_follow").performClick()
        composeRule.onNodeWithText("123").assertIsDisplayed()
        composeRule.onNodeWithTag("user_profile_back").performClick()
        composeRule.onNodeWithTag("friends_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("friend_row_mina").assertDoesNotExist()
        tab("My")
        composeRule.onNodeWithTag("my_stat_following").onChildren().onFirst()
            .assertTextEquals("2")
        tab("Friends")
        composeRule.onNodeWithTag("friends_tab_Followers").performClick()
        composeRule.onNodeWithTag("friend_identity_mina").performClick()
        composeRule.onNodeWithTag("user_profile_follow").performClick()
        composeRule.onNodeWithText("124").assertIsDisplayed()
        pressBack()
        composeRule.onNodeWithTag("friends_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("friend_follow_mina").assertIsDisplayed()
        composeRule.onNodeWithTag("friend_identity_joon").performClick()
        composeRule.onNodeWithTag("user_profile_screen").assertDoesNotExist()
    }

    @Test
    fun homeAuthorVoteAndDetailAreSeparateAndHideBottomOnDetail() {
        showMain()
        val id = MockFeedRepository.AIRPODS_ID
        composeRule.onNodeWithTag("wish_author_name_$id").performClick()
        composeRule.onNodeWithTag("user_profile_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_navigation").assertDoesNotExist()
        pressBack()
        composeRule.onNodeWithTag("wish_feed").assertIsDisplayed()
        composeRule.onNodeWithTag("vote_bye_$id").performClick()
        composeRule.onNodeWithTag("user_profile_screen").assertDoesNotExist()
        composeRule.onNodeWithTag("wish_card_$id").performClick()
        composeRule.onNodeWithText("Wish details").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_navigation").assertDoesNotExist()
        pressBack()
        composeRule.onNodeWithTag("wish_feed").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_navigation").assertIsDisplayed()
        composeRule.onNodeWithTag("wish_author_avatar_${MockFeedRepository.MECHANICAL_KEYBOARD_ID}")
            .performScrollTo().performClick()
        composeRule.onNodeWithTag("user_profile_screen").assertDoesNotExist()
    }

    @Test
    fun newWishEndTimeAndDirtyDiscardKeepExistingBackFlow() {
        showMain()
        composeRule.onNodeWithTag("new_wish").performClick()
        composeRule.onNodeWithTag("new_wish_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_navigation").assertDoesNotExist()
        composeRule.onNodeWithText("Set end time").performScrollTo().performClick()
        composeRule.onNodeWithTag("end_time_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_navigation").assertDoesNotExist()
        pressBack()
        composeRule.onNodeWithTag("new_wish_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("new_wish_product_name").performTextInput("Draft")
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithTag("new_wish_discard_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("new_wish_discard_cancel").performClick()
        composeRule.onNodeWithTag("new_wish_screen").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithTag("new_wish_discard_confirm").performClick()
        composeRule.onNodeWithTag("wish_feed").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_navigation").assertIsDisplayed()
    }

    @Test
    fun myPointsReviewUnavailableAndDirtyReviewNavigation() {
        showMain()
        tab("My")
        composeRule.onNodeWithTag("my_point_shortcut").performClick()
        composeRule.onNodeWithTag("points_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_navigation").assertDoesNotExist()
        pressBack()
        composeRule.onNodeWithTag("my_page_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("my_review_my-wish-vacuum").performClick()
        composeRule.onNodeWithText("Review information is unavailable.").assertIsDisplayed()
        composeRule.onNodeWithTag("my_page_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("my_review_my-wish-airpods").performClick()
        composeRule.onNodeWithTag("review_content").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_navigation").assertDoesNotExist()
        composeRule.onNodeWithTag("review_choice_DidNot").performClick()
        pressBack()
        composeRule.onNodeWithTag("review_discard_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("review_discard_cancel").performClick()
        composeRule.onNodeWithTag("review_content").assertIsDisplayed()
        composeRule.onNodeWithTag("review_back").performClick()
        composeRule.onNodeWithTag("review_discard_confirm").performClick()
        composeRule.onNodeWithTag("my_page_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_navigation").assertIsDisplayed()
    }

    @Test
    fun reviewSubmitStaysOnScreenAndTopLevelSystemBackGoesHome() {
        showMain()
        tab("My")
        composeRule.onNodeWithTag("my_review_my-wish-airpods").performClick()
        composeRule.onNodeWithTag("review_choice_DidNot").performClick()
        composeRule.onNodeWithTag("review_submit").performClick()
        composeRule.onNodeWithText("Review submitted.").assertIsDisplayed()
        composeRule.onNodeWithTag("review_content").assertIsDisplayed()
        pressBack()
        composeRule.onNodeWithTag("my_page_screen").assertIsDisplayed()
        pressBack()
        composeRule.onNodeWithTag("wish_feed").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_Home").assertIsSelected()
    }
}
