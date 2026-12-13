package com.example.buyorbye.ui.my

import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.example.buyorbye.data.feed.*
import com.example.buyorbye.data.feed.comment.PURCHASE_RESULT_COMMENT_DELETE_MESSAGE
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Source compilation only in INT-09D; execution requires a separately approved device session. */
class MyCommentsRestrictionScreenTest {
    @get:Rule val rule = createComposeRule()
    private fun row(result: Boolean) = OwnedCommentUiData("owned", MockFeedRepository().getWishes().first()
        .copy(purchaseStatus = if (result) PurchaseStatus.Bought else PurchaseStatus.Voting), "Original comment")
    @Test fun confirmedResultDeleteShowsDarkBottomSnackbarWithoutDeleteOrUndo() {
        var deletes = 0
        rule.setContent { BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
            MyCommentsScreen(listOf(row(true)), {}, {}, serverDelete = { deletes++ }, deleteEnabled = { false })
        } }
        rule.onNodeWithTag("delete_comment_owned").performScrollTo().performClick()
        rule.onNodeWithText(PURCHASE_RESULT_COMMENT_DELETE_MESSAGE).assertIsDisplayed()
        rule.onNodeWithText("Undo").assertDoesNotExist()
        rule.onNodeWithTag("my_comments_count").assertTextEquals("1 comments")
        rule.onNodeWithTag("my_comment_owned").assertExists()
        rule.runOnIdle { assertEquals(0, deletes) }
        val snack = rule.onNodeWithTag("my_comments_snackbar")
        // Material Snackbar's tagged modifier includes its 12dp outer padding. The old
        // y=height/8 sample hit that white padding, not the dark Surface (runtime screenshot).
        rule.mainClock.advanceTimeBy(500) // finish bounded enter animation, no wall-clock sleep
        rule.waitForIdle()
        val pixels = snack.captureToImage().toPixelMap()
        val density = snack.fetchSemanticsNode().layoutInfo.density
        val sampleX = pixels.width / 2
        val sampleY = with(density) { 12.dp.roundToPx() } + 1
        com.example.buyorbye.ui.c3Record("snackbar-background", mapOf(
            "boundsPx" to snack.fetchSemanticsNode().boundsInRoot.toString(),
            "sampleX" to sampleX, "sampleY" to sampleY,
            "sampleArgb" to pixels[sampleX, sampleY].toArgb(), "clockMs" to rule.mainClock.currentTime))
        com.example.buyorbye.ui.c3Screenshot(rule, "snackbar-final")
        assertEquals(Color(0xFF111827).toArgb(), pixels[sampleX, sampleY].toArgb())
        val gap = rule.onNodeWithTag("my_comments_screen").getUnclippedBoundsInRoot().bottom - snack.getUnclippedBoundsInRoot().bottom
        assertTrue(gap >= 0.dp && gap <= 96.dp)
    }
    @Test fun typedRestrictionEventKeepsVotingRowAndDoesNotOfferUndo() {
        var sequence by mutableIntStateOf(0)
        rule.setContent { BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
            MyCommentsScreen(listOf(row(false)), {}, {}, serverDelete = { sequence++ }, restrictionSequence = sequence)
        } }
        rule.onNodeWithTag("delete_comment_owned").performScrollTo().performClick()
        rule.onNodeWithText(PURCHASE_RESULT_COMMENT_DELETE_MESSAGE).assertIsDisplayed()
        rule.onNodeWithTag("my_comments_count").assertTextEquals("1 comments")
        rule.onNodeWithText("Undo").assertDoesNotExist()
    }
}
