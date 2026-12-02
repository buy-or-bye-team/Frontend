package com.example.buyorbye.data.personal

import com.example.buyorbye.data.feed.VoteChoice
import com.example.buyorbye.data.auth.FirebaseAuthRepository
import com.example.buyorbye.data.feed.read.ReadSnapshot
import com.example.buyorbye.data.feed.read.VoteReadDocument
import com.example.buyorbye.data.feed.read.WishReadAccessPolicy
import com.example.buyorbye.data.feed.read.WishReadDocument
import com.example.buyorbye.data.feed.read.WishReadItem
import com.example.buyorbye.data.feed.read.WishReadMapper
import com.example.buyorbye.data.model.UserDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

internal interface PersonalWishGateway : com.example.buyorbye.data.social.ReportedUsersReadGateway {
    val authenticatedUserId: String?
    suspend fun liked(uid: String): List<WishReadDocument>
    fun observeParents(uid: String, ids: List<String>): Flow<ReadSnapshot<List<WishReadDocument>>> =
        flow { emit(ReadSnapshot(byIds(uid, ids), false)) }
    suspend fun owned(uid: String): List<WishReadDocument>
    suspend fun votes(uid: String): List<VoteReadDocument>
    fun observeVotes(uid: String): Flow<ReadSnapshot<List<VoteReadDocument>>> =
        flow { emit(ReadSnapshot(votes(uid), false)) }
    suspend fun byIds(uid: String, ids: List<String>): List<WishReadDocument>
}

internal sealed interface PersonalReadState {
    data object Loading : PersonalReadState
    data object Error : PersonalReadState
    data class Content(
        val profile: UserDto,
        val followerCount: Int,
        val followingCount: Int,
        val owned: List<WishReadItem>,
        val voted: List<WishReadItem>,
    ) : PersonalReadState
}

internal class PersonalWishReadRepository(
    private val gateway: PersonalWishGateway = FirestorePersonalWishGateway(),
    private val profiles: (String) -> Flow<ReadSnapshot<UserDto?>> = FirebaseAuthRepository()::observeProfileSnapshots,
) {
    private data class Lists(val owned: List<WishReadItem>, val voted: List<WishReadItem>)
    private data class PersonalVote(val wishId: String, val choice: VoteChoice, val lastVotedAt: Long)

    /** Vote mirrors and their parents stay live; owned-list reentry retains its existing query. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun observe(uid: String): Flow<PersonalReadState> {
        val owned = flow {
            require(uid.isNotBlank() && gateway.authenticatedUserId == uid)
            emit(gateway.owned(uid))
        }
        val personal = combine(owned, gateway.observeVotes(uid)) { documents, votes -> documents to votes }
            .flatMapLatest { (ownedDocuments, snapshot) ->
                check(gateway.authenticatedUserId == uid)
                if (snapshot.fromCache || snapshot.hasPendingWrites || snapshot.value.any { it.hasPendingWrites })
                    return@flatMapLatest flowOf<Lists?>(null)
                val votes = snapshot.value.mapNotNull { vote ->
                    val choice = WishReadMapper.vote(vote, uid) ?: return@mapNotNull null
                    val created = (vote.fields["createdAt"] as? Number)?.toLong() ?: 0L
                    val updated = (vote.fields["updatedAt"] as? Number)?.toLong() ?: 0L
                    PersonalVote(vote.documentId, choice, maxOf(created, updated))
                }.sortedWith(compareByDescending<PersonalVote> { it.lastVotedAt }.thenBy { it.wishId })
                    .distinctBy { it.wishId }
                val choices = votes.associate { it.wishId to it.choice }
                val ownItems = ownedDocuments.map { checkNotNull(WishReadMapper.map(it, uid, choices[it.documentId])) }
                    .onEach { check(it.wish.authorUserId == uid) }.sortedByDescending { it.wish.createdAt }
                gateway.observeParents(uid, votes.map { it.wishId }).map { parents ->
                    check(gateway.authenticatedUserId == uid)
                    if (parents.fromCache || parents.hasPendingWrites || parents.value.any { it.hasPendingWrites }) null
                    else {
                        val byId = parents.value.associate { doc ->
                            doc.documentId to checkNotNull(WishReadMapper.map(doc, uid, choices[doc.documentId]))
                        }
                        Lists(ownItems, votes.mapNotNull { byId[it.wishId] })
                    }
                }.onStart { emit(null) }
        }
        return combine(personal, profiles(uid), gateway.observeReportedUserIds(uid)) { lists, user, reported ->
            check(gateway.authenticatedUserId == uid)
            if (lists == null || user.fromCache || user.hasPendingWrites || reported.fromCache || reported.hasPendingWrites) {
                PersonalReadState.Loading
            } else {
                val profile = checkNotNull(user.value)
                check(profile.uid == uid && profile.nickname.isNotBlank())
                val following = profile.followingIds.toSet()
                fun visible(item: WishReadItem): Boolean = WishReadAccessPolicy.canRead(
                    item.wish.scope, item.wish.authorUserId, uid, following, item.wish.id,
                )
                PersonalReadState.Content(profile, profile.followerIds.toSet().size, following.size,
                    lists.owned.filter(::visible), lists.voted.filterNot { com.example.buyorbye.data.social.isByReportedAuthor(it.wish.authorUserId, uid, reported.value) }.map { it.copy(wish = it.wish.copy(isAccessible = visible(it))) })
            }
        }.onStart { emit(PersonalReadState.Loading) }.catch { error ->
            if (error is CancellationException) throw error
            emit(PersonalReadState.Error)
        }
    }

}
