package com.example.buyorbye.ui.home

import com.example.buyorbye.ui.friends.FriendsMockData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.buyorbye.data.feed.FeedCategoryFilter
import com.example.buyorbye.data.feed.FeedRepository
import com.example.buyorbye.data.feed.read.WishReadAccessPolicy
import com.example.buyorbye.data.feed.matches
import com.example.buyorbye.data.feed.FeedSortOption
import com.example.buyorbye.data.feed.CommentRepository
import com.example.buyorbye.data.feed.CreateWishRequest
import com.example.buyorbye.data.feed.DeletedCommentSnapshot
import com.example.buyorbye.data.feed.MockCommentRepository
import com.example.buyorbye.data.feed.MockFeedRepository
import com.example.buyorbye.data.feed.VoteChoice
import com.example.buyorbye.data.feed.Wish
import com.example.buyorbye.data.feed.WishComment
import com.example.buyorbye.data.feed.sortWishes
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class HomeTab { All, Following }

internal const val MockViewerId = "mock-user-me"

data class HomeFeedUiState(
    val selectedTab: HomeTab = HomeTab.All,
    val viewerId: String? = MockViewerId,
    val followingIds: Set<String> = emptySet(),
    val selectedCategory: FeedCategoryFilter = FeedCategoryFilter.All,
    val selectedSort: FeedSortOption = FeedSortOption.EndingSoon,
    val allWishes: List<Wish> = emptyList(),
    val visibleCommentsByWishId: Map<String, List<WishComment>> = emptyMap(),
    val referenceTime: Instant = Instant.EPOCH,
    val points: com.example.buyorbye.ui.points.MockPointState = com.example.buyorbye.ui.points.MockPointState(),
) {
    val visibleWishes: List<Wish>
        get() = sortWishes(allWishes.filter { wish ->
            wish.openForVoting(referenceTime) && canRead(wish) && (selectedTab == HomeTab.All || (wish.authorUserId != viewerId && wish.authorUserId in followingIds)) &&
                selectedCategory.matches(wish.category)
        }, selectedSort)

    fun canRead(wish: Wish) = WishReadAccessPolicy.canRead(wish.scope, wish.authorUserId, viewerId, followingIds, wish.id)

    val pointBalance: Int get() = points.balance

    val resultCount: Int get() = visibleWishes.size
}

class HomeFeedViewModel(
    private val feedRepository: FeedRepository,
    private val commentRepository: CommentRepository = MockCommentRepository(),
) : ViewModel() {

    private fun currentWishes() = feedRepository.getWishes().map {
        it.copy(commentCount = commentRepository.getVisibleComments(it.id).size)
    }
    private val initialWishes = currentWishes()
    private val _uiState = MutableStateFlow(
        HomeFeedUiState(
            followingIds = FriendsMockData.initialFollowingIds,
            allWishes = initialWishes,
            visibleCommentsByWishId = initialWishes.associate { wish ->
                wish.id to commentRepository.getVisibleComments(wish.id)
            },
            referenceTime = feedRepository.referenceTime,
        ),
    )
    val uiState = _uiState.asStateFlow()

    private val reviews = mutableMapOf<String, com.example.buyorbye.data.review.PurchaseReviewInput>()
    internal fun review(id: String) = reviews[id]
    internal fun saveReview(id: String, input: com.example.buyorbye.data.review.PurchaseReviewInput) {
        if (!input.valid() || _uiState.value.allWishes.none { it.id == id && it.authorUserId == MockViewerId }) return
        reviews[id] = input
        feedRepository.setPurchaseStatus(id, if (input.bought) com.example.buyorbye.data.feed.PurchaseStatus.Bought
            else com.example.buyorbye.data.feed.PurchaseStatus.NotBought)
        _uiState.update { it.copy(allWishes = currentWishes()) }
    }

    fun onTabSelected(tab: HomeTab) {
        _uiState.update { state ->
            if (state.selectedTab == tab) state else state.copy(selectedTab = tab)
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

    fun updateClock() { _uiState.update { it.copy(referenceTime = feedRepository.referenceTime) } }
    fun updateFollowing(ids: Set<String>) { _uiState.update { it.copy(followingIds = ids) } }

    private fun eligibleWish(id: String): Wish? {
        val state = _uiState.value
        return state.allWishes.firstOrNull { it.id == id && state.canRead(it) &&
            it.purchaseStatus == com.example.buyorbye.data.feed.PurchaseStatus.Voting }
    }

    fun onVote(wishId: String, choice: VoteChoice) {
        val wish = eligibleWish(wishId) ?: return
        if (wish.authorUserId == MockViewerId || !wish.openForVoting(feedRepository.referenceTime)) return
        _uiState.update { state ->
            feedRepository.vote(wishId, choice)
            state.copy(allWishes = currentWishes())
        }
    }

    fun onCommentSubmit(wishId: String, draft: String): Boolean {
        if (eligibleWish(wishId) == null) return false

        val comment = commentRepository.addComment(
            wishId = wishId,
            authorNickname = MOCK_COMMENT_AUTHOR,
            content = draft,
        ) ?: return false
        feedRepository.incrementCommentCount(wishId)

        _uiState.update { state ->
            state.copy(
                allWishes = currentWishes(),
                visibleCommentsByWishId = state.visibleCommentsByWishId +
                    (wishId to commentRepository.getVisibleComments(wishId)),
            )
        }
        return comment.content.isNotBlank()
    }

    fun onCommentEdit(wishId: String, commentId: String, content: String): Boolean {
        if (eligibleWish(wishId) == null) return false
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
        if (eligibleWish(wishId) == null) return null
        val deleted = commentRepository.deleteOwnedComment(wishId, commentId) ?: return null

        feedRepository.decrementCommentCount(wishId)
        _uiState.update { state ->
            state.copy(
                allWishes = currentWishes(),
                visibleCommentsByWishId = state.visibleCommentsByWishId +
                    (wishId to commentRepository.getVisibleComments(wishId)),
            )
        }
        return deleted
    }

    fun onCommentUndoDelete(snapshot: DeletedCommentSnapshot): Boolean {
        val wishId = snapshot.comment.wishId
        if (eligibleWish(wishId) == null) return false
        if (!commentRepository.restoreDeletedComment(snapshot)) return false

        feedRepository.incrementCommentCount(wishId)
        _uiState.update { state ->
            state.copy(
                allWishes = currentWishes(),
                visibleCommentsByWishId = state.visibleCommentsByWishId +
                    (wishId to commentRepository.getVisibleComments(wishId)),
            )
        }
        return true
    }

    fun onWishCreate(request: CreateWishRequest): Wish {
        val ownedRequest = if (request.authorUserId == null) request.copy(authorUserId = MockViewerId) else request
        check(_uiState.value.pointBalance >= 30) { "Not enough points to post this Wish." }
        val createdWish = feedRepository.createWish(ownedRequest)
        _uiState.update { state ->
            state.copy(
                points = state.points.copy(transactions = state.points.transactions +
                    com.example.buyorbye.data.model.PointHistoryDto(
                        historyId = createdWish.id, amount = -30,
                        reason = "Wish posted (${createdWish.title})",
                        createdAt = createdWish.createdAt.toEpochMilli())),
                allWishes = currentWishes(),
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
