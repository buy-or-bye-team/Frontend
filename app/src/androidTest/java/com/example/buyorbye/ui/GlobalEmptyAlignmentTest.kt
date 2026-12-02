package com.example.buyorbye.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.example.buyorbye.data.alerts.InboxState
import com.example.buyorbye.data.feed.*
import com.example.buyorbye.data.feed.read.*
import com.example.buyorbye.ui.alerts.FirebaseAlertsContent
import com.example.buyorbye.ui.detail.*
import com.example.buyorbye.ui.friends.*
import com.example.buyorbye.ui.home.*
import com.example.buyorbye.ui.points.*
import com.example.buyorbye.ui.profile.*
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import java.time.format.DateTimeFormatter
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs

/** Fake presentation states only. No Firebase repository, gateway or Callable is instantiated. */
class GlobalEmptyAlignmentTest {
    @get:Rule val rule = createComposeRule()
    private fun observeEmptyLayout(label: String, list: androidx.compose.foundation.lazy.LazyListState) {
        rule.runOnIdle {
            val info = list.layoutInfo
            val items = info.visibleItemsInfo
            val complete = items.size == info.totalItemsCount
            val contentHeight = if (complete) items.sumOf { it.size } +
                (info.totalItemsCount - 1).coerceAtLeast(0) * info.mainAxisItemSpacing +
                info.beforeContentPadding + info.afterContentPadding else null
            val observation = org.json.JSONObject().apply {
                put("label", label)
                put("viewportHeightPx", info.viewportSize.height)
                put("viewportStartPx", info.viewportStartOffset)
                put("viewportEndPx", info.viewportEndOffset)
                put("beforePaddingPx", info.beforeContentPadding)
                put("afterPaddingPx", info.afterContentPadding)
                put("spacingPx", info.mainAxisItemSpacing)
                put("totalItems", info.totalItemsCount)
                put("allItemsMeasured", complete)
                put("contentHeightPx", contentHeight)
                put("overflowPx", contentHeight?.minus(info.viewportSize.height))
                put("firstIndex", list.firstVisibleItemIndex)
                put("firstOffsetPx", list.firstVisibleItemScrollOffset)
                put("canScrollForward", list.canScrollForward)
                put("canScrollBackward", list.canScrollBackward)
                put("items", org.json.JSONArray().apply {
                    items.forEach { item -> put(org.json.JSONObject().apply {
                        put("key", item.key.toString()); put("index", item.index)
                        put("offsetPx", item.offset); put("heightPx", item.size)
                    }) }
                })
            }
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().sendStatus(2,
                android.os.Bundle().apply { putString("qa_observation", observation.toString()) })
        }
    }
    private fun centered(region: String, text: String) {
        val r = rule.onNodeWithTag(region).getUnclippedBoundsInRoot()
        val t = rule.onNodeWithTag(text).getUnclippedBoundsInRoot()
        assertTrue("Content area must have height", (r.bottom - r.top) > 0.dp)
        assertTrue(abs(((r.left + r.right - t.left - t.right) / 2).value) < 1f)
        assertTrue(abs(((r.top + r.bottom - t.top - t.bottom) / 2).value) < 1f)
    }
    @Test fun mockHomeAllFollowingAndCategoryCenterBelowExistingFiltersWithoutExtraScroll() {
        var state by mutableStateOf(HomeFeedUiState(allWishes = emptyList()))
        val list = androidx.compose.foundation.lazy.LazyListState()
        rule.setContent { BuyOrByeTheme {
            Column(Modifier.fillMaxSize()) {
                HomeFeedScreen(state, {}, {}, {}, {}, {}, { _, _ -> }, Modifier.weight(1f), listState = list)
                Box(Modifier.fillMaxWidth().height(56.dp).testTag("shell_bottom"))
            }
        } }
        centered("home_empty_region", "home_empty_text")
        rule.onNodeWithText("No wishes found.").assertIsDisplayed()
        val bottom = rule.onNodeWithTag("shell_bottom").getUnclippedBoundsInRoot()
        val region = rule.onNodeWithTag("home_empty_region").getUnclippedBoundsInRoot()
        val sort = rule.onNodeWithTag("sort_button").getUnclippedBoundsInRoot()
        assertTrue(region.top >= sort.bottom)
        assertTrue(region.bottom <= bottom.top)
        observeEmptyLayout("all-idle", list)
        rule.mainClock.advanceTimeByFrame()
        rule.waitForIdle()
        observeEmptyLayout("all-next-frame-idle", list)
        val screenshot = rule.onRoot().captureToImage().asAndroidBitmap()
        val instrumentation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        val screenshotFile = java.io.File.createTempFile("qa-home-empty-", ".png", instrumentation.targetContext.cacheDir)
        screenshotFile.outputStream().use { screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        instrumentation.sendStatus(2, android.os.Bundle().apply {
            putString("qa_screenshot_path", screenshotFile.absolutePath)
        })
        rule.runOnIdle { assertFalse(list.canScrollBackward) }
        rule.runOnIdle { assertFalse(list.canScrollForward); state = state.copy(selectedTab = HomeTab.Following) }
        centered("home_empty_region", "home_empty_text")
        rule.onNodeWithText("Follow people to see their wishes here.").assertIsDisplayed()
        rule.runOnIdle { state = state.copy(selectedTab = HomeTab.All, selectedCategory = FeedCategoryFilter.Other) }
        centered("home_empty_region", "home_empty_text")
        rule.runOnIdle { assertFalse(list.canScrollForward) }
    }
    @Test fun firebaseHomeSuccessfulEmptyAndFilterEmptyStaySeparateFromLoadingErrorAndInvalid() {
        var display by mutableStateOf(FirebaseHomeDisplay.Empty)
        rule.setContent { BuyOrByeTheme {
            HomeFeedScreen(HomeFeedUiState(allWishes = emptyList()), null, null, {}, {}, {}, null,
                readOnly = true, readDisplay = display)
        } }
        centered("home_empty_region", "home_empty_text")
        rule.onNodeWithText("No accessible wishes yet.").assertIsDisplayed()
        rule.runOnIdle { display = FirebaseHomeDisplay.FilterEmpty }
        centered("home_empty_region", "home_empty_text")
        rule.onNodeWithText("No wishes match this filter.").assertIsDisplayed()
        for (phase in listOf(FirebaseHomeDisplay.Loading, FirebaseHomeDisplay.Error, FirebaseHomeDisplay.AllInvalid)) {
            rule.runOnIdle { display = phase }
            rule.onNodeWithTag("home_empty_region").assertDoesNotExist()
        }
    }
    @Test fun pointHistoryCentersOnlyBelowBalanceMonthlyTotalsAndHistoryTitle() {
        rule.setContent { BuyOrByeTheme { PointsScreen(PointsMockData.sample, {}) } }
        centered("points_empty_region", "points_empty_text")
        val title = rule.onNodeWithText("Point history").getUnclippedBoundsInRoot()
        assertTrue(rule.onNodeWithTag("points_empty_region").getUnclippedBoundsInRoot().top >= title.bottom)
        rule.onNodeWithText("200 P").assertIsDisplayed()
    }
    @Test fun shortPointScreenKeepsEmptyTextReachableWhenHeadersUseTheViewport() {
        rule.setContent { BuyOrByeTheme {
            PointsScreen(PointsMockData.sample, {}, Modifier.height(240.dp))
        } }
        rule.onNodeWithTag("points_content").performScrollToNode(hasTestTag("points_empty_text"))
        rule.onNodeWithTag("points_empty_text").performScrollTo().assertIsDisplayed()
        centered("points_empty_region", "points_empty_text")
    }
    @Test fun peopleFollowingFollowersAndSearchCenterBelowSearchAndTabs() {
        var keyboard: androidx.compose.ui.platform.SoftwareKeyboardController? = null
        lateinit var focus: androidx.compose.ui.focus.FocusManager
        lateinit var view: android.view.View
        rule.setContent {
            keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
            focus = androidx.compose.ui.platform.LocalFocusManager.current
            view = androidx.compose.ui.platform.LocalView.current
            BuyOrByeTheme { FriendsScreen(emptyList(), showBottomNavigation = false) }
        }
        centered("people_empty_region", "people_empty_text")
        rule.onNodeWithText("Not following anyone yet").assertIsDisplayed()
        val tabs = rule.onNodeWithTag("friends_tab_Following").getUnclippedBoundsInRoot()
        assertTrue(rule.onNodeWithTag("people_empty_region").getUnclippedBoundsInRoot().top > tabs.bottom)
        rule.onNodeWithTag("friends_tab_Followers").performClick()
        centered("people_empty_region", "people_empty_text")
        rule.onNodeWithText("No followers yet").assertIsDisplayed()
        rule.onNodeWithTag("friends_search").performTextInput("nobody")
        rule.runOnIdle {
            focus.clearFocus()
            keyboard?.hide()
        }
        // Observe the real window IME state, then let Compose settle the resized layout.
        rule.waitUntil(5000) {
            var hidden = false
            rule.runOnIdle {
                val insets = androidx.core.view.ViewCompat.getRootWindowInsets(view)
                hidden = insets != null && !insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime())
            }
            hidden
        }
        rule.waitForIdle()
        rule.runOnIdle {
            assertFalse("IME must be hidden before checking search layout",
                requireNotNull(androidx.core.view.ViewCompat.getRootWindowInsets(view))
                    .isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()))
        }
        centered("people_empty_region", "people_empty_text")
        rule.onNodeWithText("No users found").assertIsDisplayed()
    }
    @Test fun unresolvedPeopleDoesNotBecomeSuccessfulEmpty() {
        rule.setContent { BuyOrByeTheme {
            FriendsScreen(emptyList(), statusMessage = "Checking people…", showBottomNavigation = false)
        } }
        rule.onNodeWithText("Checking people…").assertIsDisplayed()
        rule.onNodeWithTag("people_empty_region").assertDoesNotExist()
    }
    @Test fun userProfileWishesCenterBelowHeaderAndTabsAndReviewsRemainAvailable() {
        rule.setContent { BuyOrByeTheme {
            UserProfileScreen(UserProfileMockData.mina.copy(wishes = emptyList()), false, {}, {})
        } }
        centered("profile_empty_region", "user_profile_wishes_empty")
        val tabs = rule.onNodeWithTag("user_profile_tab_Wishes").getUnclippedBoundsInRoot()
        assertTrue(rule.onNodeWithTag("profile_empty_region").getUnclippedBoundsInRoot().top > tabs.bottom)
        rule.onNodeWithTag("user_profile_tab_Reviews").performScrollTo().performClick()
        rule.onNodeWithTag("user_profile_tab_Reviews").assertIsSelected()
        rule.onNodeWithTag("profile_empty_region").assertDoesNotExist()
        rule.onNodeWithText("No reviews").assertDoesNotExist()
    }
    @Test fun firebaseAlertsKeepsMockToolbarAndCentersBodyWhileErrorsStayDistinct() {
        var state by mutableStateOf<InboxState>(InboxState.Content(emptyList()))
        rule.setContent { BuyOrByeTheme {
            FirebaseAlertsContent(state, emptyMap(), DateTimeFormatter.ISO_INSTANT, {}, {}, {})
        } }
        val region = rule.onNodeWithTag("alerts_empty_region").getUnclippedBoundsInRoot()
        val text = rule.onNodeWithTag("read_state_message").getUnclippedBoundsInRoot()
        // Mock AppBar is48dp; empty content centers in the remaining body, not behind the heading.
        assertTrue(abs(((region.left + region.right - text.left - text.right) / 2).value) < 1f)
        assertTrue(abs(((region.top + 48.dp + region.bottom - text.top - text.bottom) / 2).value) < 1f)
        rule.onNodeWithText("No alerts yet").assertIsDisplayed()
        rule.onNodeWithText("Alerts").assertIsDisplayed()
        rule.runOnIdle { state = InboxState.Loading }
        rule.onNodeWithTag("alerts_empty_region").assertDoesNotExist()
        rule.runOnIdle { state = InboxState.Error }
        rule.onNodeWithText("Could not load alerts.").assertIsDisplayed()
        rule.onNodeWithTag("alerts_empty_region").assertDoesNotExist()
    }
    @Test fun detailPartialEmptiesAreBoundedAndDoNotReplaceLoadingErrorOrInvalidComments() {
        val wish = MockFeedRepository().getWishes().first()
        var comments by mutableStateOf<CommentReadState>(CommentReadState.Content(emptyList(), 0))
        rule.setContent { BuyOrByeTheme {
            FirebaseWishDetailContent(
                WishReadItem(wish, WishReadMetadata(null, 0, false, wish.purchaseStatus, null, null, null, null)),
                comments, {}, {}, {}, summary = DetailSummary.Empty, onWishAuthorClick = null)
        } }
        rule.onNodeWithTag("detail_summary_empty_text").performScrollTo()
        centered("detail_summary_empty_region", "detail_summary_empty_text")
        rule.onNodeWithTag("detail_comments_empty_text").performScrollTo()
        centered("detail_comments_empty_region", "detail_comments_empty_text")
        val body = rule.onNodeWithTag("firebase_detail_body").getUnclippedBoundsInRoot()
        val empty = rule.onNodeWithTag("detail_comments_empty_region").getUnclippedBoundsInRoot()
        assertTrue((empty.bottom - empty.top) < (body.bottom - body.top) / 2)
        rule.runOnIdle { comments = CommentReadState.Loading }
        rule.onNodeWithTag("detail_comments_empty_region").assertDoesNotExist()
        rule.runOnIdle { comments = CommentReadState.Error(WishReadSource.Comments) }
        rule.onNodeWithText("Comments unavailable.").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("detail_comments_empty_region").assertDoesNotExist()
        rule.runOnIdle { comments = CommentReadState.Content(emptyList(), 1) }
        rule.onNodeWithTag("detail_comments_empty_region").assertDoesNotExist()
        rule.onNodeWithText("Some comments could not be displayed.").performScrollTo().assertIsDisplayed()
    }
}
