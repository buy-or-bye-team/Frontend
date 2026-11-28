package com.example.buyorbye.data.feed

import com.example.buyorbye.data.feed.read.WishReadAccessPolicy
import com.example.buyorbye.data.feed.read.WishReadDocument
import com.example.buyorbye.data.feed.read.WishReadMapper
import java.time.Instant

internal enum class Participation(val closedMessage: String) {
    Vote("Voting is closed because the result has been posted."),
    Create("Comments are closed because the result has been posted."),
    Edit("Comments can no longer be edited after the result is posted."),
    Delete("Comments can no longer be deleted after the result is posted."),
    Restore("Comments can no longer be restored after the result is posted.")
}

/** Evaluated from transaction reads on each attempt, before any write. */
internal fun participationFailure(
    action: Participation, wishId: String, fields: Map<String, Any?>?, uid: String,
    viewer: Map<String, Any?>?, now: Instant, alreadyRestored: Boolean = false,
): String? {
    if (fields == null) return "Wish not found."
    val wish = WishReadMapper.map(WishReadDocument(wishId, fields), uid, null)?.wish
        ?: return "Wish state could not be verified."
    if (viewer == null || viewer["uid"] != uid) return "Could not verify your profile."
    val raw = viewer["followingIds"]
    if (raw != null && (raw !is List<*> || raw.any { it !is String })) return "Could not verify followed users."
    val following = (raw as? List<*>)?.filterIsInstance<String>().orEmpty().toSet()
    if (!WishReadAccessPolicy.canRead(wish.scope, wish.authorUserId, uid, following, wishId))
        return "This wish is only visible to followers."
    if (action == Participation.Restore && alreadyRestored) return null
    if (wish.purchaseStatus != PurchaseStatus.Voting) return action.closedMessage
    if (action == Participation.Vote) {
        if (wish.authorUserId == uid) return "You cannot vote on your own wish."
        if (!wish.openForVoting(now)) return "Voting has ended for this wish."
    }
    return null
}
