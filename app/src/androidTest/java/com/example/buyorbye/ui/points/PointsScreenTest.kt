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
    fun displaysOpeningBalanceAndEmptySessionHistory() {
        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                PointsScreen(data = PointsMockData.sample, onBack = {})
            }
        }

        composeRule.onNodeWithText("My points").assertIsDisplayed()
        composeRule.onNodeWithText("200 P").assertIsDisplayed()
        composeRule.onNodeWithText("+0P").assertIsDisplayed()
        composeRule.onNodeWithText("0P").assertIsDisplayed()
        composeRule.onNodeWithText("Point history").assertIsDisplayed()

        assertEquals(0, PointsMockData.sample.history.size)
        composeRule.onNodeWithText("No point history yet.").assertIsDisplayed()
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
                    data = MockPointState((1..5).map {
                        com.example.buyorbye.data.model.PointHistoryDto("test-$it", -30, "Wish posted $it", it.toLong())
                    }).toUi(java.time.Instant.ofEpochMilli(5), java.time.ZoneOffset.UTC),
                    onBack = {},
                    modifier = Modifier.height(320.dp),
                )
            }
        }

        composeRule.onNodeWithTag("points_content").performScrollToIndex(7)
        composeRule.onNodeWithTag("points_history_row_4").assertIsDisplayed()
        composeRule.onNodeWithText("Wish posted 1").assertIsDisplayed()
    }
}
