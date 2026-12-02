package com.example.buyorbye.data.feed.read

import com.example.buyorbye.data.feed.Wish
import kotlinx.coroutines.flow.Flow

/** Raw Firestore fields stay behind the gateway so mapping can be tested without Firebase. */
data class WishReadDocument(
    val documentId: String,
    val fields: Map<String, Any?>,
    val hasPendingWrites: Boolean = false,
)
data class VoteReadDocument(
    val documentId: String,
    val fields: Map<String, Any?>,
    val hasPendingWrites: Boolean = false,
)
data class ReadSnapshot<T>(
    val value: T,
    val fromCache: Boolean,
    val hasPendingWrites: Boolean = false,
)

typealias WishReadStatus = com.example.buyorbye.data.feed.PurchaseStatus

data class WishReadMetadata(
    val authorProfileUrl: String?,
    val likeCount: Int?,
    val isLiked: Boolean?,
    val status: WishReadStatus?,
    val satisfactionRating: Float?,
    val purchaseReview: String?,
    val aiCommentSummary: String?,
    val aiSummaryUpdatedAtMillis: Long?,
)

data class WishReadItem(val wish: Wish, val metadata: WishReadMetadata) {
    val acceptsNewParticipation: Boolean get() = metadata.status == WishReadStatus.Voting
}

enum class WishReadSource { Authentication, Wishes, Votes, Hidden, Reported, Following, Comments, Mapping, Timeout }

sealed interface WishFeedReadState {
    data object Loading : WishFeedReadState
    /** An empty list with rejectedDocumentCount > 0 is not a verified empty feed. */
    data class Content(
        val items: List<WishReadItem>,
        val rejectedDocumentCount: Int,
        /** Valid mapped wishes omitted by visibility, following, or hidden policy. */
        val accessExcludedDocumentCount: Int = 0,
        /** Server-confirmed viewer relationship used by the same access decision. */
        val followingIds: Set<String> = emptySet(),
        val hiddenWishIds: Set<String> = emptySet(),
    ) : WishFeedReadState
    data class Error(val source: WishReadSource) : WishFeedReadState
}

interface WishReadGateway : com.example.buyorbye.data.social.ReportedUsersReadGateway {
    val authenticatedUserId: String?
    fun observeWishes(): Flow<ReadSnapshot<List<WishReadDocument>>>
    fun observeUserVotes(userId: String): Flow<ReadSnapshot<List<VoteReadDocument>>>
    fun observeHiddenWishIds(userId: String): Flow<ReadSnapshot<Set<String>>>
    fun observeFollowingIds(userId: String): Flow<ReadSnapshot<Set<String>>>
    /** For INT-03D. Callers must apply WishReadAccessPolicy before presenting detail. */
    fun observeWishById(wishId: String): Flow<ReadSnapshot<WishReadDocument?>>
}
