package com.example.buyorbye.ui.my

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.example.buyorbye.ui.profile.UserProfileReviewUiData
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs

class MyPageEmptyStateTest {
    @get:Rule val rule = createComposeRule()
    @Test fun restoredLegacyReviewsValueUsesWishesAndExactlyTwoTabsEvenWithReviewProjection() {
        // Legacy rememberSaveable(mutableStateOf(...)) restores a MutableState, not an enum.
        val delegate = androidx.compose.runtime.saveable.SaveableStateRegistry(emptyMap()) { true }
        var consumed = false
        val legacyRegistry = object : androidx.compose.runtime.saveable.SaveableStateRegistry by delegate {
            override fun consumeRestored(key: String): Any? = if (!consumed) {
                consumed = true
                mutableStateOf("Reviews")
            } else delegate.consumeRestored(key)
        }
        rule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.runtime.saveable.LocalSaveableStateRegistry provides legacyRegistry
            ) { BuyOrByeTheme { MyPageScreen(empty) } }
        }
        rule.onNodeWithTag("my_tab_Wishes").assertIsSelected()
        rule.onNodeWithTag("my_tab_Votes").assertIsNotSelected()
        rule.onNodeWithTag("my_tab_Reviews").assertDoesNotExist()
        rule.onNodeWithTag("my_tabs").onChildren().assertCountEquals(2)
        assertCentered("No wishes")
    }
    private val empty = MyPageMockData.sample.copy(wishes = emptyList(), votes = emptyList(), reviews = emptyList())
    private fun assertCentered(text: String) {
        rule.onNodeWithText(text).assertIsDisplayed()
        val area = rule.onNodeWithTag("my_empty_region").getUnclippedBoundsInRoot()
        val label = rule.onNodeWithTag("my_empty_message").getUnclippedBoundsInRoot()
        assertTrue(abs(((label.left + label.right) / 2 - (area.left + area.right) / 2).value) < 1f)
        assertTrue(abs(((label.top + label.bottom) / 2 - (area.top + area.bottom) / 2).value) < 1f)
    }
    @Test fun twoSuccessfulEmptyListsUseTextOnlyRemainingAreaAndKeepHeader() {
        rule.setContent { BuyOrByeTheme { MyPageScreen(empty, Modifier.height(700.dp)) } }
        assertCentered("No wishes")
        rule.onNodeWithTag("my_profile_avatar").assertIsDisplayed()
        rule.onNodeWithTag("my_tab_Votes").performScrollTo().performClick(); assertCentered("No votes")
        rule.onNodeWithTag("my_tab_Reviews").assertDoesNotExist()
        rule.onNodeWithText("Add a short bio").assertDoesNotExist()
    }
    @Test fun veryShortScreenCanScrollToTheEmptyListWithoutMovingBottomNavigation() {
        rule.setContent { BuyOrByeTheme { MyPageScreen(empty, Modifier.height(320.dp)) } }
        val bottom = rule.onNodeWithTag("my_bottom_navigation").getUnclippedBoundsInRoot()
        rule.onNodeWithTag("my_empty_message").performScrollTo().assertIsDisplayed()
        assertCentered("No wishes")
        val after = rule.onNodeWithTag("my_bottom_navigation").getUnclippedBoundsInRoot()
        assertTrue(bottom == after)
    }
    @Test fun shortScreenKeepsScrollableHeaderAndTransitionsBetweenEmptyAndRealLists() {
        var data by mutableStateOf(empty)
        rule.setContent { BuyOrByeTheme { MyPageScreen(data, Modifier.height(480.dp)) } }
        assertCentered("No wishes")
        rule.runOnIdle { data = empty.copy(wishes = MyPageMockData.sample.wishes) }
        rule.onNodeWithTag("my_empty_message").assertDoesNotExist()
        rule.onNodeWithText("AirPods Pro (2nd gen)").performScrollTo().assertIsDisplayed()
        rule.runOnIdle { data = empty }; rule.onNodeWithTag("my_tab_Votes").performScrollTo().performClick()
        assertCentered("No votes")
        rule.runOnIdle { data = empty.copy(votes = MyPageMockData.sample.votes) }
        rule.onNodeWithText("My vote: Buy").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("my_empty_message").assertDoesNotExist()
        rule.onNodeWithTag("my_tab_Reviews").assertDoesNotExist()
        rule.runOnIdle { data = data.copy(reviews = listOf(UserProfileReviewUiData("r", "Real review", "Bought", "Good"))) }
        rule.onNodeWithTag("my_tab_Reviews").assertDoesNotExist()
        rule.onNodeWithText("My vote: Buy").assertIsDisplayed()
        rule.runOnIdle { data = empty }; assertCentered("No votes")
    }
}
