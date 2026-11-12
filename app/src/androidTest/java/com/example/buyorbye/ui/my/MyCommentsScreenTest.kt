package com.example.buyorbye.ui.my

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.example.buyorbye.data.feed.MockFeedRepository
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MyCommentsScreenTest {
    @get:Rule val rule = createComposeRule()
    private val wish = MockFeedRepository().getWishes().first()

    private fun show(comments: List<OwnedCommentUiData>) {
        rule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                MyCommentsScreen(comments, onBack = {}, onCommentClick = {})
            }
        }
    }

    @Test
    fun singleCommentKeepsCountAndBubble() {
        show(listOf(OwnedCommentUiData("one", wish, "A useful comment")))
        rule.onNodeWithTag("my_comments_count").assertTextEquals("1 comments")
        rule.onNodeWithTag("comment_product_one").assertIsDisplayed()
        rule.onNodeWithTag("comment_bubble_one").assertIsDisplayed()
        rule.onNodeWithTag("comment_divider_one").assertIsDisplayed()
    }

    @Test
    fun multipleCommentsHaveSpaceAfterDividerAndLongTextWraps() {
        show(listOf(
            OwnedCommentUiData("one", wish, "Short comment"),
            OwnedCommentUiData("two", wish, "This longer comment explains the purchase decision "
                .repeat(5)),
        ))
        rule.onNodeWithTag("my_comments_count").assertTextEquals("2 comments")
        val divider = rule.onNodeWithTag("comment_divider_one").fetchSemanticsNode().boundsInRoot
        val nextProduct = rule.onNodeWithTag("comment_product_two").fetchSemanticsNode().boundsInRoot
        val shortBubble = rule.onNodeWithTag("comment_bubble_one").fetchSemanticsNode().boundsInRoot
        val longBubble = rule.onNodeWithTag("comment_bubble_two").fetchSemanticsNode().boundsInRoot
        assertTrue(nextProduct.top > divider.bottom)
        assertTrue(longBubble.height > shortBubble.height)
    }
}
