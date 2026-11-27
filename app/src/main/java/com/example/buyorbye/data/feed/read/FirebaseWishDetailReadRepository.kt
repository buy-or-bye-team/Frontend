package com.example.buyorbye.data.feed.read

import com.example.buyorbye.data.feed.VoteChoice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

sealed interface WishDetailReadState {
    data object Loading : WishDetailReadState
    data class Content(val item: WishReadItem) : WishDetailReadState
    data object Missing : WishDetailReadState
    data object Restricted : WishDetailReadState
    data object Invalid : WishDetailReadState
    data class Error(val source: WishReadSource) : WishDetailReadState
}

interface WishDetailReadRepository {
    fun observeDetail(userId: String, wishId: String): Flow<WishDetailReadState>
    fun observeComments(userId: String, wishId: String): Flow<CommentReadState>
}

class FirebaseWishDetailReadRepository(
    private val wishGateway: WishReadGateway,
    private val commentGateway: CommentReadGateway,
) : WishDetailReadRepository {
    override fun observeDetail(userId: String, wishId: String): Flow<WishDetailReadState> {
        if (userId.isBlank() || wishId.isBlank() || wishGateway.authenticatedUserId != userId)
            return flowOf(WishDetailReadState.Error(WishReadSource.Authentication))
        val wish = wishGateway.observeWishById(wishId).tag(WishReadSource.Wishes)
        val votes = wishGateway.observeUserVotes(userId).tag(WishReadSource.Votes)
        val hidden = wishGateway.observeHiddenWishIds(userId).tag(WishReadSource.Hidden)
        val following = wishGateway.observeFollowingIds(userId).tag(WishReadSource.Following)
        return combine(wish, votes, hidden, following) { w, v, h, f ->
            if (wishGateway.authenticatedUserId != userId) return@combine WishDetailReadState.Error(WishReadSource.Authentication)
            if (w.fromCache || v.fromCache || h.fromCache || f.fromCache ||
                w.hasPendingWrites || w.value?.hasPendingWrites == true ||
                h.hasPendingWrites || f.hasPendingWrites ||
                (v.hasPendingWrites && v.value.none { it.hasPendingWrites }) ||
                v.value.any { it.documentId == wishId && it.hasPendingWrites }) {
                return@combine WishDetailReadState.Loading
            }
            val document = w.value ?: return@combine WishDetailReadState.Missing
            val votesByWish = mutableMapOf<String, VoteChoice>()
            for (vote in v.value) {
                if (vote.hasPendingWrites) continue
                val choice = WishReadMapper.vote(vote, userId)
                    ?: return@combine WishDetailReadState.Error(WishReadSource.Votes)
                votesByWish[vote.documentId] = choice
            }
            val mapped = WishReadMapper.map(document, userId, votesByWish[document.documentId])
                ?: return@combine WishDetailReadState.Invalid
            if (!WishReadAccessPolicy.canRead(mapped.wish.scope, mapped.wish.authorUserId,
                    userId, f.value, h.value, mapped.wish.id)) WishDetailReadState.Restricted
            else WishDetailReadState.Content(mapped)
        }.onStart { emit(WishDetailReadState.Loading) }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(WishDetailReadState.Error((error as? ReadFailure)?.source ?: WishReadSource.Mapping))
            }
    }

    override fun observeComments(userId: String, wishId: String): Flow<CommentReadState> {
        if (userId.isBlank() || wishId.isBlank() || wishGateway.authenticatedUserId != userId ||
            commentGateway.authenticatedUserId != userId)
            return flowOf(CommentReadState.Error(WishReadSource.Authentication))
        return commentGateway.observeComments(wishId).map { snapshot ->
            if (wishGateway.authenticatedUserId != userId || commentGateway.authenticatedUserId != userId)
                return@map CommentReadState.Error(WishReadSource.Authentication)
            if (snapshot.fromCache ||
                (snapshot.hasPendingWrites && snapshot.value.none { it.hasPendingWrites })) {
                return@map CommentReadState.Loading
            }
            var rejected = 0
            val items = snapshot.value.mapNotNull { raw ->
                if (raw.hasPendingWrites) return@mapNotNull null
                CommentReadMapper.map(raw, wishId, userId) ?: run { rejected++; null }
            }
            if (items.isEmpty() && (snapshot.hasPendingWrites ||
                    snapshot.value.any { it.hasPendingWrites })) {
                CommentReadState.Loading
            } else CommentReadState.Content(items, rejected,
                snapshot.hasPendingWrites || snapshot.value.any { it.hasPendingWrites })
        }.onStart { emit(CommentReadState.Loading) }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(CommentReadState.Error(WishReadSource.Comments))
            }
    }

    private fun <T> Flow<T>.tag(source: WishReadSource): Flow<T> = catch { failure ->
        if (failure is CancellationException) throw failure
        throw ReadFailure(source, failure)
    }
    private class ReadFailure(val source: WishReadSource, cause: Throwable) : RuntimeException(cause)
}
