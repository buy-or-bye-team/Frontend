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
        val following = gateway.observeFollowingIds(userId).tag(WishReadSource.Following)
        return combine(wishes, votes, hidden, following) { w, v, h, f ->
            if (gateway.authenticatedUserId != userId) return@combine WishFeedReadState.Error(WishReadSource.Authentication)
            if (w.fromCache || v.fromCache || h.fromCache || f.fromCache) return@combine WishFeedReadState.Loading
            val voteMap = mutableMapOf<String, com.example.buyorbye.data.feed.VoteChoice>()
            for (vote in v.value) {
                val choice = WishReadMapper.vote(vote, userId)
                    ?: return@combine WishFeedReadState.Error(WishReadSource.Votes)
                voteMap[vote.documentId] = choice
            }
            var rejected = 0
            var accessExcluded = 0
            val items = w.value.mapNotNull { document ->
                val mapped = WishReadMapper.map(document, userId, voteMap[document.documentId])
                if (mapped == null) {
                    rejected++
                    null
                } else if (WishReadAccessPolicy.canRead(
                        mapped.wish.scope,
                        mapped.wish.authorUserId,
                        userId,
                        f.value,
                        h.value,
                        mapped.wish.id,
                    )) mapped else { accessExcluded++; null }
            }
            WishFeedReadState.Content(items, rejected, accessExcluded)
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
