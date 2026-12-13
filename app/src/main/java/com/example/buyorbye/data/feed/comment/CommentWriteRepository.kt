package com.example.buyorbye.data.feed.comment

data class DeletedFirebaseComment(
    val wishId: String,
    val commentId: String,
    val data: Map<String, Any?>,
)

enum class CommentFailureReason { PurchaseResult }

sealed interface CommentWriteResult {
    data class Created(val commentId: String) : CommentWriteResult
    data object Updated : CommentWriteResult
    data class Deleted(val snapshot: DeletedFirebaseComment) : CommentWriteResult
    data object AlreadyRestored : CommentWriteResult
    data object Restored : CommentWriteResult
    data class ConfirmedFailure(val message: String, val reason: CommentFailureReason? = null) : CommentWriteResult
    data object OutcomeUnknown : CommentWriteResult
    data object AlreadyInProgress : CommentWriteResult
}

interface CommentTransactionGateway {
    val authenticatedUserId: String?
    suspend fun create(userId: String, wishId: String, nickname: String, profileUrl: String,
        content: String): CommentWriteResult
    suspend fun update(userId: String, wishId: String, commentId: String,
        content: String): CommentWriteResult
    suspend fun delete(userId: String, wishId: String, commentId: String): CommentWriteResult
    suspend fun restore(userId: String, snapshot: DeletedFirebaseComment): CommentWriteResult
}

interface CommentWriteRepository : CommentTransactionGateway

/** Serializes one Wish's comment mutations and keeps ambiguous results locked for this session. */
class FirebaseCommentWriteRepository(
    private val gateway: CommentTransactionGateway = FirestoreCommentTransactionGateway(),
) : CommentWriteRepository {
    override val authenticatedUserId: String? get() = gateway.authenticatedUserId
    private val guard = Any()
    private val inFlight = mutableSetOf<String>()
    private val uncertain = mutableSetOf<String>()

    override suspend fun create(userId: String, wishId: String, nickname: String,
        profileUrl: String, content: String): CommentWriteResult {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return CommentWriteResult.ConfirmedFailure("Please enter a comment.")
        return execute(userId, wishId) { gateway.create(userId, wishId, nickname, profileUrl, trimmed) }
    }

    override suspend fun update(userId: String, wishId: String, commentId: String,
        content: String): CommentWriteResult {
        if (!validId(commentId)) return CommentWriteResult.ConfirmedFailure("Invalid comment.")
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return CommentWriteResult.ConfirmedFailure("Please enter the updated comment.")
        return execute(userId, wishId) { gateway.update(userId, wishId, commentId, trimmed) }
    }

    override suspend fun delete(userId: String, wishId: String, commentId: String): CommentWriteResult {
        if (!validId(commentId)) return CommentWriteResult.ConfirmedFailure("Invalid comment.")
        return execute(userId, wishId) { gateway.delete(userId, wishId, commentId) }
    }

    override suspend fun restore(userId: String, snapshot: DeletedFirebaseComment): CommentWriteResult {
        if (!validId(snapshot.commentId) || snapshot.data["authorId"] != userId ||
            snapshot.data["commentId"] != snapshot.commentId ||
            snapshot.data["wishId"] != snapshot.wishId ||
            snapshot.data["createdAt"] !is Number)
            return CommentWriteResult.ConfirmedFailure("Comment cannot be restored safely.")
        return execute(userId, snapshot.wishId) { gateway.restore(userId, snapshot) }
    }

    private suspend fun execute(userId: String, wishId: String,
        action: suspend () -> CommentWriteResult): CommentWriteResult {
        if (userId.isBlank() || authenticatedUserId != userId)
            return CommentWriteResult.ConfirmedFailure("Sign in again before commenting.")
        if (!validId(wishId)) return CommentWriteResult.ConfirmedFailure("Invalid Wish.")
        val key = "$userId/$wishId"
        synchronized(guard) {
            if (key in uncertain) return CommentWriteResult.OutcomeUnknown
            if (!inFlight.add(key)) return CommentWriteResult.AlreadyInProgress
        }
        var result: CommentWriteResult = CommentWriteResult.OutcomeUnknown
        try {
            result = action()
            if (result !is CommentWriteResult.ConfirmedFailure && authenticatedUserId != userId)
                result = CommentWriteResult.OutcomeUnknown
            return result
        } catch (_: Exception) {
            return CommentWriteResult.OutcomeUnknown
        } finally {
            synchronized(guard) {
                inFlight.remove(key)
                if (result is CommentWriteResult.OutcomeUnknown) uncertain.add(key)
            }
        }
    }

    private fun validId(value: String) = value.isNotBlank() && '/' !in value
}
