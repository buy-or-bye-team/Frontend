package com.example.buyorbye.ui.navigation

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.espresso.Espresso.closeSoftKeyboard
import com.example.buyorbye.MainActivity
import com.example.buyorbye.R
import com.example.buyorbye.data.feed.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Real Mock entry, session and production NavHost; compile only until D-C approval. */
class WishAuthorProductionNavigationTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val airpods = MockFeedRepository.AIRPODS_ID
    private fun session() = ViewModelProvider(rule.activity)[MockSessionViewModel::class.java].session
    private fun login() {
        assertFalse(rule.activity.resources.getBoolean(R.bool.firebase_default_mode))
        rule.onNodeWithContentDescription("Email").performTextInput("navigation@buyorbye.test")
        rule.onNodeWithContentDescription("Password").performTextInput("mock-password")
        closeSoftKeyboard(); rule.onNodeWithText("Login").performClick()
        rule.waitUntil(5_000) {
            runCatching { rule.onNodeWithTag("wish_feed").isDisplayed() }.getOrDefault(false)
        }
        rule.onNodeWithTag("wish_feed").assertIsDisplayed()
        rule.runOnIdle {
            val state = session().home.uiState.value
            assertEquals("mina", state.allWishes.single { it.id == airpods }.authorUserId)
            assertEquals(setOf("jisoo", "theo"), state.visibleCommentsByWishId[airpods]!!.map { it.authorUserId }.toSet())
            assertFalse(state.visibleCommentsByWishId[airpods]!!.any { it.authorUserId == "mina" })
        }
    }
    private fun detail() { rule.onNodeWithTag("wish_card_$airpods").performClick() }
    private fun open(tag: String) { rule.onNodeWithTag(tag).performScrollTo().performTouchInput { click(center) } }
    private fun profile(uid: String, name: String) {
        rule.onNodeWithTag("user_profile_screen").assertIsDisplayed()
        rule.onNodeWithTag("user_profile_uid_$uid").assertExists()
        rule.onNodeWithText(name).assertIsDisplayed()
    }
    @Test fun aHomeNicknameUsesActualWishAuthor() {
        login(); open("wish_author_name_$airpods"); profile("mina", "@mina")
    }
    @Test fun bHomeAvatarUsesActualWishAuthor() {
        login(); open("wish_author_avatar_$airpods"); profile("mina", "@mina")
    }
    @Test fun cDetailNicknameNavigatesEvenWhenOwnerHasNoComments() {
        login(); detail(); open("detail_wish_author_name"); profile("mina", "@mina")
    }
    @Test fun dDetailAvatarUsesWishAuthorRatherThanViewer() {
        login(); detail(); open("detail_wish_author_avatar"); profile("mina", "@mina")
    }
    @Test fun eCommentNicknameStillUsesDistinctCommentAuthor() {
        login(); detail(); open("comment_author_name_airpods-jisoo"); profile("jisoo", "@jisoo")
    }
    @Test fun fCommentAvatarStillUsesDistinctCommentAuthor() {
        login(); detail(); open("comment_author_avatar_airpods-theo"); profile("theo", "@theo")
    }
    @Test fun gProfileBackRetainsDetailDraftVotePointsAndScroll() {
        login(); detail()
        rule.onNodeWithTag("detail_comment_input").performTextInput("Keep my unsubmitted draft")
        closeSoftKeyboard()
        rule.onNodeWithTag("detail_vote_buy").performScrollTo().performClick()
        open("detail_wish_author_name")
        profile("mina", "@mina")
        rule.onNodeWithTag("user_profile_back").performClick()
        rule.onNodeWithTag("detail_wish_author_name").assertIsDisplayed()
        rule.onNodeWithTag("detail_comment_input").assertTextContains("Keep my unsubmitted draft")
        rule.runOnIdle {
            assertEquals(210, session().home.uiState.value.pointBalance)
            assertEquals(1, session().home.uiState.value.points.transactions.size)
            assertEquals(VoteChoice.Buy, session().home.uiState.value.allWishes.single { it.id == airpods }.localVote)
        }
    }
    @Test fun hMyVotesAndLikedUseProductionDetailAuthorRoute() {
        login()
        rule.runOnIdle { session().home.onVote(airpods, VoteChoice.Bye); session().interactions.toggleLiked(airpods) }
        rule.onNodeWithTag("main_bottom_My").performClick()
        rule.onNodeWithTag("my_tab_Votes").performScrollTo().performClick()
        open("my_vote_row_$airpods"); open("detail_wish_author_name"); profile("mina", "@mina")
        rule.onNodeWithTag("user_profile_back").performClick()
        rule.onNodeWithTag("detail_back").performClick()
        rule.onNodeWithTag("my_menu_button").performClick(); rule.onNodeWithTag("my_menu_liked").performClick()
        open("liked_wish_$airpods"); open("detail_wish_author_avatar"); profile("mina", "@mina")
    }
    @Test fun iUnfollowLockedHistoryStillDeniesDetailAndRefollowRestoresHome() {
        login()
        rule.runOnIdle { session().home.onVote(MockFeedRepository.ROBOT_VACUUM_ID, VoteChoice.Bye) }
        rule.onNodeWithTag("main_bottom_Friends").performClick()
        open("friend_follow_joon")
        rule.onNodeWithTag("main_bottom_Home").performClick()
        rule.onNodeWithTag("wish_card_${MockFeedRepository.ROBOT_VACUUM_ID}").assertDoesNotExist()
        rule.onNodeWithTag("main_bottom_My").performClick()
        rule.onNodeWithTag("my_tab_Votes").performScrollTo().performClick()
        rule.onNodeWithText("My vote: Bye · Locked").assertIsDisplayed()
        rule.onNodeWithTag("my_vote_row_${MockFeedRepository.ROBOT_VACUUM_ID}").assert(!hasClickAction())
        rule.onNodeWithTag("main_bottom_Friends").performClick()
        rule.onNodeWithTag("friends_tab_Followers").performClick(); open("friend_follow_joon")
        rule.onNodeWithTag("main_bottom_Home").performClick()
        rule.onNodeWithTag("wish_card_${MockFeedRepository.ROBOT_VACUUM_ID}").performScrollTo().assertIsDisplayed()
    }
    @Test fun jBodyOverflowEditDeleteRemainIndependentOfProfileLinks() {
        login()
        var id = ""
        rule.runOnIdle {
            session().home.onCommentSubmit(airpods, "My editable comment")
            id = session().home.uiState.value.visibleCommentsByWishId[airpods]!!.last().id
        }
        detail()
        open("comment_body_$id")
        rule.onNodeWithTag("user_profile_screen").assertDoesNotExist()
        open("comment_author_name_$id"); profile("mock-user-me", "@nickname")
        rule.onNodeWithTag("user_profile_follow").assertDoesNotExist()
        rule.onNodeWithTag("user_profile_back").performClick()
        open("comment_menu_$id"); rule.onNodeWithTag("comment_edit_$id").performClick()
        rule.onNodeWithTag("detail_comment_input").assertTextContains("My editable comment")
        closeSoftKeyboard(); rule.onNodeWithTag("detail_comment_input").performTextReplacement("Edited comment")
        closeSoftKeyboard(); rule.onNodeWithTag("detail_send_comment").performClick()
        open("comment_menu_$id"); rule.onNodeWithTag("comment_delete_$id").performClick()
        rule.onNodeWithTag("user_profile_screen").assertDoesNotExist()
        rule.runOnIdle {
            assertFalse(session().home.uiState.value.visibleCommentsByWishId[airpods]!!.any { it.id == id })
            assertEquals(210, session().home.uiState.value.pointBalance)
        }
    }
    @Test fun kSelfWishAndUnavailableAuthorKeepExistingProfilePolicies() {
        login()
        var own = ""
        rule.runOnIdle {
            val created = session().home.onWishCreate(CreateWishRequest("me", FeedScope.Public, WishCategory.Other,
                "Self author Wish", 100, "USD", "", emptyList(), null))
            own = created.id
            val state = session().home.uiState.value
            assertEquals(state.viewerId, created.authorUserId)
            assertEquals(com.example.buyorbye.ui.home.HomeTab.All, state.selectedTab)
            assertEquals(FeedCategoryFilter.All, state.selectedCategory)
            assertEquals(FeedSortOption.EndingSoon, state.selectedSort)
            assertTrue(state.canRead(created))
            assertTrue(state.allWishes.any { it.id == own })
            assertTrue(state.visibleWishes.any { it.id == own })
            assertFalse(own in session().interactions.hiddenIds)
        }
        val preScrollNodes = rule.onAllNodesWithTag("wish_card_$own").fetchSemanticsNodes().size
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().sendStatus(2,
            android.os.Bundle().apply { putString("qa_observation", "selfWishInVisibleData=true;preScrollNodes=$preScrollNodes") })
        rule.onNodeWithTag("wish_feed").performScrollToKey(own)
        rule.onNodeWithTag("wish_card_$own").performClick()
        open("detail_wish_author_avatar"); profile("mock-user-me", "@nickname")
        rule.onNodeWithTag("user_profile_follow").assertDoesNotExist()
        rule.onNodeWithTag("user_profile_back").performClick(); rule.onNodeWithTag("detail_back").performClick()
        rule.onNodeWithTag("wish_feed").performScrollToKey(MockFeedRepository.MECHANICAL_KEYBOARD_ID)
        rule.onNodeWithTag("wish_card_${MockFeedRepository.MECHANICAL_KEYBOARD_ID}").performClick()
        open("detail_wish_author_name")
        rule.onNodeWithTag("user_profile_screen").assertDoesNotExist()
        rule.onNodeWithText("This user is not available.").assertIsDisplayed()
        rule.onNodeWithText("Mechanical keyboard").assertIsDisplayed()
    }
}
