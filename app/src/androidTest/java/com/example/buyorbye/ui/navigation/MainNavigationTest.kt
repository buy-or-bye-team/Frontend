package com.example.buyorbye.ui.navigation

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.example.buyorbye.data.feed.FeedRepository
import com.example.buyorbye.data.feed.CommentRepository
import com.example.buyorbye.data.feed.MockCommentRepository
import com.example.buyorbye.data.feed.WishComment
import androidx.test.espresso.Espresso.pressBack
import com.example.buyorbye.data.feed.MockFeedRepository
import com.example.buyorbye.data.feed.CreateWishRequest
import com.example.buyorbye.data.feed.FeedScope
import com.example.buyorbye.data.feed.WishCategory
import com.example.buyorbye.data.feed.VoteChoice
import com.example.buyorbye.ui.home.HomeFeedViewModel
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import androidx.compose.ui.unit.dp

class MainNavigationTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun twoMyPageTabsKeepReviewCreateEditInitialDataAndFirstRewardOnly() {
        val model = HomeFeedViewModel(MockFeedRepository())
        val owned = ownWish(model, "Review retained after tab restoration")
        showMain(model = model)
        tab("My")
        composeRule.onNodeWithTag("my_tabs").onChildren().assertCountEquals(2)
        composeRule.onNodeWithTag("my_tab_Reviews").assertDoesNotExist()
        composeRule.onNodeWithTag("my_review_${owned.id}").performScrollTo().performClick()
        composeRule.onNodeWithTag("review_choice_Bought").performClick()
        composeRule.onNodeWithTag("review_star_4").performClick()
        composeRule.onNodeWithTag("review_input").performTextInput("Retained initial review")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        composeRule.onNodeWithTag("review_submit").performScrollTo().performClick()
        composeRule.runOnIdle {
            assertEquals(185, model.uiState.value.pointBalance)
            assertEquals(4f, model.review(owned.id)?.rating)
        }
        composeRule.onNodeWithTag("my_review_${owned.id}").performScrollTo().performClick()
        composeRule.onNodeWithTag("review_choice_Bought").assertIsSelected()
        composeRule.onNodeWithTag("review_input").assertTextContains("Retained initial review")
        val selectionBefore = composeRule.onNodeWithTag("review_input").fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.TextSelectionRange]
        composeRule.onNodeWithTag("review_input").performTextInputSelection(TextRange("Retained initial review".length))
        val selectionAfter = composeRule.onNodeWithTag("review_input").fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.TextSelectionRange]
        assertEquals(TextRange("Retained initial review".length), selectionAfter)
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().sendStatus(2,
            android.os.Bundle().apply {
                putString("qa_observation", "reviewSelectionBefore=${selectionBefore.start}:${selectionBefore.end};after=${selectionAfter.start}:${selectionAfter.end}")
            })
        composeRule.onNodeWithTag("review_input").performTextInput(" edited")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        composeRule.onNodeWithTag("review_submit").performScrollTo().performClick()
        composeRule.runOnIdle {
            assertEquals(185, model.uiState.value.pointBalance)
            assertEquals(1, model.uiState.value.points.transactions.count { it.amount == 15 })
            assertEquals("Retained initial review edited", model.review(owned.id)?.text)
        }
    }

    private fun showMain(onLogout: () -> Unit = {}, model: HomeFeedViewModel? = null) {
        composeRule.setContent {
            BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
                if (model == null) MainNavigation(onLogout = onLogout)
                else MainNavigation(onLogout = onLogout, homeViewModel = model)
            }
        }
    }

    private fun tab(name: String) {
        composeRule.onNodeWithTag("main_bottom_$name").performClick()
        composeRule.waitForIdle()
    }

    private fun ownWish(model: HomeFeedViewModel, title: String) = model.onWishCreate(
        CreateWishRequest("me", FeedScope.Public, WishCategory.Other, title, 100, "USD", "", emptyList(), null))

    @Test
    fun commentAuthorProfileRoundTripRestoresOriginDetailPagerAndDoesNotGrantRewards() {
        val id = MockFeedRepository.AIRPODS_ID
        val delegate = MockFeedRepository()
        val feed = object : FeedRepository by delegate {
            override fun getWishes() = delegate.getWishes().map {
                if (it.id == id) it.copy(photoUriStrings = listOf("content://one", "content://two")) else it
            }
        }
        val comments = object : CommentRepository by MockCommentRepository() {
            override fun getVisibleComments(wishId: String) = if (wishId == id)
                listOf(WishComment("author", id, "old nickname", "Still the same comment", authorUserId = "mina")) else emptyList()
        }
        val model = HomeFeedViewModel(feed, comments)
        model.onVote(id, VoteChoice.Bye)
        val points = model.uiState.value.points
        showMain(model = model)
        composeRule.onNodeWithTag("wish_card_$id").performClick()
        composeRule.onNodeWithTag("detail_image_pager").performTouchInput { swipeLeft() }
        composeRule.onNodeWithTag("detail_image_page").assertContentDescriptionEquals("Image 2 of 2")
        composeRule.onNodeWithTag("comment_author_name_author").performScrollTo().performClick()
        composeRule.onNodeWithText("@mina").assertIsDisplayed()
        composeRule.onNodeWithTag("user_profile_wish_$id").performScrollTo().performClick()
        composeRule.onNodeWithText("AirPods Pro (2nd gen)").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_back").performClick()
        composeRule.onNodeWithTag("user_profile_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("user_profile_back").performClick()
        composeRule.onNodeWithTag("comment_author_name_author").assertIsDisplayed()
        composeRule.onNodeWithTag("wish_feed").assertDoesNotExist()
        composeRule.onNodeWithTag("main_bottom_navigation").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_image_pager").performScrollTo()
        composeRule.onNodeWithTag("detail_image_page").assertContentDescriptionEquals("Image 2 of 2")
        composeRule.runOnIdle {
            assertEquals(points, model.uiState.value.points)
            assertEquals(VoteChoice.Bye, model.uiState.value.allWishes.single { it.id == id }.localVote)
            assertEquals("Still the same comment", model.uiState.value.visibleCommentsByWishId[id]!!.single().content)
        }
    }

    @Test
    fun ownCommentUsesExistingSelfProfileWithoutFollowAndReturnsToDetail() {
        val model = HomeFeedViewModel(MockFeedRepository())
        val owned = ownWish(model, "My actual Wish")
        val id = MockFeedRepository.AIRPODS_ID
        model.onCommentSubmit(id, "own comment")
        val comment = model.uiState.value.visibleCommentsByWishId[id]!!.last()
        showMain(model = model)
        composeRule.onNodeWithTag("wish_card_$id").performClick()
        composeRule.onNodeWithTag("comment_author_avatar_${comment.id}").performScrollTo().performClick()
        composeRule.onNodeWithText("@nickname").assertIsDisplayed()
        composeRule.onNodeWithTag("user_profile_follow").assertDoesNotExist()
        composeRule.onNodeWithTag("user_profile_wish_${owned.id}").assertExists()
        composeRule.onNodeWithTag("user_profile_back").performClick()
        composeRule.onNodeWithText("Wish details").assertIsDisplayed()
        composeRule.onNodeWithTag("comment_menu_${comment.id}").assertExists()
    }

    @Test
    fun profileWishUsesActualIdAndBackRestoresProfile() {
        val model = HomeFeedViewModel(MockFeedRepository())
        showMain(model = model)
        composeRule.onNodeWithTag("wish_author_name_${MockFeedRepository.AIRPODS_ID}").performClick()
        composeRule.onNodeWithTag("user_profile_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Budget robot vacuum").assertDoesNotExist()
        val row = composeRule.onNodeWithTag("user_profile_wish_${MockFeedRepository.AIRPODS_ID}")
        row.performScrollTo()
        val bounds = row.getUnclippedBoundsInRoot()
        row.performClick()
        composeRule.onNodeWithText("AirPods Pro (2nd gen)").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_navigation").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_back").performClick()
        composeRule.onNodeWithTag("user_profile_tab_Wishes").assertIsSelected()
        assertEquals(bounds, row.getUnclippedBoundsInRoot())
        composeRule.runOnIdle {
            assertEquals(listOf(MockFeedRepository.AIRPODS_ID), model.uiState.value.allWishes
                .filter { it.authorUserId == "mina" }.map { it.id })
        }
    }

    @Test
    fun detailSeparateVoteAndCommentFlowToTwoRewardsWithoutClearingDraft() {
        val model = HomeFeedViewModel(MockFeedRepository())
        showMain(model = model)
        composeRule.onNodeWithTag("wish_card_${MockFeedRepository.AIRPODS_ID}").performClick()
        composeRule.onNodeWithTag("mock_vote_comment").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_comment_input").performTextInput("Independent comment")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        composeRule.onNodeWithTag("detail_vote_buy").performScrollTo().performClick()
        composeRule.onNodeWithTag("detail_comment_input").assertTextContains("Independent comment")
        composeRule.runOnIdle { assertEquals(210, model.uiState.value.pointBalance) }
        composeRule.onNodeWithTag("detail_send_comment").performClick()
        composeRule.runOnIdle {
            assertEquals(220, model.uiState.value.pointBalance)
            assertEquals(listOf(10, 10), model.uiState.value.points.transactions.map { it.amount })
            assertEquals("Independent comment", model.uiState.value.visibleCommentsByWishId[MockFeedRepository.AIRPODS_ID]!!.last().content)
        }
        composeRule.onNodeWithTag("detail_back").performClick()
        tab("My")
        composeRule.onNodeWithTag("my_tab_Votes").performClick()
        composeRule.onNodeWithTag("my_vote_row_${MockFeedRepository.AIRPODS_ID}").performScrollTo().performClick()
        composeRule.onNodeWithTag("detail_vote_bye").performScrollTo().performClick()
        composeRule.onNodeWithTag("detail_back").performClick()
        composeRule.onNodeWithText("My vote: Bye").assertIsDisplayed()
        composeRule.runOnIdle {
            assertEquals(220, model.uiState.value.pointBalance)
            assertEquals(2, model.uiState.value.points.transactions.size)
        }
    }

    @Test
    fun myWishAndVoteDetailsReturnToTheSameMyTab() {
        val model = HomeFeedViewModel(MockFeedRepository())
        val first = ownWish(model, "Owned headphones")
        val second = ownWish(model, "Owned camera")
        model.onVote(MockFeedRepository.MECHANICAL_KEYBOARD_ID, VoteChoice.Buy)
        model.onVote(MockFeedRepository.ROBOT_VACUUM_ID, VoteChoice.Bye)
        showMain(model = model)
        tab("My")
        composeRule.onNodeWithTag("my_wish_row_${first.id}").performClick()
        composeRule.onNodeWithText("Wish details").assertIsDisplayed()
        composeRule.onNodeWithText("Owned headphones").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_navigation").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_back").performClick()
        composeRule.onNodeWithTag("wish_feed").assertDoesNotExist()
        composeRule.onNodeWithTag("my_tab_Wishes").assertIsSelected()
        composeRule.onNodeWithTag("main_bottom_My").assertIsSelected()

        composeRule.onNodeWithTag("my_wish_row_${second.id}").performScrollTo().performClick()
        composeRule.onNodeWithText("Owned camera").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_back").performClick()
        composeRule.onNodeWithTag("wish_feed").assertDoesNotExist()
        composeRule.onNodeWithTag("my_tab_Wishes").assertIsSelected()

        composeRule.onNodeWithTag("my_tab_Votes").performScrollTo().performClick()
        composeRule.onNodeWithTag("my_vote_row_${MockFeedRepository.MECHANICAL_KEYBOARD_ID}").performScrollTo().performClick()
        composeRule.onNodeWithText("Mechanical keyboard").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_back").performClick()
        composeRule.onNodeWithTag("wish_feed").assertDoesNotExist()
        composeRule.onNodeWithTag("my_tab_Votes").assertIsSelected()
        composeRule.onNodeWithTag("my_vote_row_${MockFeedRepository.ROBOT_VACUUM_ID}").performScrollTo().performClick()
        composeRule.onNodeWithText("Budget robot vacuum").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_back").performClick()
        composeRule.onNodeWithTag("my_tab_Votes").assertIsSelected()
        tab("Friends")
        composeRule.onNodeWithTag("friend_follow_joon").performScrollTo().performClick()
        tab("My")
        composeRule.onNodeWithTag("my_tab_Votes").performScrollTo().performClick()
        composeRule.onNodeWithTag("my_vote_row_${MockFeedRepository.ROBOT_VACUUM_ID}").performScrollTo()
            .assert(androidx.compose.ui.test.hasClickAction().not())
        composeRule.onNodeWithText("My vote: Bye · Locked").assertIsDisplayed()
        composeRule.onNodeWithText("Wish details").assertDoesNotExist()
    }

    @Test
    fun hidingLikedWishUpdatesBothListsAndCounts() {
        showMain()
        val id = MockFeedRepository.AIRPODS_ID
        composeRule.onNodeWithTag("wish_like_$id").performClick()
        tab("My")
        composeRule.onNodeWithTag("my_menu_button").performClick()
        composeRule.onNodeWithTag("my_menu_liked").performClick()
        composeRule.onNodeWithTag("liked_count").assertTextEquals("1 wishes you hearted")
        composeRule.onNodeWithTag("my_subscreen_back").performClick()
        tab("Home")
        composeRule.onNodeWithTag("wish_menu_$id").performClick()
        composeRule.onNodeWithTag("wish_not_interested_$id").performClick()
        tab("My")
        composeRule.onNodeWithTag("my_menu_button").performClick()
        composeRule.onNodeWithTag("my_menu_liked").performClick()
        composeRule.onNodeWithTag("liked_count").assertTextEquals("1 wishes you hearted")
        composeRule.onNodeWithTag("liked_wish_$id").assertIsDisplayed()
        composeRule.onNodeWithTag("my_subscreen_back").performClick()
        composeRule.onNodeWithTag("my_menu_button").performClick()
        composeRule.onNodeWithTag("my_menu_not_interested").performClick()
        composeRule.onNodeWithTag("not_interested_count").assertTextEquals("1 hidden wishes")
        composeRule.onNodeWithTag("restore_wish_$id").performClick()
        composeRule.onNodeWithTag("not_interested_count").assertTextEquals("0 hidden wishes")
        composeRule.onNodeWithTag("not_interested_empty").assertIsDisplayed()
    }

    @Test
    fun likedMenuShowsSharedWishesAndDetailReturnsToLiked() {
        showMain()
        val id = MockFeedRepository.AIRPODS_ID
        composeRule.onNodeWithTag("wish_like_$id").performClick()
        tab("My")
        composeRule.onNodeWithTag("my_menu_button").performClick()
        composeRule.onNodeWithTag("my_menu_comments").assertIsDisplayed()
        composeRule.onNodeWithTag("my_menu_liked").assertIsDisplayed()
        composeRule.onNodeWithText("Wishes you hearted").assertIsDisplayed()
        composeRule.onNodeWithTag("my_menu_not_interested").assertIsDisplayed()
        composeRule.onNodeWithTag("my_logout").assertIsDisplayed()
        composeRule.onNodeWithTag("my_menu_liked").performClick()
        composeRule.onNodeWithTag("main_bottom_navigation").assertDoesNotExist()
        composeRule.onNodeWithTag("liked_count").assertTextEquals("1 wishes you hearted")
        composeRule.onNodeWithTag("liked_vote_$id").assertTextEquals("Vote").performClick()
        composeRule.onNodeWithText("Wish details").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_vote_buy").performScrollTo().performClick()
        composeRule.onNodeWithTag("detail_back").performClick()
        composeRule.onNodeWithTag("liked_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("liked_vote_$id").assertTextEquals("✓ Voted")
        composeRule.onNodeWithTag("liked_wish_$id").performClick()
        composeRule.onNodeWithText("Wish details").assertIsDisplayed()
        pressBack()
        composeRule.onNodeWithTag("liked_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("my_subscreen_back").performClick()
        composeRule.onNodeWithTag("my_page_screen").assertIsDisplayed()
    }

    @Test
    fun homeAndDetailShareLikeAndUnlikingInLikedDetailRemovesRow() {
        showMain()
        val id = MockFeedRepository.AIRPODS_ID
        composeRule.onNodeWithTag("wish_like_$id")
            .assertContentDescriptionEquals("Like AirPods Pro (2nd gen), 0 likes")
            .performClick().assertIsSelected()
        composeRule.onNodeWithTag("wish_card_$id").performClick()
        composeRule.onNodeWithTag("detail_like_$id").assertIsSelected()
            .assertContentDescriptionEquals("Unlike AirPods Pro (2nd gen), 1 like")
        composeRule.onNodeWithTag("detail_like_${id}_icon_filled", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("detail_like_${id}_count", useUnmergedTree = true).assertTextEquals("1")
        com.example.buyorbye.ui.c3LikeBounds(composeRule.onNodeWithTag("detail_like_$id"), "detail-like-before")
        com.example.buyorbye.ui.c3Screenshot(composeRule, "detail-like")
        com.example.buyorbye.ui.c3CheckLikeTouch(composeRule,
            composeRule.onNodeWithTag("detail_like_$id"), initiallySelected = true) {
            composeRule.onNodeWithTag("detail_like_$id").assertIsDisplayed()
            composeRule.onNodeWithText("Wish details").assertIsDisplayed()
        }
        composeRule.onNodeWithTag("detail_like_${id}_count", useUnmergedTree = true).assertTextEquals("1")
        composeRule.onNodeWithTag("detail_back").performClick()
        composeRule.onNodeWithTag("wish_like_$id").assertIsSelected()
        tab("My")
        composeRule.onNodeWithTag("my_menu_button").performClick()
        composeRule.onNodeWithTag("my_menu_liked").performClick()
        composeRule.onNodeWithTag("liked_count").assertTextEquals("1 wishes you hearted")
        composeRule.onNodeWithTag("liked_wish_$id").performClick()
        composeRule.onNodeWithTag("detail_like_$id").performClick()
        composeRule.onNodeWithTag("detail_like_$id")
            .assertContentDescriptionEquals("Like AirPods Pro (2nd gen), 0 likes")
        composeRule.onNodeWithTag("detail_back").performClick()
        composeRule.onNodeWithTag("liked_count").assertTextEquals("0 wishes you hearted")
        composeRule.onNodeWithTag("liked_empty").assertIsDisplayed()
        composeRule.onNodeWithTag("my_subscreen_back").performClick()
        tab("Home")
        composeRule.onNodeWithTag("wish_like_$id")
            .assertContentDescriptionEquals("Like AirPods Pro (2nd gen), 0 likes")
    }

    @Test
    fun likedEmptyAndCommentDeleteUseSharedState() {
        showMain()
        tab("My")
        composeRule.onNodeWithTag("my_menu_button").performClick()
        composeRule.onNodeWithTag("my_menu_liked").performClick()
        composeRule.onNodeWithTag("liked_empty").assertIsDisplayed()
        composeRule.onNodeWithTag("my_subscreen_back").performClick()
        tab("Home")
        val id = MockFeedRepository.AIRPODS_ID
        composeRule.onNodeWithTag("wish_card_$id").performClick()
        composeRule.onNodeWithTag("detail_comment_input").performTextInput("Delete from My")
        composeRule.onNodeWithTag("detail_send_comment").performClick()
        composeRule.onNodeWithTag("detail_back").performClick()
        tab("My")
        composeRule.onNodeWithTag("my_menu_button").performClick()
        composeRule.onNodeWithTag("my_menu_comments").performClick()
        composeRule.onNodeWithTag("my_comments_count").assertTextEquals("1 comments")
        composeRule.onNodeWithText("Delete from My").assertIsDisplayed()
        composeRule.onNodeWithTag("delete_comment_$id-local-1").performClick()
        composeRule.onNodeWithTag("my_comments_empty").assertIsDisplayed()
    }

    @Test
    fun logoutClearsLikedAndHiddenSessionState() {
        var logoutCount = 0
        showMain(onLogout = { logoutCount++ })
        val id = MockFeedRepository.AIRPODS_ID
        composeRule.onNodeWithTag("wish_like_$id").performClick()
        composeRule.onNodeWithTag("wish_menu_$id").performClick()
        composeRule.onNodeWithTag("wish_not_interested_$id").performClick()
        tab("My")
        composeRule.onNodeWithTag("my_menu_button").performClick()
        composeRule.onNodeWithTag("my_logout").performClick()
        composeRule.onNodeWithTag("logout_confirm").performClick()
        composeRule.runOnIdle { assertEquals(1, logoutCount) }
        composeRule.onNodeWithTag("my_menu_button").performClick()
        composeRule.onNodeWithTag("my_menu_liked").performClick()
        composeRule.onNodeWithTag("liked_empty").assertIsDisplayed()
        composeRule.onNodeWithTag("my_subscreen_back").performClick()
        composeRule.onNodeWithTag("my_menu_button").performClick()
        composeRule.onNodeWithTag("my_menu_not_interested").performClick()
        composeRule.onNodeWithTag("not_interested_empty").assertIsDisplayed()
    }

    @Test
    fun tabsHaveOneBottomBarAndRestoreStateOnReturn() {
        showMain()
        composeRule.onNodeWithTag("main_bottom_navigation").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_Home").assertIsSelected()
        tab("Friends")
        composeRule.onNodeWithTag("friends_bottom_navigation").assertDoesNotExist()
        composeRule.onNodeWithTag("friends_tab_Followers").performClick()
        composeRule.onNodeWithTag("friends_search").performTextInput("mina")
        tab("Friends") // Reselecting the current tab does not reset its state.
        composeRule.onNodeWithTag("friends_tab_Followers").assertIsSelected()
        composeRule.onNodeWithTag("friends_search").assertTextContains("mina")
        tab("Alerts")
        composeRule.onNodeWithTag("alerts_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("alerts_bottom_navigation").assertDoesNotExist()
        tab("My")
        composeRule.onNodeWithTag("my_bottom_navigation").assertDoesNotExist()
        composeRule.onNodeWithTag("my_tab_Votes").performClick()
        tab("Friends")
        composeRule.onNodeWithTag("friends_tab_Followers").assertIsSelected()
        composeRule.onNodeWithTag("friends_search").assertTextContains("mina")
        tab("My")
        composeRule.onNodeWithTag("my_tab_Votes").assertIsSelected()
        tab("Home")
        composeRule.onNodeWithTag("wish_feed").assertIsDisplayed()
    }

    @Test
    fun myFollowersShortcutOpensFollowersWithSelectedBottomTabAndPreservesSearch() {
        showMain()
        tab("My")
        val statsBounds = composeRule.onNodeWithTag("my_stats").getUnclippedBoundsInRoot()
        val statsHeight = statsBounds.bottom - statsBounds.top
        val followersBounds = composeRule.onNodeWithTag("my_stat_followers").getUnclippedBoundsInRoot()
        assertEquals(statsHeight,
            followersBounds.bottom - followersBounds.top)
        composeRule.onNodeWithTag("my_stat_followers").performClick()
        composeRule.onNodeWithTag("friends_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("friends_tab_Followers").assertIsSelected()
            .assertTextEquals("Followers 5")
        composeRule.onNodeWithTag("friends_tab_Following").assertIsNotSelected()
        composeRule.onNodeWithTag("main_bottom_Friends").assertIsSelected()
        composeRule.onNodeWithTag("friends_search").performTextInput("jisoo")
        composeRule.onNodeWithTag("friend_follow_jisoo").assertIsDisplayed().performClick()
        tab("My")
        composeRule.onNodeWithTag("my_stat_following").assertTextEquals("4", "Following")
        tab("Friends")
        composeRule.onNodeWithTag("friends_tab_Followers").assertIsSelected()
        composeRule.onNodeWithTag("friends_search").assertTextContains("jisoo")
    }

    @Test
    fun myFollowingShortcutSelectsFollowingAfterFriendsWasOnFollowers() {
        val model = HomeFeedViewModel(MockFeedRepository())
        val initial = model.uiState.value
        val initialOwned = initial.allWishes.count { it.authorUserId == initial.viewerId && it.isAccessible && initial.canRead(it) }
        assertEquals(0, initialOwned)
        showMain(model = model)
        tab("Friends")
        composeRule.onNodeWithTag("friends_tab_Followers").performClick()
        tab("My")
        val statsBounds = composeRule.onNodeWithTag("my_stats").getUnclippedBoundsInRoot()
        val statsHeight = statsBounds.bottom - statsBounds.top
        val followingBounds = composeRule.onNodeWithTag("my_stat_following").getUnclippedBoundsInRoot()
        assertEquals(statsHeight,
            followingBounds.bottom - followingBounds.top)
        composeRule.onNodeWithTag("my_stat_following").performClick()
        composeRule.onNodeWithTag("friends_tab_Following").assertIsSelected()
            .assertTextEquals("Following 3")
        composeRule.onNodeWithTag("friends_tab_Followers").assertIsNotSelected()
        composeRule.onNodeWithTag("main_bottom_Friends").assertIsSelected()
        composeRule.onNodeWithTag("my_tab_Wishes").assertDoesNotExist()
        tab("My")
        composeRule.onNodeWithTag("my_tab_Wishes").assertIsSelected()
        composeRule.onNodeWithTag("my_stat_wishes").onChildren().onFirst()
            .assertTextEquals(initialOwned.toString())
    }

    @Test
    fun homeFeedScrollPositionSurvivesTabSwitch() {
        showMain()
        val wishTag = "wish_card_${MockFeedRepository.MECHANICAL_KEYBOARD_ID}"
        composeRule.onNodeWithTag("wish_feed").performScrollToIndex(4)
        val before = composeRule.onNodeWithTag(wishTag).fetchSemanticsNode().boundsInRoot.top
        tab("Friends")
        tab("Home")
        val after = composeRule.onNodeWithTag(wishTag).fetchSemanticsNode().boundsInRoot.top
        assertEquals(before, after, 1f)
    }

    @Test
    fun hiddenWishCanBeRestoredFromMyMenuAndHomeFollowSharesFriendsState() {
        showMain()
        val id = MockFeedRepository.AIRPODS_ID
        composeRule.onNodeWithTag("wish_follow_$id").performClick()
        composeRule.onNodeWithTag("wish_menu_$id").performClick()
        composeRule.onNodeWithTag("wish_not_interested_$id").performClick()
        composeRule.onNodeWithTag("wish_card_$id").assertDoesNotExist()
        tab("Friends")
        composeRule.onNodeWithTag("friends_tab_Followers").performClick()
        composeRule.onNodeWithTag("friend_follow_mina").assertIsDisplayed()
        tab("My")
        composeRule.onNodeWithTag("my_menu_button").performClick()
        composeRule.onNodeWithTag("my_menu_not_interested").performClick()
        composeRule.onNodeWithTag("not_interested_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_navigation").assertDoesNotExist()
        composeRule.onNodeWithTag("hidden_wish_$id").assertIsDisplayed()
        composeRule.onNodeWithTag("restore_wish_$id").performClick()
        composeRule.onNodeWithTag("not_interested_empty").assertIsDisplayed()
        composeRule.onNodeWithTag("my_subscreen_back").performClick()
        tab("Home")
        composeRule.onNodeWithTag("wish_card_$id").assertIsDisplayed()
    }

    @Test
    fun unfollowedHiddenWishShowsOnlyUnhideInMyMenu() {
        showMain()
        val id = MockFeedRepository.ROBOT_VACUUM_ID
        composeRule.onNodeWithTag("wish_feed").performScrollToKey(id)
        composeRule.onNodeWithTag("wish_menu_$id").performClick()
        composeRule.onNodeWithTag("wish_not_interested_$id").performClick()
        tab("Friends")
        composeRule.onNodeWithTag("friend_follow_joon").performScrollTo().performClick()
        tab("My")
        composeRule.onNodeWithTag("my_menu_button").performClick()
        composeRule.onNodeWithTag("my_menu_not_interested").performClick()
        composeRule.onNodeWithTag("not_interested_count").assertTextEquals("1 hidden wishes")
        composeRule.onNodeWithTag("hidden_wish_$id").assertDoesNotExist()
        composeRule.onNodeWithText("Budget robot vacuum", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithText("Unavailable wish · Undo hide").performClick()
        composeRule.onNodeWithTag("not_interested_empty").assertIsDisplayed()
    }

    @Test
    fun myCommentsUsesDetailCommentStateAndReturnsToTheCorrectWish() {
        showMain()
        val id = MockFeedRepository.AIRPODS_ID
        composeRule.onNodeWithTag("wish_card_$id").performClick()
        composeRule.onNodeWithTag("detail_comment_input").performTextInput("My 5B comment")
        composeRule.onNodeWithTag("detail_send_comment").performClick()
        composeRule.onNodeWithTag("detail_back").performClick()
        tab("My")
        composeRule.onNodeWithTag("my_menu_button").performClick()
        composeRule.onNodeWithTag("my_menu_comments").performClick()
        composeRule.onNodeWithTag("my_comments_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_navigation").assertDoesNotExist()
        composeRule.onNodeWithText("My 5B comment").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Wish details").assertIsDisplayed()
        composeRule.onNodeWithText("AirPods Pro (2nd gen)").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_back").performClick()
        composeRule.onNodeWithTag("my_comments_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("wish_feed").assertDoesNotExist()
        composeRule.onNodeWithText("My 5B comment").assertIsDisplayed()
    }

    @Test
    fun myCommentsEmptyStateAndBackKeepTheMyTab() {
        showMain()
        tab("My")
        composeRule.onNodeWithTag("my_menu_button").performClick()
        composeRule.onNodeWithTag("my_menu_comments").performClick()
        composeRule.onNodeWithTag("my_comments_empty").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_navigation").assertDoesNotExist()
        composeRule.onNodeWithTag("my_subscreen_back").performClick()
        composeRule.onNodeWithTag("my_page_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_My").assertIsSelected()
    }

    @Test
    fun likedSelectionSurvivesTabSwitchAndReportShowsMockSnackbar() {
        showMain()
        val id = MockFeedRepository.AIRPODS_ID
        composeRule.onNodeWithTag("wish_like_$id").performClick()
        tab("Friends")
        tab("Home")
        composeRule.onNodeWithTag("wish_like_$id").assertIsSelected()
        composeRule.onNodeWithTag("wish_menu_$id").performClick()
        composeRule.onNodeWithTag("wish_report_$id").performClick()
        composeRule.onNodeWithTag("report_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("report_reason").assertDoesNotExist()
        composeRule.onNodeWithTag("report_confirm").performClick()
        composeRule.onNodeWithText("Mock report submitted.").assertIsDisplayed()
        composeRule.onNodeWithTag("wish_card_$id").assertDoesNotExist()
    }

    @Test
    fun homeBuyVoteAppearsInDetailAndBackKeepsTheHomeResult() {
        showMain()
        val id = MockFeedRepository.AIRPODS_ID
        composeRule.onNodeWithTag("vote_buy_$id").performClick()
        composeRule.onNodeWithTag("wish_card_$id").performClick()
        composeRule.onNodeWithTag("detail_voted", useUnmergedTree = true)
            .performScrollTo().assertTextEquals("✓ Voted: Buy")
        composeRule.onNodeWithTag("detail_body").performScrollToIndex(2)
        composeRule.onNodeWithTag("detail_total_votes", useUnmergedTree = true)
            .assertTextEquals("101 votes")
        composeRule.onNodeWithTag("detail_vote_buy").performScrollTo().assertIsSelected()
        composeRule.onNodeWithTag("detail_vote_buy").assertTextEquals("✓ Buy (your vote)")
        composeRule.onNodeWithTag("detail_back").performClick()
        composeRule.onNodeWithTag("wish_voted_$id", useUnmergedTree = true)
            .performScrollTo().assertTextEquals("✓ Voted: Buy")
        composeRule.onNodeWithTag("main_bottom_navigation").assertIsDisplayed()
    }

    @Test
    fun homeByeAndDetailVoteSwitchStaySyncedAfterBack() {
        showMain()
        val id = MockFeedRepository.AIRPODS_ID
        composeRule.onNodeWithTag("vote_bye_$id").performClick()
        composeRule.onNodeWithTag("wish_card_$id").performClick()
        composeRule.onNodeWithTag("detail_voted", useUnmergedTree = true)
            .performScrollTo().assertTextEquals("✓ Voted: Bye")
        composeRule.onNodeWithTag("detail_vote_bye").performScrollTo().assertIsSelected()
        composeRule.onNodeWithTag("detail_vote_buy").performClick().assertIsSelected()
        composeRule.onNodeWithTag("detail_voted", useUnmergedTree = true)
            .performScrollTo().assertTextEquals("✓ Voted: Buy")
        composeRule.onNodeWithTag("detail_back").performClick()
        composeRule.onNodeWithTag("wish_voted_$id", useUnmergedTree = true)
            .performScrollTo().assertTextEquals("✓ Voted: Buy")
        composeRule.onNodeWithTag("wish_total_votes_$id", useUnmergedTree = true)
            .assertTextEquals("101 votes")
        composeRule.onNodeWithTag("main_bottom_navigation").assertIsDisplayed()
    }

    @Test
    fun alertsInlineResultSurvivesTabSwitch() {
        showMain()
        tab("Alerts")
        composeRule.onNodeWithTag("alert_row_result-mina").performClick()
        composeRule.onNodeWithText("Worth every penny. The noise cancelling is great.", substring = true)
            .assertIsDisplayed()
        tab("Home")
        tab("Alerts")
        composeRule.onNodeWithText("Worth every penny. The noise cancelling is great.", substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun friendsProfileBackAndFollowShareTheSameState() {
        showMain()
        tab("Friends")
        composeRule.onNodeWithTag("friend_identity_mina").performClick()
        composeRule.onNodeWithTag("user_profile_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_navigation").assertDoesNotExist()
        composeRule.onNodeWithTag("user_profile_follow").performClick()
        composeRule.onNodeWithText("123").assertIsDisplayed()
        composeRule.onNodeWithTag("user_profile_back").performClick()
        composeRule.onNodeWithTag("friends_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("friend_row_mina").assertDoesNotExist()
        tab("My")
        composeRule.onNodeWithTag("my_stat_following").assertTextEquals("2", "Following")
        tab("Friends")
        composeRule.onNodeWithTag("friends_tab_Followers").performClick()
        composeRule.onNodeWithTag("friend_identity_mina").performClick()
        composeRule.onNodeWithTag("user_profile_follow").performClick()
        composeRule.onNodeWithText("124").assertIsDisplayed()
        pressBack()
        composeRule.onNodeWithTag("friends_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("friend_follow_mina").assertIsDisplayed()
        composeRule.onNodeWithTag("friend_identity_joon").performClick()
        composeRule.onNodeWithTag("user_profile_screen").assertDoesNotExist()
    }

    @Test
    fun homeAuthorVoteAndDetailAreSeparateAndHideBottomOnDetail() {
        showMain()
        val id = MockFeedRepository.AIRPODS_ID
        composeRule.onNodeWithTag("wish_author_name_$id").performClick()
        composeRule.onNodeWithTag("user_profile_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_navigation").assertDoesNotExist()
        pressBack()
        composeRule.onNodeWithTag("wish_feed").assertIsDisplayed()
        composeRule.onNodeWithTag("vote_bye_$id").performClick()
        composeRule.onNodeWithTag("user_profile_screen").assertDoesNotExist()
        composeRule.onNodeWithTag("wish_card_$id").performClick()
        composeRule.onNodeWithText("Wish details").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_navigation").assertDoesNotExist()
        pressBack()
        composeRule.onNodeWithTag("wish_feed").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_navigation").assertIsDisplayed()
        composeRule.onNodeWithTag("wish_author_avatar_${MockFeedRepository.MECHANICAL_KEYBOARD_ID}")
            .performScrollTo().performClick()
        composeRule.onNodeWithTag("user_profile_screen").assertDoesNotExist()
    }

    @Test
    fun newWishEndTimeAndDirtyDiscardKeepExistingBackFlow() {
        showMain()
        composeRule.onNodeWithTag("new_wish").performClick()
        composeRule.onNodeWithTag("new_wish_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_navigation").assertDoesNotExist()
        composeRule.onNodeWithText("Set end time").performScrollTo().performClick()
        composeRule.onNodeWithTag("end_time_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_navigation").assertDoesNotExist()
        pressBack()
        composeRule.onNodeWithTag("new_wish_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("new_wish_product_name").performTextInput("Draft")
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithTag("new_wish_discard_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("new_wish_discard_cancel").performClick()
        composeRule.onNodeWithTag("new_wish_screen").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithTag("new_wish_discard_confirm").performClick()
        composeRule.onNodeWithTag("wish_feed").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_navigation").assertIsDisplayed()
    }

    @Test
    fun myPointsReviewUnavailableAndDirtyReviewNavigation() {
        val model = HomeFeedViewModel(MockFeedRepository())
        val owned = ownWish(model, "Owned review product")
        showMain(model = model)
        tab("My")
        composeRule.onNodeWithTag("my_point_shortcut").performClick()
        composeRule.onNodeWithTag("points_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_navigation").assertDoesNotExist()
        pressBack()
        composeRule.onNodeWithTag("my_page_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("my_review_my-wish-vacuum").assertDoesNotExist()
        composeRule.onNodeWithTag("my_page_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("my_review_${owned.id}").performScrollTo().performClick()
        composeRule.onNodeWithTag("review_content").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_navigation").assertDoesNotExist()
        composeRule.onNodeWithTag("review_choice_DidNot").performClick()
        pressBack()
        composeRule.onNodeWithTag("review_discard_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("review_discard_cancel").performClick()
        composeRule.onNodeWithTag("review_content").assertIsDisplayed()
        composeRule.onNodeWithTag("review_back").performClick()
        composeRule.onNodeWithTag("review_discard_confirm").performClick()
        composeRule.onNodeWithTag("my_page_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_navigation").assertIsDisplayed()
    }

    @Test
    fun reviewSubmitStaysOnScreenAndTopLevelSystemBackGoesHome() {
        val model = HomeFeedViewModel(MockFeedRepository())
        val owned = ownWish(model, "Owned review product")
        showMain(model = model)
        tab("My")
        composeRule.onNodeWithTag("my_review_${owned.id}").performScrollTo().performClick()
        composeRule.onNodeWithTag("review_choice_DidNot").performClick()
        composeRule.onNodeWithTag("review_submit").performClick()
        composeRule.onNodeWithTag("review_content").assertDoesNotExist()
        composeRule.runOnIdle {
            assertEquals(false, model.review(owned.id)?.bought)
            assertEquals(com.example.buyorbye.data.feed.PurchaseStatus.NotBought,
                model.uiState.value.allWishes.single { it.id == owned.id }.purchaseStatus)
        }
        composeRule.onNodeWithTag("my_page_screen").assertIsDisplayed()
        pressBack()
        composeRule.onNodeWithTag("wish_feed").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_Home").assertIsSelected()
    }
}
