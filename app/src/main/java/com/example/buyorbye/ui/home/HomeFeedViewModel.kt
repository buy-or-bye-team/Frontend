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
    val reportedUserIds: Set<String> = emptySet(),
    val selectedCategory: FeedCategoryFilter = FeedCategoryFilter.All,
    val selectedSort: FeedSortOption = FeedSortOption.EndingSoon,
    val allWishes: List<Wish> = emptyList(),
    val visibleCommentsByWishId: Map<String, List<WishComment>> = emptyMap(),
    val referenceTime: Instant = Instant.EPOCH,
    val points: com.example.buyorbye.ui.points.MockPointState = com.example.buyorbye.ui.points.MockPointState(),
    val purchaseReviews: Map<String, com.example.buyorbye.data.review.PurchaseReviewInput> = emptyMap(),
) {
    val visibleWishes: List<Wish>
        get() = sortWishes(allWishes.filter { wish ->
            wish.openForVoting(referenceTime) && canRead(wish) && !byReportedAuthor(wish) && (selectedTab == HomeTab.All || (wish.authorUserId != viewerId && wish.authorUserId in followingIds)) &&
                selectedCategory.matches(wish.category)
        }, selectedSort)

    fun byReportedAuthor(wish: Wish) = com.example.buyorbye.data.social.isByReportedAuthor(wish.authorUserId, viewerId, reportedUserIds)

    fun canRead(wish: Wish) = WishReadAccessPolicy.canRead(wish.scope, wish.authorUserId, viewerId, followingIds, wish.id)

    val pointBalance: Int get() = points.balance

    val resultCount: Int get() = visibleWishes.size
}

class HomeFeedViewModel(
    private val feedRepository: FeedRepository,
    private val commentRepository: CommentRepository = MockCommentRepository(),
    private val viewerId: String = MockViewerId,
) : ViewModel() {

    private var sessionActive = true
    private val pendingCommentDeletes = mutableMapOf<String, DeletedCommentSnapshot>()

    private fun currentWishes() = feedRepository.getWishes().map {
        it.copy(commentCount = commentRepository.getVisibleComments(it.id).size)
    }
    private val initialWishes = currentWishes()
    private val _uiState = MutableStateFlow(
        HomeFeedUiState(
            viewerId = viewerId,
            followingIds = FriendsMockData.initialFollowingIds,
            allWishes = initialWishes,
            visibleCommentsByWishId = initialWishes.associate { wish ->
                wish.id to commentRepository.getVisibleComments(wish.id)
            },
            referenceTime = feedRepository.referenceTime,
        ),
    )
    val uiState = _uiState.asStateFlow()

    // Eligibility outlives comment deletion/Undo. Seed activity is never retroactively rewarded.
    private val rewardedComments = initialWishes.filter { wish ->
        commentRepository.getVisibleComments(wish.id).any { it.isOwnedByCurrentUser || it.authorUserId == viewerId }
    }.mapTo(mutableSetOf()) { it.id }
    internal fun review(id: String) = _uiState.value.purchaseReviews[id]
    @Synchronized internal fun saveReview(id: String, input: com.example.buyorbye.data.review.PurchaseReviewInput) {
        if (!sessionActive || !input.valid()) return
        val wish = currentWishes().firstOrNull { it.id == id && it.authorUserId == viewerId } ?: return
        val state = _uiState.value
        val rewardId = "review:$viewerId:$id"
        val first = wish.purchaseStatus == com.example.buyorbye.data.feed.PurchaseStatus.Voting &&
            id !in state.purchaseReviews && state.points.transactions.none { it.historyId == rewardId }
        feedRepository.setPurchaseStatus(id, if (input.bought) com.example.buyorbye.data.feed.PurchaseStatus.Bought
            else com.example.buyorbye.data.feed.PurchaseStatus.NotBought)
        val points = if (first) state.points.copy(transactions = state.points.transactions +
            com.example.buyorbye.data.model.PointHistoryDto(rewardId, 15, "Purchase reviewed",
                feedRepository.referenceTime.toEpochMilli())) else state.points
        _uiState.value = state.copy(allWishes = currentWishes(), points = points,
            purchaseReviews = state.purchaseReviews + (id to input))
    }

    @Synchronized fun onTabSelected(tab: HomeTab) {
        _uiState.update { state ->
            if (state.selectedTab == tab) state else state.copy(selectedTab = tab)
        }
    }

    @Synchronized fun onCategorySelected(category: FeedCategoryFilter) {
        _uiState.update { state ->
            if (state.selectedCategory == category) state
            else state.copy(selectedCategory = category)
        }
    }

    @Synchronized fun onSortApplied(sort: FeedSortOption) {
        _uiState.update { state ->
            if (state.selectedSort == sort) state else state.copy(selectedSort = sort)
        }
    }

    @Synchronized fun updateClock() {
        if (!sessionActive) return
        publish(_uiState.value.points)
    }
    @Synchronized fun updateFollowing(ids: Set<String>) {
        if (sessionActive) _uiState.update { it.copy(followingIds = ids) }
    }

    private fun publish(points: com.example.buyorbye.ui.points.MockPointState) {
        val wishes = currentWishes()
        _uiState.value = _uiState.value.copy(allWishes = wishes, points = points,
            referenceTime = feedRepository.referenceTime,
            visibleCommentsByWishId = wishes.associate { it.id to commentRepository.getVisibleComments(it.id) })
    }

    private fun eligibleWish(id: String): Wish? {
        val state = _uiState.value
        if (!sessionActive) return null
        return currentWishes().firstOrNull { it.id == id && it.isAccessible && state.canRead(it) &&
            it.purchaseStatus == com.example.buyorbye.data.feed.PurchaseStatus.Voting }
    }

    @Synchronized fun onVote(wishId: String, choice: VoteChoice) {
        onVoteWithComment(wishId, choice, "")
    }

    /** Compatibility helper with independent reward markers; current UI never supplies a comment here. */
    @Synchronized fun onVoteWithComment(wishId: String, choice: VoteChoice, draft: String): Boolean {
        val wish = eligibleWish(wishId) ?: return false
        if (wish.authorUserId.isNullOrBlank() || wish.authorUserId == viewerId ||
            !wish.openForVoting(feedRepository.referenceTime)) return false
        val content = draft.trim()
        val effect = com.example.buyorbye.data.feed.vote.VoteTransactionPolicy.effect(
            wish.localVote, choice, wish.buyVotes, wish.byeVotes)
        if (!effect.changed && content.isEmpty()) return true
        val comment = if (content.isNotEmpty())
            commentRepository.addComment(wishId, MOCK_COMMENT_AUTHOR, content) ?: return false else null
        if (comment != null) commentRepository.attachLocalAuthor(comment, viewerId)
        try {
            feedRepository.vote(wishId, choice)
        } catch (failure: Exception) {
            // Concrete Mock repositories are synchronous. A rejected vote must not retain its draft comment.
            if (comment != null) commentRepository.deleteOwnedComment(wishId, comment.id)
            return false
        }
        if (comment != null) feedRepository.incrementCommentCount(wishId)
        val state = _uiState.value
        val rewardId = "vote:$viewerId:$wishId"
        var points = if (effect.first && state.points.transactions.none { it.historyId == rewardId })
            state.points.copy(transactions = state.points.transactions + com.example.buyorbye.data.model.PointHistoryDto(
                historyId = rewardId, amount = 10, reason = "Voted",
                createdAt = feedRepository.referenceTime.toEpochMilli())) else state.points
        if (comment != null) {
            val commentId = "comment:$viewerId:$wishId"
            if (wishId !in rewardedComments && points.transactions.none { it.historyId == commentId }) {
                points = points.copy(transactions = points.transactions + com.example.buyorbye.data.model.PointHistoryDto(
                    commentId, 10, "Commented", feedRepository.referenceTime.toEpochMilli()))
            }
            rewardedComments += wishId
        }
        publish(points)
        return true
    }

    @Synchronized fun onCommentSubmit(wishId: String, draft: String): Boolean {
        val wish = eligibleWish(wishId) ?: return false

        val comment = commentRepository.addComment(
            wishId = wishId,
            authorNickname = MOCK_COMMENT_AUTHOR,
            content = draft,
        ) ?: return false
        commentRepository.attachLocalAuthor(comment, viewerId)
        feedRepository.incrementCommentCount(wishId)

        val state = _uiState.value
        val rewardId = "comment:$viewerId:$wishId"
        val first = !wish.authorUserId.isNullOrBlank() && wish.authorUserId != viewerId &&
            wishId !in rewardedComments && state.points.transactions.none { it.historyId == rewardId }
        rewardedComments += wishId
        val points = if (first) state.points.copy(transactions = state.points.transactions +
            com.example.buyorbye.data.model.PointHistoryDto(rewardId, 10, "Commented",
                feedRepository.referenceTime.toEpochMilli())) else state.points
        publish(points)
        return comment.content.isNotBlank()
    }

    @Synchronized fun onCommentEdit(wishId: String, commentId: String, content: String): Boolean {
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

    @Synchronized fun onCommentDelete(wishId: String, commentId: String): DeletedCommentSnapshot? {
        if (eligibleWish(wishId) == null) return null
        val deleted = commentRepository.deleteOwnedComment(wishId, commentId) ?: return null
        pendingCommentDeletes[commentId] = deleted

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

    @Synchronized fun commentDeleteRestriction(wishId: String): String? {
        if (!sessionActive) return null
        val state = _uiState.value
        val wish = currentWishes().firstOrNull { it.id == wishId && state.canRead(it) }
        return com.example.buyorbye.data.feed.comment.purchaseResultDeleteMessage(wish)
    }

    @Synchronized fun onCommentUndoDelete(snapshot: DeletedCommentSnapshot): Boolean {
        val wishId = snapshot.comment.wishId
        if (pendingCommentDeletes[snapshot.comment.id] !== snapshot) return false
        if (eligibleWish(wishId) == null) return false
        if (!commentRepository.restoreDeletedComment(snapshot)) return false
        pendingCommentDeletes.remove(snapshot.comment.id)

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

    @Synchronized fun onWishCreate(request: CreateWishRequest): Wish {
        check(sessionActive) { "Mock session has ended." }
        val ownedRequest = request.copy(authorUserId = viewerId)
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

    @Synchronized fun endSession() {
        sessionActive = false
        rewardedComments.clear()
        pendingCommentDeletes.clear()
        _uiState.value = HomeFeedUiState(viewerId = null)
    }

    override fun onCleared() { endSession() }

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
