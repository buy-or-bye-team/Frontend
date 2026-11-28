package com.example.buyorbye.ui.review

import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso.pressBack
import com.example.buyorbye.data.review.PurchaseReviewInput
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class PurchaseReviewScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private fun showScreen(onBack: () -> Unit = {}, modifier: Modifier = Modifier) {
        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                PurchaseReviewScreen(PurchaseReviewMockData.product, onBack, modifier)
            }
        }
    }

    @Test
    fun initialScreenHasNoChoiceAndZeroRating() {
        showScreen()
        composeRule.onNodeWithText("Review").assertIsDisplayed()
        composeRule.onNodeWithText("AirPods Pro (2nd gen)").assertIsDisplayed()
        composeRule.onNodeWithText("Result: Buy 62%").assertIsDisplayed()
        composeRule.onNodeWithTag("review_choice_Bought").assertIsNotSelected()
        composeRule.onNodeWithTag("review_choice_DidNot").assertIsNotSelected()
        composeRule.onNodeWithText("Satisfaction").assertDoesNotExist()
        composeRule.onNodeWithTag("review_input").assertDoesNotExist()
        composeRule.onNodeWithTag("review_submit").assertIsEnabled()
    }

    @Test
    fun choicesAreExclusiveAndRatingSupportsOneThroughFive() {
        showScreen()
        composeRule.onNodeWithTag("review_choice_Bought").performClick().assertIsSelected()
        composeRule.onNodeWithText("Satisfaction").assertIsDisplayed()
        composeRule.onNodeWithTag("review_input").assertIsDisplayed()
        composeRule.onNodeWithText("0 / 5").assertIsDisplayed()
        composeRule.onNodeWithTag("review_choice_DidNot").performClick().assertIsSelected()
        composeRule.onNodeWithTag("review_choice_Bought").assertIsNotSelected()
        composeRule.onNodeWithText("Satisfaction").assertDoesNotExist()
        composeRule.onNodeWithTag("review_input").assertDoesNotExist()
        composeRule.onNodeWithTag("review_choice_Bought").performClick()
        for (score in 1..5) {
            composeRule.onNodeWithTag("review_star_$score").performClick().assertIsSelected()
            composeRule.onNodeWithText("$score / 5").assertIsDisplayed()
        }
    }

    @Test
    fun reviewLimitsUnicodeCodePointsWithoutSplittingEmoji() {
        showScreen()
        composeRule.onNodeWithTag("review_choice_Bought").performClick()
        val allowed = "가".repeat(199) + "😀"
        composeRule.onNodeWithTag("review_input").performTextInput(allowed + "X")
        composeRule.onNodeWithTag("review_input").assertTextEquals(allowed)
    }

    @Test
    fun validationAndSuccessfulSubmissionStayOnScreen() {
        showScreen()
        composeRule.onNodeWithTag("review_submit").performClick()
        composeRule.onNodeWithText("Choose whether you bought it.").assertIsDisplayed()

        composeRule.onNodeWithTag("review_choice_Bought").performClick()
        composeRule.onNodeWithTag("review_submit").performClick()
        composeRule.onNodeWithText("Select a satisfaction rating.").assertIsDisplayed()

        composeRule.onNodeWithTag("review_star_4").performClick()
        composeRule.onNodeWithTag("review_input").performTextInput("   ")
        composeRule.onNodeWithTag("review_submit").performClick()
        composeRule.onNodeWithText("Write a review.").assertIsDisplayed()

        composeRule.onNodeWithTag("review_input").performTextClearance()
        composeRule.onNodeWithTag("review_input").performTextInput("Sounds great!")
        composeRule.onNodeWithTag("review_submit").performClick()
        composeRule.onNodeWithText("Review submitted.").assertIsDisplayed()
        composeRule.onNodeWithTag("review_submit").assertIsNotEnabled()
        composeRule.onNodeWithTag("review_choice_DidNot").assertIsNotEnabled()
        composeRule.onNodeWithTag("review_star_4").assertIsNotEnabled()
        composeRule.onNodeWithTag("review_input").assertIsNotEnabled()
        composeRule.onNodeWithText("Review").assertIsDisplayed()
    }

    @Test
    fun didNotCanSubmitWithoutRatingOrReview() {
        showScreen()
        composeRule.onNodeWithTag("review_choice_DidNot").performClick()
        composeRule.onNodeWithText("Satisfaction").assertDoesNotExist()
        composeRule.onNodeWithTag("review_input").assertDoesNotExist()
        composeRule.onNodeWithTag("review_submit").performClick()
        composeRule.onNodeWithText("Review submitted.").assertIsDisplayed()
        composeRule.onNodeWithTag("review_submit").assertIsNotEnabled()
        composeRule.onNodeWithTag("review_choice_Bought").assertIsNotEnabled()
    }

    @Test
    fun switchingBackToBoughtRestoresRatingAndReview() {
        showScreen()
        composeRule.onNodeWithTag("review_choice_Bought").performClick()
        composeRule.onNodeWithTag("review_star_3").performClick()
        composeRule.onNodeWithTag("review_input").performTextInput("Worth it 😀")
        composeRule.onNodeWithTag("review_choice_DidNot").performScrollTo().performClick()
        composeRule.onNodeWithText("Satisfaction").assertDoesNotExist()
        composeRule.onNodeWithTag("review_input").assertDoesNotExist()
        composeRule.onNodeWithTag("review_choice_Bought").performClick()
        composeRule.onNodeWithText("3 / 5").assertIsDisplayed()
        composeRule.onNodeWithTag("review_input").assertTextEquals("Worth it 😀")
        composeRule.onNodeWithTag("review_choice_DidNot").performScrollTo().performClick()
        composeRule.onNodeWithTag("review_submit").performClick()
        composeRule.onNodeWithText("Review submitted.").assertIsDisplayed()
    }

    @Test
    fun editingServerReviewPrefillsFractionalRatingAndClearsHiddenFieldsOnDidNot() {
        val existing = PurchaseReviewInput(true, 3.5f, "Saved review")
        var submitted: PurchaseReviewInput? = null
        composeRule.setContent {
            PurchaseReviewScreen(PurchaseReviewProduct("Server wish", "Buy 2 · Bye 1"), onBack = {},
                initial = existing, onSubmit = { submitted = it })
        }
        composeRule.onNodeWithTag("review_choice_Bought").assertIsSelected()
        composeRule.onNodeWithText("3.5 / 5").assertIsDisplayed()
        composeRule.onNodeWithTag("review_input").assertTextEquals("Saved review")
        composeRule.onNodeWithTag("review_choice_DidNot").performScrollTo().performClick()
        composeRule.onNodeWithTag("review_submit").performScrollTo().performClick()
        composeRule.runOnIdle { assertEquals(PurchaseReviewInput(false, 0f, ""), submitted) }
        composeRule.onNodeWithText("Review submitted.").assertDoesNotExist()
    }

    @Test
    fun backCallbackAndSmallScreenScrollWork() {
        var backCount = 0
        showScreen(onBack = { backCount++ }, modifier = Modifier.height(320.dp))
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.runOnIdle { assertEquals(1, backCount) }
        composeRule.onNodeWithTag("review_choice_Bought").performClick()
        composeRule.onNodeWithTag("review_submit").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("review_input").assertIsDisplayed()
    }

    @Test
    fun dirtyBackUsesSharedDialogAndKeepsDraftUntilDiscard() {
        var backCount = 0
        showScreen(onBack = { backCount++ })
        composeRule.onNodeWithTag("review_choice_Bought").performClick()
        composeRule.onNodeWithTag("review_star_3").performClick()
        composeRule.onNodeWithTag("review_input").performTextInput("Keep this draft")
        composeRule.onNodeWithTag("review_back").performClick()
        composeRule.onNodeWithTag("review_discard_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Discard review?").assertIsDisplayed()
        composeRule.onNodeWithText("Your review changes will be lost.").assertIsDisplayed()
        composeRule.onNodeWithTag("review_discard_cancel").assertTextEquals("Keep editing")
            .performClick()
        composeRule.onNodeWithTag("review_input").assertTextEquals("Keep this draft")
        composeRule.runOnIdle { assertEquals(0, backCount) }
        composeRule.onNodeWithTag("review_back").performClick()
        pressBack()
        composeRule.onNodeWithTag("review_discard_dialog").assertDoesNotExist()
        composeRule.onNodeWithTag("review_input").assertTextEquals("Keep this draft")
        composeRule.onNodeWithTag("review_back").performClick()
        composeRule.onNodeWithTag("review_discard_confirm").assertTextEquals("Discard")
            .performClick()
        composeRule.runOnIdle { assertEquals(1, backCount) }
    }
}
