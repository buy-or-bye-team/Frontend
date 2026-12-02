package com.example.buyorbye.data.feed

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await

/** Narrow adapter for the actual retryable SDK transaction, shared with protocol fakes. */
internal interface ParticipationStore {
    val authenticatedUserId: String?
    fun newId(collectionPath: String): String
    suspend fun hasCommentBy(wishId: String, userId: String): Boolean
    suspend fun <T> transaction(action: (ParticipationTransaction) -> T): T
}

internal interface ParticipationTransaction {
    fun get(path: String): Map<String, Any?>?
    fun set(path: String, fields: Map<String, Any?>)
    fun update(path: String, fields: Map<String, Any?>)
    fun increment(path: String, field: String, amount: Long)
    fun delete(path: String)
}

internal class FirestoreParticipationStore(
    private val auth: FirebaseAuth,
    private val db: FirebaseFirestore,
) : ParticipationStore {
    override val authenticatedUserId get() = auth.currentUser?.uid
    override fun newId(collectionPath: String) = db.collection(collectionPath).document().id
    override suspend fun hasCommentBy(wishId: String, userId: String): Boolean {
        check(authenticatedUserId == userId)
        val result = db.collection("wishes").document(wishId).collection("comments")
            .whereEqualTo("authorId", userId).limit(1).get(Source.SERVER).await()
        check(authenticatedUserId == userId && !result.metadata.isFromCache && !result.metadata.hasPendingWrites())
        return !result.isEmpty
    }
    override suspend fun <T> transaction(action: (ParticipationTransaction) -> T): T =
        db.runTransaction { tx ->
            action(object : ParticipationTransaction {
                override fun get(path: String): Map<String, Any?>? = tx.get(db.document(path)).let {
                    if (it.exists()) it.data.orEmpty() else null
                }
                override fun set(path: String, fields: Map<String, Any?>) { tx.set(db.document(path), fields) }
                override fun update(path: String, fields: Map<String, Any?>) { tx.update(db.document(path), fields) }
                override fun increment(path: String, field: String, amount: Long) {
                    tx.update(db.document(path), field, FieldValue.increment(amount))
                }
                override fun delete(path: String) { tx.delete(db.document(path)) }
            })
        }.await()
}

internal fun commentPointsFor(wishAuthorId: String, commenterId: String,
    alreadyRewarded: Boolean, commentRewardPoints: Int = 10): Int =
    if (alreadyRewarded || wishAuthorId == commenterId) 0 else commentRewardPoints.coerceAtLeast(0)

internal fun commentRewardPath(uid: String, wishId: String) = "users/$uid/commentRewards/$wishId"
internal fun commentRewardRecord(wishId: String, now: Long): Map<String, Any?> =
    mapOf("wishId" to wishId, "usedAt" to now)
