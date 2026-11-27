package com.example.buyorbye.data.feed.like

sealed interface LikeWriteResult {
    data class Toggled(val isLikedNow: Boolean) : LikeWriteResult
    data class ConfirmedFailure(val message: String) : LikeWriteResult
    data object OutcomeUnknown : LikeWriteResult
    data object AlreadyInProgress : LikeWriteResult
}

interface LikeTransactionGateway {
    val authenticatedUserId: String?
    suspend fun toggle(userId: String, wishId: String): LikeWriteResult
}

interface LikeWriteRepository : LikeTransactionGateway

/** A toggle cannot be retried after an ambiguous result without possibly reversing it. */
class FirebaseLikeWriteRepository(
    private val gateway: LikeTransactionGateway = FirestoreLikeTransactionGateway(),
) : LikeWriteRepository {
    override val authenticatedUserId: String? get() = gateway.authenticatedUserId
    private val guard = Any()
    private val inFlight = mutableSetOf<String>()
    private val uncertain = mutableSetOf<String>()

    override suspend fun toggle(userId: String, wishId: String): LikeWriteResult {
        if (userId.isBlank() || authenticatedUserId != userId)
            return LikeWriteResult.ConfirmedFailure("Sign in again before liking this Wish.")
        if (wishId.isBlank() || '/' in wishId)
            return LikeWriteResult.ConfirmedFailure("Invalid Wish.")
        val key = "$userId/$wishId"
        synchronized(guard) {
            if (key in uncertain) return LikeWriteResult.OutcomeUnknown
            if (!inFlight.add(key)) return LikeWriteResult.AlreadyInProgress
        }
        var result: LikeWriteResult = LikeWriteResult.OutcomeUnknown
        try {
            result = gateway.toggle(userId, wishId)
            if (result !is LikeWriteResult.ConfirmedFailure && authenticatedUserId != userId)
                result = LikeWriteResult.OutcomeUnknown
            return result
        } catch (_: Exception) {
            return LikeWriteResult.OutcomeUnknown
        } finally {
            synchronized(guard) {
                inFlight.remove(key)
                if (result is LikeWriteResult.OutcomeUnknown) uncertain.add(key)
            }
        }
    }
}
