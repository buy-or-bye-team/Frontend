package com.example.buyorbye.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.sp
import com.example.buyorbye.data.feed.MockFeedRepository
import com.example.buyorbye.data.feed.read.*
import com.example.buyorbye.data.feed.write.*
import com.example.buyorbye.ui.components.*
import com.example.buyorbye.ui.detail.*
import com.example.buyorbye.ui.my.FirebaseMyWishDelete
import com.example.buyorbye.ui.my.MyPageWish
import com.example.buyorbye.ui.my.MyPageWishRow
import com.example.buyorbye.ui.review.ReviewAction
import com.example.buyorbye.ui.review.ReviewSavedEffect
import com.example.buyorbye.ui.theme.BuyOrByeTheme
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Fake-only UI regression; compile/package here, execution requires an approved isolated device. */
class UiParityRegressionTest {
    @get:Rule val rule = createComposeRule()

    @Test fun loadingNeverShowsRetryButConfirmedErrorCanRecover() {
        var loading by mutableStateOf(true)
        var retries = 0
        rule.setContent { BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
            ReadStateFrame("My points", if (loading) "Loading…" else "Could not load points",
                loading = loading, onRetry = { retries++ })
        } }
        rule.onNodeWithTag("read_loading").assertExists()
        rule.onNodeWithTag("read_retry").assertDoesNotExist()
        rule.onNodeWithText("No wishes").assertDoesNotExist()
        rule.runOnIdle { loading = false }
        rule.onNodeWithTag("read_loading").assertDoesNotExist()
        rule.onNodeWithTag("read_retry").performClick()
        rule.runOnIdle { assertEquals(1, retries) }
    }

    @Test fun detailHeaderKeepsDescriptionWithoutDeleteLogoutOrInternalCopy() {
        val wish = MockFeedRepository().getWishes().first().copy(description = "Actual product description")
        var deleted = 0
        rule.setContent { BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
            FirebaseWishDetailContent(WishReadItem(wish, WishReadMetadata(null, 0, false,
                wish.purchaseStatus, null, null, null, null)), CommentReadState.Content(emptyList(), 0),
                onBack = {}, onLogout = {}, onRetryComments = {}, onDeleteWish = { deleted++ },
                deleteEnabled = true, onWishAuthorClick = null)
        } }
        rule.onNodeWithTag("firebase_wish_delete").assertDoesNotExist()
        rule.onNodeWithText("Log out").assertDoesNotExist()
        rule.onNodeWithText("Like this Wish, comment below, or add one with your vote.").assertDoesNotExist()
        rule.onNodeWithText("Status: Voting").assertDoesNotExist()
        rule.onNodeWithText("Actual product description").performScrollTo().assertIsDisplayed()
        rule.runOnIdle { assertEquals(0, deleted) }
    }

    @Test fun summaryUsesFrameAndEmptyTypographyWithNoLoadingRequestAction() {
        var summary by mutableStateOf<DetailSummary>(DetailSummary.Loading)
        var calls = 0
        rule.setContent { BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
            CommentSummarySection(summary) { calls++ }
        } }
        rule.onNodeWithTag("detail_comment_summary").assertExists()
        rule.onNodeWithText("Summarize comments").assertDoesNotExist()
        rule.onNodeWithText("Retry summary").assertDoesNotExist()
        rule.runOnIdle { summary = DetailSummary.Empty }
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithTag("detail_summary_empty_text").performSemanticsAction(
            androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { it(results) }
        assertEquals(14.sp, results.single().layoutInput.style.fontSize)
        rule.runOnIdle { summary = DetailSummary.Available }
        rule.onNodeWithText("Summarize comments").performClick()
        rule.runOnIdle { assertEquals(1, calls) }
    }

    @Test fun onlyConfirmedReviewSuccessNavigatesAndNeverTwiceOnRecomposition() {
        var action by mutableStateOf<ReviewAction>(ReviewAction.Ready)
        var active by mutableStateOf(true)
        var exits = 0
        rule.setContent {
            ReviewSavedEffect("owner", "wish", active, action) { exits++ }
            Text("Editor")
        }
        rule.runOnIdle { action = ReviewAction.Unknown }
        rule.runOnIdle { assertEquals(0, exits); action = ReviewAction.Saved(15) }
        rule.runOnIdle { assertEquals(1, exits); action = ReviewAction.Saved(0) }
        rule.runOnIdle { assertEquals(1, exits); active = false }
        rule.runOnIdle { assertEquals(1, exits) }
    }

    @Test fun reportIsConciseAndCancelDoesNotSubmit() {
        var submitted = 0
        var cancelled = 0
        rule.setContent { BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
            ReportConfirmation(onCancel = { cancelled++ }, onConfirm = { submitted++ })
        } }
        rule.onNodeWithTag("report_reason").assertDoesNotExist()
        rule.onNodeWithTag("report_confirm").assertIsEnabled()
        rule.onNodeWithTag("report_cancel").performClick()
        rule.runOnIdle { assertEquals(0, submitted); assertEquals(1, cancelled) }
        rule.onNodeWithTag("report_confirm").performClick()
        rule.runOnIdle { assertEquals(1, submitted) }
    }

    @Test fun wishManagementMenuDoesNotOpenDetailOrDeleteUntilChosen() {
        var opened = 0
        var requested = 0
        rule.setContent { BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
            MyPageWishRow(MyPageWish("wish", "wish", "Owned item", "Buy 100% · 2 comments"),
                onWishClick = { opened++ }, onDeleteClick = { requested++ })
        } }
        rule.onNodeWithTag("my_wish_manage_wish").performClick()
        rule.runOnIdle { assertEquals(0, requested); assertEquals(0, opened) }
        rule.onNodeWithTag("my_wish_delete_wish").performClick()
        rule.runOnIdle { assertEquals(1, requested); assertEquals(0, opened) }
    }

    @Test fun firebaseHomeAuthorTargetsUidAndProfileBackNeverOpensDetail() {
        val wish = MockFeedRepository().getWishes().first().copy(authorUserId = "actual-author", authorNickname = "DisplayName")
        var profileId by mutableStateOf<String?>(null)
        var detailEntries = 0
        rule.setContent { BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
            if (profileId == null) com.example.buyorbye.ui.home.WishCard(wish, java.time.Instant.now(),
                onClick = { detailEntries++ }, onVote = {}, onAuthorClick = { profileId = it },
                readOnly = true, allowReadOnlyDetail = true, allowAuthorProfile = true)
            else com.example.buyorbye.ui.profile.UserProfileScreen(
                com.example.buyorbye.ui.profile.UserProfileUiData(profileId!!, "DisplayName", "", null,
                    0, 0, 0, emptyList(), emptyList()), isFollowing = false,
                onFollowToggle = {}, onBack = { profileId = null })
        } }
        rule.onNodeWithTag("wish_author_name_${wish.id}").performClick()
        rule.runOnIdle { assertEquals("actual-author", profileId); assertEquals(0, detailEntries) }
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithTag("wish_card_${wish.id}").assertExists()
        rule.runOnIdle { assertEquals(0, detailEntries) }
    }

    @Test fun nonOwnerCannotConfirmManagedDelete() {
        var calls = 0
        val fake = object : WishDeleteRepository {
            override val authenticatedUserId = "viewer"
            override suspend fun delete(request: DeleteWishRequest): DeleteWishResult { calls++; return DeleteWishResult.NotOwner }
        }
        rule.setContent { BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
            FirebaseMyWishDelete("viewer", "other-wish", "other-author", true, fake,
                sessionActive = { true }, onDismiss = {}, onCanLeaveChanged = {})
        } }
        rule.onNodeWithTag("my_wish_delete_confirm").assertIsNotEnabled()
        rule.runOnIdle { assertEquals(0, calls) }
    }

    @Test fun confirmedManagedDeleteKeepsNavigationLockedAndSubmitsOnlyOnce() {
        val reply = CompletableDeferred<DeleteWishResult>()
        var calls = 0
        val fake = object : WishDeleteRepository {
            override val authenticatedUserId = "owner"
            override suspend fun delete(request: DeleteWishRequest): DeleteWishResult {
                calls++; assertEquals(DeleteWishRequest("owner", "managed"), request)
                return reply.await()
            }
        }
        var selected by mutableStateOf(true)
        var canLeave: () -> Boolean = { true }
        rule.setContent { BuyOrByeTheme(darkTheme = false, dynamicColor = false) {
            if (selected) FirebaseMyWishDelete("owner", "managed", "owner", true, fake,
                sessionActive = { it == "owner" }, onDismiss = { selected = false },
                onCanLeaveChanged = { canLeave = it }) else Text("My")
        } }
        rule.onNodeWithTag("my_wish_delete_confirm").performClick()
        rule.onNodeWithTag("my_wish_delete_confirm").assertIsNotEnabled()
        rule.onNodeWithTag("my_wish_delete_cancel").assertIsNotEnabled()
        rule.runOnIdle { assertEquals(1, calls); assertFalse(canLeave()); reply.complete(DeleteWishResult.Success("owner", "managed")) }
        rule.onNodeWithText("My").assertExists()
        rule.runOnIdle { assertEquals(1, calls); assertTrue(canLeave()) }
    }
}
