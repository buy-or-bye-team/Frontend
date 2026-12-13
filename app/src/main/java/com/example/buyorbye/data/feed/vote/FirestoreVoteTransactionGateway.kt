package com.example.buyorbye.data.feed.vote

import com.example.buyorbye.data.feed.VoteChoice
import com.example.buyorbye.data.feed.Participation
import com.example.buyorbye.data.feed.participationFailure
import java.time.Instant
import java.time.Clock
import com.example.buyorbye.data.feed.ParticipationStore
import com.example.buyorbye.data.feed.FirestoreParticipationStore
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException

/** PR9 vote-only SDK gateway; no comment submission or combined History. */
class FirestoreVoteTransactionGateway(
    auth: FirebaseAuth = FirebaseAuth.getInstance(),
    firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) : VoteTransactionGateway by VoteTransactionOperation(FirestoreParticipationStore(auth, firestore))

internal class VoteTransactionOperation(
    private val store: ParticipationStore,
    private val clock: Clock = Clock.systemUTC(),
) : VoteTransactionGateway {
    override val authenticatedUserId get() = store.authenticatedUserId

    override suspend fun submit(request: VoteWriteRequest): VoteWriteResult {
        val uid = request.userId
        if (authenticatedUserId != uid) return VoteWriteResult.ConfirmedFailure("Sign in again before voting.")
        val wishRef = "wishes/${request.wishId}"
        val voteRef = "$wishRef/votes/$uid"
        val voterRef = "users/$uid"
        val userVoteRef = "$voterRef/userVotes/${request.wishId}"
        // Stable IDs across the retryable transaction callback.
        val historyId = store.newId("$voterRef/pointHistory")
        val historyRef = "$voterRef/pointHistory/$historyId"
        val alertId = store.newId("users/$uid/alerts")
        val choice = if (request.choice == VoteChoice.Buy) "BUY" else "BYE"
        return try {
            val earned = store.transaction { transaction ->
                if (authenticatedUserId != uid) throw Rejected("Sign in again before voting.")
                val wish = transaction.get(wishRef)
                val oldVote = transaction.get(voteRef)
                val voter = transaction.get(voterRef)
                val now = clock.millis()
                participationFailure(Participation.Vote, request.wishId, wish, uid, voter, Instant.ofEpochMilli(now))
                    ?.let { throw Rejected(it) }
                val authorId = (wish?.get("authorId") as? String).orEmpty()
                val previous = when ((oldVote?.get("choice") as? String)?.uppercase()) {
                    "BUY" -> VoteChoice.Buy
                    "BYE" -> VoteChoice.Bye
                    else -> null
                }
                val effect = VoteTransactionPolicy.effect(previous, request.choice,
                    ((wish?.get("buyCount") as? Number)?.toLong() ?: 0L).toInt(),
                    ((wish?.get("byeCount") as? Number)?.toLong() ?: 0L).toInt(), request.voteRewardPoints)
                val earnedPoints = effect.earnedPoints
                val nickname = request.voterNickname.ifBlank { (voter?.get("nickname") as? String).orEmpty() }
                    .ifBlank { "Anonymous" }

                if (effect.changed) {
                    val voteFields = mapOf(
                        "userId" to uid,
                        "choice" to choice,
                        "createdAt" to (((oldVote?.get("createdAt") as? Number)?.toLong() ?: 0L).takeIf { it > 0L } ?: now),
                        "updatedAt" to if (effect.first) 0L else now,
                    )
                    transaction.set(voteRef, voteFields)
                    transaction.set(userVoteRef, voteFields)
                    transaction.update(wishRef, mapOf("buyCount" to effect.buyCount,
                        "byeCount" to effect.byeCount))
                }
                if (earnedPoints > 0) {
                    transaction.increment(voterRef, "points", earnedPoints.toLong())
                    transaction.set(historyRef, mapOf("historyId" to historyId,
                        "amount" to earnedPoints,
                        "reason" to "Voted",
                        "createdAt" to now))
                }
                if (effect.first && authorId.isNotBlank()) {
                    val alertRef = "users/$authorId/alerts/$alertId"
                    transaction.set(alertRef, mapOf(
                        "alertId" to alertId, "targetUserId" to authorId,
                        "type" to "VOTE", "actorId" to uid, "actorNickname" to nickname,
                        "wishId" to request.wishId, "wishTitle" to (wish?.get("title") as? String).orEmpty(),
                        "message" to "@${nickname.removePrefix("@")} voted ${request.choice.name} on your wish",
                        "voterChoice" to choice, "resultStatus" to "", "satisfactionRating" to 0f,
                        "purchaseReview" to "", "isRead" to false, "createdAt" to now,
                    ))
                }
                earnedPoints
            }
            VoteWriteResult.Success(earned)
        } catch (error: Rejected) {
            VoteWriteResult.ConfirmedFailure(error.message ?: "Vote rejected.")
        } catch (error: FirebaseFirestoreException) {
            when (error.code) {
                FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                    VoteWriteResult.ConfirmedFailure("Sign in again to continue.")
                FirebaseFirestoreException.Code.PERMISSION_DENIED,
                FirebaseFirestoreException.Code.INVALID_ARGUMENT ->
                    VoteWriteResult.ConfirmedFailure("Vote was rejected by the server.")
                else -> VoteWriteResult.OutcomeUnknown
            }
        } catch (_: Exception) {
            VoteWriteResult.OutcomeUnknown
        }
    }

    private class Rejected(message: String) : IllegalStateException(message)
}
