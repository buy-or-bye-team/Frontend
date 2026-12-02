package com.example.buyorbye.data.feed.read

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart

interface WishFeedReadRepository {
    /** One subscription per signed-in UID; UI filtering and sorting belong to INT-03C. */
    fun observeFeed(userId: String): Flow<WishFeedReadState>
}

class FirebaseWishReadRepository(private val gateway: WishReadGateway) : WishFeedReadRepository {
    override fun observeFeed(userId: String): Flow<WishFeedReadState> {
        if (userId.isBlank() || gateway.authenticatedUserId != userId) {
            return flowOf(WishFeedReadState.Error(WishReadSource.Authentication))
        }
        val wishes = gateway.observeWishes().tag(WishReadSource.Wishes)
        val votes = gateway.observeUserVotes(userId).tag(WishReadSource.Votes)
        val hidden = gateway.observeHiddenWishIds(userId).tag(WishReadSource.Hidden)
        val reported = gateway.observeReportedUserIds(userId).tag(WishReadSource.Reported)
        val following = gateway.observeFollowingIds(userId).tag(WishReadSource.Following)
        return combine(wishes, votes, hidden, following, reported) { w, v, h, f, r ->
            if (gateway.authenticatedUserId != userId) return@combine WishFeedReadState.Error(WishReadSource.Authentication)
            if (w.fromCache || v.fromCache || h.fromCache || f.fromCache || r.fromCache || r.hasPendingWrites ||
                h.hasPendingWrites || f.hasPendingWrites ||
                (w.hasPendingWrites && w.value.none { it.hasPendingWrites }) ||
                (v.hasPendingWrites && v.value.none { it.hasPendingWrites })) {
                return@combine WishFeedReadState.Loading
            }
            // Query metadata describes the whole result. Keep unrelated server-confirmed documents,
            // but never present a locally changed Wish or vote as confirmed content.
            val pendingVoteIds = v.value.filter { it.hasPendingWrites }.mapTo(mutableSetOf()) { it.documentId }
            val voteMap = mutableMapOf<String, com.example.buyorbye.data.feed.VoteChoice>()
            for (vote in v.value) {
                if (vote.hasPendingWrites) continue
                val choice = WishReadMapper.vote(vote, userId)
                    ?: return@combine WishFeedReadState.Error(WishReadSource.Votes)
                voteMap[vote.documentId] = choice
            }
            var rejected = 0
            var accessExcluded = 0
            val items = w.value.mapNotNull { document ->
                if (document.hasPendingWrites || document.documentId in pendingVoteIds) return@mapNotNull null
                val mapped = WishReadMapper.map(document, userId, voteMap[document.documentId])
                if (mapped == null) {
                    rejected++
                    null
                } else if (mapped.wish.id !in h.value && !com.example.buyorbye.data.social.isByReportedAuthor(mapped.wish.authorUserId, userId, r.value) && WishReadAccessPolicy.canRead(
                        mapped.wish.scope,
                        mapped.wish.authorUserId,
                        userId,
                        f.value,
                        mapped.wish.id,
                    )) mapped else { accessExcluded++; null }
            }
            if (items.isEmpty() && (w.hasPendingWrites || v.hasPendingWrites ||
                    w.value.any { it.hasPendingWrites } || v.value.any { it.hasPendingWrites })) {
                WishFeedReadState.Loading
            } else WishFeedReadState.Content(items, rejected, accessExcluded, f.value, h.value)
        }.onStart { emit(WishFeedReadState.Loading) }
            .catch { failure ->
                if (failure is CancellationException) throw failure
                emit(WishFeedReadState.Error((failure as? ReadFailure)?.source ?: WishReadSource.Mapping))
            }
    }

    private fun <T> Flow<T>.tag(source: WishReadSource): Flow<T> = catch { failure ->
        if (failure is CancellationException) throw failure
        throw ReadFailure(source, failure)
    }

    private class ReadFailure(val source: WishReadSource, cause: Throwable) : RuntimeException(cause)
}
