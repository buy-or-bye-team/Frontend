package com.example.buyorbye.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.buyorbye.data.feed.FeedCategoryFilter
import com.example.buyorbye.data.feed.FeedRepository
import com.example.buyorbye.data.feed.FeedScope
import com.example.buyorbye.data.feed.FeedSortOption
import com.example.buyorbye.data.feed.MockFeedRepository
import com.example.buyorbye.data.feed.VoteChoice
import com.example.buyorbye.data.feed.Wish
import com.example.buyorbye.data.feed.filterAndSortWishes
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class HomeFeedUiState(
    val selectedScope: FeedScope = FeedScope.Public,
    val selectedCategory: FeedCategoryFilter = FeedCategoryFilter.All,
    val selectedSort: FeedSortOption = FeedSortOption.EndingSoon,
    val allWishes: List<Wish> = emptyList(),
    val referenceTime: Instant = Instant.EPOCH,
) {
    val visibleWishes: List<Wish>
        get() = filterAndSortWishes(
            wishes = allWishes,
            scope = selectedScope,
            category = selectedCategory,
            sort = selectedSort,
        )

    val resultCount: Int get() = visibleWishes.size
}

class HomeFeedViewModel(
    private val feedRepository: FeedRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        HomeFeedUiState(
            allWishes = feedRepository.getWishes(),
            referenceTime = feedRepository.referenceTime,
        ),
    )
    val uiState = _uiState.asStateFlow()

    fun onScopeSelected(scope: FeedScope) {
        _uiState.update { state ->
            if (state.selectedScope == scope) state else state.copy(selectedScope = scope)
        }
    }

    fun onCategorySelected(category: FeedCategoryFilter) {
        _uiState.update { state ->
            if (state.selectedCategory == category) state
            else state.copy(selectedCategory = category)
        }
    }

    fun onSortApplied(sort: FeedSortOption) {
        _uiState.update { state ->
            if (state.selectedSort == sort) state else state.copy(selectedSort = sort)
        }
    }

    fun onVote(wishId: String, choice: VoteChoice) {
        _uiState.update { state ->
            state.copy(allWishes = feedRepository.vote(wishId, choice))
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                HomeFeedViewModel(feedRepository = MockFeedRepository())
            }
        }
    }
}
