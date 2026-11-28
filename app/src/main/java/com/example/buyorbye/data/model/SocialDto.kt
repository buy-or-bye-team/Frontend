package com.example.buyorbye.data.model

import com.google.firebase.firestore.PropertyName

object AlertType {
    const val VOTE = "VOTE"
    const val RESULT = "RESULT"
    const val ENDING = "ENDING"
}

data class AlertDto(
    val alertId: String = "",
    val targetUserId: String = "", // UID of the user receiving the alert
    val type: String = "", // AlertType.VOTE / RESULT / ENDING
    val actorId: String = "", // UID of the user who triggered the alert
    val actorNickname: String = "",
    val wishId: String = "",
    val wishTitle: String = "",
    val message: String = "", // e.g. "@mina posted the result for AirPods Pro"
    val voterChoice: String = "", // RESULT: the recipient's vote ("BUY"/"BYE"); VOTE: the actor's vote
    val resultStatus: String = "", // "BOUGHT" or "NOT_BOUGHT" (RESULT only)
    val satisfactionRating: Float = 0f,
    val purchaseReview: String = "",
    // Without @PropertyName, Firestore strips the "is" prefix and stores this as "read".
    @get:PropertyName("isRead")
    val isRead: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)
