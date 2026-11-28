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

internal interface PersonalWishGateway {
    val authenticatedUserId: String?
    suspend fun liked(uid: String): List<WishReadDocument>
    fun observeParents(uid: String, ids: List<String>): Flow<ReadSnapshot<List<WishReadDocument>>> =
        flow { emit(ReadSnapshot(byIds(uid, ids), false)) }
    suspend fun owned(uid: String): List<WishReadDocument>
    suspend fun votes(uid: String): List<VoteReadDocument>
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

    /** The personal queries are one-shot. Only the viewer's existing access inputs stay live. */
    fun observe(uid: String): Flow<PersonalReadState> {
        val personal = flow {
            require(uid.isNotBlank() && gateway.authenticatedUserId == uid)
            emit(loadLists(uid))
        }
        return combine(personal, profiles(uid)) { lists, user ->
            check(gateway.authenticatedUserId == uid)
            if (user.fromCache || user.hasPendingWrites) {
                PersonalReadState.Loading
            } else {
                val profile = checkNotNull(user.value)
                check(profile.uid == uid && profile.nickname.isNotBlank())
                val following = profile.followingIds.toSet()
                fun visible(item: WishReadItem): Boolean = WishReadAccessPolicy.canRead(
                    item.wish.scope, item.wish.authorUserId, uid, following, item.wish.id,
                )
                PersonalReadState.Content(profile, profile.followerIds.toSet().size, following.size,
                    lists.owned.filter(::visible), lists.voted.map { it.copy(wish = it.wish.copy(isAccessible = visible(it))) })
            }
        }.onStart { emit(PersonalReadState.Loading) }.catch { error ->
            if (error is CancellationException) throw error
            emit(PersonalReadState.Error)
        }
    }

    private suspend fun loadLists(uid: String): Lists {
        val votes = gateway.votes(uid).mapNotNull { vote ->
            val choice = WishReadMapper.vote(vote, uid) ?: return@mapNotNull null
            val created = vote.fields["createdAt"] as? Long ?: 0L
            val updated = vote.fields["updatedAt"] as? Long ?: 0L
            PersonalVote(vote.documentId, choice, maxOf(created, updated))
        }.sortedWith(compareByDescending<PersonalVote> { it.lastVotedAt }.thenBy { it.wishId })
        val choices = votes.associate { it.wishId to it.choice }
        fun map(document: WishReadDocument): WishReadItem =
            checkNotNull(WishReadMapper.map(document, uid, choices[document.documentId]))

        val owned = gateway.owned(uid).map(::map).onEach { check(it.wish.authorUserId == uid) }
            .sortedByDescending { it.wish.createdAt }
        val ownedById = owned.associateBy { it.wish.id }
        val remaining = choices.keys.filterNot { it in ownedById }
        val byId = ownedById + gateway.byIds(uid, remaining).map(::map).associateBy { it.wish.id }
        return Lists(owned, votes.mapNotNull { byId[it.wishId] })
    }
}
