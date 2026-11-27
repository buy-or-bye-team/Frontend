package com.example.buyorbye.data.social.follow

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.tasks.await

/** Mirrors Backend toggleFollow: both relationship arrays change in one transaction. */
class FirestoreFollowTransactionGateway(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) : FollowTransactionGateway {
    override val authenticatedUserId: String? get() = auth.currentUser?.uid

    override suspend fun toggle(userId: String, targetUserId: String): FollowWriteResult {
        if (authenticatedUserId != userId)
            return FollowWriteResult.ConfirmedFailure("Sign in again before following.")
        val meRef = firestore.collection("users").document(userId)
        val targetRef = firestore.collection("users").document(targetUserId)
        return try {
            val isFollowing = firestore.runTransaction { tx ->
                if (authenticatedUserId != userId) throw Rejected("Authentication changed.")
                val me = tx.get(meRef)
                val target = tx.get(targetRef)
                if (!me.exists()) throw Rejected("Current user profile not found.")
                if (!target.exists()) throw Rejected("Target user profile not found.")
                val following = ids(me.get("followingIds"))
                val followers = ids(target.get("followerIds"))
                val now = if (targetUserId in following) {
                    following.remove(targetUserId)
                    followers.remove(userId)
                    false
                } else {
                    following.add(targetUserId)
                    followers.add(userId)
                    true
                }
                tx.update(meRef, "followingIds", following)
                tx.update(targetRef, "followerIds", followers)
                now
            }.await()
            FollowWriteResult.Toggled(isFollowing)
        } catch (error: Rejected) {
            FollowWriteResult.ConfirmedFailure(error.message ?: "Follow rejected.")
        } catch (error: FirebaseFirestoreException) {
            when (error.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED,
                FirebaseFirestoreException.Code.INVALID_ARGUMENT ->
                    FollowWriteResult.ConfirmedFailure("Follow was rejected by the server.")
                else -> FollowWriteResult.OutcomeUnknown
            }
        } catch (_: Exception) { FollowWriteResult.OutcomeUnknown }
    }

    private fun ids(raw: Any?): MutableList<String> = when (raw) {
        null -> mutableListOf()
        is List<*> -> if (raw.all { it is String }) raw.filterIsInstance<String>().toMutableList()
            else throw Rejected("Invalid relationship data.")
        else -> throw Rejected("Invalid relationship data.")
    }
    private class Rejected(message: String) : IllegalStateException(message)
}
