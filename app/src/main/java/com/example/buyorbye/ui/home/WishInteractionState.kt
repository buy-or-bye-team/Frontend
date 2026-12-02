package com.example.buyorbye.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Mock interactions owned by one signed-in Main session. Wishes remain in the feed repository. */
class WishInteractionState(val viewerId: String = MockViewerId) {
    var likedIds by mutableStateOf<Set<String>>(emptySet())
        private set

    var hiddenIds by mutableStateOf<Set<String>>(emptySet())
        private set

    var reportedIds by mutableStateOf<Set<String>>(emptySet())
        private set

    var reportedUserIds by mutableStateOf<Set<String>>(emptySet())
        private set

    fun toggleLiked(wishId: String) {
        if (wishId in likedIds) {
            likedIds = likedIds - wishId
        } else {
            likedIds = likedIds + wishId
        }
    }

    /** Mock Wishes have no server like count; this session contributes either zero or one. */
    fun likeCount(wishId: String): Int = if (wishId in likedIds) 1 else 0

    fun hide(wishId: String) {
        hiddenIds = hiddenIds + wishId
    }

    fun restore(wishId: String) {
        hiddenIds = hiddenIds - wishId
    }

    fun clear() {
        likedIds = emptySet()
        hiddenIds = emptySet()
        reportedIds = emptySet()
        reportedUserIds = emptySet()
    }

    /** One viewer's irreversible author exclusion, independent of reversible per-Wish hiding. */
    fun report(wish: com.example.buyorbye.data.feed.Wish, reason: String): Result<Unit> {
        if (reason.trim().isEmpty()) return Result.failure(IllegalArgumentException("Please enter a reason for the report."))
        if (wish.authorUserId == viewerId) return Result.failure(IllegalArgumentException("You cannot report your own wish."))
        if (wish.id in reportedIds) return Result.failure(IllegalStateException("You already reported this wish."))
        reportedIds = reportedIds + wish.id
        wish.authorUserId?.takeIf { it.isNotBlank() }?.let { reportedUserIds = reportedUserIds + it }
        return Result.success(Unit)
    }
}
