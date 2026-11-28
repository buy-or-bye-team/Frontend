package com.example.buyorbye.ui.home

import com.example.buyorbye.data.feed.FeedCategoryFilter
import com.example.buyorbye.data.feed.CreateWishRequest
import com.example.buyorbye.data.feed.FeedScope
import com.example.buyorbye.data.feed.FeedSortOption
import com.example.buyorbye.data.feed.MockFeedRepository
import com.example.buyorbye.data.feed.MockCommentRepository
import com.example.buyorbye.data.feed.VoteChoice
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeFeedViewModelTest {

    private val clock = Clock.fixed(
        Instant.parse("2026-11-07T00:00:00Z"),
        ZoneOffset.UTC,
    )

    @Test
    fun allMockCountsFollowActualRowsAndCreatedPhotosAndBalanceSurviveVotes() {
        val comments = MockCommentRepository()
        val model = HomeFeedViewModel(MockFeedRepository(clock), comments)
        fun verify() {
            model.uiState.value.allWishes.forEach { wish ->
                assertEquals(comments.getVisibleComments(wish.id).size, wish.commentCount)
            }
        }
        verify()
        assertEquals(200, model.uiState.value.pointBalance)
        val wish = model.onWishCreate(CreateWishRequest("me", FeedScope.Public,
            com.example.buyorbye.data.feed.WishCategory.Other, "Photos", 100, "USD",
            "description", listOf("content://one", "content://two"), null))
        assertEquals(listOf("content://one", "content://two"), wish.photoUriStrings)
        assertEquals(170, model.uiState.value.pointBalance)
        model.onCommentSubmit(wish.id, "hello")
        verify()
        val row = comments.getVisibleComments(wish.id).single()
        model.onCommentEdit(wish.id, row.id, "edited")
        verify()
        val snapshot = model.onCommentDelete(wish.id, row.id)!!
        verify()
        assertTrue(model.onCommentUndoDelete(snapshot))
        assertFalse(model.onCommentUndoDelete(snapshot))
        model.onVote(MockFeedRepository.AIRPODS_ID, VoteChoice.Bye)
        verify()
        assertEquals(170, model.uiState.value.pointBalance)
    }

    @Test
    fun initialAllShowsEveryoneAndFollowedFollowersWishesAndActualCount() {
        val viewModel = HomeFeedViewModel(MockFeedRepository(clock))
        val state = viewModel.uiState.value

        assertEquals(HomeTab.All, state.selectedTab)
        assertEquals(FeedCategoryFilter.All, state.selectedCategory)
        assertEquals(FeedSortOption.EndingSoon, state.selectedSort)
        assertEquals(3, state.resultCount)
        assertEquals(
            listOf(
                MockFeedRepository.AIRPODS_ID,
                MockFeedRepository.MECHANICAL_KEYBOARD_ID,
                MockFeedRepository.ROBOT_VACUUM_ID,
            ),
            state.visibleWishes.map { it.id },
        )
    }

    @Test
    fun scopeAndCategoryChangesRecomputeVisibleWishesWithoutDuplicatedState() {
        val viewModel = HomeFeedViewModel(MockFeedRepository(clock))

        viewModel.onTabSelected(HomeTab.Following)
        assertEquals(2, viewModel.uiState.value.resultCount)

        viewModel.onCategorySelected(FeedCategoryFilter.Electronics)
        assertEquals(
            MockFeedRepository.AIRPODS_ID,
            viewModel.uiState.value.visibleWishes.single().id,
        )
        assertEquals(1, viewModel.uiState.value.resultCount)

        viewModel.onCategorySelected(FeedCategoryFilter.Home)
        assertEquals(
            MockFeedRepository.ROBOT_VACUUM_ID,
            viewModel.uiState.value.visibleWishes.single().id,
        )
        assertEquals(1, viewModel.uiState.value.resultCount)
    }

    @Test
    fun allAndFollowingUseViewerToAuthorAccessAcrossVisibilityAndOwner() {
        val template = MockFeedRepository(clock).getWishes().first()
        val wishes = listOf("me", "followed", "stranger").flatMap { id ->
            FeedScope.entries.map { scope ->
                template.copy(id = "$id-$scope", scope = scope, authorUserId = id)
            }
        }
        val state = HomeFeedUiState(viewerId = "me", followingIds = setOf("followed","me"), allWishes = wishes)
        fun HomeFeedUiState.ids() = visibleWishes.map { it.id }.toSet()
        assertEquals(setOf("me-Public","me-Friends","followed-Public","followed-Friends","stranger-Public"), state.ids())
        val following = state.copy(selectedTab = HomeTab.Following)
        assertEquals(setOf("followed-Public","followed-Friends"), following.ids())
        assertTrue(following.copy(followingIds = emptySet()).ids().isEmpty())
        assertFalse("followed-Friends" in state.copy(followingIds = emptySet()).ids())
        assertTrue(state.copy(viewerId = null).ids().isEmpty())
    }

    @Test
    fun appliedSortAndVoteUpdateCanonicalStateImmediately() {
        val viewModel = HomeFeedViewModel(MockFeedRepository(clock))

        viewModel.onSortApplied(FeedSortOption.PriceHighToLow)
        assertEquals(FeedSortOption.PriceHighToLow, viewModel.uiState.value.selectedSort)

        viewModel.onVote(MockFeedRepository.AIRPODS_ID, VoteChoice.Bye)
        val airPods = viewModel.uiState.value.allWishes
            .first { it.id == MockFeedRepository.AIRPODS_ID }
        assertEquals(VoteChoice.Bye, airPods.localVote)
        assertEquals(39, airPods.byeVotes)
    }

    @Test
    fun commentSubmissionUpdatesVisibleCommentsAndSharedWishCountAtomically() {
        val viewModel = HomeFeedViewModel(
            feedRepository = MockFeedRepository(clock),
            commentRepository = MockCommentRepository(),
        )

        assertEquals(
            2,
            viewModel.uiState.value
                .visibleCommentsByWishId[MockFeedRepository.AIRPODS_ID]
                .orEmpty()
                .size,
        )
        assertEquals(false, viewModel.onCommentSubmit(MockFeedRepository.AIRPODS_ID, "   "))
        assertEquals(false, viewModel.onCommentSubmit("missing", "Not added"))

        assertEquals(
            true,
            viewModel.onCommentSubmit(
                MockFeedRepository.AIRPODS_ID,
                "  A useful mock comment.  ",
            ),
        )
        val stateAfterComment = viewModel.uiState.value
        val airPods = stateAfterComment.allWishes
            .first { it.id == MockFeedRepository.AIRPODS_ID }
        val keyboard = stateAfterComment.allWishes
            .first { it.id == MockFeedRepository.MECHANICAL_KEYBOARD_ID }
        val visibleComments = stateAfterComment
            .visibleCommentsByWishId[MockFeedRepository.AIRPODS_ID]
            .orEmpty()

        assertEquals(3, airPods.commentCount)
        assertEquals(0, keyboard.commentCount)
        assertEquals(3, visibleComments.size)
        assertEquals("me", visibleComments.last().authorNickname)
        assertEquals("A useful mock comment.", visibleComments.last().content)

        viewModel.onVote(MockFeedRepository.AIRPODS_ID, VoteChoice.Bye)
        assertEquals(
            3,
            viewModel.uiState.value.allWishes
                .first { it.id == MockFeedRepository.AIRPODS_ID }
                .commentCount,
        )
    }

    @Test
    fun editPreservesCountAndDeleteSynchronizesCountExactlyOnce() {
        val viewModel = HomeFeedViewModel(
            feedRepository = MockFeedRepository(clock),
            commentRepository = MockCommentRepository(),
        )
        assertTrue(viewModel.onCommentSubmit(MockFeedRepository.AIRPODS_ID, "Original"))
        val owned = viewModel.uiState.value
            .visibleCommentsByWishId[MockFeedRepository.AIRPODS_ID]
            .orEmpty()
            .last()

        assertTrue(viewModel.onCommentEdit(owned.wishId, owned.id, "  Edited  "))
        assertEquals(
            "Edited",
            viewModel.uiState.value.visibleCommentsByWishId[owned.wishId].orEmpty().last().content,
        )
        assertEquals(
            3,
            viewModel.uiState.value.allWishes.first { it.id == owned.wishId }.commentCount,
        )
        assertFalse(viewModel.onCommentEdit(owned.wishId, owned.id, "   "))
        assertFalse(
            viewModel.onCommentEdit(
                owned.wishId,
                "airpods-jisoo",
                "Seeded comments stay read-only",
            ),
        )

        val deleted = viewModel.onCommentDelete(owned.wishId, owned.id)!!
        assertEquals(null, viewModel.onCommentDelete(owned.wishId, owned.id))
        assertEquals(null, viewModel.onCommentDelete(owned.wishId, "airpods-jisoo"))
        assertEquals(null, viewModel.onCommentDelete("missing", owned.id))

        val finalState = viewModel.uiState.value
        assertEquals(2, finalState.allWishes.first { it.id == owned.wishId }.commentCount)
        assertEquals(
            0,
            finalState.allWishes
                .first { it.id == MockFeedRepository.MECHANICAL_KEYBOARD_ID }
                .commentCount,
        )
        assertEquals(2, finalState.visibleCommentsByWishId[owned.wishId].orEmpty().size)

        assertTrue(viewModel.onCommentUndoDelete(deleted))
        assertFalse(viewModel.onCommentUndoDelete(deleted))
        val restoredState = viewModel.uiState.value
        assertEquals(3, restoredState.allWishes.first { it.id == owned.wishId }.commentCount)
        assertEquals(
            deleted.comment,
            restoredState.visibleCommentsByWishId[owned.wishId].orEmpty().last(),
        )
    }

    @Test
    fun creatingWishUpdatesCanonicalFeedAndInitializesEmptyComments() {
        val viewModel = HomeFeedViewModel(MockFeedRepository(clock), MockCommentRepository())
        val created = viewModel.onWishCreate(
            CreateWishRequest(
                authorNickname = "me",
                scope = FeedScope.Public,
                category = com.example.buyorbye.data.feed.WishCategory.Other,
                title = "Created from form",
                priceMinorUnits = 12_345,
                currencyCode = "USD",
                description = "",
                photoUriStrings = emptyList(),
                endsAt = null,
            ),
        )

        assertEquals(MockViewerId, created.authorUserId)
        viewModel.onVote(created.id, VoteChoice.Buy)
        assertEquals(created, viewModel.uiState.value.allWishes.last())
        assertTrue(viewModel.uiState.value.visibleCommentsByWishId[created.id].orEmpty().isEmpty())
        assertTrue(created in viewModel.uiState.value.visibleWishes)
    }
}
