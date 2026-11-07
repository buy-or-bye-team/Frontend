package com.example.buyorbye.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.espresso.Espresso.pressBack
import com.example.buyorbye.data.feed.FeedSortOption
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

class SortBottomSheetTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun sixOptionsAreSingleChoiceAndOnlyApplyCommitsPendingSort() {
        var appliedSort by mutableStateOf(FeedSortOption.EndingSoon)
        var visible by mutableStateOf(true)

        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                if (visible) {
                    SortBottomSheet(
                        appliedSort = appliedSort,
                        onApply = {
                            appliedSort = it
                            visible = false
                        },
                        onDismiss = { visible = false },
                    )
                }
            }
        }

        composeRule.onNodeWithText("Sort by").assertIsDisplayed()
        listOf(
            "Ending soon",
            "Newest",
            "Most votes",
            "Fewest votes",
            "Price: high to low",
            "Price: low to high",
        ).forEach { composeRule.onNodeWithText(it).assertIsDisplayed() }
        composeRule.onAllNodesWithText("Apply").assertCountEquals(1)
        composeRule.onNodeWithTag("sort_option_EndingSoon").assertIsSelected()

        composeRule.onNodeWithTag("sort_option_Newest").performClick().assertIsSelected()
        composeRule.runOnIdle { assertEquals(FeedSortOption.EndingSoon, appliedSort) }

        composeRule.onNodeWithTag("sort_apply").performClick()
        composeRule.runOnIdle {
            assertEquals(FeedSortOption.Newest, appliedSort)
            assertFalse(visible)
        }
    }

    @Test
    fun systemBackDismissesWithoutApplyingPendingSort() {
        var appliedSort by mutableStateOf(FeedSortOption.EndingSoon)
        var visible by mutableStateOf(true)

        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                if (visible) {
                    SortBottomSheet(
                        appliedSort = appliedSort,
                        onApply = { appliedSort = it },
                        onDismiss = { visible = false },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("sort_option_PriceHighToLow").performClick()
        pressBack()
        composeRule.waitUntil(timeoutMillis = 5_000) { !visible }
        composeRule.runOnIdle {
            assertEquals(FeedSortOption.EndingSoon, appliedSort)
            assertFalse(visible)
        }
    }
}
