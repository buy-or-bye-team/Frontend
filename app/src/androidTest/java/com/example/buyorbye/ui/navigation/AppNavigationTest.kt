package com.example.buyorbye.ui.navigation

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.Espresso.pressBackUnconditionally
import com.example.buyorbye.MainActivity
import com.example.buyorbye.data.feed.MockFeedRepository
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AppNavigationTest {
    @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

    private fun login() {
        composeRule.onNodeWithContentDescription("Email").performTextInput("nav@buyorbye.test")
        composeRule.onNodeWithContentDescription("Password").performTextInput("test-password")
        closeSoftKeyboard()
        composeRule.onNodeWithText("Login").performClick()
        composeRule.waitUntil(5_000) {
            runCatching {
                composeRule.onNodeWithTag("wish_feed").isDisplayed() &&
                    composeRule.onNodeWithTag("main_bottom_navigation").isDisplayed()
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("wish_feed").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_navigation").assertIsDisplayed()
    }

    @Test
    fun activityRecreationKeepsLoginAndSignUpScreens() {
        composeRule.onNodeWithText("Login").assertIsDisplayed()
        composeRule.activityRule.scenario.recreate()
        composeRule.onNodeWithText("Login").assertIsDisplayed()

        composeRule.onNodeWithTag("login_sign_up").performClick()
        composeRule.onNodeWithTag("create_account").assertIsDisplayed()
        composeRule.activityRule.scenario.recreate()
        composeRule.onNodeWithTag("create_account").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithText("Login").assertIsDisplayed()
    }

    @Test
    fun activityRecreationKeepsAuthenticatedHomeAndMainTabs() {
        login()
        composeRule.activityRule.scenario.recreate()
        composeRule.onNodeWithTag("wish_feed").assertIsDisplayed()
        composeRule.onNodeWithText("Login").assertDoesNotExist()

        composeRule.onNodeWithTag("main_bottom_Friends").performClick()
        composeRule.onNodeWithTag("friends_screen").assertIsDisplayed()
        composeRule.activityRule.scenario.recreate()
        composeRule.onNodeWithTag("friends_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Login").assertDoesNotExist()

        composeRule.onNodeWithTag("main_bottom_My").performClick()
        composeRule.onNodeWithTag("my_page_screen").assertIsDisplayed()
        composeRule.activityRule.scenario.recreate()
        composeRule.onNodeWithTag("my_page_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Login").assertDoesNotExist()
    }

    @Test
    fun logoutThenActivityRecreationKeepsLoginScreen() {
        login()
        composeRule.onNodeWithTag("main_bottom_My").performClick()
        composeRule.onNodeWithTag("my_menu_button").performClick()
        composeRule.onNodeWithTag("my_logout").performClick()
        composeRule.onNodeWithTag("logout_confirm").performClick()
        composeRule.onNodeWithText("Login").assertIsDisplayed()

        composeRule.activityRule.scenario.recreate()
        composeRule.onNodeWithText("Login").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_navigation").assertDoesNotExist()
    }

    @Test
    fun loginLogoutCancelConfirmAndReloginResetMainState() {
        login()
        composeRule.onNodeWithTag("main_bottom_Friends").performClick()
        composeRule.onNodeWithTag("friend_follow_mina").performClick()
        composeRule.onNodeWithTag("main_bottom_My").performClick()
        composeRule.onNodeWithTag("my_stat_following").assertTextEquals("2", "Following")
        composeRule.onNodeWithTag("my_tab_Votes").performClick()
        composeRule.onNodeWithTag("my_menu_button").performClick()
        composeRule.onNodeWithTag("my_logout").performClick()
        composeRule.onNodeWithTag("logout_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("logout_cancel").performClick()
        composeRule.onNodeWithTag("my_page_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("my_menu_button").performClick()
        composeRule.onNodeWithTag("my_logout").performClick()
        composeRule.onNodeWithTag("logout_confirm").performClick()
        composeRule.onNodeWithText("Login").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_navigation").assertDoesNotExist()
        login()
        composeRule.onNodeWithTag("main_bottom_Home").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_My").performClick()
        composeRule.onNodeWithTag("my_tab_Wishes").assertIsDisplayed()
        composeRule.onNodeWithTag("my_stat_following").assertTextEquals("3", "Following")
    }

    @Test
    fun logoutRemovesMainBackStack() {
        login()
        composeRule.onNodeWithTag("main_bottom_My").performClick()
        composeRule.onNodeWithTag("my_menu_button").performClick()
        composeRule.onNodeWithTag("my_logout").performClick()
        composeRule.onNodeWithTag("logout_confirm").performClick()
        composeRule.onNodeWithText("Login").assertIsDisplayed()
        val activity = composeRule.activity
        pressBackUnconditionally()
        composeRule.waitUntil(5_000) { activity.isFinishing || activity.isDestroyed }
        assertTrue(activity.isFinishing || activity.isDestroyed)
    }

    @Test
    fun systemBackDismissesLogoutDialogAndStaysOnMyPage() {
        login()
        composeRule.onNodeWithTag("main_bottom_My").performClick()
        composeRule.onNodeWithTag("my_menu_button").performClick()
        composeRule.onNodeWithTag("my_logout").performClick()
        composeRule.onNodeWithTag("logout_dialog").assertIsDisplayed()
        pressBack()
        composeRule.onNodeWithTag("logout_dialog").assertDoesNotExist()
        composeRule.onNodeWithTag("my_page_screen").assertIsDisplayed()
    }

    @Test
    fun logoutClearsHiddenWishFromTheNextLoginSession() {
        login()
        val id = MockFeedRepository.AIRPODS_ID
        composeRule.onNodeWithTag("wish_menu_$id").performClick()
        composeRule.onNodeWithTag("wish_not_interested_$id").performClick()
        composeRule.onNodeWithTag("wish_card_$id").assertDoesNotExist()
        composeRule.onNodeWithTag("main_bottom_My").performClick()
        composeRule.onNodeWithTag("my_menu_button").performClick()
        composeRule.onNodeWithTag("my_logout").performClick()
        composeRule.onNodeWithTag("logout_confirm").performClick()
        login()
        composeRule.onNodeWithTag("wish_card_$id").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_My").performClick()
        composeRule.onNodeWithTag("my_menu_button").performClick()
        composeRule.onNodeWithTag("my_menu_not_interested").performClick()
        composeRule.onNodeWithTag("not_interested_empty").assertIsDisplayed()
    }

    @Test
    fun systemBackAtHomeRootUsesAndroidDefaultExit() {
        login()
        val activity = composeRule.activity
        pressBackUnconditionally()
        composeRule.waitUntil(5_000) { activity.isFinishing || activity.isDestroyed }
        assertTrue(activity.isFinishing || activity.isDestroyed)
    }
}
