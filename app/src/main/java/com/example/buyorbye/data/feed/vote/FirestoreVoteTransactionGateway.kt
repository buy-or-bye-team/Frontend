package com.example.buyorbye.data.feed.vote

import com.example.buyorbye.data.feed.VoteChoice
import com.example.buyorbye.data.feed.commentCountUpdate
import com.example.buyorbye.data.feed.Participation
import com.example.buyorbye.data.feed.participationFailure
import java.time.Instant
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.tasks.await

/** Mirrors the reference Backend's submitVoteAndComment transaction without a second reward write. */
class FirestoreVoteTransactionGateway(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) : VoteTransactionGateway {
    override val authenticatedUserId: String? get() = auth.currentUser?.uid

    override suspend fun submit(request: VoteWriteRequest): VoteWriteResult {
        val uid = request.userId
        if (authenticatedUserId != uid) return VoteWriteResult.ConfirmedFailure("Sign in again before voting.")
        val wishRef = firestore.collection("wishes").document(request.wishId)
        val voteRef = wishRef.collection("votes").document(uid)
        val voterRef = firestore.collection("users").document(uid)
        val userVoteRef = voterRef.collection("userVotes").document(request.wishId)
        // Allocate once per app request, outside Firestore's retryable transaction callback.
        val commentRef = wishRef.collection("comments").document()
        val historyRef = voterRef.collection("pointHistory").document()
        val alertId = firestore.collection("users").document(uid).collection("alerts").document().id
        val comment = request.commentText.trim()
        val choice = if (request.choice == VoteChoice.Buy) "BUY" else "BYE"
        return try {
            val earned = firestore.runTransaction { transaction ->
                if (authenticatedUserId != uid) throw Rejected("Sign in again before voting.")
                val wish = transaction.get(wishRef)
                val oldVote = transaction.get(voteRef)
                val voter = transaction.get(voterRef)
                val now = System.currentTimeMillis()
                participationFailure(Participation.Vote, wish.id, wish.data, uid, voter.data, Instant.ofEpochMilli(now))
                    ?.let { throw Rejected(it) }
                val authorId = wish.getString("authorId").orEmpty()
                val previous = when (oldVote.getString("choice")?.uppercase()) {
                    "BUY" -> VoteChoice.Buy
                    "BYE" -> VoteChoice.Bye
                    else -> null
                }
                val effect = VoteTransactionPolicy.effect(previous, request.choice,
                    (wish.getLong("buyCount") ?: 0L).toInt(),
                    (wish.getLong("byeCount") ?: 0L).toInt(), comment.isNotEmpty())
                val earnedPoints = effect.earnedPoints
                val nickname = request.voterNickname.ifBlank { voter.getString("nickname").orEmpty() }
                    .ifBlank { "Anonymous" }

                if (effect.changed) {
                    val voteFields = mapOf(
                        "userId" to uid,
                        "choice" to choice,
                        "createdAt" to ((oldVote.getLong("createdAt") ?: 0L).takeIf { it > 0L } ?: now),
                        "updatedAt" to if (effect.first) 0L else now,
                    )
                    transaction.set(voteRef, voteFields)
                    transaction.set(userVoteRef, voteFields)
                    transaction.update(wishRef, mapOf("buyCount" to effect.buyCount,
                        "byeCount" to effect.byeCount))
                }
                if (comment.isNotEmpty()) {
                    transaction.set(commentRef, mapOf(
                        "commentId" to commentRef.id, "wishId" to request.wishId,
                        "authorId" to uid, "authorNickname" to nickname,
                        "authorProfileUrl" to request.voterProfileUrl, "voteChoice" to choice,
                        "content" to comment, "createdAt" to now,
                    ))
                    transaction.update(wishRef, commentCountUpdate(FieldValue.increment(1L)))
                }
                if (earnedPoints > 0) {
                    transaction.update(voterRef, "points", FieldValue.increment(earnedPoints.toLong()))
                    transaction.set(historyRef, mapOf("historyId" to historyRef.id,
                        "amount" to earnedPoints,
                        "reason" to if (comment.isEmpty()) "Voted" else "Voted and commented",
                        "createdAt" to now))
                }
                if (effect.first && authorId.isNotBlank()) {
                    val alertRef = firestore.collection("users").document(authorId)
                        .collection("alerts").document(alertId)
                    transaction.set(alertRef, mapOf(
                        "alertId" to alertRef.id, "targetUserId" to authorId,
                        "type" to "VOTE", "actorId" to uid, "actorNickname" to nickname,
                        "wishId" to request.wishId, "wishTitle" to wish.getString("title").orEmpty(),
                        "message" to "@${nickname.removePrefix("@")} voted ${request.choice.name} on your wish",
                        "voterChoice" to choice, "resultStatus" to "", "satisfactionRating" to 0f,
                        "purchaseReview" to "", "isRead" to false, "createdAt" to now,
                    ))
                }
                earnedPoints
            }.await()
            VoteWriteResult.Success(earned, comment.isNotEmpty())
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
