package com.example.buyorbye.ui.my

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import com.example.buyorbye.data.feed.MockFeedRepository
import com.example.buyorbye.data.personal.HiddenEntry
import com.example.buyorbye.data.personal.HiddenRecord
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class WishListsScreenTest {
    @get:Rule val rule = createComposeRule()
    private val repository = MockFeedRepository()
    private val wishes = repository.getWishes().mapIndexed { index, wish ->
        if (index == 0) wish.copy(title = "A longer product title that wraps into a second line")
        else wish
    }

    @Test
    fun likedRowsKeepTextAndButtonSeparateAndScrollOnSmallScreen() {
        rule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                Box(Modifier.height(320.dp)) {
                    LikedScreen(wishes, repository.referenceTime, onBack = {}, onWishClick = {})
                }
            }
        }
        val id = wishes.first().id
        rule.onNodeWithTag("liked_count").assertTextEquals("4 wishes you hearted")
        val title = rule.onNodeWithTag("wish_list_title_$id", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val meta = rule.onNodeWithTag("wish_list_meta_$id", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val deadline = rule.onNodeWithTag("wish_list_deadline_$id", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val action = rule.onNodeWithTag("liked_vote_$id").fetchSemanticsNode().boundsInRoot
        assertTrue(title.bottom < meta.top)
        assertTrue(meta.bottom < deadline.top)
        assertTrue(title.right <= action.left)
        rule.onNodeWithTag("liked_list").performScrollToIndex(wishes.lastIndex)
        rule.onNodeWithTag("liked_wish_${wishes.last().id}").assertIsDisplayed()
    }

    @Test
    fun hiddenRowsKeepMutedLayoutAndUndoButtonSeparateOnSmallScreen() {
        rule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                Box(Modifier.height(320.dp)) {
                    val entries = wishes.map { HiddenEntry(HiddenRecord(it.id, 0), it) }
                    HiddenWishesContent(entries, onBack = {}, onRestore = {}, referenceTime = repository.referenceTime)
                }
            }
        }
        val id = wishes.first().id
        rule.onNodeWithTag("not_interested_count").assertTextEquals("4 hidden wishes")
        val title = rule.onNodeWithTag("wish_list_title_$id", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val meta = rule.onNodeWithTag("wish_list_meta_$id", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val deadline = rule.onNodeWithTag("wish_list_deadline_$id", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val action = rule.onNodeWithTag("restore_wish_$id").fetchSemanticsNode().boundsInRoot
        assertTrue(title.bottom < meta.top)
        assertTrue(meta.bottom < deadline.top)
        assertTrue(title.right <= action.left)
        rule.onNodeWithTag("not_interested_list").performScrollToIndex(wishes.lastIndex)
        rule.onNodeWithTag("hidden_wish_${wishes.last().id}").assertIsDisplayed()
    }
}
