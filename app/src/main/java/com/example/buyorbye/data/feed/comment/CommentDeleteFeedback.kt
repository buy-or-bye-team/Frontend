package com.example.buyorbye.data.feed.comment

import com.example.buyorbye.data.feed.PurchaseStatus
import com.example.buyorbye.data.feed.Wish

internal const val PURCHASE_RESULT_COMMENT_DELETE_MESSAGE =
    "This wish already has a confirmed purchase result. Comments can no longer be deleted."

internal fun purchaseResultDeleteMessage(wish: Wish?): String? =
    if (wish != null && wish.isAccessible && wish.purchaseStatus != PurchaseStatus.Voting)
        PURCHASE_RESULT_COMMENT_DELETE_MESSAGE else null

/** UI decision shared by both My Comments routes. Inaccessible rows never dispatch a delete. */
internal fun requestCommentDelete(wish: Wish, delete: () -> Unit): String? {
    if (!wish.isAccessible) return null
    purchaseResultDeleteMessage(wish)?.let { return it }
    delete()
    return null
}
