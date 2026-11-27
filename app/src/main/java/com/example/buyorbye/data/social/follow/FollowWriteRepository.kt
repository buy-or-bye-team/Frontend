package com.example.buyorbye.data.social.follow

sealed interface FollowWriteResult {
    data class Toggled(val isFollowingNow: Boolean) : FollowWriteResult
    data class ConfirmedFailure(val message: String) : FollowWriteResult
    data object OutcomeUnknown : FollowWriteResult
    data object AlreadyInProgress : FollowWriteResult
}

interface FollowTransactionGateway {
    val authenticatedUserId: String?
    suspend fun toggle(userId: String, targetUserId: String): FollowWriteResult
}

interface FollowWriteRepository : FollowTransactionGateway

/** A repeated toggle reverses the relation, so ambiguous requests stay locked. */
class FirebaseFollowWriteRepository(
    private val gateway: FollowTransactionGateway = FirestoreFollowTransactionGateway(),
) : FollowWriteRepository {
    override val authenticatedUserId: String? get() = gateway.authenticatedUserId
    private val guard = Any()
    private val inFlight = mutableSetOf<String>()
    private val uncertain = mutableSetOf<String>()

    override suspend fun toggle(userId: String, targetUserId: String): FollowWriteResult {
        if (userId.isBlank() || authenticatedUserId != userId)
            return FollowWriteResult.ConfirmedFailure("Sign in again before following.")
        if (targetUserId.isBlank() || '/' in targetUserId)
            return FollowWriteResult.ConfirmedFailure("Invalid user.")
        if (userId == targetUserId)
            return FollowWriteResult.ConfirmedFailure("You cannot follow yourself.")
        val key = "$userId/$targetUserId"
        synchronized(guard) {
            if (key in uncertain) return FollowWriteResult.OutcomeUnknown
            if (!inFlight.add(key)) return FollowWriteResult.AlreadyInProgress
        }
        var result: FollowWriteResult = FollowWriteResult.OutcomeUnknown
        try {
            result = gateway.toggle(userId, targetUserId)
            if (result !is FollowWriteResult.ConfirmedFailure && authenticatedUserId != userId)
                result = FollowWriteResult.OutcomeUnknown
            return result
        } catch (_: Exception) {
            return FollowWriteResult.OutcomeUnknown
        } finally {
            synchronized(guard) {
                inFlight.remove(key)
                if (result is FollowWriteResult.OutcomeUnknown) uncertain.add(key)
            }
        }
    }
}
