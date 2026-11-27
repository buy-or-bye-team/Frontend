package com.example.buyorbye.data.feed.vote

import com.example.buyorbye.data.feed.VoteChoice

data class VoteWriteRequest(
    val userId: String,
    val wishId: String,
    val choice: VoteChoice,
    val commentText: String = "",
    val voterNickname: String = "",
    val voterProfileUrl: String = "",
)

sealed interface VoteWriteResult {
    data class Success(val earnedPoints: Int, val commentSubmitted: Boolean) : VoteWriteResult
    data class ConfirmedFailure(val message: String) : VoteWriteResult
    data object OutcomeUnknown : VoteWriteResult
    data object AlreadyInProgress : VoteWriteResult
}

interface VoteTransactionGateway {
    val authenticatedUserId: String?
    suspend fun submit(request: VoteWriteRequest): VoteWriteResult
}

interface VoteWriteRepository {
    val authenticatedUserId: String?
    suspend fun submit(request: VoteWriteRequest): VoteWriteResult
}

/** One local dispatch per Wish at a time. An ambiguous result stays locked for this repository session. */
class FirebaseVoteWriteRepository(
    private val gateway: VoteTransactionGateway = FirestoreVoteTransactionGateway(),
) : VoteWriteRepository {
    override val authenticatedUserId: String? get() = gateway.authenticatedUserId
    private val guard = Any()
    private val inFlight = mutableSetOf<String>()
    private val uncertain = mutableSetOf<String>()

    override suspend fun submit(request: VoteWriteRequest): VoteWriteResult {
        if (request.userId.isBlank() || authenticatedUserId != request.userId)
            return VoteWriteResult.ConfirmedFailure("Sign in again before voting.")
        if (request.wishId.isBlank() || '/' in request.wishId)
            return VoteWriteResult.ConfirmedFailure("Invalid Wish.")
        val key = "${request.userId}/${request.wishId}"
        synchronized(guard) {
            if (key in uncertain) return VoteWriteResult.OutcomeUnknown
            if (!inFlight.add(key)) return VoteWriteResult.AlreadyInProgress
        }
        var result: VoteWriteResult = VoteWriteResult.OutcomeUnknown
        try {
            result = gateway.submit(request.copy(commentText = request.commentText.trim()))
            if (result is VoteWriteResult.Success && authenticatedUserId != request.userId)
                result = VoteWriteResult.OutcomeUnknown
            return result
        } catch (_: Exception) {
            // A dispatched Firestore transaction can commit before its acknowledgement is lost.
            return VoteWriteResult.OutcomeUnknown
        } finally {
            synchronized(guard) {
                inFlight.remove(key)
                if (result is VoteWriteResult.OutcomeUnknown) uncertain.add(key)
            }
        }
    }
}
