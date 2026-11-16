package com.example.buyorbye.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Mock interactions owned by one signed-in Main session. Wishes remain in the feed repository. */
class WishInteractionState {
    var likedIds by mutableStateOf<Set<String>>(emptySet())
        private set

    var hiddenIds by mutableStateOf<Set<String>>(emptySet())
        private set

    var reportedIds by mutableStateOf<Set<String>>(emptySet())
        private set

    fun toggleLiked(wishId: String) {
        if (wishId in likedIds) {
            likedIds = likedIds - wishId
        } else {
            hiddenIds = hiddenIds - wishId
            likedIds = likedIds + wishId
        }
    }

    /** Mock Wishes have no server like count; this session contributes either zero or one. */
    fun likeCount(wishId: String): Int = if (wishId in likedIds) 1 else 0

    fun hide(wishId: String) {
        likedIds = likedIds - wishId
        hiddenIds = hiddenIds + wishId
    }

    fun restore(wishId: String) {
        hiddenIds = hiddenIds - wishId
    }

    fun clear() {
        likedIds = emptySet()
        hiddenIds = emptySet()
        reportedIds = emptySet()
    }

    /** Returns false for a duplicate mock report. Nothing is sent to a server. */
    fun report(wishId: String): Boolean {
        if (wishId in reportedIds) return false
        reportedIds = reportedIds + wishId
        return true
    }
}
