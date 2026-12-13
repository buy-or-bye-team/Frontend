package com.example.buyorbye.data.feed.like

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.tasks.await

/** Mirrors Backend toggleLikeWish: one read-modify-write on wishes/{wishId}. */
class FirestoreLikeTransactionGateway(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) : LikeTransactionGateway {
    override val authenticatedUserId: String? get() = auth.currentUser?.uid

    override suspend fun toggle(userId: String, wishId: String): LikeWriteResult {
        if (authenticatedUserId != userId)
            return LikeWriteResult.ConfirmedFailure("Sign in again before liking this Wish.")
        val wishRef = firestore.collection("wishes").document(wishId)
        return try {
            val isLikedNow = firestore.runTransaction { transaction ->
                if (authenticatedUserId != userId) throw Rejected("Authentication changed.")
                val snapshot = transaction.get(wishRef)
                if (!snapshot.exists()) throw Rejected("Wish not found.")
                val raw = snapshot.get("likedUserIds")
                if (raw != null && (raw !is List<*> || raw.any { it !is String }))
                    throw Rejected("Wish likes are unavailable.")
                val current = (raw as? List<*>)?.map { it as String }?.toMutableList()
                    ?: mutableListOf()
                val liked = if (userId in current) { current.remove(userId); false }
                    else { current.add(userId); true }
                transaction.update(wishRef, "likedUserIds", current)
                liked
            }.await()
            LikeWriteResult.Toggled(isLikedNow)
        } catch (error: Rejected) {
            LikeWriteResult.ConfirmedFailure(error.message ?: "Like rejected.")
        } catch (error: FirebaseFirestoreException) {
            when (error.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED,
                FirebaseFirestoreException.Code.INVALID_ARGUMENT ->
                    LikeWriteResult.ConfirmedFailure("Like was rejected by the server.")
                else -> LikeWriteResult.OutcomeUnknown
            }
        } catch (_: Exception) { LikeWriteResult.OutcomeUnknown }
    }

    private class Rejected(message: String) : IllegalStateException(message)
}
