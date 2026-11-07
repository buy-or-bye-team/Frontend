package com.example.buyorbye.ui.home

import com.example.buyorbye.data.feed.FeedCategoryFilter
import com.example.buyorbye.data.feed.FeedScope
import com.example.buyorbye.data.feed.FeedSortOption
import com.example.buyorbye.data.feed.MockFeedRepository
import com.example.buyorbye.data.feed.VoteChoice
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeFeedViewModelTest {

    private val clock = Clock.fixed(
        Instant.parse("2026-11-07T00:00:00Z"),
        ZoneOffset.UTC,
    )

    @Test
    fun initialStateShowsBothPublicWishesAndActualCount() {
        val viewModel = HomeFeedViewModel(MockFeedRepository(clock))
        val state = viewModel.uiState.value

        assertEquals(FeedScope.Public, state.selectedScope)
        assertEquals(FeedCategoryFilter.All, state.selectedCategory)
        assertEquals(FeedSortOption.EndingSoon, state.selectedSort)
        assertEquals(2, state.resultCount)
        assertEquals(
            listOf(
                MockFeedRepository.AIRPODS_ID,
                MockFeedRepository.MECHANICAL_KEYBOARD_ID,
            ),
            state.visibleWishes.map { it.id },
        )
    }

    @Test
    fun scopeAndCategoryChangesRecomputeVisibleWishesWithoutDuplicatedState() {
        val viewModel = HomeFeedViewModel(MockFeedRepository(clock))

        viewModel.onScopeSelected(FeedScope.Friends)
        assertEquals(2, viewModel.uiState.value.resultCount)

        viewModel.onCategorySelected(FeedCategoryFilter.Electronics)
        assertEquals(
            MockFeedRepository.WIRELESS_HEADPHONES_ID,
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
}
