package com.example.buyorbye.data.social

import com.example.buyorbye.data.feed.FeedScope
import com.example.buyorbye.data.feed.read.ReadSnapshot
import com.example.buyorbye.data.feed.read.WishReadDocument
import com.example.buyorbye.data.feed.read.WishReadStatus
import com.example.buyorbye.data.model.AlertDto
import com.example.buyorbye.data.model.AlertType
import com.example.buyorbye.data.model.PointHistoryDto
import com.example.buyorbye.data.review.OwnerReviewRead
import com.example.buyorbye.data.review.ownerReview
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/** Integration copy of the Backend purchase transaction. The app links no Backend Gradle module. */
internal class FirebaseSocialRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
) {
    suspend fun completePurchaseReview(
        wishId: String,
        authorId: String,
        satisfactionRating: Float,
        purchaseReview: String,
        bonusPoints: Int = 15,
        finalStatus: String = "BOUGHT",
    ): Result<Int> {
        return try {
            require(authorId.isNotBlank() && '/' !in authorId && auth.currentUser?.uid == authorId)
            require(wishId.isNotBlank() && '/' !in wishId)
            val normalized = finalStatus.trim().uppercase()
            require(normalized == "BOUGHT" || normalized == "NOT_BOUGHT")
            val wishRef = db.collection("wishes").document(wishId)
            val users = db.collection("users")
            val userRef = users.document(authorId)
            val historyRef = userRef.collection("pointHistory").document()
            val voteSnapshot = wishRef.collection("votes").get(Source.SERVER).await()
            require(!voteSnapshot.metadata.isFromCache && !voteSnapshot.metadata.hasPendingWrites())
            val voters = voteSnapshot.documents.mapNotNull { doc ->
                require(!doc.metadata.isFromCache && !doc.metadata.hasPendingWrites())
                val choice = doc.getString("choice")?.trim()?.uppercase()
                if (choice != "BUY" && choice != "BYE") return@mapNotNull null
                val voter = doc.getString("userId").orEmpty().ifBlank { doc.id }
                require(voter == doc.id) { "Conflicting vote identity." }
                voter to choice
            }
            val earned = db.runTransaction { transaction ->
                val snap = transaction.get(wishRef)
                val author = transaction.get(userRef)
                require(auth.currentUser?.uid == authorId) { "Session changed." }
                val doc = snap.data?.let { WishReadDocument(snap.id, it, snap.metadata.hasPendingWrites()) }
                val owner = ownerReview(authorId, wishId, ReadSnapshot(doc, snap.metadata.isFromCache))
                // Recheck on every transaction attempt in case visibility or ownership changed.
                require(owner is OwnerReviewRead.Content && owner.canSave) { "Review unavailable." }
                val followers = if (owner.status == WishReadStatus.Voting && owner.item.wish.scope == FeedScope.Friends) {
                    require(author.exists() && author.getString("uid") == authorId)
                    val ids = author.get("followerIds")
                    require(ids is List<*> && ids.all { it is String }) { "Unverified follower list." }
                    ids.filterIsInstance<String>().toSet()
                } else emptySet()
                val effects = reviewEffects(owner.status, owner.item.wish.scope, authorId, followers, voters, bonusPoints)
                val trimmed = purchaseReview.trim()
                transaction.update(wishRef, mapOf("status" to normalized,
                    "satisfactionRating" to satisfactionRating, "purchaseReview" to trimmed))
                val points = effects.reward
                if (points > 0) {
                    transaction.update(userRef, "points", FieldValue.increment(points.toLong()))
                    transaction.set(historyRef, PointHistoryDto(historyRef.id, points, "Purchase review bonus"))
                }
                val nickname = owner.item.wish.authorNickname
                val title = owner.item.wish.title
                val now = System.currentTimeMillis()
                effects.recipients.forEach { (voterId, choice) ->
                    val alert = users.document(voterId).collection("alerts").document()
                    transaction.set(alert, AlertDto(alertId = alert.id, targetUserId = voterId,
                        type = AlertType.RESULT, actorId = authorId, actorNickname = nickname,
                        wishId = wishId, wishTitle = title,
                        message = "@${nickname.removePrefix("@")} posted the result for $title",
                        voterChoice = choice, resultStatus = normalized,
                        satisfactionRating = satisfactionRating, purchaseReview = trimmed, createdAt = now))
                }
                points
            }.await()
            Result.success(earned)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Result.failure(failure)
        }
    }
}

internal fun shouldReceiveResultAlert(visibility: FeedScope, owner: String, voter: String, followers: Set<String>): Boolean =
    voter.isNotBlank() && voter != owner && (visibility == FeedScope.Public || voter in followers)

internal data class ReviewEffects(val reward: Int, val recipients: List<Pair<String, String>>)

internal fun reviewEffects(previous: WishReadStatus?, scope: FeedScope, owner: String, followers: Set<String>,
    votes: List<Pair<String, String>>, bonus: Int): ReviewEffects {
    require(previous != null)
    if (previous != WishReadStatus.Voting) return ReviewEffects(0, emptyList())
    return ReviewEffects(bonus.coerceAtLeast(0), votes.filter { shouldReceiveResultAlert(scope, owner, it.first, followers) })
}
