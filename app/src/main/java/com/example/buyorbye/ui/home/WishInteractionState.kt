package com.example.buyorbye.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Mock interactions owned by one signed-in Main session. Wishes remain in the feed repository. */
class WishInteractionState {
    var interestedIds by mutableStateOf<Set<String>>(emptySet())
        private set

    var hiddenIds by mutableStateOf<Set<String>>(emptySet())
        private set

    var reportedIds by mutableStateOf<Set<String>>(emptySet())
        private set

    fun toggleInterested(wishId: String) {
        interestedIds = if (wishId in interestedIds) interestedIds - wishId else interestedIds + wishId
    }

    fun hide(wishId: String) {
        hiddenIds = hiddenIds + wishId
    }

    fun restore(wishId: String) {
        hiddenIds = hiddenIds - wishId
    }

    /** Returns false for a duplicate mock report. Nothing is sent to a server. */
    fun report(wishId: String): Boolean {
        if (wishId in reportedIds) return false
        reportedIds = reportedIds + wishId
        return true
    }
}
