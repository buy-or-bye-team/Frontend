package com.example.buyorbye.data.feed.write

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.tasks.await

data class DeleteWishRequest(val userId: String, val wishId: String)

sealed interface DeleteWishResult {
    data class Success(val userId: String, val wishId: String) : DeleteWishResult
    data class CompletedForPreviousUser(val userId: String, val wishId: String) : DeleteWishResult
    data object InvalidRequest : DeleteWishResult
    data object AuthenticationFailure : DeleteWishResult
    data object NotOwner : DeleteWishResult
    data object Missing : DeleteWishResult
    data object ConfirmedFailure : DeleteWishResult
    data class OutcomeUnknown(val userId: String, val wishId: String) : DeleteWishResult
    data object AlreadyInProgress : DeleteWishResult
}

interface WishDeleteGateway {
    val authenticatedUserId: String?
    /** Backend deleteWish transaction: read/authorize/delete only the top-level Wish document. */
    suspend fun deleteWish(userId: String, wishId: String): DeleteWishResult
}

interface WishDeleteRepository {
    val authenticatedUserId: String?
    suspend fun delete(request: DeleteWishRequest): DeleteWishResult
}

/** SDK calls occur only when deleteWish is invoked; no delete is run during construction. */
class FirestoreWishDeleteGateway(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) : WishDeleteGateway {
    override val authenticatedUserId: String? get() = auth.currentUser?.uid

    override suspend fun deleteWish(userId: String, wishId: String): DeleteWishResult {
        if (authenticatedUserId != userId) return DeleteWishResult.AuthenticationFailure
        val wishRef = firestore.collection("wishes").document(wishId)
        return try {
            firestore.runTransaction { transaction ->
                if (authenticatedUserId != userId) throw AuthenticationChangedException()
                val snapshot = transaction.get(wishRef)
                if (!snapshot.exists()) throw MissingWishException()
                val ownerId = snapshot.getString("authorId")?.takeIf { it.isNotBlank() }
                    ?: throw NotOwnerException()
                if (ownerId != userId) throw NotOwnerException()
                transaction.delete(wishRef)
            }.await()
            DeleteWishResult.Success(userId, wishId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: MissingWishException) {
            DeleteWishResult.Missing
        } catch (_: NotOwnerException) {
            DeleteWishResult.NotOwner
        } catch (_: AuthenticationChangedException) {
            DeleteWishResult.AuthenticationFailure
        } catch (error: FirebaseFirestoreException) {
            when (error.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED -> DeleteWishResult.NotOwner
                FirebaseFirestoreException.Code.INVALID_ARGUMENT -> DeleteWishResult.ConfirmedFailure
                else -> DeleteWishResult.OutcomeUnknown(userId, wishId)
            }
        } catch (_: Exception) {
            // A lost response does not prove that the server rejected the deletion.
            DeleteWishResult.OutcomeUnknown(userId, wishId)
        }
    }

    private class MissingWishException : IllegalStateException()
    private class NotOwnerException : IllegalStateException()
    private class AuthenticationChangedException : IllegalStateException()
}

/** In-memory duplicate/unknown guard; process death and other devices are outside this contract. */
class FirebaseWishDeleteRepository(private val gateway: WishDeleteGateway = FirestoreWishDeleteGateway()) :
    WishDeleteRepository {
    private val mutex = Mutex()
    private val completed = LinkedHashMap<String, DeleteWishResult>()
    private val unknown = mutableMapOf<String, DeleteWishResult.OutcomeUnknown>()
    override val authenticatedUserId: String? get() = gateway.authenticatedUserId

    override suspend fun delete(request: DeleteWishRequest): DeleteWishResult {
        if (!validId(request.userId) || !validId(request.wishId)) return DeleteWishResult.InvalidRequest
        if (authenticatedUserId != request.userId) return DeleteWishResult.AuthenticationFailure
        if (!mutex.tryLock()) return DeleteWishResult.AlreadyInProgress
        val key = "${request.userId}\u0000${request.wishId}"
        var remoteStarted = false
        try {
            completed[key]?.let { prior ->
                return if (prior is DeleteWishResult.Success && authenticatedUserId != request.userId)
                    DeleteWishResult.CompletedForPreviousUser(request.userId, request.wishId)
                else prior
            }
            unknown[key]?.let { return it }
            remoteStarted = true
            val result = gateway.deleteWish(request.userId, request.wishId)
            val isolated = if (result is DeleteWishResult.Success && authenticatedUserId != request.userId)
                DeleteWishResult.CompletedForPreviousUser(request.userId, request.wishId) else result
            remember(key, isolated)
            return isolated
        } catch (cancelled: CancellationException) {
            if (remoteStarted) remember(key, DeleteWishResult.OutcomeUnknown(request.userId, request.wishId))
            throw cancelled
        } catch (_: Exception) {
            val result = DeleteWishResult.OutcomeUnknown(request.userId, request.wishId)
            if (remoteStarted) remember(key, result)
            return result
        } finally {
            mutex.unlock()
        }
    }

    private fun remember(key: String, result: DeleteWishResult) {
        if (result is DeleteWishResult.OutcomeUnknown) unknown[key] = result
        if (result is DeleteWishResult.Success || result is DeleteWishResult.CompletedForPreviousUser ||
            result is DeleteWishResult.OutcomeUnknown) {
            completed[key] = result
            if (completed.size > 32) completed.remove(completed.keys.first())
        }
    }

    private fun validId(id: String) = id.isNotBlank() && '/' !in id && '\u0000' !in id
}
