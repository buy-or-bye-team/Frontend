package com.example.buyorbye.ui.navigation

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import org.junit.Rule
import org.junit.Test

class MainNavigationShellTest {
    @get:Rule val rule = createComposeRule()

    @Test fun tabsRestoreLocalScreenStateAndChildHidesBar() {
        var child by mutableStateOf(false)
        rule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                var selected by rememberSaveable { mutableStateOf(MainTab.Home) }
                val screens = rememberSaveableStateHolder()
                MainNavigationShell(selected, !child, { selected = it }) { padding ->
                    screens.SaveableStateProvider(selected) {
                        var text by rememberSaveable { mutableStateOf("") }
                        TextField(text, { text = it }, Modifier.padding(padding)
                            .consumeWindowInsets(padding).testTag("local_query"))
                    }
                }
            }
        }
        rule.onNodeWithTag("main_bottom_Friends").performClick().assertIsSelected()
        rule.onNodeWithTag("local_query").performTextInput("kept")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        rule.onNodeWithTag("main_bottom_My").performClick().assertIsSelected()
        rule.onNodeWithTag("main_bottom_Friends").performClick()
        rule.onNodeWithTag("local_query").assertTextContains("kept")
        rule.onAllNodesWithTag("main_bottom_navigation").assertCountEquals(1)
        rule.runOnIdle { child = true }
        rule.onNodeWithTag("main_bottom_navigation").assertDoesNotExist()
        rule.runOnIdle { child = false }
        rule.onNodeWithTag("main_bottom_Friends").assertIsSelected()
    }

    @Test fun differentSessionKeyStartsAtHomeWithoutPriorTabState() {
        var uid by mutableStateOf("first")
        rule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                key(uid) {
                    var selected by rememberSaveable { mutableStateOf(MainTab.Home) }
                    MainNavigationShell(selected, true, { selected = it }) { Text(uid) }
                }
            }
        }
        rule.onNodeWithTag("main_bottom_My").performClick().assertIsSelected()
        rule.runOnIdle { uid = "second" }
        rule.onNodeWithTag("main_bottom_Home").assertIsSelected()
        rule.onNodeWithText("second").assertIsDisplayed()
    }
}
