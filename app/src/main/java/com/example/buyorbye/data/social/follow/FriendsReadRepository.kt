package com.example.buyorbye.data.social.follow

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.transformLatest

data class RelationshipSnapshot(
    val followingIds: Set<String>,
    val followerIds: Set<String>,
    val fromCache: Boolean = false,
    val hasPendingWrites: Boolean = false,
)

data class FriendProfile(val uid: String, val nickname: String)

sealed interface FriendsReadState {
    data object Loading : FriendsReadState
    data class Content(
        val followingIds: Set<String>,
        val followerIds: Set<String>,
        val profiles: List<FriendProfile>,
        val unresolvedIds: Set<String> = emptySet(),
    ) : FriendsReadState
    data object Error : FriendsReadState
}

interface FriendsReadGateway {
    val authenticatedUserId: String?
    fun observeRelationships(userId: String): Flow<RelationshipSnapshot>
    suspend fun getUsersByIds(userIds: List<String>): List<FriendProfile>
}

interface FriendsReadRepository {
    fun observe(userId: String): Flow<FriendsReadState>
}

/** Only the viewer's following/follower IDs are resolved; no global user search. */
class FirebaseFriendsReadRepository(
    private val gateway: FriendsReadGateway = FirestoreFriendsReadGateway(),
) : FriendsReadRepository {
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observe(userId: String): Flow<FriendsReadState> {
        if (userId.isBlank() || gateway.authenticatedUserId != userId)
            return flowOf(FriendsReadState.Error)
        return gateway.observeRelationships(userId).distinctUntilChanged().transformLatest { relation ->
            emit(FriendsReadState.Loading)
            if (gateway.authenticatedUserId != userId) {
                emit(FriendsReadState.Error); return@transformLatest
            }
            if (relation.fromCache || relation.hasPendingWrites) return@transformLatest
            val ids = (relation.followingIds + relation.followerIds) - userId
            if (ids.any { it.isBlank() || '/' in it }) {
                emit(FriendsReadState.Error); return@transformLatest
            }
            val profiles = if (ids.isEmpty()) emptyList() else gateway.getUsersByIds(ids.sorted())
            if (gateway.authenticatedUserId != userId) {
                emit(FriendsReadState.Error); return@transformLatest
            }
            val valid = profiles.filter { it.uid in ids && it.uid != userId && it.nickname.isNotBlank() }
                .distinctBy { it.uid }
            emit(FriendsReadState.Content(relation.followingIds, relation.followerIds, valid,
                ids - valid.mapTo(mutableSetOf()) { it.uid }))
        }.onStart { emit(FriendsReadState.Loading) }.catch { error ->
            if (error is CancellationException) throw error
            emit(FriendsReadState.Error)
        }
    }
}
