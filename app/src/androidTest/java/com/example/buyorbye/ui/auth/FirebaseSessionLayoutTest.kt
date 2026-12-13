package com.example.buyorbye.ui.auth

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class FirebaseSessionLayoutTest {
    @get:Rule val rule = createComposeRule()

    @Test fun offlineErrorActionsRemainVisibleAndInvokeOnlyTheirCallbacks() {
        var retries = 0
        var signOuts = 0
        rule.setContent { BuyOrByeTheme {
            Box(Modifier.size(320.dp, 480.dp)) {
                FirebaseSessionStatusScreen("Offline", { retries++ }, { signOuts++ })
            }
        } }
        rule.onNodeWithText("Retry").assertIsDisplayed().performClick()
        rule.onNodeWithText("Sign out").assertIsDisplayed().performClick()
        rule.runOnIdle { assertEquals(1, retries); assertEquals(1, signOuts) }
    }

    @Test fun offlineErrorActionsFitACompactHeight() {
        rule.setContent { BuyOrByeTheme {
            Box(Modifier.size(320.dp, 240.dp)) { FirebaseSessionStatusScreen("Offline") }
        } }
        rule.onNodeWithText("Retry").assertIsDisplayed()
        rule.onNodeWithText("Sign out").assertIsDisplayed()
    }

    @Test fun checkingSessionDoesNotExposeErrorActions() {
        rule.setContent { BuyOrByeTheme { FirebaseSessionStatusScreen() } }
        rule.onNodeWithTag("read_loading").assertIsDisplayed()
        rule.onNodeWithText("Retry").assertDoesNotExist()
        rule.onNodeWithText("Sign out").assertDoesNotExist()
    }
}
