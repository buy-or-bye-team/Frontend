package com.example.buyorbye.ui.points

import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class PointsScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun displaysMockBalanceStatsAndFiveHistoryItems() {
        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                PointsScreen(data = PointsMockData.sample, onBack = {})
            }
        }

        composeRule.onNodeWithText("My points").assertIsDisplayed()
        composeRule.onNodeWithText("200 P").assertIsDisplayed()
        composeRule.onNodeWithText("+000P").assertIsDisplayed()
        composeRule.onNodeWithText("-000P").assertIsDisplayed()
        composeRule.onNodeWithText("Point history").assertIsDisplayed()

        PointsMockData.sample.history.forEachIndexed { index, item ->
            composeRule.onNodeWithTag("points_content").performScrollToIndex(index + 3)
            composeRule.onNodeWithTag("points_history_row_$index").assertIsDisplayed()
            composeRule.onNodeWithText(item.date).assertIsDisplayed()
            if (item.event == "Posted a wishlist") {
                composeRule.onNodeWithText(item.event).assertIsDisplayed()
                composeRule.onNodeWithText(item.amount).assertIsDisplayed()
            }
        }
        assertEquals(5, PointsMockData.sample.history.size)
    }

    @Test
    fun backButtonInvokesCallback() {
        var backCount = 0
        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                PointsScreen(data = PointsMockData.sample, onBack = { backCount++ })
            }
        }

        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.runOnIdle { assertEquals(1, backCount) }
    }

    @Test
    fun smallScreenCanScrollToLastHistoryItem() {
        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                PointsScreen(
                    data = PointsMockData.sample,
                    onBack = {},
                    modifier = Modifier.height(320.dp),
                )
            }
        }

        composeRule.onNodeWithTag("points_content").performScrollToIndex(7)
        composeRule.onNodeWithTag("points_history_row_4").assertIsDisplayed()
        composeRule.onNodeWithText("2026.11.01").assertIsDisplayed()
    }
}
