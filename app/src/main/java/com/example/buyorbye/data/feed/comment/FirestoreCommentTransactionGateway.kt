package com.example.buyorbye.data.feed.comment

import com.example.buyorbye.data.feed.commentCountUpdate
import com.example.buyorbye.data.feed.Participation
import com.example.buyorbye.data.feed.participationFailure
import java.time.Instant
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
                val wish = tx.get(wishRef)
                verify(tx, wish, userId, Participation.Create)
                val now = System.currentTimeMillis()
                tx.set(commentRef, mapOf(
                    "commentId" to commentRef.id, "wishId" to wishId, "authorId" to userId,
                    "authorNickname" to nickname.ifBlank { "Anonymous" },
                    "authorProfileUrl" to profileUrl, "voteChoice" to "",
                    "content" to content, "createdAt" to now,
                ))
                tx.update(wishRef, commentCountUpdate(FieldValue.increment(1L)))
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
                verify(tx, wish, userId, Participation.Edit)
                if (comment.getString("content") != content) {
                    tx.update(commentRef, "content", content)
                    tx.update(wishRef, "aiSummaryUpdatedAt", 0L)
                }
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
                verify(tx, wish, userId, Participation.Delete)
                val nextCount = ((wish.getLong("commentCount") ?: 0L) - 1L).coerceAtLeast(0L).toInt()
                tx.delete(commentRef)
                if (wish.exists()) tx.update(wishRef, commentCountUpdate(nextCount))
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
                val wish = tx.get(wishRef)
                val existing = tx.get(commentRef)
                if (existing.exists() && existing.getString("authorId") != userId)
                    throw Rejected("You can only restore your own comments.")
                verify(tx, wish, userId, Participation.Restore, existing.exists())
                if (!existing.exists()) {
                    tx.set(commentRef, snapshot.data)
                    tx.update(wishRef, commentCountUpdate(FieldValue.increment(1L)))
                    CommentWriteResult.Restored
                } else CommentWriteResult.AlreadyRestored
            }.await()
        }
    }

    private fun verify(tx: com.google.firebase.firestore.Transaction,
        wish: com.google.firebase.firestore.DocumentSnapshot, uid: String,
        action: Participation, alreadyRestored: Boolean = false) {
        val profile = tx.get(firestore.collection("users").document(uid))
        participationFailure(action, wish.id, wish.data, uid, profile.data, Instant.now(), alreadyRestored)
            ?.let { throw Rejected(it) }
    }

    private suspend fun transact(userId: String,
        action: suspend () -> CommentWriteResult): CommentWriteResult {
        if (authenticatedUserId != userId)
            return CommentWriteResult.ConfirmedFailure("Sign in again before commenting.")
        return try { action() }
        catch (error: Rejected) { CommentWriteResult.ConfirmedFailure(error.message ?: "Comment rejected.") }
        catch (error: FirebaseFirestoreException) {
            when (error.code) {
                FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                    CommentWriteResult.ConfirmedFailure("Sign in again to continue.")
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
