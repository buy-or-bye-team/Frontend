package com.example.buyorbye.ui.navigation

import androidx.lifecycle.ViewModelProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.espresso.Espresso.closeSoftKeyboard
import com.example.buyorbye.MainActivity
import com.example.buyorbye.data.feed.*
import com.example.buyorbye.data.review.PurchaseReviewInput
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Compile-only in INT-09F-1R-B. No device/ActivityScenario execution is authorized here. */
class MockSessionRecreationTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private fun login() {
        rule.onNodeWithContentDescription("Email").performTextInput("session@buyorbye.test")
        rule.onNodeWithContentDescription("Password").performTextInput("mock-password")
        closeSoftKeyboard(); rule.onNodeWithText("Login").performClick()
        rule.waitUntil(5_000) { runCatching { rule.onNodeWithTag("wish_feed").isDisplayed() }.getOrDefault(false) }
    }
    private fun session() = ViewModelProvider(rule.activity)[MockSessionViewModel::class.java].session

    @Test fun realActivityRecreationKeepsBusinessSessionThenPostingDebitsExistingBalance() {
        login()
        lateinit var original: MockSessionState
        rule.runOnIdle {
            original = session()
            original.home.onVote(MockFeedRepository.AIRPODS_ID, VoteChoice.Buy)
            original.home.onCommentSubmit(MockFeedRepository.AIRPODS_ID, "retained comment")
            original.home.onVote(MockFeedRepository.MECHANICAL_KEYBOARD_ID, VoteChoice.Bye)
            original.follow.toggle("joon"); original.interactions.toggleLiked(MockFeedRepository.AIRPODS_ID)
            original.interactions.hide(MockFeedRepository.MECHANICAL_KEYBOARD_ID)
            assertEquals(230, original.home.uiState.value.pointBalance)
        }
        // Enter New Wish before recreation: exercises the root branch and retained draft owner too.
        rule.onNodeWithTag("new_wish").performClick()
        rule.onNodeWithTag("new_wish_product_name").performTextInput("Retained UAT Wish")
        rule.onNodeWithTag("new_wish_price").performTextInput("10")
        closeSoftKeyboard()
        rule.activityRule.scenario.recreate()
        rule.onNodeWithTag("new_wish_product_name").assertTextContains("Retained UAT Wish")
        rule.onNodeWithTag("new_wish_post").performScrollTo().performClick()
        rule.onNodeWithTag("detail_back").performClick()
        rule.onNodeWithTag("main_bottom_My").performClick()
        rule.onNodeWithText("200 P").assertIsDisplayed()
        rule.runOnIdle {
            assertSame(original, session())
            val state = session().home.uiState.value
            assertEquals(listOf(10, 10, 10, -30), state.points.transactions.map { it.amount })
            assertEquals("retained comment", state.visibleCommentsByWishId[MockFeedRepository.AIRPODS_ID]!!.last().content)
            assertFalse(session().follow.isFollowing("joon"))
            assertTrue(MockFeedRepository.AIRPODS_ID in session().interactions.likedIds)
            session().home.onCommentSubmit(MockFeedRepository.AIRPODS_ID, "no duplicate reward")
            assertEquals(200, session().home.uiState.value.pointBalance)
        }
    }

    @Test fun actualUnfollowLockedRowSurvivesRecreationAndRefollowRestoresAccess() {
        login()
        rule.runOnIdle { session().home.onVote(MockFeedRepository.ROBOT_VACUUM_ID, VoteChoice.Bye) }
        rule.onNodeWithTag("main_bottom_Friends").performClick()
        rule.onNodeWithTag("friend_follow_joon").performScrollTo().performClick()
        rule.onNodeWithTag("main_bottom_My").performClick()
        rule.onNodeWithTag("my_tab_Votes").performScrollTo().performClick()
        rule.onNodeWithText("My vote: Bye · Locked").assertIsDisplayed()
        rule.activityRule.scenario.recreate()
        rule.onNodeWithText("My vote: Bye · Locked").assertIsDisplayed()
        rule.onNodeWithTag("my_vote_row_${MockFeedRepository.ROBOT_VACUUM_ID}").assert(!hasClickAction())
        rule.onNodeWithTag("main_bottom_Friends").performClick()
        rule.onNodeWithTag("friends_tab_Followers").performClick()
        rule.onNodeWithTag("friend_follow_joon").performScrollTo().performClick()
        rule.onNodeWithTag("main_bottom_My").performClick()
        rule.onNodeWithTag("my_tab_Votes").performScrollTo().performClick()
        rule.onNodeWithTag("my_vote_row_${MockFeedRepository.ROBOT_VACUUM_ID}").performScrollTo().performClick()
        rule.onNodeWithText("Wish details").assertIsDisplayed()
        rule.runOnIdle { assertEquals(210, session().home.uiState.value.pointBalance) }
    }

    @Test fun recreationRetainsPurchaseStatusReviewPhotosAndSessionUndoToken() {
        login()
        lateinit var undo: DeletedCommentSnapshot
        var ownId = ""
        rule.runOnIdle {
            val m = session().home
            ownId = m.onWishCreate(CreateWishRequest("me", FeedScope.Public, WishCategory.Other,
                "Reviewed photo Wish", 100, "USD", "", listOf("content://one", "content://two"), null)).id
            m.saveReview(ownId, PurchaseReviewInput(false, 0f, ""))
            m.onCommentSubmit(MockFeedRepository.AIRPODS_ID, "undo me")
            undo = m.onCommentDelete(MockFeedRepository.AIRPODS_ID,
                m.uiState.value.visibleCommentsByWishId[MockFeedRepository.AIRPODS_ID]!!.last().id)!!
        }
        rule.activityRule.scenario.recreate()
        rule.runOnIdle {
            val m = session().home; val own = m.uiState.value.allWishes.single { it.id == ownId }
            assertEquals(PurchaseStatus.NotBought, own.purchaseStatus)
            assertEquals(listOf("content://one", "content://two"), own.photoUriStrings)
            assertNotNull(m.review(ownId)); assertTrue(m.onCommentUndoDelete(undo))
            assertEquals(195, m.uiState.value.pointBalance)
        }
    }
}
