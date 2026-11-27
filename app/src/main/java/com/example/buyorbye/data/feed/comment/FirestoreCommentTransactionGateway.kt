package com.example.buyorbye.data.feed.comment

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.tasks.await

/** Reference Backend Comment CRUD transaction shapes; the existing Detail read listener is reused. */
class FirestoreCommentTransactionGateway(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) : CommentTransactionGateway {
    override val authenticatedUserId: String? get() = auth.currentUser?.uid

    override suspend fun create(userId: String, wishId: String, nickname: String,
        profileUrl: String, content: String): CommentWriteResult {
        val wishRef = firestore.collection("wishes").document(wishId)
        val commentRef = wishRef.collection("comments").document()
        return transact(userId) {
            firestore.runTransaction { tx ->
                checkAuth(userId)
                if (!tx.get(wishRef).exists()) throw Rejected("Wish not found.")
                val now = System.currentTimeMillis()
                tx.set(commentRef, mapOf(
                    "commentId" to commentRef.id, "wishId" to wishId, "authorId" to userId,
                    "authorNickname" to nickname.ifBlank { "Anonymous" },
                    "authorProfileUrl" to profileUrl, "voteChoice" to "",
                    "content" to content, "createdAt" to now,
                ))
                tx.update(wishRef, "commentCount", FieldValue.increment(1L))
            }.await()
            CommentWriteResult.Created(commentRef.id)
        }
    }

    override suspend fun update(userId: String, wishId: String, commentId: String,
        content: String): CommentWriteResult {
        val wishRef = firestore.collection("wishes").document(wishId)
        val commentRef = wishRef.collection("comments").document(commentId)
        return transact(userId) {
            firestore.runTransaction { tx ->
                checkAuth(userId)
                val wish = tx.get(wishRef)
                val comment = tx.get(commentRef)
                if (!comment.exists()) throw Rejected("Comment not found.")
                if (comment.getString("authorId") != userId)
                    throw Rejected("You can only edit your own comments.")
                tx.update(commentRef, "content", content)
                if (wish.exists()) tx.update(wishRef, "aiSummaryUpdatedAt", 0L)
            }.await()
            CommentWriteResult.Updated
        }
    }

    override suspend fun delete(userId: String, wishId: String,
        commentId: String): CommentWriteResult {
        val wishRef = firestore.collection("wishes").document(wishId)
        val commentRef = wishRef.collection("comments").document(commentId)
        return transact(userId) {
            val snapshot = firestore.runTransaction { tx ->
                checkAuth(userId)
                val wish = tx.get(wishRef)
                val comment = tx.get(commentRef)
                if (!comment.exists()) throw Rejected("Comment not found.")
                if (comment.getString("authorId") != userId)
                    throw Rejected("You can only delete your own comments.")
                val nextCount = ((wish.getLong("commentCount") ?: 0L) - 1L).coerceAtLeast(0L).toInt()
                tx.delete(commentRef)
                if (wish.exists()) tx.update(wishRef, mapOf("commentCount" to nextCount,
                    "aiSummaryUpdatedAt" to 0L))
                DeletedFirebaseComment(wishId, commentId, comment.data.orEmpty().toMap())
            }.await()
            CommentWriteResult.Deleted(snapshot)
        }
    }

    override suspend fun restore(userId: String,
        snapshot: DeletedFirebaseComment): CommentWriteResult {
        val wishRef = firestore.collection("wishes").document(snapshot.wishId)
        val commentRef = wishRef.collection("comments").document(snapshot.commentId)
        return transact(userId) {
            firestore.runTransaction { tx ->
                checkAuth(userId)
                if (!tx.get(wishRef).exists()) throw Rejected("Wish not found.")
                if (!tx.get(commentRef).exists()) {
                    tx.set(commentRef, snapshot.data)
                    tx.update(wishRef, mapOf("commentCount" to FieldValue.increment(1L),
                        "aiSummaryUpdatedAt" to 0L))
                }
            }.await()
            CommentWriteResult.Restored
        }
    }

    private suspend fun transact(userId: String,
        action: suspend () -> CommentWriteResult): CommentWriteResult {
        if (authenticatedUserId != userId)
            return CommentWriteResult.ConfirmedFailure("Sign in again before commenting.")
        return try { action() }
        catch (error: Rejected) { CommentWriteResult.ConfirmedFailure(error.message ?: "Comment rejected.") }
        catch (error: FirebaseFirestoreException) {
            when (error.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED,
                FirebaseFirestoreException.Code.INVALID_ARGUMENT ->
                    CommentWriteResult.ConfirmedFailure("Comment was rejected by the server.")
                else -> CommentWriteResult.OutcomeUnknown
            }
        } catch (_: Exception) { CommentWriteResult.OutcomeUnknown }
    }

    private fun checkAuth(userId: String) {
        if (authenticatedUserId != userId) throw Rejected("Sign in again before commenting.")
    }
    private class Rejected(message: String) : IllegalStateException(message)
}
