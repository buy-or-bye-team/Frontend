package com.example.buyorbye.data.feed.write

import com.example.buyorbye.data.feed.FeedScope
import com.example.buyorbye.data.feed.WishCategory
import java.time.Instant

/** Long cents are converted to Firestore Double only while exactly representable. */
internal object WishWritePolicy {
    const val POINT_COST = 30
    const val MAX_IMAGES = 5
    const val MAX_EXACT_DOUBLE_CENTS = 9_007_199_254_740_991L

    fun validate(request: WishWriteRequest, now: Instant): Result<ValidatedWishWrite> {
        if (request.userId.isBlank() || request.operationId.isBlank())
            return Result.failure(IllegalArgumentException("User and operation IDs are required."))
        val title = request.title.trim()
        if (title.isBlank()) return Result.failure(IllegalArgumentException("Product name is required."))
        if (request.priceMinorUnits <= 0L || request.priceMinorUnits > MAX_EXACT_DOUBLE_CENTS)
            return Result.failure(IllegalArgumentException("Price cannot be represented exactly in cents."))
        if (request.photoUriStrings.size > MAX_IMAGES || request.photoUriStrings.any { it.isBlank() } ||
            request.photoUriStrings.distinct().size != request.photoUriStrings.size)
            return Result.failure(IllegalArgumentException("Choose up to five distinct photos."))
        if (request.endsAt != null && !request.endsAt.isAfter(now))
            return Result.failure(IllegalArgumentException("End time must be in the future."))
        if (request.endsAt != null && runCatching { request.endsAt.toEpochMilli() }.isFailure)
            return Result.failure(IllegalArgumentException("End time cannot be stored as milliseconds."))
        return Result.success(ValidatedWishWrite(title, request.priceMinorUnits, request.category,
            request.visibility, request.description.trim(), request.photoUriStrings.toList(),
            request.endsAt, request.isUrgent))
    }

    fun wishFields(id: String, userId: String, authorNickname: String, authorProfileUrl: String,
        wish: ValidatedWishWrite, imageUrls: List<String>, createdAt: Long): Map<String, Any> {
        require(id.isNotBlank() && userId.isNotBlank() && imageUrls.size <= MAX_IMAGES)
        return mapOf(
            "wishId" to id,
            "authorId" to userId,
            "authorNickname" to authorNickname,
            "authorProfileUrl" to authorProfileUrl,
            "title" to wish.title,
            "price" to wish.priceMinorUnits.toDouble(),
            "currencyCode" to "USD",
            "category" to wish.category.toDtoCategory(),
            "description" to wish.description,
            "imageUrl" to imageUrls.firstOrNull().orEmpty(),
            "imageUrls" to imageUrls,
            "visibility" to when (wish.visibility) { FeedScope.Public -> "ALL"; FeedScope.Friends -> "FRIENDS" },
            "isUrgent" to wish.isUrgent,
            "deadlineMillis" to (wish.endsAt?.toEpochMilli() ?: 0L),
            "buyCount" to 0,
            "byeCount" to 0,
            "commentCount" to 0,
            "likedUserIds" to emptyList<String>(),
            "status" to "VOTING",
            "satisfactionRating" to 0f,
            "purchaseReview" to "",
            "aiCommentSummary" to "",
            "aiSummaryUpdatedAt" to 0L,
            "createdAt" to createdAt,
        )
    }

    fun pointHistoryFields(id: String, title: String, createdAt: Long): Map<String, Any> = mapOf(
        "historyId" to id,
        "amount" to -POINT_COST,
        "reason" to "Wish posted ($title)",
        "createdAt" to createdAt,
    )

    private fun WishCategory.toDtoCategory(): String = when (this) {
        WishCategory.Electronics -> "Electronics"
        WishCategory.Beauty -> "Beauty"
        WishCategory.Fashion -> "Fashion"
        WishCategory.Home -> "Home"
        WishCategory.Food -> "Food"
        WishCategory.Hobby -> "Hobby"
        WishCategory.Other -> "Other"
    }
}
