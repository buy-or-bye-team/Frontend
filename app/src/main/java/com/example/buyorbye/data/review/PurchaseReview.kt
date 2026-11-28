package com.example.buyorbye.data.review

import com.example.buyorbye.data.feed.FeedScope
import com.example.buyorbye.data.feed.read.ReadSnapshot
import com.example.buyorbye.data.feed.read.WishReadDocument
import com.example.buyorbye.data.feed.read.WishReadItem
import com.example.buyorbye.data.feed.read.WishReadMapper
import com.example.buyorbye.data.feed.read.WishReadStatus

data class PurchaseReviewInput(val bought: Boolean, val rating: Float, val text: String) {
    internal val finalStatus get() = if (bought) "BOUGHT" else "NOT_BOUGHT"
    internal fun valid() = if (bought) rating in 1f..5f && text.isNotBlank() &&
        text.codePointCount(0, text.length) <= 200 else rating == 0f && text.isEmpty()
}

internal sealed interface OwnerReviewRead {
    data object Loading : OwnerReviewRead
    data object Unavailable : OwnerReviewRead
    data object Error : OwnerReviewRead
    data class Content(val item: WishReadItem) : OwnerReviewRead {
        val status get() = item.metadata.status
        val canSave get() = status != null
        val existing get() = when (status) {
            WishReadStatus.Bought, WishReadStatus.NotBought -> PurchaseReviewInput(
                status == WishReadStatus.Bought, item.metadata.satisfactionRating ?: 0f,
                item.metadata.purchaseReview.orEmpty())
            else -> null
        }
    }
}

internal fun ownerReview(uid: String, wishId: String, snapshot: ReadSnapshot<WishReadDocument?>): OwnerReviewRead {
    if (snapshot.fromCache || snapshot.hasPendingWrites || snapshot.value?.hasPendingWrites == true)
        return OwnerReviewRead.Loading
    val doc = snapshot.value ?: return OwnerReviewRead.Unavailable
    if (uid.isBlank() || doc.documentId != wishId || doc.fields["authorId"] != uid) return OwnerReviewRead.Unavailable
    val item = WishReadMapper.map(doc, uid, null) ?: return OwnerReviewRead.Error
    return OwnerReviewRead.Content(item)
}
