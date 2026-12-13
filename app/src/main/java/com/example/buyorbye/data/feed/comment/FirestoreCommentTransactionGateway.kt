package com.example.buyorbye.data.feed.comment

import com.example.buyorbye.data.feed.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import java.time.Clock

/** SDK gateway; actual operation bodies also run against the narrow transaction protocol fake. */
class FirestoreCommentTransactionGateway(
    auth: FirebaseAuth = FirebaseAuth.getInstance(),
    firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) : CommentTransactionGateway by CommentTransactionOperation(FirestoreParticipationStore(auth, firestore))

internal class CommentTransactionOperation(
    private val store: ParticipationStore,
    private val clock: Clock = Clock.systemUTC(),
) : CommentTransactionGateway {
    override val authenticatedUserId get() = store.authenticatedUserId

    override suspend fun create(userId: String, wishId: String, nickname: String,
        profileUrl: String, content: String): CommentWriteResult {
        val wishRef = "wishes/$wishId"
        val commentId = store.newId("$wishRef/comments")
        val commentRef = "$wishRef/comments/$commentId"
        val userRef = "users/$userId"
        val rewardRef = commentRewardPath(userId, wishId)
        val historyId = store.newId("$userRef/pointHistory")
        return transact(userId) {
            val trimmed = content.trim()
            if (trimmed.isEmpty()) throw Rejected("Please enter a comment.")
            // SDK queries cannot run inside a transaction. A failed/unconfirmed query is not absence.
            val hasEarlierComment = store.hasCommentBy(wishId, userId)
            store.transaction { tx ->
                checkAuth(userId)
                val wish = tx.get(wishRef)
                val marker = tx.get(rewardRef)
                verify(tx, wishId, wish, userId, Participation.Create)
                val now = clock.millis()
                val points = commentPointsFor((wish?.get("authorId") as? String).orEmpty(),
                    userId, hasEarlierComment || marker != null)
                tx.set(commentRef, mapOf(
                    "commentId" to commentId, "wishId" to wishId, "authorId" to userId,
                    "authorNickname" to nickname.ifBlank { "Anonymous" }, "authorProfileUrl" to profileUrl,
                    "voteChoice" to "", "content" to trimmed, "createdAt" to now))
                tx.increment(wishRef, "commentCount", 1L)
                tx.update(wishRef, mapOf("aiSummaryUpdatedAt" to 0L))
                if (marker == null) tx.set(rewardRef, commentRewardRecord(wishId, now))
                if (points > 0) {
                    tx.increment(userRef, "points", points.toLong())
                    tx.set("$userRef/pointHistory/$historyId", mapOf("historyId" to historyId,
                        "amount" to points, "reason" to "Commented", "createdAt" to now))
                }
            }
            CommentWriteResult.Created(commentId)
        }
    }

    override suspend fun update(userId: String, wishId: String, commentId: String,
        content: String): CommentWriteResult = transact(userId) {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) throw Rejected("Please enter the updated comment.")
        val wishRef = "wishes/$wishId"
        val commentRef = "$wishRef/comments/$commentId"
        store.transaction { tx ->
            checkAuth(userId)
            val wish = tx.get(wishRef)
            val comment = tx.get(commentRef) ?: throw Rejected("Comment not found.")
            if (comment["authorId"] != userId) throw Rejected("You can only edit your own comments.")
            verify(tx, wishId, wish, userId, Participation.Edit)
            if (comment["content"] != trimmed) {
                tx.update(commentRef, mapOf("content" to trimmed))
                tx.update(wishRef, mapOf("aiSummaryUpdatedAt" to 0L))
            }
        }
        CommentWriteResult.Updated
    }

    override suspend fun delete(userId: String, wishId: String, commentId: String): CommentWriteResult = transact(userId) {
        val wishRef = "wishes/$wishId"
        val commentRef = "$wishRef/comments/$commentId"
        val rewardRef = commentRewardPath(userId, wishId)
        val snapshot = store.transaction { tx ->
            checkAuth(userId)
            val wish = tx.get(wishRef)
            val comment = tx.get(commentRef) ?: throw Rejected("Comment not found.")
            val marker = tx.get(rewardRef)
            if (comment["authorId"] != userId) throw Rejected("You can only delete your own comments.")
            verify(tx, wishId, wish, userId, Participation.Delete)
            val count = (((wish?.get("commentCount") as? Number)?.toLong() ?: 0L) - 1L).coerceAtLeast(0L).toInt()
            tx.delete(commentRef)
            if (wish != null) tx.update(wishRef, commentCountUpdate(count))
            // Preserve legacy eligibility even when the final existing comment is deleted.
            if (marker == null) tx.set(rewardRef, commentRewardRecord(wishId, clock.millis()))
            DeletedFirebaseComment(wishId, commentId, comment.toMap())
        }
        CommentWriteResult.Deleted(snapshot)
    }

    override suspend fun restore(userId: String, snapshot: DeletedFirebaseComment): CommentWriteResult = transact(userId) {
        val wishRef = "wishes/${snapshot.wishId}"
        val commentRef = "$wishRef/comments/${snapshot.commentId}"
        store.transaction { tx ->
            checkAuth(userId)
            val wish = tx.get(wishRef)
            val existing = tx.get(commentRef)
            if (existing != null && existing["authorId"] != userId)
                throw Rejected("You can only restore your own comments.")
            verify(tx, snapshot.wishId, wish, userId, Participation.Restore, existing != null)
            if (existing == null) {
                tx.set(commentRef, snapshot.data)
                tx.increment(wishRef, "commentCount", 1L)
                tx.update(wishRef, mapOf("aiSummaryUpdatedAt" to 0L))
                CommentWriteResult.Restored
            } else CommentWriteResult.AlreadyRestored
        }
    }

    private fun verify(tx: ParticipationTransaction, wishId: String, wish: Map<String, Any?>?,
        uid: String, action: Participation, alreadyRestored: Boolean = false) {
        val profile = tx.get("users/$uid")
        participationFailure(action, wishId, wish, uid, profile, clock.instant(), alreadyRestored)
            ?.let { throw Rejected(it, if (it == action.closedMessage) CommentFailureReason.PurchaseResult else null) }
    }

    private suspend fun transact(userId: String, action: suspend () -> CommentWriteResult): CommentWriteResult {
        if (authenticatedUserId != userId)
            return CommentWriteResult.ConfirmedFailure("Sign in again before commenting.")
        return try { action() }
        catch (error: Rejected) { CommentWriteResult.ConfirmedFailure(error.message ?: "Comment rejected.", error.reason) }
        catch (error: FirebaseFirestoreException) {
            when (error.code) {
                FirebaseFirestoreException.Code.UNAUTHENTICATED -> CommentWriteResult.ConfirmedFailure("Sign in again to continue.")
                FirebaseFirestoreException.Code.PERMISSION_DENIED, FirebaseFirestoreException.Code.INVALID_ARGUMENT ->
                    CommentWriteResult.ConfirmedFailure("Comment was rejected by the server.")
                else -> CommentWriteResult.OutcomeUnknown
            }
        } catch (_: Exception) { CommentWriteResult.OutcomeUnknown }
    }
    private fun checkAuth(userId: String) {
        if (authenticatedUserId != userId) throw Rejected("Sign in again before commenting.")
    }
    private class Rejected(message: String, val reason: CommentFailureReason? = null) : IllegalStateException(message)
}
