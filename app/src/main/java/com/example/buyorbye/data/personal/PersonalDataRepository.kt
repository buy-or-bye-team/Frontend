package com.example.buyorbye.data.personal

import com.example.buyorbye.data.auth.FirebaseAuthRepository
import com.example.buyorbye.data.feed.Wish
import com.example.buyorbye.data.feed.PurchaseStatus
import com.example.buyorbye.data.feed.read.CommentReadItem
import com.example.buyorbye.data.feed.read.ReadSnapshot
import com.example.buyorbye.data.feed.read.WishReadAccessPolicy
import com.example.buyorbye.data.feed.read.WishReadMapper
import com.example.buyorbye.data.model.PointHistoryDto
import com.example.buyorbye.data.model.UserDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*

internal sealed interface PersonalDataState<out T> {
    data object Loading : PersonalDataState<Nothing>
    data object Error : PersonalDataState<Nothing>
    data class Content<T>(val value: T) : PersonalDataState<T>
}

internal data class PointLedger(val balance: Int, val entries: List<PointHistoryDto>)
internal data class PersonalComment(val item: CommentReadItem, val wish: Wish)
internal data class PersonalComments(val rows: List<PersonalComment>, val accessibleParents: Set<String>, val writableParents: Set<String>)
internal data class HiddenEntry(val record: HiddenRecord, val visibleWish: Wish?)

internal class PersonalDataRepository(
    private val wishes: PersonalWishGateway,
    private val data: PersonalDataGateway,
    private val profiles: (String) -> Flow<ReadSnapshot<UserDto?>>,
) {
    companion object {
        fun create(): PersonalDataRepository {
            val store = FirestorePersonalWishGateway()
            return PersonalDataRepository(store, FirestorePersonalDataGateway(store),
                FirebaseAuthRepository()::observeProfileSnapshots)
        }
    }

    fun points(uid: String): Flow<PersonalDataState<PointLedger>> =
        combine(profiles(uid), data.history(uid)) { user, history ->
            if (!user.confirmed || !history.confirmed) PersonalDataState.Loading
            else {
                val profile = verifiedUser(user, uid)
                PersonalDataState.Content(PointLedger(profile.points, history.value.sortedByDescending { it.createdAt }))
            }
        }.guarded()

    fun comments(uid: String, undoParent: String?): Flow<PersonalDataState<PersonalComments>> {
        val lookup = flow {
            check(uid.isNotBlank() && wishes.authenticatedUserId == uid)
            val rows = data.comments(uid).onEach { check(it.authorUserId == uid && it.comment.isOwnedByCurrentUser) }
                .sortedByDescending { it.createdAtMillis }
            val ids = rows.map { it.comment.wishId } + listOfNotNull(undoParent)
            val votes = wishes.votes(uid).associate { it.documentId to WishReadMapper.vote(it, uid) }
            wishes.observeParents(uid, ids).collect { snapshot ->
                val parents = if (!snapshot.confirmed) null else snapshot.value.associate { doc ->
                    doc.documentId to checkNotNull(WishReadMapper.map(doc, uid, votes[doc.documentId])).wish
                }
                emit(rows to parents)
            }
        }
        return combine(lookup, profiles(uid)) { (rows, parents), user ->
            if (!user.confirmed || parents == null) PersonalDataState.Loading
            else {
                val following = verifiedUser(user, uid).followingIds.toSet()
                val visible = parents.filterValues { canRead(it, uid, following) }
                val items = rows.mapNotNull { row -> parents[row.comment.wishId]?.let {
                    PersonalComment(row, it.copy(isAccessible = it.id in visible))
                } }
                PersonalDataState.Content(PersonalComments(items, visible.keys,
                    visible.filterValues { it.purchaseStatus == PurchaseStatus.Voting }.keys))
            }
        }.guarded()
    }

    suspend fun getLikedWishes(userId: String): Result<List<Wish>> = try {
        getLikedWishes(userId, verifiedUser(profiles(userId).first { it.confirmed }, userId),
            wishes.observeReportedUserIds(userId).first { it.confirmed }.value)
    } catch (cancelled: CancellationException) { throw cancelled }
      catch (failure: Exception) { Result.failure(failure) }

    private suspend fun getLikedWishes(userId: String, profile: UserDto, reported: Set<String>): Result<List<Wish>> = try {
        val votes = wishes.votes(userId).associate { it.documentId to WishReadMapper.vote(it, userId) }
        val following = profile.followingIds.toSet()
        val rows = wishes.liked(userId).map { doc ->
            val wish = checkNotNull(WishReadMapper.map(doc, userId, votes[doc.documentId])).wish
            check(wish.isLikedByCurrentUser)
            wish.copy(isAccessible = canRead(wish, userId, following))
        }.filterNot { com.example.buyorbye.data.social.isByReportedAuthor(it.authorUserId, userId, reported) }
            .sortedWith(compareByDescending<Wish> { it.createdAt }.thenBy { it.id })
        check(wishes.authenticatedUserId == userId)
        Result.success(rows)
    } catch (cancelled: CancellationException) { throw cancelled }
      catch (failure: Exception) { Result.failure(failure) }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun liked(uid: String): Flow<PersonalDataState<List<Wish>>> {
        return combine(profiles(uid), wishes.observeReportedUserIds(uid)) { user, reported -> user to reported }.transformLatest { (snapshot, reported) ->
            emit(PersonalDataState.Loading)
            if (snapshot.confirmed && reported.confirmed) {
                val rows = getLikedWishes(uid, verifiedUser(snapshot, uid), reported.value).getOrThrow()
                emit(PersonalDataState.Content(rows))
            }
        }.guarded()
    }

    fun hidden(uid: String): Flow<PersonalDataState<List<HiddenEntry>>> {
        val lookup = flow {
            check(uid.isNotBlank() && wishes.authenticatedUserId == uid)
            val records = data.hidden(uid).sortedByDescending { it.hiddenAt }
            emit(records to loadWishes(uid, records.map { it.wishId }))
        }
        return combine(lookup, profiles(uid), wishes.observeReportedUserIds(uid)) { (records, parents), user, reported ->
            if (!user.confirmed || !reported.confirmed) PersonalDataState.Loading
            else {
                val following = verifiedUser(user, uid).followingIds.toSet()
                PersonalDataState.Content(records.filterNot { com.example.buyorbye.data.social.isByReportedAuthor(parents[it.wishId]?.authorUserId, uid, reported.value) }.map { record ->
                    HiddenEntry(record, parents[record.wishId]?.takeIf { canRead(it, uid, following) })
                })
            }
        }.guarded()
    }

    private fun verifiedUser(snapshot: ReadSnapshot<UserDto?>, uid: String): UserDto =
        checkNotNull(snapshot.value).also { check(uid.isNotBlank() && wishes.authenticatedUserId == uid && it.uid == uid) }

    private fun canRead(wish: Wish, uid: String, following: Set<String>): Boolean =
        WishReadAccessPolicy.canRead(wish.scope, wish.authorUserId, uid, following, wish.id)

    private suspend fun loadWishes(uid: String, ids: List<String>): Map<String, Wish> {
        if (ids.isEmpty()) return emptyMap()
        val votes = wishes.votes(uid).associate { it.documentId to WishReadMapper.vote(it, uid) }
        return wishes.byIds(uid, ids.distinct()).associate { doc ->
            doc.documentId to checkNotNull(WishReadMapper.map(doc, uid, votes[doc.documentId])).wish
        }
    }

    private val ReadSnapshot<*>.confirmed get() = !fromCache && !hasPendingWrites
    private fun <T> Flow<PersonalDataState<T>>.guarded(): Flow<PersonalDataState<T>> =
        onStart { emit(PersonalDataState.Loading) }.catch {
            if (it is CancellationException) throw it
            emit(PersonalDataState.Error)
        }
}
