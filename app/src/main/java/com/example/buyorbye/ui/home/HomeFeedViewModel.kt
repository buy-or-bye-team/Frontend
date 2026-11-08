package com.example.buyorbye.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.buyorbye.data.feed.FeedCategoryFilter
import com.example.buyorbye.data.feed.FeedRepository
import com.example.buyorbye.data.feed.FeedScope
import com.example.buyorbye.data.feed.FeedSortOption
import com.example.buyorbye.data.feed.CommentRepository
import com.example.buyorbye.data.feed.CreateWishRequest
import com.example.buyorbye.data.feed.DeletedCommentSnapshot
import com.example.buyorbye.data.feed.MockCommentRepository
import com.example.buyorbye.data.feed.MockFeedRepository
import com.example.buyorbye.data.feed.VoteChoice
import com.example.buyorbye.data.feed.Wish
import com.example.buyorbye.data.feed.WishComment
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
    val visibleCommentsByWishId: Map<String, List<WishComment>> = emptyMap(),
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
    private val commentRepository: CommentRepository = MockCommentRepository(),
) : ViewModel() {

    private val initialWishes = feedRepository.getWishes()
    private val _uiState = MutableStateFlow(
        HomeFeedUiState(
            allWishes = initialWishes,
            visibleCommentsByWishId = initialWishes.associate { wish ->
                wish.id to commentRepository.getVisibleComments(wish.id)
            },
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

    fun onCommentSubmit(wishId: String, draft: String): Boolean {
        if (_uiState.value.allWishes.none { wish -> wish.id == wishId }) return false

        val comment = commentRepository.addComment(
            wishId = wishId,
            authorNickname = MOCK_COMMENT_AUTHOR,
            content = draft,
        ) ?: return false
        val updatedWishes = feedRepository.incrementCommentCount(wishId)

        _uiState.update { state ->
            state.copy(
                allWishes = updatedWishes,
                visibleCommentsByWishId = state.visibleCommentsByWishId +
                    (wishId to commentRepository.getVisibleComments(wishId)),
            )
        }
        return comment.content.isNotBlank()
    }

    fun onCommentEdit(wishId: String, commentId: String, content: String): Boolean {
        if (_uiState.value.allWishes.none { wish -> wish.id == wishId }) return false
        commentRepository.updateOwnedComment(wishId, commentId, content) ?: return false

        _uiState.update { state ->
            state.copy(
                visibleCommentsByWishId = state.visibleCommentsByWishId +
                    (wishId to commentRepository.getVisibleComments(wishId)),
            )
        }
        return true
    }

    fun onCommentDelete(wishId: String, commentId: String): DeletedCommentSnapshot? {
        if (_uiState.value.allWishes.none { wish -> wish.id == wishId }) return null
        val deleted = commentRepository.deleteOwnedComment(wishId, commentId) ?: return null

        val updatedWishes = feedRepository.decrementCommentCount(wishId)
        _uiState.update { state ->
            state.copy(
                allWishes = updatedWishes,
                visibleCommentsByWishId = state.visibleCommentsByWishId +
                    (wishId to commentRepository.getVisibleComments(wishId)),
            )
        }
        return deleted
    }

    fun onCommentUndoDelete(snapshot: DeletedCommentSnapshot): Boolean {
        val wishId = snapshot.comment.wishId
        if (_uiState.value.allWishes.none { wish -> wish.id == wishId }) return false
        if (!commentRepository.restoreDeletedComment(snapshot)) return false

        val updatedWishes = feedRepository.incrementCommentCount(wishId)
        _uiState.update { state ->
            state.copy(
                allWishes = updatedWishes,
                visibleCommentsByWishId = state.visibleCommentsByWishId +
                    (wishId to commentRepository.getVisibleComments(wishId)),
            )
        }
        return true
    }

    fun onWishCreate(request: CreateWishRequest): Wish {
        val createdWish = feedRepository.createWish(request)
        _uiState.update { state ->
            state.copy(
                allWishes = feedRepository.getWishes(),
                visibleCommentsByWishId = state.visibleCommentsByWishId +
                    (createdWish.id to commentRepository.getVisibleComments(createdWish.id)),
            )
        }
        return createdWish
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                HomeFeedViewModel(
                    feedRepository = MockFeedRepository(),
                    commentRepository = MockCommentRepository(),
                )
            }
        }

        private const val MOCK_COMMENT_AUTHOR = "me"
    }
}
