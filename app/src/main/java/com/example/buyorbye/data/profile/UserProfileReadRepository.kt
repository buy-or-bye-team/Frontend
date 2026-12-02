package com.example.buyorbye.data.profile

import com.example.buyorbye.data.feed.read.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*

/** Public presentation fields only; never transports another user's email, balance or activity. */
internal data class PublicUserProfile(val uid: String, val nickname: String, val avatarUrl: String?,
    val followerIds: Set<String>, val followingIds: Set<String>)

internal sealed interface UserProfileReadState {
    data object Loading : UserProfileReadState
    data object Error : UserProfileReadState
    data object Unavailable : UserProfileReadState
    data class Content(val profile: PublicUserProfile, val viewerFollowingIds: Set<String>,
        val wishes: List<WishReadItem>) : UserProfileReadState
}

internal interface UserProfileReadGateway : com.example.buyorbye.data.social.ReportedUsersReadGateway {
    val authenticatedUserId: String?
    fun observeUser(viewer: String, target: String): Flow<ReadSnapshot<PublicUserProfile?>>
    fun observeFollowing(viewer: String): Flow<ReadSnapshot<Set<String>>>
    fun observeVotes(viewer: String): Flow<ReadSnapshot<List<VoteReadDocument>>>
    fun observeAuthorWishes(viewer: String, target: String, includeFollowers: Boolean): Flow<ReadSnapshot<List<WishReadDocument>>>
}

internal class UserProfileReadRepository(private val gateway: UserProfileReadGateway) {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(viewer: String, target: String): Flow<UserProfileReadState> = flow {
        require(validUid(viewer) && validUid(target) && gateway.authenticatedUserId == viewer)
        emitAll(combine(gateway.observeUser(viewer, target), gateway.observeFollowing(viewer), gateway.observeReportedUserIds(viewer)) { user, following, reported -> Triple(user, following, reported) }
            .transformLatest { (user, following, reported) ->
                emit(UserProfileReadState.Loading)
                check(gateway.authenticatedUserId == viewer)
                if (!user.confirmed || !following.confirmed || !reported.confirmed) return@transformLatest
                val profile = user.value
                if (profile == null) { emit(UserProfileReadState.Unavailable); return@transformLatest }
                check(profile.uid == target && profile.nickname.isNotBlank())
                check((profile.followerIds + profile.followingIds + following.value).all(::validUid))
                if (com.example.buyorbye.data.social.isByReportedAuthor(target, viewer, reported.value)) {
                    emit(UserProfileReadState.Content(profile, following.value, emptyList()))
                    return@transformLatest
                }
                val includeFollowers = viewer == target || target in following.value
                combine(gateway.observeAuthorWishes(viewer, target, includeFollowers), gateway.observeVotes(viewer)) { wishes, votes -> wishes to votes }
                    .collect { (snapshot, votes) ->
                    check(gateway.authenticatedUserId == viewer)
                    if (!snapshot.confirmed || snapshot.value.any { it.hasPendingWrites } ||
                        !votes.confirmed || votes.value.any { it.hasPendingWrites }) {
                        emit(UserProfileReadState.Loading)
                    } else {
                        val choices = votes.value.associate { it.documentId to WishReadMapper.vote(it, viewer) }
                        val rows = snapshot.value.map { doc ->
                            checkNotNull(WishReadMapper.map(doc, viewer, choices[doc.documentId])).also {
                                check(it.wish.authorUserId == target)
                            }
                        }.filter { item -> WishReadAccessPolicy.canRead(item.wish.scope, target, viewer, following.value, item.wish.id) }
                            .distinctBy { it.wish.id }
                            .sortedWith(compareByDescending<WishReadItem> { it.wish.createdAt }.thenBy { it.wish.id })
                        emit(UserProfileReadState.Content(profile, following.value, rows))
                    }
                }
            }.buffer(0))
    }.onStart { emit(UserProfileReadState.Loading) }.catch {
        if (it is CancellationException) throw it
        emit(UserProfileReadState.Error)
    }

    private val ReadSnapshot<*>.confirmed get() = !fromCache && !hasPendingWrites
    private fun validUid(uid: String) = uid.isNotBlank() && '/' !in uid
}
