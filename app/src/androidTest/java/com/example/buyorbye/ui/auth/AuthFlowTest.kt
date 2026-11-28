package com.example.buyorbye.ui.auth

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso.pressBack
import com.example.buyorbye.MainActivity
import org.junit.Rule
import org.junit.Test

class AuthFlowTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun loginSignUpAndAppBarBackNavigationWork() {
        composeRule.onNodeWithText("Login").assertIsDisplayed()
        composeRule.onNodeWithTag("login_sign_up").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithContentDescription("Back")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("Back").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithText("Login").assertIsDisplayed()
    }

    @Test
    fun systemBackFromSignUpReturnsToLogin() {
        composeRule.onNodeWithText("Login").assertIsDisplayed()
        composeRule.onNodeWithTag("login_sign_up").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithContentDescription("Back")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("Back").assertIsDisplayed()

        pressBack()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Login").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Login").assertIsDisplayed()
    }

    @Test
    fun successfulMockLoginOpensHomeFeed() {
        composeRule.onNodeWithContentDescription("Email")
            .performTextInput("home@buyorbye.test")
        composeRule.onNodeWithContentDescription("Password")
            .performTextInput("not-a-real-password")
        composeRule.onNodeWithText("Login").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Buy or Bye").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Buy or Bye").assertIsDisplayed()
        composeRule.onNodeWithText("3 wishes").assertIsDisplayed()
    }
}
