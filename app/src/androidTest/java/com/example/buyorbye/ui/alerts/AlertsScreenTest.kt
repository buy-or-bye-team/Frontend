package com.example.buyorbye.ui.alerts

import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.click
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AlertsScreenTest {
    @get:Rule val composeRule = createComposeRule()
    @Test fun firebaseAlertHasNoViewWishButtonAndKeepsReadAndResultExpansion() {
        val alert = com.example.buyorbye.data.alerts.InboxAlert(
            com.example.buyorbye.data.alerts.AlertReceipt("result", "viewer", 0, false),
            com.example.buyorbye.data.alerts.AlertBody("RESULT", "author", "Nickname", "wish", "Result received", "BUY", "BOUGHT", 4.0, "Useful"),
            accessibleWishId = "wish")
        var reads = 0
        composeRule.setContent { BuyOrByeTheme {
            FirebaseAlertsContent(com.example.buyorbye.data.alerts.InboxState.Content(listOf(alert)), emptyMap(),
                java.time.format.DateTimeFormatter.ISO_INSTANT.withZone(java.time.ZoneOffset.UTC), {}, { reads++ }, {})
        } }
        composeRule.onNodeWithText("View wish").assertDoesNotExist()
        composeRule.onNodeWithTag("alert_row_result").performClick()
        composeRule.onNodeWithTag("alert_result_card_result", useUnmergedTree = true).assertExists()
        composeRule.runOnIdle { assertEquals(1, reads) }
    }

    private fun showScreen(modifier: Modifier = Modifier) {
        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                AlertsScreen(AlertsMockData.alerts, modifier)
            }
        }
    }

    private fun readState(id: String, value: String) =
        composeRule.onNodeWithTag("alert_row_$id")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, value))

    @Test
    fun initialScreenIsSimpleWithoutModeControlOrResultCards() {
        showScreen()
        composeRule.onAllNodesWithText("Alerts").assertCountEquals(2)
        composeRule.onNodeWithTag("alerts_mode_control").assertDoesNotExist()
        composeRule.onAllNodesWithText("Tap to see the result", useUnmergedTree = true)
            .assertCountEquals(0)
        listOf("result-mina", "result-joon", "result-theo").forEach { id ->
            composeRule.onNodeWithTag("alert_result_card_$id", useUnmergedTree = true).assertDoesNotExist()
            composeRule.onNodeWithTag("alert_chevron_$id", useUnmergedTree = true)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Chevron right")))
        }
    }

    @Test
    fun firstResultExpandsAndCollapsesWhileStayingRead() {
        showScreen()
        readState("result-mina", "Unread")
        composeRule.onNodeWithTag("alert_unread_dot_result-mina", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("alert_row_result-mina").performClick()
        composeRule.onNodeWithTag("alert_result_card_result-mina", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("alert_chevron_result-mina", useUnmergedTree = true)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Chevron up")))
        composeRule.onNodeWithText("Bought it", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("4/5", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("alert_rating_stars_result-mina", useUnmergedTree = true)
            .assertExists()
        composeRule.onNodeWithText("You voted Buy · matched the result", useUnmergedTree = true).assertExists()
        readState("result-mina", "Read")
        composeRule.onNodeWithTag("alert_unread_dot_result-mina", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("alert_chevron_result-mina", useUnmergedTree = true)
            .performTouchInput { click() }
        composeRule.onNodeWithTag("alert_result_card_result-mina", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("alert_chevron_result-mina", useUnmergedTree = true)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Chevron right")))
        readState("result-mina", "Read")
    }

    @Test
    fun resultCardsExpandIndependentlyAndShowMatchedAndUnmatchedData() {
        showScreen()
        composeRule.onNodeWithTag("alert_row_result-mina").performClick()
        composeRule.onNodeWithTag("alert_row_result-joon").performScrollTo().performClick()
        composeRule.onNodeWithTag("alert_result_card_result-mina", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("alert_result_card_result-joon", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("Didn't buy", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("You voted Bye · matched the result", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("alert_rating_stars_result-joon", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("alerts_list").performScrollToIndex(2)
        composeRule.onNodeWithTag("alert_row_result-theo").performClick()
        composeRule.onNodeWithTag("alert_result_card_result-theo", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("You voted Bye · unmatched the result", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("\"The sound quality was better than expected.\"", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("alert_rating_stars_result-theo", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("5/5", useUnmergedTree = true).assertExists()
    }

    @Test
    fun zeroRatingOmitsStarsAndScoreWhileKeepingTheSavedResult() {
        val saved = requireNotNull(AlertsMockData.alerts.single { it.id == "result-joon" }.resultDetail)
        composeRule.setContent { AlertsResultCard(saved.copy(rating = 0), "result") }
        composeRule.onNodeWithTag("alert_rating_stars_result").assertDoesNotExist()
        composeRule.onNodeWithText("0/5").assertDoesNotExist()
        composeRule.onNodeWithText("Didn't buy").assertIsDisplayed()
        composeRule.onNodeWithText(saved.review, substring = true).assertIsDisplayed()
    }

    @Test
    fun expandedCardAlignsWithMessageToTheRightOfBadge() {
        showScreen()
        composeRule.onNodeWithTag("alert_row_result-mina").performClick()
        val badge = composeRule.onNodeWithTag("alert_badge_result-mina", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val message = composeRule.onNodeWithTag("alert_message_result-mina", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val card = composeRule.onNodeWithTag("alert_result_card_result-mina", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(card.left > badge.right)
        assertTrue(card.left >= message.left - 1.dp)
        assertTrue(card.top > message.bottom)
    }

    @Test
    fun onlyActorNicknamesHaveBoldSpans() {
        showScreen()
        listOf("result-mina", "result-joon", "result-theo", "vote-jisoo").forEach { id ->
            composeRule.onNodeWithTag("alerts_list").performScrollToIndex(AlertsMockData.alerts.indexOfFirst { it.id == id })
            val text = composeRule.onNodeWithTag("alert_message_$id", useUnmergedTree = true)
                .fetchSemanticsNode().config[SemanticsProperties.Text].first()
            val actor = AlertsMockData.alerts.first { it.id == id }.actorNickname!!
            assertEquals(actor, text.text.substring(0, actor.length))
            assertEquals(FontWeight.Bold, text.spanStyles.single().item.fontWeight)
            assertEquals(actor.length, text.spanStyles.single().end)
        }
        composeRule.onNodeWithTag("alerts_list").performScrollToIndex(4)
        val endingText = composeRule.onNodeWithTag("alert_message_ending-wish", useUnmergedTree = true)
            .fetchSemanticsNode().config[SemanticsProperties.Text].first()
        assertTrue(endingText.spanStyles.isEmpty())
    }

    @Test
    fun voteAndEndingRemainReadOnlyNotificationsWithoutNavigation() {
        showScreen()
        composeRule.onNodeWithTag("alerts_list").performScrollToIndex(3)
        composeRule.onNodeWithText("@jisoo voted Buy on your wish", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("alert_row_vote-jisoo").performClick()
        readState("vote-jisoo", "Read")
        composeRule.onNodeWithTag("alerts_list").performScrollToIndex(4)
        composeRule.onNodeWithText("Your wish ends in 1 hour", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("alert_row_ending-wish").performClick()
        readState("ending-wish", "Read")
        composeRule.onNodeWithTag("alerts_screen").assertExists()
    }

    @Test
    fun bottomNavigationIsDisplayOnlyAndSmallScreenScrollsToLastAlert() {
        showScreen(modifier = Modifier.height(320.dp))
        composeRule.onNodeWithTag("alerts_bottom_Alerts").assertIsSelected().assertIsDisplayed()
        listOf("Home", "Friends", "My").forEach { item ->
            composeRule.onNodeWithTag("alerts_bottom_$item").assertIsNotSelected()
                .assert(!hasClickAction())
        }
        composeRule.onNodeWithTag("alerts_list").performScrollToIndex(4)
        composeRule.onNodeWithTag("alert_row_ending-wish").assertIsDisplayed()
        composeRule.onNodeWithTag("alerts_bottom_Alerts").assertIsDisplayed()
    }
}
