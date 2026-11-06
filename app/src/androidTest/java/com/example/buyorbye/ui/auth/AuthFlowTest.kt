package com.example.buyorbye.ui.auth

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
        composeRule.onNodeWithText("Sign up").performClick()
        composeRule.onNodeWithTag("create_account").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithText("Login").assertIsDisplayed()
    }

    @Test
    fun systemBackFromSignUpReturnsToLogin() {
        composeRule.onNodeWithText("Sign up").performClick()
        composeRule.onNodeWithTag("create_account").assertIsDisplayed()

        pressBack()

        composeRule.onNodeWithText("Login").assertIsDisplayed()
    }
}
