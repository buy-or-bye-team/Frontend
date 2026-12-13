package com.example.buyorbye.ui.home

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.buyorbye.data.feed.*
import com.example.buyorbye.ui.navigation.MainNavigation
import com.example.buyorbye.ui.navigation.MockSessionViewModel
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ReportedAuthorIntegrationTest {
    @get:Rule val rule = createComposeRule()
    private val a1 = MockFeedRepository.AIRPODS_ID
    private val a2 = "second-mina-wish"
    private val b = MockFeedRepository.MECHANICAL_KEYBOARD_ID
    private lateinit var owner: MockSessionViewModel
    private lateinit var ownedCommentId: String
    private lateinit var model: HomeFeedViewModel

    private fun show(legacyAuthor: Boolean = false) {
        owner = MockSessionViewModel()
        if (!owner.session.follow.isFollowing("mina")) owner.session.follow.toggle("mina")
        val original = MockFeedRepository()
        val wish = original.getWishes().first { it.id == a1 }
            .copy(authorUserId = if (legacyAuthor) null else "mina", localVote = VoteChoice.Buy)
        val feed = object : FeedRepository by original {
            override fun getWishes() = listOf(wish,
                wish.copy(id = a2, title = "Second mina wish"),
                wish.copy(id = "mina-review", title = "Mina reviewed item", purchaseStatus = PurchaseStatus.Bought),
                original.getWishes().first { it.id == b })
        }
        val comments = MockCommentRepository()
        comments.addComment(a1, "nickname", "My retained comment")?.let { comments.attachLocalAuthor(it, MockViewerId); ownedCommentId = it.id }
        model = HomeFeedViewModel(feed, comments)
        rule.setContent { BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
            MainNavigation({}, homeViewModel = model, sessionOwner = owner)
        } }
    }
    private fun card(id: String) {
        rule.onNodeWithTag("wish_feed").performScrollToKey(id)
        rule.onNodeWithTag("wish_card_$id").assertIsDisplayed()
    }
    private fun report(id: String = a1) {
        card(id)
        rule.onNodeWithTag("wish_menu_$id").performClick()
        rule.onNodeWithTag("wish_report_$id").performClick()
        rule.onNodeWithTag("report_confirm").assertIsEnabled()
        rule.onNodeWithTag("report_reason").assertDoesNotExist()
        rule.onNodeWithTag("report_confirm").performClick()
    }
    private fun myMenu(tag: String) {
        rule.onNodeWithTag("main_bottom_My").performClick()
        rule.onNodeWithTag("my_menu_button").performClick()
        rule.onNodeWithTag(tag).performClick()
    }

    @Test fun twoAuthorWishesDisappearFromBothHomeTabsWithoutAddingHiddenRecords() {
        show(); card(a1); card(a2)
        rule.onNodeWithTag("wish_feed").performScrollToKey("scope")
        rule.onNodeWithTag("scope_Following").performClick(); card(a1); card(a2)
        rule.onNodeWithTag("wish_feed").performScrollToKey("scope")
        rule.onNodeWithTag("scope_All").performClick()
        report()
        rule.onNodeWithTag("wish_card_$a1").assertDoesNotExist()
        rule.onNodeWithTag("wish_card_$a2").assertDoesNotExist()
        card(b)
        rule.onNodeWithTag("wish_feed").performScrollToKey("scope")
        rule.onNodeWithTag("scope_Following").performClick()
        rule.onNodeWithTag("wish_card_$a1").assertDoesNotExist()
        rule.onNodeWithTag("wish_card_$a2").assertDoesNotExist()
        rule.runOnIdle {
            assertEquals(setOf("mina"), owner.session.interactions.reportedUserIds)
            assertTrue(owner.session.interactions.hiddenIds.isEmpty())
            assertEquals(4, model.uiState.value.allWishes.size)
        }
        com.example.buyorbye.ui.c3Screenshot(rule, "pr5-two-wish-author-filter")
    }

    @Test fun personalRowsDisappearButCommentsDirectDetailAndProfileInformationRemainReachable() {
        show()
        rule.runOnIdle { owner.session.interactions.toggleLiked(a1); owner.session.interactions.hide(a2) }
        myMenu("my_menu_liked")
        rule.onNodeWithTag("liked_wish_$a1").assertIsDisplayed()
        rule.onNodeWithTag("my_subscreen_back").performClick()
        rule.onNodeWithTag("my_tab_Votes").performScrollTo().performClick()
        rule.onNodeWithTag("my_vote_row_$a1").assertIsDisplayed()
        rule.onNodeWithTag("my_menu_button").performClick()
        rule.onNodeWithTag("my_menu_not_interested").performClick()
        rule.onNodeWithTag("hidden_wish_$a2").assertIsDisplayed()
        rule.onNodeWithTag("my_subscreen_back").performClick()
        rule.onNodeWithTag("main_bottom_Home").performClick()
        report()
        myMenu("my_menu_liked")
        rule.onNodeWithTag("liked_wish_$a1").assertDoesNotExist()
        rule.onNodeWithTag("my_subscreen_back").performClick()
        rule.onNodeWithTag("my_tab_Votes").performScrollTo().performClick()
        rule.onNodeWithTag("my_vote_row_$a1").assertDoesNotExist()
        rule.onNodeWithTag("my_menu_button").performClick()
        rule.onNodeWithTag("my_menu_not_interested").performClick()
        rule.onNodeWithTag("not_interested_empty").assertIsDisplayed()
        rule.onNodeWithTag("my_subscreen_back").performClick()
        rule.onNodeWithTag("my_menu_button").performClick()
        rule.onNodeWithTag("my_menu_comments").performClick()
        rule.onNodeWithText("My retained comment").assertIsDisplayed()
        rule.onNodeWithTag("comment_product_$ownedCommentId").performClick()
        rule.onNodeWithText("Wish details").assertIsDisplayed()
        rule.onNodeWithTag("detail_wish_author_name").performScrollTo().performClick()
        rule.onNodeWithTag("user_profile_uid_mina").assertExists()
        rule.onNodeWithTag("user_profile_follow").assertIsDisplayed()
        rule.onNodeWithTag("user_profile_wishes_empty").assertIsDisplayed()
        rule.onNodeWithTag("user_profile_tab_Reviews").performClick()
        rule.onAllNodes(hasTestTag("user_profile_review_profile-review-airpods")).assertCountEquals(0)
        rule.onNodeWithTag("user_profile_back").performClick()
        rule.onNodeWithText("Wish details").assertIsDisplayed()
        rule.runOnIdle {
            assertEquals(setOf(a1), owner.session.interactions.likedIds)
            assertEquals(setOf(a2), owner.session.interactions.hiddenIds)
            assertEquals(VoteChoice.Buy, model.uiState.value.allWishes.first { it.id == a1 }.localVote)
        }
        com.example.buyorbye.ui.c3Screenshot(rule, "pr5-comment-direct-detail-preserved")
    }

    @Test fun profileBothListsArePopulatedBeforeReportAndEmptyAfterWithoutUnfollow() {
        show(); card(a1)
        rule.onNodeWithTag("wish_author_name_$a1").performClick()
        rule.onNodeWithTag("user_profile_wish_$a1").assertExists()
        rule.onNodeWithTag("user_profile_tab_Reviews").performClick()
        rule.onNodeWithTag("user_profile_review_profile-review-airpods").assertExists()
        rule.onNodeWithTag("user_profile_back").performClick()
        report()
        rule.runOnIdle { assertTrue(owner.session.follow.isFollowing("mina")) }
        myMenu("my_menu_comments")
        rule.onNodeWithTag("comment_product_$ownedCommentId").performClick()
        rule.onNodeWithTag("detail_wish_author_name").performScrollTo().performClick()
        rule.onNodeWithTag("user_profile_tab_Wishes").performClick()
        rule.onNodeWithTag("user_profile_wishes_empty").assertIsDisplayed()
        rule.onNodeWithTag("user_profile_tab_Reviews").performClick()
        rule.onNodeWithTag("user_profile_review_profile-review-airpods").assertDoesNotExist()
        rule.onNodeWithTag("user_profile_uid_mina").assertExists()
        rule.onNodeWithTag("user_profile_follow").assertIsDisplayed()
        com.example.buyorbye.ui.c3Screenshot(rule, "pr5-profile-rows-empty-user-retained")
    }

    @Test fun reportedAuthorDuplicateGuardRemainsAfterRestoreAndRefollow() {
        show()
        card(a1)
        rule.onNodeWithTag("wish_menu_$a1").performClick()
        rule.onNodeWithTag("wish_report_$a1").performClick()
        rule.onNodeWithTag("report_reason").assertDoesNotExist()
        rule.onNodeWithTag("report_cancel").performClick()
        rule.runOnIdle { assertTrue(owner.session.interactions.reportedUserIds.isEmpty()) }
        report()
        rule.runOnIdle {
            owner.session.interactions.restore(a2)
            owner.session.follow.toggle("mina"); owner.session.follow.toggle("mina")
            val wish = model.uiState.value.allWishes.first { it.id == a1 }
            assertEquals("You already reported this wish.", owner.session.interactions.report(wish, "Spam").exceptionOrNull()?.message)
            assertEquals(setOf(a1), owner.session.interactions.reportedIds)
            assertEquals(setOf("mina"), owner.session.interactions.reportedUserIds)
            assertTrue(owner.session.interactions.hiddenIds.isEmpty())
        }
        rule.onNodeWithTag("wish_card_$a1").assertDoesNotExist()
        rule.onNodeWithTag("wish_card_$a2").assertDoesNotExist()
    }
}
