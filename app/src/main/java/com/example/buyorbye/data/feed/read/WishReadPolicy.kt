package com.example.buyorbye.data.feed.read

import com.example.buyorbye.data.feed.FeedScope

/** Backend legacy spellings are normalized once for feed and future detail reads. */
object WishVisibilityNormalizer {
    fun normalize(raw: String?): FeedScope? = when (raw?.trim()?.uppercase()) {
        "ALL" -> FeedScope.Public
        "FRIENDS", "FRIEND", "친구" -> FeedScope.Friends
        else -> null
    }
}

object WishReadAccessPolicy {
    fun canRead(
        visibility: FeedScope?,
        authorId: String?,
        currentUserId: String?,
        followingIds: Set<String>,
        hiddenWishIds: Set<String>,
        wishId: String,
    ): Boolean {
        if (visibility == null || authorId.isNullOrBlank() || currentUserId.isNullOrBlank() || wishId.isBlank()) return false
        if (wishId in hiddenWishIds) return false
        return visibility == FeedScope.Public || authorId == currentUserId || authorId in followingIds
    }
}
